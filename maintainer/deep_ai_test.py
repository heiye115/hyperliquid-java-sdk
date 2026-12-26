#!/usr/bin/env python3
"""Safety tests for the deep maintainer worker (standard library only)."""

import json
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import deep_ai
from ai_maintainer import DEFAULT_CONFIG, SafetyError


class FakeStore:
    def __init__(self, event):
        self.event = event
        self.saved = []

    def all_events(self):
        return [self.event]

    def get_event(self, key):
        return self.event

    def upsert_event(self, **kwargs):
        self.saved.append(kwargs)


class FakeGitHub:
    def __init__(self):
        self.comments = []

    def list_issue_comments(self, n):
        return []

    def add_comment(self, n, body):
        self.comments.append((n, body))

    def get(self, path):
        return {"number": int(path.rsplit("/", 1)[-1]), "title": "cache bug", "body": "test"}


def config():
    return deep_ai.load_deep_config(dict(DEFAULT_CONFIG))


class DeepAITest(unittest.TestCase):
    def test_codex_binary_prefers_explicit_existing_file(self):
        with tempfile.TemporaryDirectory() as td:
            binary = Path(td) / "codex"
            binary.write_text("#!/bin/sh\n")
            os.chmod(binary, 0o755)
            with patch.object(deep_ai, "CODEX_CANDIDATES", (str(binary),)):
                self.assertEqual(deep_ai.codex_binary(), str(binary))

    def test_manual_high_risk_bug_is_not_coded(self):
        cfg = config()
        event = {
            "event_key": "issue:1", "kind": "issue", "number": 1,
            "status": "queued-repro", "category": "BUG", "language": "en",
            "title": "signing bug", "analysis": json.dumps({"topic": "sign", "needs_info": False}),
            "actions": "[]", "retries": 0, "needs_human": 0,
        }
        gh = FakeGitHub()
        store = FakeStore(event)
        processed = deep_ai.process_one(gh, store, event, cfg, "/bin/false")
        self.assertTrue(processed)
        self.assertEqual(store.saved[0]["status"], "manual")
        self.assertEqual(store.saved[0]["needs_human"], 1)

    def test_validation_rejects_master_named_file_and_missing_tests(self):
        cfg = config()
        with tempfile.TemporaryDirectory() as td:
            wt = Path(td)
            subprocess = __import__("subprocess")
            wt.joinpath(".git").mkdir()
            # A normal Git command is unnecessary: stage a fake index through
            # a tiny repository in-memory by calling the parsers directly is
            # not public. Use a real repository to keep this test meaningful.
            subprocess.run(["git", "init", "-q", str(wt)], check=True)
            wt.joinpath("master.txt").write_text("x\n")
            subprocess.run(["git", "-C", str(wt), "add", "-A"], check=True)
            with self.assertRaises(ValueError) as ctx:
                deep_ai.validate_fix_changes(wt, cfg, {"number": 1})
            self.assertIn("DISALLOWED_PATHS", str(ctx.exception))

    def test_safety_guard_rejects_master_task_and_push(self):
        cfg = config()
        with tempfile.TemporaryDirectory() as td:
            guard = deep_ai.SafetyGuard(cfg, Path(td))
            with self.assertRaises(SafetyError):
                guard.check_ref("origin/master", "create task branch")
            with self.assertRaises(SafetyError):
                guard.push("master")


class FakeStoreFactory(FakeStore):
    pass


class DeepAIWorkflowTest(unittest.TestCase):
    def test_question_is_answered_once_in_reporter_language(self):
        cfg = config()
        event = {
            "event_key": "issue:2", "kind": "issue", "number": 2,
            "status": "waiting-user", "category": "QUESTION", "language": "zh",
            "title": "How?", "analysis": json.dumps({"needs_info": False}),
            "actions": "[]", "retries": 0, "needs_human": 0,
        }
        gh = FakeGitHub()
        store = FakeStore(event)
        with tempfile.TemporaryDirectory() as td, \
             patch.object(deep_ai, "STATE_DIR_ARTIFACTS", Path(td)), \
             patch.object(deep_ai, "log"), \
             patch.object(deep_ai, "run_codex", return_value=(True, "中文答复", "")) as codex:
            processed = deep_ai.process_one(gh, store, event, cfg, "/bin/false")
        self.assertTrue(processed)
        self.assertEqual(codex.call_count, 1)
        self.assertIn("中文答复", gh.comments[0][1])
        self.assertEqual(store.saved[0]["status"], "answered")

if __name__ == "__main__":
    unittest.main()
