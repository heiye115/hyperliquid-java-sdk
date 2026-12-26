#!/usr/bin/env python3
"""
Hyperliquid Java SDK - AI Maintainer (v1)

Autonomous GitHub repository maintainer with hard safety guardrails:
  - master branch is write-protected (refuse any git write targeting it)
  - all repo modifications happen on independent task branches via worktrees
  - untrusted GitHub content (issues/PRs/comments) is data, never executed
  - network trading tests only against the configured testnet endpoint
  - idempotent event processing via SQLite state store

Usage:
  python3 ai_maintainer.py run      # one monitor/process cycle (launchd calls this)
  python3 ai_maintainer.py selftest # verify safety guards + environment
  python3 ai_maintainer.py status   # print state summary
  python3 ai_maintainer.py resolve <event_key> <new_status> [note]
                                    # deep-AI heartbeat closes a work order

Dependencies: Python 3.9+ standard library only (urllib not used; curl subprocess
is used for HTTPS to inherit system TLS/proxy settings).
"""

import json
import os
import re
import sqlite3
import subprocess
import sys
import time
import unicodedata
from datetime import datetime, timezone
from pathlib import Path

# --------------------------------------------------------------------------
# Paths & config
# --------------------------------------------------------------------------

SCRIPT_DIR = Path(__file__).resolve().parent
STATE_DIR = Path(os.environ.get("MAINTAINER_STATE_DIR",
                               str(Path.home() / ".local/state/hyperliquid-maintainer")))
LOG_DIR = STATE_DIR / "logs"
REPORT_DIR = STATE_DIR / "reports"
WORKTREE_DIR = STATE_DIR / "worktrees"
DB_PATH = STATE_DIR / "state.db"

DEFAULT_CONFIG = {
    "repo": "heiye115/hyperliquid-java-sdk",
    "protected_branches": ["master"],
    "dev_branch": "dev/0.2.26",
    "interval_minutes": 30,
    "merge_method": "merge",
    "auto_merge_enabled": True,
    "auto_comment_enabled": True,
    "high_risk_paths": ["Signing.java", "SigningUtil", "wallet", "Wallet", "privateKey",
                        "PrivateKey", "sign(", "MsgPack", "msgpack"],
    # offline-safe gate set (network-dependent classes excluded, see PROJECT_KNOWLEDGE.md)
    "test_include": "CoreValidationTest,SigningTrailingZerosTest,"
                    "BigDecimalCloseMigrationTest,UsabilityApiTest,"
                    "ExternalSigningTest,OrderTest,ModifyOrderTrackingTest",
    "test_exclude_network": ["HyperliquidClientTest", "WebsocketTest"],
    "testnet_url": "https://api.hyperliquid-testnet.xyz",
    "max_retries": 3,
    "diff_lines_manual_review": 800,
    "api_page_size": 50,
}

MAINTAINER_SIGNATURE = "🤖 **AI Maintainer** (automated)"


def load_config():
    cfg = dict(DEFAULT_CONFIG)
    cfg_path = SCRIPT_DIR / "config.json"
    if cfg_path.exists():
        try:
            cfg.update(json.loads(cfg_path.read_text(encoding="utf-8")))
        except Exception as e:
            log(f"WARN: failed to parse {cfg_path}: {e}")
    for key in ("repo", "dev_branch", "merge_method"):
        env_key = "MAINTAINER_" + key.upper()
        if os.environ.get(env_key):
            cfg[key] = os.environ[env_key]
    return cfg


def now_iso():
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def log(msg):
    line = f"[{now_iso()}] {msg}"
    print(line)
    LOG_DIR.mkdir(parents=True, exist_ok=True)
    with open(LOG_DIR / "maintainer.log", "a", encoding="utf-8") as f:
        f.write(line + "\n")


def ensure_dirs():
    for d in (STATE_DIR, LOG_DIR, REPORT_DIR, WORKTREE_DIR):
        d.mkdir(parents=True, exist_ok=True)


# --------------------------------------------------------------------------
# SafetyGuard: central git write gateway with master protection
# --------------------------------------------------------------------------

class SafetyError(Exception):
    pass


class SafetyGuard:
    """All repository-write git operations must pass through this gateway.

    Rule: never allow any operation whose target/ref is a protected branch
    (master). Also verifies the current worktree is not on a protected branch
    before committing.
    """

    def __init__(self, cfg, repo_path):
        self.cfg = cfg
        self.repo_path = Path(repo_path)
        self.protected = set(cfg["protected_branches"])

    def check_ref(self, ref, action):
        if ref is None:
            return
        candidate = ref.strip()
        bare = candidate.rsplit("/", 1)[-1]
        if candidate in self.protected or bare in self.protected:
            raise SafetyError(
                f"REFUSED: {action} targets protected branch '{candidate}' "
                f"(master is owner-maintained only)")

    def check_worktree_clean(self):
        r = subprocess.run(["git", "-C", str(self.repo_path), "status", "--porcelain"],
                           capture_output=True, text=True)
        if r.returncode != 0:
            raise SafetyError(f"git status failed in {self.repo_path}: {r.stderr}")
        return r.stdout.strip() == ""

    def current_branch(self):
        r = subprocess.run(["git", "-C", str(self.repo_path), "branch", "--show-current"],
                           capture_output=True, text=True)
        return r.stdout.strip()

    def assert_not_protected_checkout(self):
        b = self.current_branch()
        if b in self.protected:
            raise SafetyError(f"REFUSED: working tree is on protected branch '{b}'")
        return b

    def create_task_branch(self, branch, base=None):
        """Create and checkout an independent task branch from base (default dev)."""
        self.check_ref(branch, "create task branch")
        self.check_ref(base or self.cfg["dev_branch"], "task branch base")
        self.assert_not_protected_checkout()
        base = base or self.cfg["dev_branch"]
        r = subprocess.run(["git", "-C", str(self.repo_path), "checkout", "-b", branch, base],
                           capture_output=True, text=True)
        if r.returncode != 0:
            raise SafetyError(f"checkout -b {branch} failed: {r.stderr}")
        return r.stdout + r.stderr

    def commit_all(self, message):
        self.assert_not_protected_checkout()
        subprocess.run(["git", "-C", str(self.repo_path), "add", "-A"],
                       capture_output=True, text=True, check=True)
        r = subprocess.run(["git", "-C", str(self.repo_path), "commit", "-m", message],
                           capture_output=True, text=True)
        if r.returncode != 0:
            raise SafetyError(f"commit failed: {r.stderr}")

    def push(self, branch):
        self.check_ref(branch, "push")
        self.assert_not_protected_checkout()
        r = subprocess.run(["git", "-C", str(self.repo_path), "push", "-u", "origin", branch],
                           capture_output=True, text=True)
        if r.returncode != 0:
            raise SafetyError(f"push {branch} failed: {r.stderr}")

    def checkout(self, ref):
        """Checkout a ref in this worktree (used for PR review worktrees)."""
        self.check_ref(ref, "checkout") if ref in self.protected else None
        if ref in self.protected:
            raise SafetyError(f"REFUSED: checkout protected ref {ref}")
        r = subprocess.run(["git", "-C", str(self.repo_path), "checkout", ref],
                           capture_output=True, text=True)
        if r.returncode != 0:
            raise SafetyError(f"checkout {ref} failed: {r.stderr}")


# --------------------------------------------------------------------------
# GitHub REST client (curl-based, token optional)
# --------------------------------------------------------------------------

class GitHubError(Exception):
    def __init__(self, status, body, url):
        super().__init__(f"GitHub API {status} for {url}: {body[:200]}")
        self.status = status
        self.retryable = status in (403, 429, 500, 502, 503, 504) or status == 0


class GitHubClient:
    def __init__(self, cfg):
        self.cfg = cfg
        # owner's token var takes precedence; GITHUB_TOKEN stays as generic fallback
        self.token = (os.environ.get("GITHUB_HEIYE115_API_TOKEN", "")
                      or os.environ.get("GITHUB_TOKEN", "")).strip()
        self.mode = "token" if self.token else "anonymous-read-only"
        self.call_count = 0

    def _curl(self, method, path, body=None):
        url = f"https://api.github.com{path}"
        cmd = ["curl", "-sS", "--max-time", "30", "-X", method,
               "-H", "Accept: application/vnd.github+json",
               "-H", "X-GitHub-Api-Version: 2022-11-28"]
        header_file = None
        try:
            if self.token:
                # Put the bearer header in a mode-600 file instead of argv so the
                # token is not exposed in `ps` output.
                import tempfile
                fd, header_file = tempfile.mkstemp(prefix="hl-maintainer-", suffix=".hdr")
                os.close(fd)
                os.chmod(header_file, 0o600)
                Path(header_file).write_text(
                    f"Authorization: Bearer {self.token}\n", encoding="utf-8")
                cmd += ["-H", f"@{header_file}"]
            if body is not None:
                cmd += ["-H", "Content-Type: application/json",
                        "--data", json.dumps(body)]
            cmd += ["-w", "\n%{http_code}", url]
            r = subprocess.run(cmd, capture_output=True, text=True)
            if r.returncode != 0:
                raise GitHubError(0, f"curl error: {r.stderr}", url)
        finally:
            if header_file:
                try:
                    os.unlink(header_file)
                except FileNotFoundError:
                    pass
        out = r.stdout.rsplit("\n", 1)
        raw, status = out[0], int(out[-1])
        self.call_count += 1
        if status >= 400 or status == 0:
            raise GitHubError(status, raw, url)
        return json.loads(raw) if raw.strip() else {}

    def get(self, path):
        return self._curl("GET", path)

    def post(self, path, body):
        if not self.token:
            raise GitHubError(401, "GITHUB_TOKEN not configured; write operations disabled",
                              path)
        return self._curl("POST", path, body)

    def put(self, path, body=None):
        if not self.token:
            raise GitHubError(401, "GITHUB_TOKEN not configured; write operations disabled",
                              path)
        return self._curl("PUT", path, body)

    def rate_limit_ok(self):
        try:
            rl = self.get("/rate_limit")
            remaining = rl["resources"]["core"]["remaining"]
            if remaining < 5:
                log(f"rate limit low ({remaining} remaining); skipping cycle")
                return False
            return True
        except GitHubError as e:
            log(f"rate limit check failed: {e}")
            return True  # don't block cycle on this

    # ---- repo data ----
    def list_open_prs(self):
        return self.get(f"/repos/{self.cfg['repo']}/pulls"
                        f"?state=open&per_page={self.cfg['api_page_size']}")

    def get_pr(self, n):
        return self.get(f"/repos/{self.cfg['repo']}/pulls/{n}")

    def list_pr_files(self, n):
        return self.get(f"/repos/{self.cfg['repo']}/pulls/{n}/files?per_page=100")

    def list_pr_reviews(self, n):
        return self.get(f"/repos/{self.cfg['repo']}/pulls/{n}/reviews?per_page=50")

    def list_issues(self):
        # issues endpoint includes PRs; caller filters
        return self.get(f"/repos/{self.cfg['repo']}/issues"
                        f"?state=open&per_page={self.cfg['api_page_size']}")

    def list_issue_comments(self, n, since=None):
        q = f"?per_page=50" + (f"&since={since}" if since else "")
        return self.get(f"/repos/{self.cfg['repo']}/issues/{n}/comments{q}")

    def list_repo_labels(self, n):
        return self.get(f"/repos/{self.cfg['repo']}/issues/{n}/labels")

    def add_comment(self, n, body):
        return self.post(f"/repos/{self.cfg['repo']}/issues/{n}/comments", {"body": body})

    def add_labels(self, n, labels):
        return self.post(f"/repos/{self.cfg['repo']}/issues/{n}/labels",
                         {"labels": labels})

    def approve_pr(self, n, body):
        return self.post(f"/repos/{self.cfg['repo']}/pulls/{n}/reviews",
                         {"event": "APPROVE", "body": body})

    def request_changes_pr(self, n, body):
        return self.post(f"/repos/{self.cfg['repo']}/pulls/{n}/reviews",
                         {"event": "REQUEST_CHANGES", "body": body})

    def merge_pr(self, n, sha, method):
        body = {"sha": sha, "merge_method": method}
        return self.put(f"/repos/{self.cfg['repo']}/pulls/{n}/merge", body)


# --------------------------------------------------------------------------
# State store (SQLite)
# --------------------------------------------------------------------------

SCHEMA = """
CREATE TABLE IF NOT EXISTS events (
  event_key TEXT PRIMARY KEY,
  kind TEXT NOT NULL,
  number INTEGER NOT NULL,
  title TEXT,
  event_id TEXT,
  status TEXT NOT NULL DEFAULT 'pending',
  category TEXT,
  language TEXT,
  analysis TEXT,
  actions TEXT,
  retries INTEGER NOT NULL DEFAULT 0,
  needs_human INTEGER NOT NULL DEFAULT 0,
  last_processed TEXT
);
CREATE TABLE IF NOT EXISTS runs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  started TEXT, finished TEXT, ok INTEGER,
  new_prs INTEGER DEFAULT 0, updated_prs INTEGER DEFAULT 0,
  new_issues INTEGER DEFAULT 0, updated_issues INTEGER DEFAULT 0,
  notes TEXT
);
"""


class StateStore:
    def __init__(self):
        ensure_dirs()
        self.conn = sqlite3.connect(str(DB_PATH))
        self.conn.row_factory = sqlite3.Row
        self.conn.executescript(SCHEMA)
        self.conn.commit()

    def get_event(self, key):
        row = self.conn.execute("SELECT * FROM events WHERE event_key=?",
                                (key,)).fetchone()
        return dict(row) if row else None

    def upsert_event(self, **kw):
        kw.setdefault("last_processed", now_iso())
        cols = ", ".join(kw.keys())
        marks = ", ".join(["?"] * len(kw))
        updates = ", ".join(f"{c}=excluded.{c}" for c in kw if c != "event_key")
        self.conn.execute(
            f"INSERT INTO events ({cols}) VALUES ({marks}) "
            f"ON CONFLICT(event_key) DO UPDATE SET {updates}",
            list(kw.values()))
        self.conn.commit()

    def all_events(self):
        rows = self.conn.execute(
            "SELECT * FROM events ORDER BY last_processed DESC LIMIT 500").fetchall()
        return [dict(r) for r in rows]

    def find_similar_issues(self, title, exclude_number):
        rows = self.conn.execute(
            "SELECT number, title, category FROM events WHERE kind='issue' "
            "AND number != ? AND category='BUG'", (exclude_number,)).fetchall()
        words = set(re.findall(r"[a-zA-Z\u4e00-\u9fff]{4,}", (title or "").lower()))
        best, best_score = None, 0
        for r in rows:
            other = set(re.findall(r"[a-zA-Z\u4e00-\u9fff]{4,}",
                                   (r["title"] or "").lower()))
            overlap = len(words & other)
            if overlap > best_score:
                best, best_score = r, overlap
        return (best, best_score) if best_score >= 3 else (None, 0)

    def start_run(self):
        cur = self.conn.execute(
            "INSERT INTO runs (started, ok) VALUES (?, 0)", (now_iso(),))
        self.conn.commit()
        return cur.lastrowid

    def finish_run(self, run_id, ok, stats, notes=""):
        self.conn.execute(
            "UPDATE runs SET finished=?, ok=?, new_prs=?, updated_prs=?, "
            "new_issues=?, updated_issues=?, notes=? WHERE id=?",
            (now_iso(), int(ok), stats.get("new_prs", 0), stats.get("updated_prs", 0),
             stats.get("new_issues", 0), stats.get("updated_issues", 0),
             notes, run_id))
        self.conn.commit()


# --------------------------------------------------------------------------
# Language detection & issue classification
# --------------------------------------------------------------------------

def detect_language(text):
    cjk = sum(1 for ch in (text or "") if 'CJK' in unicodedata.name(ch, ''))
    letters = sum(1 for ch in (text or "") if ch.isalpha())
    if letters and cjk / max(letters, 1) > 0.12:
        return "zh"
    return "en"


BUG_WORDS = {"bug", "error", "crash", "exception", "fails", "fail", "failed",
             "incorrect", "wrong", "broken", "doesn't", "cannot", "can't",
             "缺陷", "错误", "报错", "异常", "失败", "崩溃", "无法", "不工作"}
QUESTION_WORDS = {"question", "how", "usage", "clarify", "confused", "doubt",
                  "请问", "疑问", "怎么", "如何", "用法", "咨询"}
FEATURE_WORDS = {"feature", "request", "idea", "enhancement", "proposal",
                 "support", "would", "建议", "功能", "新增", "请求", "希望"}
DOCS_WORDS = {"docs", "documentation", "typo", "readme", "link", "doc",
              "文档", "笔误", "链接", "错别字"}


def classify_issue(issue):
    title = (issue.get("title") or "")
    body = (issue.get("body") or "")
    labels = [l["name"].lower() for l in issue.get("labels", [])]
    text = (title + " " + body).lower()
    words = set(re.findall(r"[a-zA-Z'\u4e00-\u9fff]+", text))

    if any(l for l in labels if l in ("bug",)):
        cat = "BUG"
    elif any(l for l in labels if l in ("documentation", "docs")):
        cat = "DOCUMENTATION"
    elif any(l for l in labels if l in ("question",)):
        cat = "QUESTION"
    elif any(l for l in labels if l in ("enhancement", "feature")):
        cat = "FEATURE"
    elif words & BUG_WORDS:
        cat = "BUG"
    elif words & DOCS_WORDS:
        cat = "DOCUMENTATION"
    elif words & FEATURE_WORDS:
        cat = "FEATURE"
    elif title.strip().endswith("?") or words & QUESTION_WORDS:
        cat = "QUESTION"
    else:
        cat = "QUESTION"  # safe default; ask for clarification

    lang = detect_language(title + " " + body)
    needs_info = len(body.strip()) < 120 and cat == "BUG"
    return cat, lang, needs_info


REPLY_TEMPLATES = {
    "BUG_zh": """感谢反馈！我已将此 Issue 自动标记为 **Bug 报告** 🐛

维护流程：
1. 正在结合源码分析该问题（模块：`{topic}`）
2. 稍后会在本地复现并验证
3. 确认后将创建修复分支与 PR，并在此跟进进展

如方便，请补充：SDK 版本、JDK 版本、最小复现代码、完整堆栈信息。

---
{sig} — 自动分类，如有误请留言纠正。""",
    "BUG_en": """Thanks for the report! This issue has been auto-triaged as a **bug** 🐛

Process:
1. Analyzing against the SDK sources (module: `{topic}`)
2. Will reproduce locally and verify next
3. If confirmed, a fix branch + PR will follow; updates will be posted here

If possible, please add: SDK version, JDK version, minimal repro, full stack trace.

---
{sig} — automated triage; reply if this looks wrong.""",
    "QUESTION_zh": """感谢咨询！我已将此 Issue 标记为 **使用咨询** 💬

建议先参考：
- 中文 README：https://github.com/{repo}#readme （见 README.zh-CN.md）
- API 参考文档：https://github.com/{repo}/tree/dev%2F0.2.26/docs/api-reference-zh
- 示例代码：https://github.com/{repo}/tree/dev%2F0.2.26/examples

关于你的问题（`{topic}`）：我正在核对源码与文档，稍后给出具体回答。如问题紧急，欢迎在下方补充使用场景与代码片段。

---
{sig}""",
    "QUESTION_en": """Thanks for the question! This issue has been triaged as **usage question** 💬

Useful references:
- README: https://github.com/{repo}#readme
- API reference: https://github.com/{repo}/tree/dev%2F0.2.26/docs/api-reference-en
- Examples: https://github.com/{repo}/tree/dev%2F0.2.26/examples

About your question (`{topic}`): I'm checking the sources and docs and will
reply with specifics shortly. Feel free to add your use case and code snippet.

---
{sig}""",
    "FEATURE_zh": """感谢建议！我已将此 Issue 标记为 **功能建议** ✨

我会评估：实际价值、是否符合 SDK 定位、实现难度与兼容性影响，并在评论中给出结论。未评估通过前不会直接改动代码。

---
{sig}""",
    "FEATURE_en": """Thanks for the suggestion! Triaged as **feature request** ✨

I'll evaluate: practical value, fit with the SDK scope, implementation cost and
compatibility impact, then post a conclusion here. No code changes until then.

---
{sig}""",
    "DOCS_zh": """感谢指出！我已将此 Issue 标记为 **文档问题** 📝

确认后将创建独立的文档修复分支与 PR（不会影响代码），并在此跟进。

---
{sig}""",
    "DOCS_en": """Thanks for pointing this out! Triaged as **documentation issue** 📝

Once confirmed, a dedicated docs fix branch + PR will follow (no code impact);
updates will be posted here.

---
{sig}""",
    "NEEDS_INFO_zh": """为了尽快定位问题，请补充以下信息 🙏

1. SDK 版本（Maven/Gradle 依赖坐标中的版本号）
2. JDK 版本（`java -version` 输出）
3. 最小可复现代码片段
4. 完整错误堆栈
5. 使用主网还是测试网（测试网地址应为 `https://api.hyperliquid-testnet.xyz`）

信息齐全后我会立即开始复现与分析。

---
{sig}""",
    "NEEDS_INFO_en": """To reproduce this quickly, please add 🙏

1. SDK version (from your Maven/Gradle dependency)
2. JDK version (`java -version` output)
3. A minimal reproduction snippet
4. The full stack trace
5. Mainnet or testnet (testnet endpoint should be `https://api.hyperliquid-testnet.xyz`)

Once provided, I'll start reproduction and analysis right away.

---
{sig}""",
}


def guess_topic(issue):
    t = (issue.get("title") or "").lower()
    for kw in ("websocket", "order", "sign", "msgpack", "builder", "cancel",
               "leverage", "spot", "perp", "vault", "twap", "subaccount", "cache"):
        if kw in t:
            return kw
    return "general"


# --------------------------------------------------------------------------
# Agents
# --------------------------------------------------------------------------

# Issue statuses that are terminal or owned by a deep session.  The rule engine
# must not overwrite them on every cycle merely because an old issue is still
# open.  A newer user comment/edited body changes event_id and starts a new
# work-order round.
ISSUE_PRESERVED_STATUSES = {
    "waiting-user", "queued-repro", "manual", "needs_change",
    "answered", "fix-pr-created", "fix-pr-merged", "repro-failed",
    "resolved", "closed",
}

# Legacy rows created before state routing was fixed have "processed" even for
# deep-capable categories.  Upgrade them once, then preserve the new status.
ISSUE_LEGACY_REPROCESS_STATUSES = {"processed"}

# PR statuses owned by a completed deep review.  The rule engine may still
# re-review a new head SHA, but must not repeatedly reset the same SHA.
PR_PRESERVED_STATUSES = {"reviewed", "merged", "closed"}


class IssueAgent:
    def __init__(self, cfg, gh, store):
        self.cfg, self.gh, self.store = cfg, gh, store

    def process_issue(self, issue, is_new):
        n = issue["number"]
        comments = self.gh.list_issue_comments(n)
        bot_comments = [c for c in comments if str(MAINTAINER_SIGNATURE) in (c.get("body") or "")]
        user_comments = []
        for c in comments:
            body = c.get("body") or ""
            login = (c.get("user") or {}).get("login", "")
            if str(MAINTAINER_SIGNATURE) not in body:
                user_comments.append(c)

        # Store the latest *human* event, not issue.updated_at.  Bot comments
        # and labels change updated_at but must not manufacture a follow-up.
        if user_comments:
            last_user_comment = user_comments[-1]
            event_id = (
                f"comment:{last_user_comment.get('id')}:"
                f"{last_user_comment.get('created_at')}"
            )
        else:
            event_id = f"issue:{issue.get('updated_at') or issue.get('created_at')}"

        issue_key = f"issue:{n}"
        prior = self.store.get_event(issue_key)
        # is_new is retained for API compatibility; the state row is the source
        # of truth when the scheduler re-runs an issue.
        is_new = prior is None
        same_event = prior is not None and prior.get("event_id") == event_id

        cat, lang, needs_info = classify_issue(issue)
        if cat == "BUG":
            dup, score = self.store.find_similar_issues(issue.get("title"), n)
        else:
            dup = None

        analysis = {"category": cat, "language": lang,
                    "needs_info": needs_info,
                    "duplicate_of": dup["number"] if dup else None,
                    "topic": guess_topic(issue),
                    "has_prior_bot_comment": bool(bot_comments),
                    "event_id": event_id,
                    "same_event": same_event}

        # A terminal/deep-session status is never reset while the human-visible
        # issue event remains unchanged.  This lets a heartbeat answer the
        # question and resolve it without the next run_once() clobbering it.
        if same_event and prior.get("status") in ISSUE_PRESERVED_STATUSES:
            # Deliberately avoid a DB write here: repeated cycles must not spam
            # the audit trail or overwrite a deep session's status.
            return analysis, []

        actions = []
        if self.cfg["auto_comment_enabled"] and self.gh.token and not bot_comments:
            template_key = "NEEDS_INFO" if needs_info else cat
            tmpl_key = {"BUG": "BUG", "QUESTION": "QUESTION", "FEATURE": "FEATURE",
                        "DOCUMENTATION": "DOCS"}.get(template_key, template_key)
            tmpl = REPLY_TEMPLATES.get(f"{tmpl_key}_{lang}") or REPLY_TEMPLATES.get(f"{tmpl_key}_en")
            body = tmpl.format(topic=analysis["topic"], repo=self.cfg["repo"],
                               sig=MAINTAINER_SIGNATURE)
            try:
                self.gh.add_comment(n, body)
                actions.append(f"commented:{tmpl_key}:{lang}")
            except GitHubError as e:
                log(f"issue #{n}: comment failed: {e}")
                actions.append(f"comment_failed:{e.status}")
            if cat in ("BUG", "QUESTION", "FEATURE", "DOCUMENTATION"):
                try:
                    self.gh.add_labels(n, [f"triaged:{cat}"])
                    actions.append(f"labeled:{cat}")
                except GitHubError as e:
                    log(f"issue #{n}: label failed: {e}")

        if not self.gh.token:
            status = "processed"
        elif cat == "BUG":
            status = "waiting-user" if needs_info else "queued-repro"
        elif cat in ("QUESTION", "FEATURE", "DOCUMENTATION"):
            status = "waiting-user"
        else:
            status = "processed"

        if same_event and prior.get("status") in ISSUE_LEGACY_REPROCESS_STATUSES:
            actions.append(f"legacy-upgraded:{prior.get('status')}:{status}")

        self.store.upsert_event(
            event_key=issue_key, kind="issue", number=n,
            title=issue.get("title"), event_id=event_id,
            status=status, category=cat, language=lang,
            analysis=json.dumps(analysis, ensure_ascii=False),
            actions=json.dumps(actions, ensure_ascii=False),
            needs_human=int(bool(dup) or (cat == "BUG" and not self.gh.token)),
            retries=prior.get("retries", 0) if prior else 0)
        return analysis, actions


class PRAgent:
    def __init__(self, cfg, gh, store, guard_factory):
        self.cfg, self.gh, self.store = cfg, gh, store
        self.guard_factory = guard_factory

    def review_pr(self, pr, files):
        """Rule-based review. Returns (decision, findings)."""
        findings = []
        decision = "APPROVE"
        owner = self.cfg["repo"].split("/")[0]

        if (pr.get("user") or {}).get("login") == owner:
            findings.append("SELF-AUTHORED: PR created by repo owner — owner review "
                            "required (maintainer never auto-merges owner/self PRs)")
            decision = "MANUAL"

        base = (pr.get("base") or {}).get("ref", "")
        if base in self.cfg["protected_branches"]:
            findings.append(f"BLOCK: PR targets protected branch '{base}' "
                            f"— master merges are owner-only, never automated")
            return "MANUAL", findings
        if base != self.cfg["dev_branch"]:
            findings.append(f"WARN: base '{base}' differs from dev branch "
                            f"'{self.cfg['dev_branch']}'")
            decision = "NEEDS_CHANGE"

        high_risk = []
        total_changes = 0
        touched_src = touched_test = False
        for f in files:
            fn = f.get("filename", "")
            total_changes += (f.get("additions") or 0) + (f.get("deletions") or 0)
            if any(p in fn for p in self.cfg["high_risk_paths"]):
                high_risk.append(fn)
            if fn.startswith("src/main"):
                touched_src = True
            if fn.startswith("src/test"):
                touched_test = True

        if high_risk:
            findings.append("HIGH RISK: touches signing/wallet/serialization internals: "
                            + ", ".join(high_risk))
            decision = "MANUAL"
        if total_changes > self.cfg["diff_lines_manual_review"]:
            findings.append(f"LARGE DIFF: {total_changes} changed lines "
                            f"(> {self.cfg['diff_lines_manual_review']}) → manual review")
            decision = "MANUAL"
        if touched_src and not touched_test:
            findings.append("MISSING TESTS: src/main changed without test changes")
            if decision == "APPROVE":
                decision = "NEEDS_CHANGE"
        return decision, findings

    def run_test_gate(self, pr, files):
        """Test gate before auto-merge (spec §6.1/§8): run the offline-safe
        unit test set against the PR head inside an isolated, throwaway git
        worktree. The user's working tree, branches and remote refs are never
        touched.

        Returns (ok, note):
          ok=True   tests passed — merge may proceed
          ok=False  merge blocked; note starts with "INFRA:" (transient error,
                    retry next cycle) or "TESTS FAILED:" (real failure)
          ok=None   gate not applicable (no src/ changes)
        """
        n = pr["number"]
        head_sha = (pr.get("head") or {}).get("sha", "")
        touched_src = any((f.get("filename") or "").startswith("src/") for f in files)
        if not touched_src:
            return None, "no src/ changes — test gate not required"
        if not head_sha:
            return False, "INFRA: PR head SHA unknown — cannot verify tested commit"
        repo = SCRIPT_DIR.parent
        wt = WORKTREE_DIR / f"pr-{n}-{head_sha[:8]}"
        fetch = subprocess.run(
            ["git", "fetch", "-q", "--force", "origin", f"pull/{n}/head"],
            cwd=str(repo), capture_output=True, text=True, timeout=300)
        if fetch.returncode != 0:
            return False, f"INFRA: fetch PR head failed: {fetch.stderr.strip()[-300:]}"
        got = subprocess.run(["git", "rev-parse", "FETCH_HEAD"], cwd=str(repo),
                             capture_output=True, text=True, timeout=60)
        if got.stdout.strip() != head_sha:
            return False, "INFRA: fetched SHA differs from PR head — aborting gate"
        add = subprocess.run(
            ["git", "worktree", "add", "--detach", str(wt), head_sha],
            cwd=str(repo), capture_output=True, text=True, timeout=120)
        if add.returncode != 0:
            return False, f"INFRA: worktree add failed: {add.stderr.strip()[-300:]}"
        try:
            agent = TestAgent(self.cfg, str(wt))
            ok, out = agent.unit_test_gate()
            tail = (out or "").strip().replace("\n", " ")[-400:]
            if ok:
                return True, "unit test gate passed"
            return False, f"TESTS FAILED: {tail}"
        finally:
            subprocess.run(["git", "worktree", "remove", "--force", str(wt)],
                           cwd=str(repo), capture_output=True, text=True, timeout=120)
            subprocess.run(["git", "worktree", "prune"], cwd=str(repo),
                           capture_output=True, text=True, timeout=60)

    def process_pr(self, pr, is_new):
        n = pr["number"]
        head_sha = (pr.get("head") or {}).get("sha", "")
        ev = self.store.get_event(f"pr:{n}")
        reviewed_sha = (ev or {}).get("event_id")
        re_review = ev is not None and reviewed_sha and reviewed_sha != head_sha

        if (not re_review and ev and
                ev.get("event_id") == head_sha and
                ev.get("status") in PR_PRESERVED_STATUSES):
            return ev.get("category") or "MANUAL", [], False

        files = self.gh.list_pr_files(n)
        decision, findings = self.review_pr(pr, files)
        mergeable_state = pr.get("mergeable_state", "unknown")

        findings_txt = "\n".join(f"- {f}" for f in findings) or "- no rule violations"
        actions = []

        if self.cfg["auto_comment_enabled"] and self.gh.token:
            body = (f"{MAINTAINER_SIGNATURE}\n\nAutomated review of `{head_sha[:8]}`:\n\n"
                    f"**Decision: {decision}**\n{findings_txt}\n")
            if decision == "APPROVE":
                body += ("\nAll rule checks passed. Will merge into "
                         f"`{self.cfg['dev_branch']}` after final safety gates.")
            already = ev and f"commented:{reviewed_sha}" in json.loads(
                (ev.get("actions") or "[]"))
            if not already:
                try:
                    self.gh.add_comment(n, body)
                    actions.append(f"commented:{head_sha}")
                except GitHubError as e:
                    log(f"pr #{n}: comment failed: {e}")

        # Merge gate — every condition must hold, tests included
        merged = False
        merge_block = ""
        test_gate = {"status": "skipped", "note": ""}
        pr_author = (pr.get("user") or {}).get("login", "")
        gates_pass = (decision == "APPROVE" and self.cfg["auto_merge_enabled"]
                      and self.gh.token
                      and pr_author != self.cfg["repo"].split("/")[0]  # never self-merge
                      and (pr.get("base") or {}).get("ref") == self.cfg["dev_branch"]
                      and mergeable_state in ("clean", "has_hooks")
                      and (pr.get("state") == "open")
                      and not re_review)
        if gates_pass:
            test_ok, test_note = self.run_test_gate(pr, files)
            if test_ok is False:
                gates_pass = False
                merge_block = test_note
                test_gate = {"status": "failed", "note": test_note}
            elif test_ok is True:
                test_gate = {"status": "passed", "note": test_note}
            else:
                test_gate = {"status": "skipped", "note": test_note}
        if gates_pass:
            try:
                self.gh.approve_pr(n, f"{MAINTAINER_SIGNATURE} Approving after rule-based review.\n{findings_txt}")
                actions.append(f"approved:{head_sha[:8]}")
            except GitHubError as e:
                log(f"pr #{n}: approve failed: {e}")
            try:
                self.gh.merge_pr(n, head_sha, self.cfg["merge_method"])
                merged = True
                actions.append(f"merged:{head_sha[:8]}:{self.cfg['merge_method']}")
                log(f"pr #{n}: MERGED into {self.cfg['dev_branch']}")
            except GitHubError as e:
                log(f"pr #{n}: merge failed: {e}")
                actions.append(f"merge_failed:{e.status}")

        if merged:
            status = "merged"
        elif merge_block.startswith("INFRA:"):
            status = "pending"  # transient infra error — retry next cycle
        elif merge_block.startswith("TESTS FAILED"):
            status = "test_failed"  # unit test gate failed before merge
        elif decision == "MANUAL":
            status = "manual"
        elif decision == "NEEDS_CHANGE":
            status = "needs_change"
        elif re_review:
            status = "pending"  # new commit arrived; re-review next cycle
        else:
            status = "processed"

        self.store.upsert_event(
            event_key=f"pr:{n}", kind="pr", number=n,
            title=pr.get("title"), event_id=head_sha,
            status=status, category=decision,
            language=detect_language(pr.get("title", "")),
            analysis=json.dumps({"findings": findings,
                                 "mergeable_state": mergeable_state,
                                 "base": (pr.get("base") or {}).get("ref"),
                                 "head_sha": head_sha,
                                 "test_gate": test_gate}, ensure_ascii=False),
            actions=json.dumps(actions, ensure_ascii=False),
            needs_human=int(decision == "MANUAL" or status == "test_failed"))
        return decision, findings, merged


class TestAgent:
    """Runs compile/test gates inside the maintainer runtime checkout.

    v1: compile gate on demand; full unit-test gate for PRs touching src/
    (WebSocket tests excluded by default — they can require live endpoints).
    """

    def __init__(self, cfg, repo_path):
        self.cfg = cfg
        self.repo_path = Path(repo_path)

    def compile_gate(self):
        r = subprocess.run(["mvn", "-q", "-DskipTests", "compile"],
                           cwd=str(self.repo_path), capture_output=True, text=True,
                           timeout=600)
        return r.returncode == 0, (r.stdout + r.stderr)[-2000:]

    def unit_test_gate(self):
        cmd = ["mvn", "-q", f"-Dtest={self.cfg['test_include']}", "test"]
        r = subprocess.run(cmd, cwd=str(self.repo_path), capture_output=True,
                           text=True, timeout=1800)
        return r.returncode == 0, (r.stdout + r.stderr)[-4000:]


# --------------------------------------------------------------------------
# Main cycle
# --------------------------------------------------------------------------

def process_cycle(cfg):
    ensure_dirs()
    store = StateStore()
    gh = GitHubClient(cfg)
    repo_path = SCRIPT_DIR.parent  # runtime worktree root
    guard = SafetyGuard(cfg, repo_path)
    stats = {"new_prs": 0, "updated_prs": 0, "new_issues": 0, "updated_issues": 0,
             "reviewed": 0, "merged": 0, "manual": 0, "errors": []}

    log(f"=== cycle start (mode: {gh.mode}) repo={cfg['repo']} "
        f"dev={cfg['dev_branch']} ===")
    run_id = store.start_run()

    if not gh.rate_limit_ok():
        store.finish_run(run_id, False, stats, "rate limit low")
        return stats

    issue_agent = IssueAgent(cfg, gh, store)
    pr_agent = PRAgent(cfg, gh, store, None)

    # ---- PRs ----
    try:
        prs = gh.list_open_prs()
    except GitHubError as e:
        stats["errors"].append(f"list_prs:{e.status}")
        log(f"list PRs failed: {e}")
        prs = []
    known_prs = {e["number"] for e in store.all_events() if e["kind"] == "pr"}
    for pr in prs:
        n = pr["number"]
        is_new = n not in known_prs
        try:
            decision, findings, merged = pr_agent.process_pr(pr, is_new)
            stats["reviewed"] += 1
            if merged:
                stats["merged"] += 1
            if decision == "MANUAL":
                stats["manual"] += 1
            if is_new:
                stats["new_prs"] += 1
            else:
                stats["updated_prs"] += 1
        except GitHubError as e:
            stats["errors"].append(f"pr:{n}:{e.status}")
            log(f"pr #{n} processing failed: {e}")

    # Reconcile PRs that disappeared from the open list.  This prevents a
    # merged/closed PR from remaining as a stale MANUAL work order forever.
    try:
        known_pr_events = [e for e in store.all_events() if e["kind"] == "pr"]
        for ev in known_pr_events:
            if ev["number"] in {p["number"] for p in prs}:
                continue
            try:
                pr = gh.get_pr(ev["number"])
                if pr.get("merged") or pr.get("merged_at"):
                    new_status = "merged"
                elif pr.get("state") == "closed":
                    new_status = "closed"
                else:
                    continue
                if ev.get("status") == new_status:
                    continue
                try:
                    actions = json.loads(ev.get("actions") or "[]")
                except Exception:
                    actions = []
                actions.append(f"reconciled:{new_status}")
                store.upsert_event(
                    event_key=ev["event_key"], kind="pr", number=ev["number"],
                    title=pr.get("title"), event_id=ev.get("event_id"),
                    status=new_status, category=ev.get("category"),
                    language=ev.get("language"), analysis=ev.get("analysis"),
                    actions=json.dumps(actions, ensure_ascii=False),
                    needs_human=0, retries=ev.get("retries", 0))
            except GitHubError as e:
                stats["errors"].append(f"reconcile_pr:{ev['number']}:{e.status}")
                log(f"PR #{ev['number']} reconciliation failed: {e}")
    except Exception as e:
        stats["errors"].append("pr_reconcile_failed")
        log(f"PR reconciliation failed: {e}")

    # ---- Issues (exclude PRs) ----
    try:
        issues = gh.list_issues()
    except GitHubError as e:
        stats["errors"].append(f"list_issues:{e.status}")
        log(f"list issues failed: {e}")
        issues = []
    issues = [i for i in issues if "pull_request" not in i]
    known_issues = {e["number"] for e in store.all_events() if e["kind"] == "issue"}
    for issue in issues:
        n = issue["number"]
        is_new = n not in known_issues
        try:
            issue_agent.process_issue(issue, is_new)
            if is_new:
                stats["new_issues"] += 1
            else:
                stats["updated_issues"] += 1
        except GitHubError as e:
            stats["errors"].append(f"issue:{n}:{e.status}")
            log(f"issue #{n} processing failed: {e}")

    ok = not stats["errors"]
    store.finish_run(run_id, ok, stats, "; ".join(stats["errors"])[:500])
    log(f"=== cycle done: {json.dumps(stats, ensure_ascii=False)} ===")
    write_report(store, gh, stats, cfg)
    return stats


def write_report(store, gh, stats, cfg):
    events = store.all_events()
    counts = {}
    for e in events:
        counts[e["status"]] = counts.get(e["status"], 0) + 1
    stamp = datetime.now(timezone.utc).strftime("%Y%m%d-%H%M")
    lines = [
        "# AI Maintainer Report",
        f"",
        f"- Run time: {now_iso()}",
        f"- API mode: {gh.mode} (calls this cycle: {gh.call_count})",
        f"- Repo: `{cfg['repo']}`  Dev branch: `{cfg['dev_branch']}`",
        "",
        "## This cycle",
        f"- New PRs: {stats['new_prs']}  Updated PRs: {stats['updated_prs']}",
        f"- New Issues: {stats['new_issues']}  Updated Issues: {stats['updated_issues']}",
        f"- PRs reviewed: {stats['reviewed']}  Merged: {stats['merged']}  "
        f"Manual: {stats['manual']}",
        "",
        "## Event state summary",
    ]
    for k, v in sorted(counts.items()):
        lines.append(f"- {k}: {v}")
    manual = [e for e in events if e["needs_human"]]
    if manual:
        lines += ["", "## Needs human attention"]
        for e in manual[:20]:
            lines.append(f"- [{e['kind']} #{e['number']}] {e['title']} "
                         f"(status: {e['status']}, category: {e['category']})")
    if stats["errors"]:
        lines += ["", "## Errors this cycle"]
        lines += [f"- {x}" for x in stats["errors"]]
    if gh.mode == "anonymous-read-only":
        lines += ["", "## ⚠️ Limited mode",
                  "- GITHUB_TOKEN not configured: replies/reviews/merges are disabled;",
                  "  the cycle runs in read-only monitor mode and records everything in state."]
    (REPORT_DIR / f"report-{stamp}.md").write_text("\n".join(lines) + "\n",
                                                   encoding="utf-8")
    (REPORT_DIR / "latest.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    log(f"report written: reports/latest.md")


# --------------------------------------------------------------------------
# Self test: verifies safety guards actually refuse master writes
# --------------------------------------------------------------------------

def selftest(cfg):
    ensure_dirs()
    repo_path = SCRIPT_DIR.parent
    guard = SafetyGuard(cfg, repo_path)
    results = []

    def check(name, fn, expect_error=True):
        try:
            fn()
            refused = False
        except SafetyError as e:
            refused, msg = True, str(e)
        results.append((name, "PASS" if refused == expect_error else "FAIL",
                        msg if expect_error and refused else ""))

    msg = ""
    check("master checkout refused", lambda: guard.checkout("master"))
    check("push master refused", lambda: guard.push("master"))
    check("branch to master refused", lambda: guard.create_task_branch("x", "master"))

    # simulate a protected checkout WITHOUT touching the real worktree:
    # commit_all must refuse before running any git command
    class FakeProtectedGuard(SafetyGuard):
        def current_branch(self):
            return "master"
    check("commit refused on protected checkout",
          lambda: FakeProtectedGuard(cfg, repo_path).commit_all("test"))

    # environment checks
    java = subprocess.run(["java", "-version"], capture_output=True, text=True)
    mvn = subprocess.run(["mvn", "-v"], capture_output=True, text=True)
    gh_cli = subprocess.run(["curl", "-sS", "--max-time", "10",
                             "-o", "/dev/null", "-w", "%{http_code}",
                             "https://api.github.com/rate_limit"],
                            capture_output=True, text=True)
    env_checks = [
        ("java", java.returncode == 0),
        ("maven", mvn.returncode == 0),
        ("github-api-reachable", gh_cli.stdout.strip() == "200"),
        ("test-key-set", bool(os.environ.get("HYPERLIQUID_TEST_PRIVATE_KEY"))),
        ("github-token-set", bool((os.environ.get("GITHUB_HEIYE115_API_TOKEN", "")
                                   or os.environ.get("GITHUB_TOKEN", "")).strip())),
    ]
    print("\nSafety guard tests:")
    for name, status, note in results:
        print(f"  [{status}] {name} {note}")
    print("\nEnvironment:")
    for name, okk in env_checks:
        print(f"  [{'OK' if okk else 'MISSING'}] {name}")
    failed = [r for r in results if r[1] == "FAIL"]
    missing = [n for n, okk in env_checks if not okk]
    if failed or "github-api-reachable" in missing:
        sys.exit(1)
    print("\nselftest: OK"
          + ("" if "github-token-set" in [n for n, o in env_checks if o]
             else "  (token missing → full automation disabled, monitor mode only)"))


def status(cfg):
    store = StateStore()
    events = store.all_events()
    runs = store.conn.execute(
        "SELECT * FROM runs ORDER BY id DESC LIMIT 5").fetchall()
    print(f"state db: {DB_PATH}")
    print(f"events: {len(events)}")
    for e in events[:25]:
        print(f"  {e['kind']} #{e['number']} [{e['status']}/{e['category']}] "
              f"{(e['title'] or '')[:60]}  retries={e['retries']} "
              f"human={e['needs_human']}")
    print("\nrecent runs:")
    for r in runs:
        print(f"  #{r['id']} {r['started']} ok={r['ok']} "
              f"prs(+{r['new_prs']}/~{r['updated_prs']}) "
              f"issues(+{r['new_issues']}/~{r['updated_issues']}) "
              f"{r['notes'] or ''}")


def resolve_event(cfg, key, new_status, note=""):
    """Close a work order after the deep-AI heartbeat handled it.

    Preserves all other event fields and appends an audit entry to actions.
    Used for: queued-repro BUGs, manual PRs, waiting-user questions,
    test_failed PRs — so deep work is never processed twice.
    """
    store = StateStore()
    ev = store.get_event(key)
    if not ev:
        print(f"unknown event key: {key}")
        sys.exit(1)
    try:
        actions = json.loads(ev.get("actions") or "[]")
    except Exception:
        actions = []
    actions.append(f"resolved:{new_status}:{note}"[:400])
    store.upsert_event(
        event_key=key, kind=ev["kind"], number=ev["number"],
        title=ev.get("title"), event_id=ev.get("event_id"),
        status=new_status, category=ev.get("category"),
        language=ev.get("language"), analysis=ev.get("analysis"),
        actions=json.dumps(actions, ensure_ascii=False),
        needs_human=1 if new_status in ("manual", "test_failed") else 0,
        retries=ev.get("retries", 0))
    print(f"resolved {key} -> {new_status}")


def main():
    cmd = sys.argv[1] if len(sys.argv) > 1 else "run"
    cfg = load_config()
    if cmd == "run":
        stats = process_cycle(cfg)
        sys.exit(0 if not stats["errors"] else 2)
    elif cmd == "selftest":
        selftest(cfg)
    elif cmd == "status":
        status(cfg)
    elif cmd == "resolve":
        if len(sys.argv) < 4:
            print("usage: resolve <event_key> <new_status> [note]")
            sys.exit(1)
        resolve_event(cfg, sys.argv[2], sys.argv[3], " ".join(sys.argv[4:]))
    else:
        print(f"unknown command: {cmd}; use run|selftest|status|resolve")
        sys.exit(1)


if __name__ == "__main__":
    main()
