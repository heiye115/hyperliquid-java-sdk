# Exchange

**Class:** `io.github.hyperliquid.sdk.apis.Exchange`

Maps to Hyperliquid `POST /exchange`. Obtain the instance with
`HyperliquidClient.getExchange()`.

## Design rules

- Orders are fully specified, immutable requests.
- `placeOrder` and `placeOrders` are the primary APIs.
- No strategy builders, breakout helpers, or implicit position inference exist.
- `closeAllPositions()` is the one retained position convenience.
- `postAction(...)` is the raw escape hatch.
- Typed action APIs do not return `JsonNode`.
- Internal actions allocate a process-local monotonic nonce per signing
  address; explicit `noop`/multi-signature nonces and external signing remain
  caller-controlled.

## Request-level settings

| Method | Description |
|---|---|
| `String getVaultAddress()` | Current vault/subaccount address |
| `void setVaultAddress(String vaultAddress)` | Target vault/subaccount |
| `void setExpiresAfter(Long expiresAfter)` | Default action expiration |

## Orders

| Method | Description |
|---|---|
| `PlaceOrderResponse placeOrder(PlaceOrderRequest request)` | Submit one order |
| `PlaceOrderResponse placeOrder(PlaceOrderRequest request, PlaceOrderOptions options)` | Add builder fee/expiration |
| `BulkPlaceOrderResponse placeOrders(BulkPlaceOrderRequest request)` | Submit a bulk action |
| `ModifyOrderResponse modifyOrder(ModifyOrderRequest request)` | Modify by OID |
| `ModifyOrderResponse modifyOrder(ModifyOrderRequest request, Long expiresAfter)` | Modify with expiration |
| `ModifyOrderReceipt modifyOrderTracked(ModifyOrderRequest request)` | Modify and track replacement OID |
| `ModifyOrderResponse modifyOrders(List<ModifyOrderRequest> requests)` | Batch modify |
| `CancelOrdersResponse cancel(String coinName, long oid)` | Cancel one order |
| `CancelOrdersResponse cancelOrders(List<CancelOrderRequest> requests)` | Cancel by OIDs |
| `CancelOrdersResponse cancelByCloid(String coinName, Cloid cloid)` | Cancel by client id |
| `CancelOrdersResponse cancelByCloids(List<CancelOrderByCloidRequest> requests)` | Cancel by client ids |
| `TwapOrderResponse twapOrder(TwapOrderRequest request)` | TWAP order |
| `TwapCancelResponse twapCancel(String coinName, long twapId)` | TWAP cancel |
| `TrailingStopResponse trailingStop(...)` | Protocol trailing-stop action |
| `ExchangeActionResponse scheduleCancel(Long timeMs)` | Scheduled cancellation |
| `BulkPlaceOrderResponse closeAllPositions()` | Close all non-zero perp positions with the default 5% slippage |
| `BulkPlaceOrderResponse closeAllPositions(String slippage)` | Close all non-zero perp positions with caller-provided slippage |
| `String computeSlippagePrice(...)` | Explicit slippage-price helper |

`PlaceOrderRequest.limit(...)` requires a limit price. Market-like execution is
an IOC limit order with a caller-selected price. `PlaceOrderRequest.trigger(...)`
uses the official trigger, TP/SL, and reduce-only fields.

### Order response semantics

`isSuccess()` and `requireSuccess()` accept the official order states:

| State | Meaning |
|---|---|
| `resting` | The order is accepted and rests on the book |
| `filled` | The IOC/limit order matched immediately |
| `waitingForTrigger` | A trigger order is accepted and waits for its trigger price |
| `waitingForFill` | A grouped TP/SL child waits for its parent entry to fill |
| `error` | This child order was rejected |

Hyperliquid can return `resting` even for some accepted trigger orders. Bare
string states are also accepted. Treat any `error` entry as a rejection; do not
infer success only from HTTP 200 or top-level `status=ok`.

TP/SL direction follows Hyperliquid's side semantics. For example, to protect a
long position, use `SELL + TP` above the entry price and `SELL + SL` below it.
For a short position, use `BUY + TP` below and `BUY + SL` above. A standalone
stop-buy above market is therefore `BUY + SL`, not `BUY + TP`.

### Modify semantics

`ModifyOrderRequest.alwaysPlace` maps to the official action key `a`. Set it to
`true` to place the replacement even when cancelling the old order fails. When
it is omitted or `false`, the SDK omits `a`, as the protocol requires.

With `always_place=false`, a non-trigger replacement must be ALO, or a
non-executable GTC order; the server overrides that GTC order's TIF to ALO.

## Leverage, margin, and vaults

| Method | Description |
|---|---|
| `UpdateLeverageResponse updateLeverage(String coinName, boolean crossed, int leverage)` | Cross/isolated leverage |
| `ExchangeActionResponse updateIsolatedMargin(String coinName, BigDecimal amount)` | Add/remove isolated margin |
| `ExchangeActionResponse topUpIsolatedOnlyMargin(String coin, String leverage)` | Isolated-only margin target |
| `ExchangeActionResponse vaultTransfer(String vaultAddress, boolean isDeposit, long usd)` | Vault transfer |

## Transfers and user-signed actions

| Method | Description |
|---|---|
| `ExchangeActionResponse usdSend(String amount, String destination)` | USDC transfer |
| `ExchangeActionResponse spotSend(String amount, String destination, String token)` | Spot transfer |
| `ExchangeActionResponse withdraw3(String amount, String destination)` | Bridge withdrawal |
| `ExchangeActionResponse usdClassTransfer(boolean toPerp, String amount)` | Perp/spot class transfer |
| `ExchangeActionResponse sendAsset(...)` / `agentSendAsset(...)` | HIP-3 asset transfer |
| `ExchangeActionResponse sendToEvmWithData(...)` | EVM transfer with payload |
| `ExchangeActionResponse subAccountTransfer(...)` / `subAccountSpotTransfer(...)` | Subaccount transfers |
| `ApproveAgentResponse approveAgent(String name)` | Create and approve agent |
| `ApproveBuilderFeeResponse approveBuilderFee(String builder, String maxFeeRate)` | Approve builder fee |
| `UserSetAbstractionResponse userSetAbstraction(...)` | User abstraction mode |
| `ExchangeActionResponse userDexAbstraction(...)` | User-side dex abstraction |

## Account and protocol actions

Most actions return `ExchangeActionResponse`.

| Method | Description |
|---|---|
| `createSubAccount`, `setReferrer`, `tokenDelegate(TokenDelegateRequest)`, `convertToMultiSigUser`, `multiSig` | Account, staking, multisig |
| `cDeposit`, `cDeposit2`, `cWithdraw` | C-staking |
| `hip3LiquidatorTransfer` | HIP-3 backstop liquidator transfer |
| `spotDeployRegisterToken(SpotDeployRegisterTokenRequest)`, `spotDeployUserGenesis(SpotDeployUserGenesisRequest)`, and other spot-deploy actions | Spot deployment actions |
| `perpDeployRegisterAsset(PerpDeployRegisterAssetRequest)`, `perpDeploySetOracle(PerpDeploySetOracleRequest)` | Perp deployment/oracle |
| `useBigBlocks`, `noop`, `claimRewards`, `reserveRequestWeight` | EVM/misc |
| `splitOutcome`, `mergeOutcome`, `mergeQuestion`, `negateOutcome` | Outcome actions |
| `gossipPriorityBid`, `validatorL1Stream` | Priority/governance |
| `cValidatorRegister(CValidatorRegisterRequest)`, `cValidatorChangeProfile(CValidatorChangeProfileRequest)`, `cValidatorUnregister` | C validators |
| `cSignerJailSelf`, `cSignerUnjailSelf` | C signer state |

## Raw escape hatch

```java
JsonNode rawAction = exchange.postAction(Map.of("type", "noop"));
JsonNode rawActionWithExpiry = exchange.postAction(action, expiresAfterMs);
```

It signs and posts the supplied map without typed parsing. Prefer typed methods
whenever one exists.

## Builder Codes

Builder fees are set per action, not globally. Before an order can carry a
builder fee, the user must approve the builder:

```java
exchange.approveBuilderFee(builderAddress, "0.001%");
```

Then attach the fee:

```java
PlaceOrderOptions options = PlaceOrderOptions.of(new BuilderFee(builderAddress, 1));
PlaceOrderResponse response = exchange.placeOrder(request, options);

BulkPlaceOrderRequest bulk = BulkPlaceOrderRequest.of(orders)
        .withBuilderFee(new BuilderFee(builderAddress, 1));
BulkPlaceOrderResponse bulkResponse = exchange.placeOrders(bulk);
```

`BuilderFee.fee` is in tenths of basis points: `1` is `0.1 bp` (`0.001%`) and
`10` is `1 bp` (`0.01%`). `approveBuilderFee(..., maxFeeRate)` takes a percent
string such as `0.001%`.
The approve action must be signed by the main wallet.

## Complete method index

Signatures use SDK model types. Constructors are intentionally not shown; build
`Exchange` through `HyperliquidClient`.

### Request-level settings

```java
String getVaultAddress()
void setVaultAddress(String vaultAddress)
void setExpiresAfter(Long expiresAfter)
String computeSlippagePrice(String coin, boolean isBuy, String slippage)
String computeSlippagePrice(String coin, boolean isBuy, String slippage, String referencePx)
```

### Orders, modify, cancel, TWAP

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

### Leverage, margin, and vaults

```java
UpdateLeverageResponse updateLeverage(String coinName, boolean crossed, int leverage)
ExchangeActionResponse updateIsolatedMargin(String coinName, BigDecimal amount)
ExchangeActionResponse topUpIsolatedOnlyMargin(String coin, String leverage)
ExchangeActionResponse vaultTransfer(VaultTransferRequest request)
```

### Transfers and user-signed actions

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

### Account, multisig, staking, and core actions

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

### Spot deployment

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

### Perp deployment and protocol actions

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
