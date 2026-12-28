# Exchange

**类**：`io.github.hyperliquid.sdk.apis.Exchange`

对应 Hyperliquid **`POST /exchange`**：对 L1 action 使用 `Signing.signL1Action` 等签名后提交。构造器为包级/框架使用：`new Exchange(HypeHttpClient, ApiWallet, Info)`，通常通过 `HyperliquidClient` 获取实例。

## 账户与请求级参数

| 方法 | 说明 |
|------|------|
| `String getVaultAddress()` | 当前设置的 vault 地址（可为 null） |
| `void setVaultAddress(String vaultAddress)` | 子账户/金库场景：非主钱包地址时，参与 `vaultAddress` 有效载荷字段（部分 action 例外，见下） |
| `void setExpiresAfter(Long expiresAfter)` | 全局默认 action 过期时间（毫秒）；单请求可用 `postAction(action, expiresAfter)` 或订单内覆盖 |
| `void setDefaultSlippage(String slippage)` | 全局默认滑点字符串，如 `"0.05"` 表示 5% |
| `void setDefaultSlippage(String coin, String slippage)` | 按币种覆盖默认滑点 |

**`vaultAddress` 规则（与 Python 对齐）**：`usdClassTransfer`、`sendAsset` **不**附带 `vaultAddress`；若设置的 vault 与签名主地址相同，则请求中也不传 vault。

## 响应类型约定

除订单类方法（`order`、`bulkOrders`、`modifyOrder`、`twapOrder` 等）返回各自的类型化结果外，其余 action 方法统一返回 `DefaultResponse`（`io.github.hyperliquid.sdk.model.order.DefaultResponse`，结构为 `{status, response:{type}}`）：

- 成功：`{"status":"ok","response":{"type":"default"}}`（或对应 type，如 `trailingStop`）
- 失败：`{"status":"err","response":"<错误文本>"}` → 抛出 `HypeError.ActionRejectedHypeError`（`getErrorText()` 携带服务端原始文本）

## 核心发送

| 方法 | 说明 |
|------|------|
| `JsonNode postAction(Map<String, Object> action)` | L1 签名 + `POST /exchange`；nonce 为毫秒时间戳 |
| `JsonNode postAction(Map<String, Object> action, Long expiresAfter)` | 可覆盖过期时间；订单类 action 可与 `OrderRequest.getExpiresAfter()` 等配合 |

以上两个方法是**原始兜底 API**，返回未解析的 JsonNode；其余 action 方法均在此基础上做类型化解析（含错误形态转换）。

用户签名类（EIP-712 `signKnownUserSignedAction`）通过内部 `postActionWithSignature` 提交，不经过 `signL1Action` 的同一分支。

## 外部签名（硬件钱包 / KMS / 浏览器插件钱包）

两步式流程位于 **`HyperliquidClient`**（`builder().build()` 零钱包客户端即可用，见 `HyperliquidClient.md`）：构建 EIP-712 待签请求 → 外部签名 → 提交 `{r,s,v}`。`approveAgent`、`userSetAbstraction`、`approveBuilderFee`、`usdSend`、`spotSend`、`withdraw3` 有专用构建方法，通用 `buildSignRequest` 兜底其余场景。

## 订单与持仓

| 方法 | 说明 |
|------|------|
| `Order order(OrderRequest req)` | 单笔下单；永续会走 `prepareRequest`（市价开仓滑价、平仓推断、触发单默认价等）+ 数量/价格精度格式化 |
| `Order order(OrderRequest req, Map<String, Object> builder)` | 可选 **builder**：仅保留官方字段 `b`（builder 地址）、`f`（非负整数 fee） |
| `BulkOrderResponse bulkOrders(List<OrderRequest> requests)` | 批量，`grouping` 默认由内部 `buildOrderAction` 设为 `"na"`，若再传 `grouping` 会覆盖 |
| `BulkOrderResponse bulkOrders(List<OrderRequest> requests, Map<String, Object> builder, String grouping)` | `grouping`：`"na"` \| `"normalTpsl"` \| `"positionTpsl"` |
| `BulkOrderResponse bulkOrders(List<OrderRequest> requests, Map<String, Object> builder, PriorityGrouping grouping)` | 同上，`PriorityGrouping` 枚举形式 |
| `BulkOrderResponse bulkOrders(OrderGroup orderGroup)` | 从 `OrderGroup` 推断 grouping |
| `BulkOrderResponse bulkOrders(OrderGroup orderGroup, Map<String, Object> builder)` | `positionTpsl` 且缺方向/数量时，会按持仓**自动补全** |
| `CancelResponse cancel(String coinName, long oid)` | 按 OID 撤单 |
| `CancelResponse cancelOrders(List<CancelRequest> requests)` | 批量撤单 |
| `CancelResponse cancelByCloid(String coinName, Cloid cloid)` | 按客户端订单 ID 撤单 |
| `CancelResponse cancelByCloids(List<CancelByCloidRequest> requests)` | 批量按 cloid |
| `ModifyOrderResponse modifyOrder(ModifyOrderRequest request)` | 改单 |
| `ModifyOrderResponse modifyOrder(ModifyOrderRequest request, Long expiresAfter)` | 改单 + 过期 |
| `ModifyOrderResponse modifyOrders(List<ModifyOrderRequest> requests)` | 批量改单 `batchModify` |
| `ModifyOrderResponse modifyOrders(List<ModifyOrderRequest> requests, Long expiresAfter)` | |
| `TwapOrderResponse twapOrder(TwapOrderRequest req)` | TWAP 下单 |
| `TwapCancelResult twapCancel(String coinName, long twapId)` | 按 TWAP id 撤单 |
| `TrailingStopResult trailingStop(String coin, boolean isBuy, String sz, boolean reduceOnly, String retracementPct, String retracementPx, String activationPx)` | 追踪止损；`retracementPct`/`retracementPx` **必须二选一**（否则抛 `HypeError`）；返回 `{"type":"trailingStop","data":{"oid":...}}` |

**注意**：单笔 `order()` 对「市价平仓占位」「限价平仓方向」等有自动推断；**`bulkOrders` 批量平仓场景要求调用方自行写全方向与数量**（与源码注释一致）。`positionTpsl` 分组例外，可由 SDK 推断。

| 方法 | 说明 |
|------|------|
| `UpdateLeverageResponse updateLeverage(String coinName, boolean crossed, int leverage)` | 修改杠杆与全仓/逐仓 |
| `DefaultResponse updateIsolatedMargin(String amount, String coinName)` | 逐仓保证金调整；`amount` 为字符串数字，内部转为 USD 整数单位 |
| `DefaultResponse topUpIsolatedOnlyMargin(String coin, String leverage)` | `topUpIsolatedOnlyMargin`；`leverage` 为字符串 |

## 便捷开平仓与滑点

| 方法 | 说明 |
|------|------|
| `String computeSlippagePrice(String coin, boolean isBuy, String slippage)` | 基于 `getCachedAllMids`（按 `dex:` 前缀选 dex）与中间价计算滑点后价格 |
| `String computeSlippagePrice(String coin, boolean isBuy, String slippage, String referencePx)` | 以显式参考价代替缓存中间价 |
| `Order closePositionMarket(String coin)` | 市价平掉该币全部仓位（`OrderRequest.Close.marketAll`） |
| `Order closePositionMarket(String coin, String sz, String slippage, Cloid cloid)` | 可部分平仓、自定义滑点、cloid |
| `Order closePositionMarket(String coin, String sz, String slippage, Cloid cloid, Map<String, Object> builder)` | 带 builder |
| `Order closePositionLimit(Tif tif, String coin, String limitPx, Cloid cloid)` | 限价平仓，数量取绝对持仓 |
| `BulkOrderResponse closeAllPositions()` | 遍历账户持仓，逐币市价平仓；使用批量 `bulkOrders`（`na`） |

## 其他交易相关

| 方法 | 说明 |
|------|------|
| `DefaultResponse scheduleCancel(Long timeMs)` | `scheduleCancel`；`null` 表示立即取消计划 |

## 转账、授权与账户结构

| 方法 | 说明 |
|------|------|
| `DefaultResponse usdSend(String amount, String destination)` | USDC 转账（用户签名） |
| `DefaultResponse spotSend(String amount, String destination, String token)` | 现货代币转账（用户签名） |
| `DefaultResponse withdraw3(String amount, String destination)` | `withdraw3` 跨链提款（用户签名） |
| `DefaultResponse usdClassTransfer(boolean toPerp, String amount)` | Spot ↔ Perp USDC；若设置了 `vaultAddress`，金额字符串会附加 ` subaccount:0x...`（与 Python 一致） |
| `DefaultResponse sendAsset(String destination, String sourceDex, String destinationDex, String token, String amount, String fromSubAccount)` | 跨 DEX 转资产；`fromSubAccount` 可 null，否则可用当前 `vaultAddress` |
| `ApproveBuilderFeeResponse approveBuilderFee(String builder, String maxFeeRate)` | 授权 builder 费率上限；返回类型为 `io.github.hyperliquid.sdk.model.approve.ApproveBuilderFeeResponse` |
| `DefaultResponse setReferrer(String code)` | 绑定推荐码；使用 `signL1Action` 路径，载荷含 `expiresAfter` |
| `DefaultResponse createSubAccount(String name)` | 创建子账户 |
| `DefaultResponse subAccountTransfer(String subAccountUser, boolean isDeposit, long usd)` | 主子账户 USDC；`usd` 为 **micro USDC**（如 1_000_000 = 1 USDC） |
| `DefaultResponse subAccountSpotTransfer(String subAccountUser, boolean isDeposit, String token, String amount)` | 子账户现货划转 |
| `DefaultResponse vaultTransfer(String vaultAddress, boolean isDeposit, long usd)` | 金库存取；`usd` 为 micro 单位 |
| `DefaultResponse tokenDelegate(String validator, long wei, boolean isUndelegate)` | HYPE 质押/解质押 |
| `DefaultResponse convertToMultiSigUser(String signersJson)` | 转为多签账户（signers 的 JSON 字符串形式） |
| `DefaultResponse convertToMultiSigUser(List<String> authorizedUsers, int threshold)` | 转为多签账户（内部按字典序排序 authorizedUsers） |
| `DefaultResponse cDeposit(long wei)` | `cDeposit` 从现货质押（用户签名 EIP-712） |
| `DefaultResponse cWithdraw(long wei)` | `cWithdraw` 从质押提取（7 天队列，用户签名 EIP-712） |
| `DefaultResponse cDeposit2(long wei)` | `cDeposit2` 通过 agent 钱包充值（L1） |
| `DefaultResponse agentSendAsset(String destination, String sourceDex, String destinationDex, String token, String amount, String fromSubAccount)` | agent 签名的跨 DEX 代币转账（L1） |
| `DefaultResponse sendToEvmWithData(String token, String amount, String sourceDex, String destinationRecipient, String addressEncoding, int destinationChainId, long gasLimit, String data)` | Core → EVM 带 `ICoreReceiveWithData` calldata 的转账（用户签名 EIP-712） |
| `DefaultResponse hip3LiquidatorTransfer(String dex, long ntl, boolean isDeposit)` | HIP-3 DEX 的 backstop liquidator 地址存取 |
| `ApproveAgentResponse approveAgent(String name)` | 随机生成 agent 私钥，用户签名 `approveAgent`；返回 `ApproveAgentResponse`（含新 agent 私钥与地址） |
| `JsonNode approveAgent(String name, String agentAddress)` | 批准指定 agent 地址（进程内私钥签名） |
| `DefaultResponse agentEnableDexAbstraction()` | 启用 Agent 侧 Dex 抽象 |
| `AgentSetAbstractionResponse agentSetAbstraction(String abstraction)` | 设置 Agent 抽象模式（如与 Python 一致的 `"u"`/`"p"`/`"i"`） |
| `DefaultResponse userDexAbstraction(String user, boolean enabled)` | 用户侧 Dex 抽象开关（用户签名） |
| `UserSetAbstractionResponse userSetAbstraction(String user, UserAbstractionMode mode)` | 用户抽象（`signUserSetAbstractionAction`） |
| `UserSetAbstractionResponse userSetAbstraction(String user, UserAbstractionMode mode, String signatureChainId)` | 可选 EIP-712 `signatureChainId`（十六进制链 ID 字符串） |

## Spot 部署（spotDeploy）

均为 `type: spotDeploy` 下不同子字段，返回 `DefaultResponse`。

| 方法 | 用途 |
|------|------|
| `spotDeployRegisterToken(...)` | 注册新 token |
| `spotDeployUserGenesis(...)` | 创世分配 |
| `spotDeployEnableFreezePrivilege(int token)` | 冻结权限 |
| `spotDeployRevokeFreezePrivilege(int token)` | 撤销冻结权限 |
| `spotDeployFreezeUser(int token, String user, boolean freeze)` | 冻结/解冻用户 |
| `spotDeployEnableQuoteToken(int token)` | 启用为报价 token |
| `spotDeployGenesis(int token, String maxSupply, boolean noHyperliquidity)` | 完成 genesis |
| `spotDeployRegisterSpot(int baseToken, int quoteToken)` | 注册交易对 |
| `spotDeployRegisterHyperliquidity(int spot, double startPx, double orderSz, int nOrders, Integer nSeededLevels)` | Hyperliquidity |
| `spotDeploySetDeployerTradingFeeShare(int token, String share)` | 部署者分成 |

## Perp 部署与协议

| 方法 | 说明 |
|------|------|
| `DefaultResponse perpDeployRegisterAsset(String dex, Integer maxGas, String coin, int szDecimals, String oraclePx, int marginTableId, boolean onlyIsolated, Map<String, Object> schema)` | 注册永续资产；`schema` 可含 `fullName`、`collateralToken`、`oracleUpdater` |
| `DefaultResponse perpDeploySetOracle(String dex, Map<String, String> oraclePxs, List<Map<String, String>> allMarkPxs, Map<String, String> externalPerpPxs)` | Oracle 更新；各 Map 按键排序后编码 |

## 多签、治理与杂项

| 方法 | 说明 |
|------|------|
| `DefaultResponse multiSig(String multiSigUser, Map<String, Object> innerAction, List<Map<String, Object>> signatures, long nonce, String vaultAddress)` | 多签执行 |
| `DefaultResponse multiSig(String multiSigUser, Map<String, Object> innerAction, List<Map<String, Object>> signatures, long nonce)` | 使用当前 `vaultAddress` |
| `DefaultResponse useBigBlocks(boolean enable)` | `evmUserModify` / `usingBigBlocks` |
| `DefaultResponse noop(long nonce)` | 空操作测签名；使用自定义 `nonce` 的 L1 签名 |
| `DefaultResponse splitOutcome(int outcome, String amount)` | 拆分 outcome 份额（`userOutcome`） |
| `DefaultResponse mergeOutcome(int outcome, String amount)` | 合并 outcome 份额（`userOutcome`） |
| `DefaultResponse mergeQuestion(int question, String amount)` | 合并问题（`userOutcome`） |
| `DefaultResponse negateOutcome(int question, int outcome, String amount)` | 反转 outcome（`userOutcome`） |
| `DefaultResponse reserveRequestWeight(long weight, String destination)` | 预留 rate limit 权重；`destination` 为 null 时省略该字段 |
| `DefaultResponse validatorL1Stream(String riskFreeRate)` | 对齐报价资产的 risk-free rate 投票（仅验证者） |
| `DefaultResponse authorizeAqav2Role(int token, String role)` | 授权 AQAv2 角色（如 `token=0` 表示 USDC） |
| `DefaultResponse claimRewards()` | 领取推荐/质押奖励 |
| `DefaultResponse gossipPriorityBid(int slotId, String ip, int maxGas)` | Gossip 优先级竞标 |

## C Validator / C Signer（高级）

| 方法 | 说明 |
|------|------|
| `DefaultResponse cValidatorRegister(String nodeIp, String name, String description, boolean delegationsDisabled, int commissionBps, String signer, boolean unjailed, long initialWei)` | 验证者注册 |
| `DefaultResponse cValidatorChangeProfile(String nodeIp, String name, String description, boolean unjailed, Boolean disableDelegations, Integer commissionBps, String signer)` | 修改验证者资料 |
| `DefaultResponse cValidatorUnregister()` | 注销 |
| `DefaultResponse cSignerJailSelf()` | `CSignerAction` / `jailSelf` |
| `DefaultResponse cSignerUnjailSelf()` | `unjailSelf` |

## 资产 ID 解析说明

- 永续/通用：`ensureAssetId` 支持**正整数字符串**直接作为 asset id，或通过 `Info.nameToAsset` 解析名称（含 `dex:COIN`）。
- 现货下单：`resolveSpotAssetId` 支持数字字符串或符号（如 `WETH/USDC`），且 asset id 必须 **≥ 10000**。
