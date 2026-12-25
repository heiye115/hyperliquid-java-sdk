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

## v1 已知边界（诚实声明）
- 答复为「分类确认 + 文档指引」模板（双语）；深度技术解答与 Bug 修复编码需要 AI 会话
  （在状态库中表现为 `queued-repro` 工单，可交由维护者/Codex 会话处理）
- PR 审核 = 规则引擎（风险路径/测试覆盖/分支策略/规模），语义级代码理解由人工或 AI 会话补充
- 文档自动修复仅限「已验证的链接失效」场景；不会执行 Issue 中提供的 patch
