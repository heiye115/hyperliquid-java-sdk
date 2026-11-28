# Python SDK 同步追踪 (Sync Tracking: hyperliquid-python-sdk → hyperliquid-java-sdk)

> 本文档追踪 Java SDK 与官方 Python SDK 的版本差异及对齐进度。
> Java SDK 的自身增强特性（多钱包、缓存、WS 自动重连、typed model 等）不在追踪范围内。

## 版本基线

| 项目 | 版本 | 日期 |
|---|---|---|
| hyperliquid-python-sdk (参照) | **0.24.1** (`4e43627`) | 2026-11-25 |
| hyperliquid-java-sdk (本仓库) | 0.2.25 | — |

Python 参照源码位于 `docs/hyperliquid-python-sdk/`（vendor 副本，含完整 git 历史，可直接 diff 各 tag）。

## 差异清单与状态

| # | 优先级 | 差异点 | Python 来源 | 状态 |
|---|---|---|---|---|
| 1 | P0 | `Exchange.gossipPriorityBid(slotId, ip, maxGas)` 缺失 | 0.23.0 | ✅ 已实现 |
| 2 | P0 | multiSig 内嵌 `userSetAbstraction` 未做 wire 短码转换 (`disabled→i`, `unifiedAccount→u`, `portfolioMargin→p`) | 0.24.0 (#299) | ✅ 已实现 |
| 3 | P0 | `bulkOrders` 不支持 PriorityGrouping `{"p": int}` 分组 | 0.23.0 | ✅ 已实现 |
| 4 | P0 | `webData2` 无 typed WebSocket 订阅类（identifier 路由已支持 raw subscribe） | types.py | ⏸ 降级可选（raw subscribe 已可用） |
| 5 | P1 | 滑点价格未做 5 位有效数字取整 + 小数位钳制（perp 6 / spot 8，HIP-3 perp 按 perp 处理） | 0.24.1 (#350) | ✅ 已实现 |
| 6 | P1 | 平仓辅助方法（closePositionMarket / closeAllPositions 等）不回退 vaultAddress 查仓；查仓未传 dex | `market_close` | ✅ 已实现 |
| 7 | P2 | `convertToMultiSigUser` 需调用方自行拼 JSON（Python 内部构造 signers） | — | ✅ 已实现 |

状态说明：
- ✅ 已实现：代码 + 测试已合入。
- ⏸ 降级可选：功能已可用（raw subscribe），typed 类仅作 API 完备性优化。

## 已确认无差异（Java 已覆盖，无需处理）

- `spotMeta` 的 `evmContract` / `fullName` 字段、`UserFill` 的 `fee` / `tid` / `feeToken`、`AssetCtx` 的 `dayBaseVlm`
- `perpDeploySetOracle` 的 `externalPerpPxs` 排序逻辑
- `postAction` 对 `usdClassTransfer` / `sendAsset` 的 vaultAddress 排除
- `Cloid.fromInt` / `to_raw` 等价物
- 0.17.0 ~ 0.19.0 的 spotDeploy 变体与 Info 方法（staking 系列、`historicalOrders`、`portfolio`、`userRole`、`userRateLimit`、`userVaultEquities`、`userTwapSliceFills` 等）
- `userSetAbstraction` / `userDexAbstraction` 等 user-signed 签名管线（multiSig 签名问题见 #2）

## 已实现项说明

### #1 gossipPriorityBid

- `Exchange#gossipPriorityBid(int slotId, String ip, int maxGas)`，L1 签名，走统一 `postAction` 管线（nonce = 时间戳、vault 排除规则与 expiresAfter 自动生效）。
- 测试：`ExchangePythonParityTest#testGossipPriorityBid`

### #2 multiSig userSetAbstraction 短码转换

- `UserAbstractionMode` 新增 `getWireValue()` / `fromValue(String)`。
- `Exchange#toMultiSigPayloadAction(Map)`：仅当 innerAction 为 `userSetAbstraction` 且 abstraction 为全称时改写为短码，其余透传（与 Python `_multi_sig_payload_action` 一致）。
- **顺带修复 `Signing#signMultiSigAction`**：原实现与 Python `sign_multi_sig_action` 不一致（错误地对 inner action 哈希、typed data 结构错误），任何 multiSig 调用都会抛 `ClassCastException`。现按 Python 重写：对去掉 `type` 的 envelope 做 `actionHash` → 以 `HyperliquidTransaction:SendMultiSig` 类型对 `{multiSigActionHash, nonce}` 做 user-signed 签名（signatureChainId 固定 `0x66eee`，与 Python 硬编码一致）。
- 测试：`ExchangePythonParityTest#testMultiSigRewritesUserSetAbstractionToWireValue` / `#testMultiSigLeavesOtherActionsUnchanged` / `#testUserAbstractionModeWireValues`

### #5 滑点取整（含 HIP-3 修复）

- `Exchange#computeSlippagePrice(String, boolean, String, String)` 新增可选 `referencePx` 参考价重载。
- `Exchange#roundSlippagePrice(double px, int assetId, int szDecimals)`（package-private static）：
  5 位有效数字（HALF_EVEN，对应 Python `%.5g`）→ 小数位钳制 `(spot ? 8 : 6) - szDecimals`；
  **spot 判定为 `10000 <= assetId < 110000`**，HIP-3 perp（≥110000）按 perp 6 位处理（Python #350 修复）。
- 测试：`ExchangePythonParityTest#testRoundSlippagePrice*` + 端到端 `testComputeSlippagePriceEndToEnd`

### #6 平仓辅助 vault 回退 + dex 透传

- 新增 `Exchange#resolvePositionAccountAddress()`：`vaultAddress` 优先，否则 `primaryWalletAddress`（对齐 Python `market_close` 的 `vault_address > account_address > wallet`，Java 中 `account_address` 由 `ApiWallet.primaryWalletAddress` 承担）。
- `inferSignedPosition` 查仓时透传 `extractDex(coin)`（对齐 Python 的 `user_state(address, dex)`）；`closeAllPositions` 同样使用回退地址。
- 测试：`ExchangePythonParityTest#testClosePositionMarketUsesVaultAddress` / `#testClosePositionPassesDex`

## 验证方式

```bash
mvn compile
mvn test -Dtest=ExchangePythonParityTest
```

### #3 PriorityGrouping

- 新增 `model/order/PriorityGrouping`（wire 格式 `{"p": <priorityBidId>}`）。
- `Exchange#bulkOrders(List, Map, PriorityGrouping)` 新重载，wire 中原样传递 `grouping={"p": 12345}`；原 String 重载行为不变（公共管线提取为 `bulkOrdersInternal`）。
- 与 #1 `gossipPriorityBid` 配套：先竞拍 gossip 槽位，再挂优先费订单（对齐 Python `priority_fees.py` 示例）。
- 测试：`ExchangePythonParityTest#testBulkOrdersPriorityGrouping` / `#testBulkOrdersStringGroupingStillWorks`

### #7 convertToMultiSigUser 重载

- `Exchange#convertToMultiSigUser(List<String> authorizedUsers, int threshold)` 新重载：内部对 authorizedUsers 排序 + 构造 signers JSON 后委托原 String 版本（对齐 Python `convert_to_multi_sig_user`，消除调用方忘记排序的隐患）。
- 测试：`ExchangePythonParityTest#testConvertToMultiSigUserOverloadSortsAndSerializesSigners`

## 待办（降级可选）

- [ ] #4 `WebData2Subscription` typed 订阅类 + 订阅解析路由注册（仅 API 完备性优化，raw `subscribe(JsonNode)` 已可用）

---

## TWAP 与 WS 增强同步记录（社区贡献）

> 2026-11 分析社区扩展实现（11 commits，+953/-9），选择性同步如下：

### ✅ 已同步

| 块 | 内容 | 备注 |
|---|---|---|
| TWAP 功能 | `Exchange.twapOrder` / `twapCancel`、`Info.twapHistory`、`TwapOrderRequest` / `TwapOrder` / `TwapCancelResult` / `TwapHistoryEntry` / `TwapStatesSubscription` | 官方 Python SDK 亦无此功能；`details` t/s 成对 null 语义按原实现保留 |
| 签名规范化 | `Signing.removeTrailingZeros` + `writeMsgpack` 对 "p"/"s" 字段去尾零（后端 canonical 形态 re-hash，nktkas/npm 包佐证） | 我们的 `floatToWire` 已在构造期规范化普通订单，此改动为哈希时兜底（裸 `postAction` map、TWAP 路径） |
| order() typed errors | `HypeError.NotSentHypeError`（发出前失败）/ `ActionRejectedHypeError`（交易所拒绝，携带原文） | 原实现 err 时会抛晦涩的 Jackson 转换异常 |
| WS 修复 | dedicated 连接改为"先挂监听器后连接"（消除事件丢失竞态）、`addOwnConnectionListener` / `addDedicatedConnectionListener` / `isConnected` | 原实现的 `TwapStatesSubscription.toIdentifier()` 在其订阅路径是死代码（走 JsonNode 转换）；移植时在 `toIdentifier` switch 补了 `twapStates:user[:dex]` case，多用户不再撞 identifier |
| 签名 parity 修复 | `createSubAccount` / `subAccountTransfer` / `subAccountSpotTransfer` / `vaultTransfer` 签名时 vault 固定为 null（后端对这些账户级 action 忽略 vault，vault 已设置时原签名会被拒）；`approveAgent(name=null)` 签名包含 `agentName=""`、签名后移除该字段（Python 同款）；`setReferrer` 统一走 `postActionWithNullVault` | 与 Python SDK 逐行核对（`sign_l1_action(..., None, ...)` + `_post_action` wire 形态）；ECDSA 地址恢复测试严格验证 |
| Info typed 模型补齐 | 新增 16 个 typed 模型（`Delegation`/`DelegatorSummary`/`DelegatorReward`/`DelegatorHistoryEntry`/`LedgerUpdate`/`UserFundingEntry`/`TwapSliceFill`/`PerpDex`/`VaultDetails`/`VaultEquity`/`ExtraAgent`/`UserRole`/`ReferralState`/`SpotDeployState`/`DeployAuctionStatus`/`PortfolioEntry`）+ 对应 `xxxTyped` 方法（含 `queryUserToMultiSigSignersTyped`→`List<String>`、`queryUserDexAbstractionStateTyped`→`boolean`、`perpDexes()`） | 非破坏：JsonNode 变体全部保留；模型为手写 POJO（无 Lombok）；`HistoricalOrder` 跳过（已有同形状 `HistoricalOrders`） |

### ⏭ 未同步

- 每条 WS 消息的 `LOG.info` 调试日志（噪音）
- `.gitignore` 中的 `CLAUDE.md`（个人偏好，本仓库刻意跟踪）

### 与 Python SDK 对齐的冲突检查

- `writeMsgpack` 规范化只影响"非规范输入"的哈希（这类输入原本就是坏签名），对 `floatToWire` 已规范的普通订单零影响 — 与 #1/#2/#5/#6 无冲突。
- `order()` 的 err 拦截只影响失败路径的异常类型（原先是 Jackson 崩溃），成功路径行为不变。

### 测试

- `SigningTrailingZerosTest`（移植）：哈希规范化 5 用例
- `ExchangePythonParityTest` 新增 4 个 TWAP 用例（wire 结构、details 成对 null、twapCancel、twapHistory 解析）
- `ExchangePythonParityTest` 新增 5 个签名 parity 用例（ECDSA 地址恢复验证 null-vault 与空 agentName 参与签名）
- 合计 28/28 通过

---

## 签名管线全量审计（2026-11-28）

对照 Python 0.24.1 `signing.py` / `exchange.py` 逐行审计签名一致性，发现并修复 3 类不一致：

### #8 主网 user-signed action 的 signatureChainId

- Python `sign_user_signed_action` **无条件** `action["signatureChainId"] = "0x66eee"`（自 0.4.0 起，注释："can be any chain"；`hyperliquidChain` 才是环境锚点）。
- Java 原实现在主网缺失时默认 `0xa4b1` → 主网 EIP-712 domain 与 Python 不同。
- 修复：`Signing` 默认值统一为 `0x66eee`（两网一致）；调用方显式传入的 signatureChainId（`userSetAbstraction(..., chainId)` 扩展）仍优先。
- 影响面：主网 usdSend/spotSend/withdraw3/usdClassTransfer/sendAsset/approveAgent/approveBuilderFee/tokenDelegate/convertToMultiSigUser/userDexAbstraction/userSetAbstraction。

### #9 deploy/validator 类 L1 action 的 vault

- Python 对 **spotDeploy\*（全部 10 个）、perpDeploy\*（2 个）、CValidatorAction（3 个）、CSignerAction（2 个）、evmUserModify（useBigBlocks）** 均以 `vault=None` 签名（后端对这些 action 忽略 vault；配置了 vault 时按 vault 签名会被拒）——上一轮只修了 5 个账户级 action。
- Java 原实现走 `postAction`（effectiveVault）→ 配置 vault 时签名与后端预期不符。
- 修复：16 处调用点改走 `postActionWithNullVault`（签名 null vault；wire 仍带配置 vault，与 Python `_post_action` 一致）。

### #10 noop 的 expiresAfter

- Python `noop` 以 `self.expires_after` 签名；Java 原硬编码 null → 配置 expiresAfter 时签名哈希缺少 expiresAfter 后缀（wire 却带 → 后端校验失败）。
- 修复：`noop` 改用 `resolveEffectiveExpiresAfter(null)`。

### 审计结论（已验证无差异，保持现状）

- `actionHash`：msgpack + nonce/vault/expiresAfter 拼接 + keccak256 与 Python 逐字节一致（黄金向量验证）。
- EIP-712 编码：web3j `StructuredDataEncoder` 的 typeHash/domainSeparator/structHash/digest 与 eth_account 完全一致（黄金向量验证）；r/s/v 形态一致（v=27/28）。
- multiSig envelope：去除 `type` 后的 key 顺序（signatureChainId, signatures, payload）与 Python dict 插入序一致；`signatureChainId` 参与 envelope 哈希（与 Python 相同）。
- msgpack 依赖 Map 插入顺序（与 Python dict 顺序同理）——SDK 内部构造均用 LinkedHashMap；`signatures` 列表中的每个签名 Map 来自调用方（两种语言同理）。
- v 值形态：eth-account 与 web3j 均输出 27/28。
- 既有防御性差异（不视为不一致，未改）：`calculateEffectiveVaultAddress` 小写化 + vault==signer 时置 null（Python 原样传递，但两者哈希与 wire 各自自洽）；`subAccountTransfer`/`vaultTransfer` 的 `safeLower`（Python 不 lowercase，非法大小写输入两种语言都会在服务端失败）；wire 中 vaultAddress 为 null 时省略 key（Python 传 `null`，Go 解析等价）。

### 测试

- 新增 `SigningParityGoldenTest`（跨语言黄金向量：固定私钥 + 固定 action → digest/r/s/v 与 eth_account 输出逐字节比对）3 用例：usdSend、L1 order、multiSig。
- `ExchangePythonParityTest` 新增 3 用例：deploy/validator 类 null-vault 签名（6 个代表方法 + ECDSA 恢复验证）、主网 user-signed action 默认 `0x66eee`、noop 按配置 expiresAfter 签名。
- 35/35 通过（ExchangePythonParityTest 27 + SigningParityGoldenTest 3 + SigningTrailingZerosTest 5）。
