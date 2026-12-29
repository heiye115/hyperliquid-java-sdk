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

## Request-level settings

| Method | Description |
|---|---|
| `String getVaultAddress()` | Current vault/subaccount address |
| `void setVaultAddress(String vaultAddress)` | Target vault/subaccount |
| `void setExpiresAfter(Long expiresAfter)` | Default action expiration |
| `void setDefaultSlippage(String slippage)` | Global slippage for explicit price helpers |
| `void setDefaultSlippage(String coin, String slippage)` | Per-coin slippage override |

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
| `BulkPlaceOrderResponse closeAllPositions()` | Close all non-zero perp positions |
| `String computeSlippagePrice(...)` | Explicit slippage-price helper |

`PlaceOrderRequest.limit(...)` requires a limit price. Market-like execution is
an IOC limit order with a caller-selected price. `PlaceOrderRequest.trigger(...)`
uses the official trigger, TP/SL, and reduce-only fields.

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
exchange.approveBuilderFee(builderAddress, "0.001");
```

Then attach the fee:

```java
PlaceOrderOptions options = PlaceOrderOptions.of(new BuilderFee(builderAddress, 10));
PlaceOrderResponse response = exchange.placeOrder(request, options);

BulkPlaceOrderRequest bulk = BulkPlaceOrderRequest.of(orders)
        .withBuilderFee(new BuilderFee(builderAddress, 10));
BulkPlaceOrderResponse bulkResponse = exchange.placeOrders(bulk);
```

`BuilderFee.fee` is in tenths of basis points: `10` is `1 bp`. By contrast,
`approveBuilderFee(..., maxFeeRate)` takes a decimal string such as `0.001`.
The approve action must be signed by the main wallet.
