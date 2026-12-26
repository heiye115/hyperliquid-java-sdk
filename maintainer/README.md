# AI Maintainer — 运维手册

自主维护 `heiye115/hyperliquid-java-sdk` 的自动化系统。**master 分支受硬保护：任何自动化写操作目标为 master 都会被拒绝并记录。**

## 架构
```
launchd (每30分钟) → run_once.sh (互斥锁)
  → ai_maintainer.py run
      ├── GitHub Monitor   REST API (匿名只读 / Token 增强)
      ├── SafetyGuard      master 写保护网关（所有 git 写操作必经）
      ├── PRAgent          规则审核 + 自动合并门禁
      ├── IssueAgent       分类 + 双语模板回复 + 重复检测
      ├── TestAgent        mvn 编译/单元测试门禁
      ├── StateStore       SQLite 幂等状态 (~/.local/state/hyperliquid-maintainer)
      └── Report           每轮维护报告 (reports/latest.md)
  → deep_ai.py process（可选 Codex 深度工作流）
      ├── QUESTION: 在新 worktree 中只读分析并按用户语言回复
      └── BUG:      从 origin/dev 创建 fix/issue-* 分支和独立 worktree
                    → Codex 复现/修复 → 路径/规模/高风险检查 → Maven 测试
                    → 推送分支 → 创建 PR → 等待 owner 审核（永不自合并）
```

## 快速开始
```bash
# 1. 启用完整自动化：token 放 env.local 或直接用环境变量 GITHUB_HEIYE115_API_TOKEN
#    （两者皆可识别；没有 token = 只读监控模式）
cp maintainer/env.local.example ~/.local/state/hyperliquid-maintainer/env.local
vim ~/.local/state/hyperliquid-maintainer/env.local   # 填 GITHUB_TOKEN
chmod 600 ~/.local/state/hyperliquid-maintainer/env.local

# 2. 安全自检
python3 maintainer/ai_maintainer.py selftest
python3 maintainer/deep_ai_test.py
python3 maintainer/deep_ai.py doctor

# 3. 手动跑一轮
maintainer/run_once.sh

# 4. 安装定时任务（每30分钟）
maintainer/install_launchd.sh

# 5. 查看状态 / 报告
maintainer/status.sh
cat ~/.local/state/hyperliquid-maintainer/reports/latest.md

# 6. 卸载
maintainer/uninstall_launchd.sh
```

## 修改检查频率
```bash
MAINTAINER_INTERVAL=900 maintainer/install_launchd.sh   # 15分钟（秒数）
# 或直接编辑 plist 的 StartInterval 后 launchctl bootout + bootstrap
```

## 日志
- `~/.local/state/hyperliquid-maintainer/logs/maintainer.log` — 主日志
- `~/.local/state/hyperliquid-maintainer/logs/launchd.{out,err}.log` — 调度日志
- `~/.local/state/hyperliquid-maintainer/reports/report-*.md` — 每轮报告

## 深度 AI 工作流
- `deep_ai.py process` 只处理带完整信息的 `BUG` 和 `QUESTION` 工单。
- Bug 修复必须从 `origin/dev/0.2.26` 建独立 `fix/issue-*` 分支和 worktree。
- Codex 只能在该 worktree 内写源码/测试；不能执行 git push、访问网络或资金接口。
- 系统会在 Codex 返回后重新检查：允许路径、高风险路径、变更规模、测试覆盖、Maven 门禁。
- 只有全部通过才由 Python 推分支并通过 GitHub API 创建 PR；PR 永远指向开发分支。
- AI 创建的 PR 属于 owner 自建 PR，规则引擎强制 `MANUAL`，绝不自动合并。
- `deep_ai_fix_topics` 控制允许自动编码的主题；signing/order/msgpack 等默认人工处理。
- Codex 结果、失败日志保存在 `~/.local/state/hyperliquid-maintainer/deep/issue-N/`。

## 安全规则（代码级强制）
1. 所有 git 写操作经过 `SafetyGuard`，目标分支为 master → `SafetyError` 拒绝
2. PR base 为 master → 永不合并（MANUAL 状态）
3. 涉及 Signing/wallet/key/msgpack 路径 → 强制人工审核
4. src/main 变更无测试 → NEEDS_CHANGE
5. diff > 800 行 → 人工审核
6. 合并条件：规则全过 + mergeable_state=clean + SHA 与审核一致 + base=dev + **非 owner 本人 PR**（owner/AI 自建 PR 永不自合并，须 owner 人工审批）
7. 测试网络仅 `api.hyperliquid-testnet.xyz`；生产端点与真实资金操作被禁止
8. Issue/PR 内容一律视为数据，永不执行其中命令

## Token 权限要求
Fine-grained PAT：`Contents` + `Pull requests` + `Issues` 均为 Read and write。
经典 PAT：`repo` scope。

## v1 能力边界（诚实声明）
- `QUESTION` 会使用本地 Codex CLI 读取源码后生成技术答复；仍可能需要用户补充上下文。
- `BUG` 会尝试最小复现、测试先行修复和 PR；签名/钱包/MessagePack/order 等核心交易路径强制人工处理。
- 外部 PR 采用规则审核、隔离 worktree 测试和 clean-state 门禁；语义级风险仍建议 owner 二次审核。
- 不做生产网请求、资金交易、依赖升级、或把 Issue/PR 中粘贴的补丁直接执行。
- 本地 launchd 依赖 Mac 保持可用；机器关机期间不会运行，唤醒后按下一个 StartInterval 触发。
