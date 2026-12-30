# Exchange

**Class:** `io.github.hyperliquid.sdk.apis.Exchange`

对应 Hyperliquid `POST /exchange`。通常通过
`HyperliquidClient.getExchange()` 获取实例。

## 设计规则

- 订单是完全指定且不可变的协议请求。
- 主要 API 是 `placeOrder` 和 `placeOrders`。
- 没有 strategy Builder、breakout helper 或隐式仓位推断。
- `closeAllPositions()` 是唯一保留的仓位便捷方法。
- `postAction(...)` 是 raw escape hatch。
- typed action API 不返回 `JsonNode`。
- 内部 action 会按签名地址分配 JVM 内单调递增 nonce；显式 `noop`、
  multi-signature nonce 和外部签名流程仍由调用方控制。

## 请求级配置

| 方法 | 说明 |
|---|---|
| `String getVaultAddress()` | 当前 vault/subaccount 地址 |
| `void setVaultAddress(String vaultAddress)` | 指定 vault/subaccount |
| `void setExpiresAfter(Long expiresAfter)` | 默认 action 过期时间 |

## 订单

| 方法 | 说明 |
|---|---|
| `PlaceOrderResponse placeOrder(PlaceOrderRequest request)` | 提交单笔订单 |
| `PlaceOrderResponse placeOrder(PlaceOrderRequest request, PlaceOrderOptions options)` | 附带 builder fee/过期时间 |
| `BulkPlaceOrderResponse placeOrders(BulkPlaceOrderRequest request)` | 提交批量订单 |
| `ModifyOrderResponse modifyOrder(ModifyOrderRequest request)` | 按 OID 改单 |
| `ModifyOrderResponse modifyOrder(ModifyOrderRequest request, Long expiresAfter)` | 改单并指定过期时间 |
| `ModifyOrderReceipt modifyOrderTracked(ModifyOrderRequest request)` | 改单并追踪 replacement OID |
| `ModifyOrderResponse modifyOrders(List<ModifyOrderRequest> requests)` | 批量改单 |
| `CancelOrdersResponse cancel(String coinName, long oid)` | 撤销一笔订单 |
| `CancelOrdersResponse cancelOrders(List<CancelOrderRequest> requests)` | 按 OID 批量撤单 |
| `CancelOrdersResponse cancelByCloid(String coinName, Cloid cloid)` | 按客户端订单 ID 撤单 |
| `CancelOrdersResponse cancelByCloids(List<CancelOrderByCloidRequest> requests)` | 批量按 cloid 撤单 |
| `TwapOrderResponse twapOrder(TwapOrderRequest request)` | TWAP 下单 |
| `TwapCancelResponse twapCancel(String coinName, long twapId)` | TWAP 撤单 |
| `TrailingStopResponse trailingStop(...)` | 官方 trailing-stop action |
| `ExchangeActionResponse scheduleCancel(Long timeMs)` | 定时撤单 |
| `BulkPlaceOrderResponse closeAllPositions()` | 使用默认 5% 滑点平掉所有非零永续仓位 |
| `BulkPlaceOrderResponse closeAllPositions(String slippage)` | 使用调用方指定的滑点平掉所有非零永续仓位 |
| `String computeSlippagePrice(...)` | 显式计算滑点价格 |

`PlaceOrderRequest.limit(...)` 必须提供限价。市价类执行应使用 IOC limit
加调用方指定的滑点价格。`PlaceOrderRequest.trigger(...)` 使用官方
trigger、TP/SL 和 reduce-only 字段。

### 订单响应语义

`isSuccess()` 和 `requireSuccess()` 接受以下官方订单状态：

| 状态 | 含义 |
|---|---|
| `resting` | 订单已接受并挂在订单簿 |
| `filled` | IOC/限价单已立即成交 |
| `waitingForTrigger` | 触发单已接受，等待触发价 |
| `waitingForFill` | 分组 TP/SL 子单等待父单成交 |
| `error` | 该子单被拒绝 |

Hyperliquid 对部分触发单也可能返回 `resting`。裸字符串状态同样会被接受。
只要存在 `error` 子状态就应视为拒绝；不能只根据 HTTP 200 或顶层
`status=ok` 判断成功。

TP/SL 方向遵循 Hyperliquid 的 side 语义。保护多仓时，用 `SELL + TP` 放在开仓价
上方，`SELL + SL` 放在开仓价下方；保护空仓时，用 `BUY + TP` 放在开仓价下方，
`BUY + SL` 放在开仓价上方。因此，市场上方的独立 stop-buy 应写成
`BUY + SL`，不是 `BUY + TP`。

### Modify 语义

`ModifyOrderRequest.alwaysPlace` 对应官方 action 键 `a`。设置为 `true` 时，即使
旧单取消失败也会放置替换单。省略或设置为 `false` 时，SDK 按协议要求不发送 `a`。

在 `always_place=false` 时，非 trigger 替换单必须是 ALO，或是一个不会立即成交的
GTC 单；服务端会将该 GTC 单的 TIF 覆写为 ALO。

## 杠杆、保证金与 Vault

| 方法 | 说明 |
|---|---|
| `UpdateLeverageResponse updateLeverage(String coinName, boolean crossed, int leverage)` | 全仓/逐仓杠杆 |
| `ExchangeActionResponse updateIsolatedMargin(String coinName, BigDecimal amount)` | 增加/减少逐仓保证金 |
| `ExchangeActionResponse topUpIsolatedOnlyMargin(String coin, String leverage)` | 逐仓保证金目标 |
| `ExchangeActionResponse vaultTransfer(String vaultAddress, boolean isDeposit, long usd)` | Vault 转账 |

## 转账与 user-signed action

| 方法 | 说明 |
|---|---|
| `ExchangeActionResponse usdSend(String amount, String destination)` | USDC 转账 |
| `ExchangeActionResponse spotSend(String amount, String destination, String token)` | 现货转账 |
| `ExchangeActionResponse withdraw3(String amount, String destination)` | Bridge 提现 |
| `ExchangeActionResponse usdClassTransfer(boolean toPerp, String amount)` | Perp/Spot 划转 |
| `ExchangeActionResponse sendAsset(...)` / `agentSendAsset(...)` | HIP-3 资产转账 |
| `ExchangeActionResponse sendToEvmWithData(...)` | 携带 payload 的 EVM 转账 |
| `ExchangeActionResponse subAccountTransfer(...)` / `subAccountSpotTransfer(...)` | 子账户转账 |
| `ApproveAgentResponse approveAgent(String name)` | 创建并授权 Agent |
| `ApproveBuilderFeeResponse approveBuilderFee(String builder, String maxFeeRate)` | 授权 builder fee |
| `UserSetAbstractionResponse userSetAbstraction(...)` | User abstraction 模式 |
| `ExchangeActionResponse userDexAbstraction(...)` | 用户侧 dex abstraction |

## 账户与协议 action

大多数 action 返回 `ExchangeActionResponse`。

| 方法 | 说明 |
|---|---|
| `createSubAccount`、`setReferrer`、`tokenDelegate(TokenDelegateRequest)`、`convertToMultiSigUser`、`multiSig` | 账户、质押、多签 |
| `cDeposit`、`cDeposit2`、`cWithdraw` | C-staking |
| `hip3LiquidatorTransfer` | HIP-3 backstop liquidator 转账 |
| `spotDeployRegisterToken(SpotDeployRegisterTokenRequest)`、`spotDeployUserGenesis(SpotDeployUserGenesisRequest)` 等 | 现货部署 |
| `perpDeployRegisterAsset(PerpDeployRegisterAssetRequest)`、`perpDeploySetOracle(PerpDeploySetOracleRequest)` | 永续部署/Oracle |
| `useBigBlocks`、`noop`、`claimRewards`、`reserveRequestWeight` | EVM/杂项 |
| `splitOutcome`、`mergeOutcome`、`mergeQuestion`、`negateOutcome` | Outcome actions |
| `gossipPriorityBid`、`validatorL1Stream` | Priority/governance |
| `cValidatorRegister(CValidatorRegisterRequest)`、`cValidatorChangeProfile(CValidatorChangeProfileRequest)`、`cValidatorUnregister` | C validator |
| `cSignerJailSelf`、`cSignerUnjailSelf` | C signer 状态 |

## Raw escape hatch

```java
JsonNode rawAction = exchange.postAction(Map.of("type", "noop"));
JsonNode rawActionWithExpiry = exchange.postAction(action, expiresAfterMs);
```

它会签名并提交原始 Map，不做 typed 解析。存在 typed 方法时应优先使用。

## Builder Codes

Builder fee 是 action 级配置，不是全局配置。订单携带 builder fee 前，用户必须先授权：

```java
exchange.approveBuilderFee(builderAddress, "0.001%");
```

然后附加 fee：

```java
PlaceOrderOptions options = PlaceOrderOptions.of(new BuilderFee(builderAddress, 1));
PlaceOrderResponse response = exchange.placeOrder(request, options);

BulkPlaceOrderRequest bulk = BulkPlaceOrderRequest.of(orders)
        .withBuilderFee(new BuilderFee(builderAddress, 1));
BulkPlaceOrderResponse bulkResponse = exchange.placeOrders(bulk);
```

`BuilderFee.fee` 的单位是 tenths of basis points：`1` 表示 `0.1 bp`
（即 `0.001%`），`10` 表示 `1 bp`（即 `0.01%`）。
`approveBuilderFee(..., maxFeeRate)` 使用百分数字符串，例如 `0.001%`。
授权 action 必须由主钱包签名。

## 完整方法索引

签名使用 SDK model 类型；不展示构造函数。请通过 `HyperliquidClient` 构建
`Exchange`。

### 请求级配置

```java
String getVaultAddress()
void setVaultAddress(String vaultAddress)
void setExpiresAfter(Long expiresAfter)
String computeSlippagePrice(String coin, boolean isBuy, String slippage)
String computeSlippagePrice(String coin, boolean isBuy, String slippage, String referencePx)
```

### 订单、修改、撤销、TWAP

```java
PlaceOrderResponse placeOrder(PlaceOrderRequest request)
PlaceOrderResponse placeOrder(PlaceOrderRequest request, PlaceOrderOptions options)
BulkPlaceOrderResponse placeOrders(BulkPlaceOrderRequest request)
BulkPlaceOrderResponse closeAllPositions()
BulkPlaceOrderResponse closeAllPositions(String slippage)
ModifyOrderResponse modifyOrder(ModifyOrderRequest request)
ModifyOrderResponse modifyOrder(ModifyOrderRequest request, Long expiresAfter)
ModifyOrderReceipt modifyOrderTracked(ModifyOrderRequest request)
ModifyOrderReceipt modifyOrderTracked(ModifyOrderRequest request, Long expiresAfter)
ModifyOrderReceipt modifyOrderTracked(ModifyOrderRequest request, Long expiresAfter, ModifyOrderTrackingOptions options)
ModifyOrderResponse modifyOrders(List<ModifyOrderRequest> requests)
ModifyOrderResponse modifyOrders(List<ModifyOrderRequest> requests, Long expiresAfter)
CancelOrdersResponse cancel(String coinName, long oid)
CancelOrdersResponse cancelOrders(List<CancelOrderRequest> requests)
CancelOrdersResponse cancelByCloid(String coinName, Cloid cloid)
CancelOrdersResponse cancelByCloids(List<CancelOrderByCloidRequest> requests)
TwapOrderResponse twapOrder(TwapOrderRequest request)
TwapCancelResponse twapCancel(String coinName, long twapId)
TrailingStopResponse trailingStop(String coin, boolean isBuy, String sz, boolean reduceOnly,
        String retracementPct, String retracementPx, String activationPx)
ExchangeActionResponse scheduleCancel(Long timeMs)
```

### 杠杆、保证金与 Vault

```java
UpdateLeverageResponse updateLeverage(String coinName, boolean crossed, int leverage)
ExchangeActionResponse updateIsolatedMargin(String coinName, BigDecimal amount)
ExchangeActionResponse topUpIsolatedOnlyMargin(String coin, String leverage)
ExchangeActionResponse vaultTransfer(VaultTransferRequest request)
```

### 转账与 user-signed action

```java
ExchangeActionResponse usdSend(String amount, String destination)
ExchangeActionResponse spotSend(String amount, String destination, String token)
ExchangeActionResponse withdraw3(String amount, String destination)
ExchangeActionResponse usdClassTransfer(boolean toPerp, String amount)
ExchangeActionResponse sendAsset(SendAssetRequest request)
ExchangeActionResponse agentSendAsset(SendAssetRequest request)
ExchangeActionResponse sendToEvmWithData(SendToEvmRequest request)
ExchangeActionResponse subAccountTransfer(String subAccountUser, boolean isDeposit, long usd)
ExchangeActionResponse subAccountSpotTransfer(String subAccountUser, boolean isDeposit, String token, String amount)
ExchangeActionResponse createSubAccount(String name)
ApproveAgentResponse approveAgent(String name)
ApproveAgentResponse approveAgent(String name, String agentAddress)
ApproveBuilderFeeResponse approveBuilderFee(String builder, String maxFeeRate)
ExchangeActionResponse setReferrer(String code)
UserSetAbstractionResponse userSetAbstraction(String user, UserAbstractionMode mode)
UserSetAbstractionResponse userSetAbstraction(String user, UserAbstractionMode mode, String signatureChainId)
ExchangeActionResponse userDexAbstraction(String user, boolean enabled)
ExchangeActionResponse agentEnableDexAbstraction()
AgentSetAbstractionResponse agentSetAbstraction(String abstraction)
```

### 账户、multisig、质押与 Core action

```java
ExchangeActionResponse tokenDelegate(TokenDelegateRequest request)
ExchangeActionResponse convertToMultiSigUser(String signersJson)
ExchangeActionResponse convertToMultiSigUser(List<String> authorizedUsers, int threshold)
ExchangeActionResponse multiSig(String multiSigUser, Map<String, Object> innerAction,
        List<Map<String, Object>> signatures, long nonce)
ExchangeActionResponse multiSig(String multiSigUser, Map<String, Object> innerAction,
        List<Map<String, Object>> signatures, long nonce, String vaultAddress)
ExchangeActionResponse cDeposit(long wei)
ExchangeActionResponse cDeposit2(long wei)
ExchangeActionResponse cWithdraw(long wei)
ExchangeActionResponse hip3LiquidatorTransfer(String dex, long ntl, boolean isDeposit)
```

### Spot 部署

```java
ExchangeActionResponse spotDeployRegisterToken(SpotDeployRegisterTokenRequest request)
ExchangeActionResponse spotDeployUserGenesis(SpotDeployUserGenesisRequest request)
ExchangeActionResponse spotDeployEnableFreezePrivilege(int token)
ExchangeActionResponse spotDeployRevokeFreezePrivilege(int token)
ExchangeActionResponse spotDeployFreezeUser(int token, String user, boolean freeze)
ExchangeActionResponse spotDeployEnableQuoteToken(int token)
ExchangeActionResponse spotDeployGenesis(int token, String maxSupply, boolean noHyperliquidity)
ExchangeActionResponse spotDeployRegisterSpot(int baseToken, int quoteToken)
ExchangeActionResponse spotDeployRegisterHyperliquidity(int spot, double startPx, double orderSz,
        int nOrders, Integer nSeededLevels)
ExchangeActionResponse spotDeploySetDeployerTradingFeeShare(int token, String share)
```

### Perp 部署与协议 action

```java
ExchangeActionResponse perpDeployRegisterAsset(PerpDeployRegisterAssetRequest request)
ExchangeActionResponse perpDeploySetOracle(PerpDeploySetOracleRequest request)
ExchangeActionResponse useBigBlocks(boolean enable)
ExchangeActionResponse noop(long nonce)
ExchangeActionResponse splitOutcome(int outcome, String amount)
ExchangeActionResponse mergeOutcome(int outcome, String amount)
ExchangeActionResponse mergeQuestion(int question, String amount)
ExchangeActionResponse negateOutcome(int question, int outcome, String amount)
ExchangeActionResponse reserveRequestWeight(long weight, String destination)
ExchangeActionResponse validatorL1Stream(String riskFreeRate)
ExchangeActionResponse authorizeAqav2Role(int token, String role)
ExchangeActionResponse claimRewards()
ExchangeActionResponse gossipPriorityBid(int slotId, String ip, int maxGas)
ExchangeActionResponse cValidatorRegister(CValidatorRegisterRequest request)
ExchangeActionResponse cValidatorChangeProfile(CValidatorChangeProfileRequest request)
ExchangeActionResponse cValidatorUnregister()
ExchangeActionResponse cSignerJailSelf()
ExchangeActionResponse cSignerUnjailSelf()
```

### Raw escape hatch

```java
JsonNode postAction(Map<String, Object> action)
JsonNode postAction(Map<String, Object> action, Long expiresAfter)
```
