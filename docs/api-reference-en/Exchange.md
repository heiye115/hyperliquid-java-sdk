# Exchange

**Class:** `io.github.hyperliquid.sdk.apis.Exchange`

Maps to Hyperliquid **`POST /exchange`**: L1 actions signed with `Signing.signL1Action` (and related helpers), then posted. Constructed as `new Exchange(HypeHttpClient, ApiWallet, Info)` inside the SDK; obtain instances via `HyperliquidClient`.

## Account and request-level settings

| Method | Description |
|--------|-------------|
| `String getVaultAddress()` | Current vault address (may be null) |
| `void setVaultAddress(String vaultAddress)` | For subaccount/vault flows: affects `vaultAddress` in payload (exceptions below) |
| `void setExpiresAfter(Long expiresAfter)` | Default action expiry (ms); per-call `postAction(action, expiresAfter)` or order fields can override |
| `void setDefaultSlippage(String slippage)` | Global slippage string, e.g. `"0.05"` = 5% |
| `void setDefaultSlippage(String coin, String slippage)` | Per-coin override |

**`vaultAddress` rules (Python-aligned):** `usdClassTransfer` and `sendAsset` **omit** `vaultAddress`; if vault equals signer primary, it is also omitted.

## Response type conventions

Except for order-style methods (`order`, `bulkOrders`, `modifyOrder`, `twapOrder`, …) which return their own typed results, all other action methods return `DefaultResponse` (`io.github.hyperliquid.sdk.model.order.DefaultResponse`, shape `{status, response:{type}}`):

- Success: `{"status":"ok","response":{"type":"default"}}` (or the matching type, e.g. `trailingStop`)
- Failure: `{"status":"err","response":"<error text>"}` → throws `HypeError.ActionRejectedHypeError` (`getErrorText()` carries the server's raw text)

## Core submission

| Method | Description |
|--------|-------------|
| `JsonNode postAction(Map<String, Object> action)` | L1 sign + `POST /exchange`; nonce = ms timestamp |
| `JsonNode postAction(Map<String, Object> action, Long expiresAfter)` | Optional expiry; orders may use `OrderRequest.getExpiresAfter()` |

These two are the **raw escape-hatch APIs**, returning unparsed JsonNode; all other action methods add typed parsing (including error-shape conversion) on top.

User-signed actions (`signKnownUserSignedAction`) use internal `postActionWithSignature`, not the same path as plain `signL1Action` for all fields.

## External signing (hardware wallet / KMS / browser wallet)

Two-step flow lives on **`HyperliquidClient`** (works with a wallet-less `builder().build()` client — see `HyperliquidClient.md`): build the EIP-712 request → sign it externally → submit the `{r,s,v}` back. Dedicated builders exist for `approveAgent`, `userSetAbstraction`, `approveBuilderFee`, `usdSend`, `spotSend`, `withdraw3`; the generic `buildSignRequest` covers everything else.

## Orders and positions

| Method | Description |
|--------|-------------|
| `Order order(OrderRequest req)` | Single order; perp runs `prepareRequest` + size/price rounding |
| `Order order(OrderRequest req, Map<String, Object> builder)` | Optional **builder**: only `b` (address), `f` (non-negative integer fee) |
| `BulkOrderResponse bulkOrders(List<OrderRequest> requests)` | Batch; default grouping `"na"` from `buildOrderAction` unless overridden |
| `BulkOrderResponse bulkOrders(List<OrderRequest> requests, Map<String, Object> builder, String grouping)` | `grouping`: `"na"` \| `"normalTpsl"` \| `"positionTpsl"` |
| `BulkOrderResponse bulkOrders(List<OrderRequest> requests, Map<String, Object> builder, PriorityGrouping grouping)` | Same, `PriorityGrouping` enum form |
| `BulkOrderResponse bulkOrders(OrderGroup orderGroup)` | Grouping from `OrderGroup` |
| `BulkOrderResponse bulkOrders(OrderGroup orderGroup, Map<String, Object> builder)` | For `positionTpsl`, may auto-fill side/size from position |
| `CancelResponse cancel(String coinName, long oid)` | CancelResponse by OID |
| `CancelResponse cancelOrders(List<CancelRequest> requests)` | Batch cancel |
| `CancelResponse cancelByCloid(String coinName, Cloid cloid)` | CancelResponse by client order id |
| `CancelResponse cancelByCloids(List<CancelByCloidRequest> requests)` | Batch by cloid |
| `ModifyOrderResponse modifyOrder(ModifyOrderRequest request)` | Modify order |
| `ModifyOrderResponse modifyOrder(ModifyOrderRequest request, Long expiresAfter)` | With expiry |
| `ModifyOrderResponse modifyOrders(List<ModifyOrderRequest> requests)` | `batchModify` |
| `ModifyOrderResponse modifyOrders(List<ModifyOrderRequest> requests, Long expiresAfter)` | |
| `TwapOrderResponse twapOrder(TwapOrderRequest req)` | TWAP order placement |
| `TwapCancelResult twapCancel(String coinName, long twapId)` | CancelResponse by TWAP id |
| `TrailingStopResult trailingStop(String coin, boolean isBuy, String sz, boolean reduceOnly, String retracementPct, String retracementPx, String activationPx)` | Trailing stop; **exactly one** of `retracementPct`/`retracementPx` required (else `HypeError`); returns `{"type":"trailingStop","data":{"oid":...}}` |

**Note:** Single `order()` auto-fills some close-position and trigger defaults; **`bulkOrders` batch closes require explicit side/size** (see source). `positionTpsl` is the exception.

| Method | Description |
|--------|-------------|
| `UpdateLeverageResponse updateLeverage(String coinName, boolean crossed, int leverage)` | Leverage and cross/isolated |
| `DefaultResponse updateIsolatedMargin(String amount, String coinName)` | Isolated margin update; `amount` string parsed to internal USD int |
| `DefaultResponse topUpIsolatedOnlyMargin(String coin, String leverage)` | `topUpIsolatedOnlyMargin`; `leverage` is a string |

## Open/close helpers and slippage

| Method | Description |
|--------|-------------|
| `String computeSlippagePrice(String coin, boolean isBuy, String slippage)` | Uses `getCachedAllMids` (DEX from `dex:` prefix) and mid |
| `String computeSlippagePrice(String coin, boolean isBuy, String slippage, String referencePx)` | Explicit reference price instead of cached mid |
| `Order closePositionMarket(String coin)` | Market-close full position (`OrderRequest.Close.marketAll`) |
| `Order closePositionMarket(String coin, String sz, String slippage, Cloid cloid)` | Partial, slippage, cloid |
| `Order closePositionMarket(String coin, String sz, String slippage, Cloid cloid, Map<String, Object> builder)` | With builder |
| `Order closePositionLimit(Tif tif, String coin, String limitPx, Cloid cloid)` | Limit close, size = \|position\| |
| `BulkOrderResponse closeAllPositions()` | One IOC market close per coin via `bulkOrders` (`na`) |

## Other trading

| Method | Description |
|--------|-------------|
| `DefaultResponse scheduleCancel(Long timeMs)` | `scheduleCancel`; null = cancel scheduled cancel immediately |

## Transfers, approvals, account structure

| Method | Description |
|--------|-------------|
| `DefaultResponse usdSend(String amount, String destination)` | USDC send (user-signed) |
| `DefaultResponse spotSend(String amount, String destination, String token)` | Spot token send (user-signed) |
| `DefaultResponse withdraw3(String amount, String destination)` | `withdraw3` bridge withdraw (user-signed) |
| `DefaultResponse usdClassTransfer(boolean toPerp, String amount)` | Spot ↔ perp USDC; if `vaultAddress` set, amount string may append ` subaccount:0x...` |
| `DefaultResponse sendAsset(String destination, String sourceDex, String destinationDex, String token, String amount, String fromSubAccount)` | Cross-DEX send; `fromSubAccount` null or vault |
| `ApproveBuilderFeeResponse approveBuilderFee(String builder, String maxFeeRate)` | Approve builder fee cap; returns `io.github.hyperliquid.sdk.model.approve.ApproveBuilderFeeResponse` |
| `DefaultResponse setReferrer(String code)` | Referral bind; uses `signL1Action` payload with `expiresAfter` |
| `DefaultResponse createSubAccount(String name)` | Create subaccount |
| `DefaultResponse subAccountTransfer(String subAccountUser, boolean isDeposit, long usd)` | Main ↔ sub USDC; **micro USDC** (e.g. 1_000_000 = 1 USDC) |
| `DefaultResponse subAccountSpotTransfer(String subAccountUser, boolean isDeposit, String token, String amount)` | Spot subaccount transfer |
| `DefaultResponse vaultTransfer(String vaultAddress, boolean isDeposit, long usd)` | Vault deposit/withdraw; micro units |
| `DefaultResponse tokenDelegate(String validator, long wei, boolean isUndelegate)` | HYPE stake / unstake |
| `DefaultResponse convertToMultiSigUser(String signersJson)` | Convert to multisig (signers as JSON string) |
| `DefaultResponse convertToMultiSigUser(List<String> authorizedUsers, int threshold)` | Convert to multisig (list sorted lexicographically internally) |
| `DefaultResponse cDeposit(long wei)` | `cDeposit` deposit from spot into staking (user-signed EIP-712) |
| `DefaultResponse cWithdraw(long wei)` | `cWithdraw` withdrawal from staking (7-day queue, user-signed EIP-712) |
| `DefaultResponse cDeposit2(long wei)` | `cDeposit2` deposit with an agent wallet (L1) |
| `DefaultResponse agentSendAsset(String destination, String sourceDex, String destinationDex, String token, String amount, String fromSubAccount)` | Agent-signed cross-DEX token send (L1) |
| `DefaultResponse sendToEvmWithData(String token, String amount, String sourceDex, String destinationRecipient, String addressEncoding, int destinationChainId, long gasLimit, String data)` | Core → EVM transfer with `ICoreReceiveWithData` calldata (user-signed EIP-712) |
| `DefaultResponse hip3LiquidatorTransfer(String dex, long ntl, boolean isDeposit)` | Deposit/withdraw from an HIP-3 DEX's backstop liquidator address |
| `ApproveAgentResponse approveAgent(String name)` | Random agent key + `approveAgent`; returns new agent key/address |
| `JsonNode approveAgent(String name, String agentAddress)` | Approve an existing agent address (in-process key signing) |
| `DefaultResponse agentEnableDexAbstraction()` | Enable agent-side DEX abstraction |
| `AgentSetAbstractionResponse agentSetAbstraction(String abstraction)` | Agent abstraction mode (`"u"`/`"p"`/`"i"` etc., Python-aligned) |
| `DefaultResponse userDexAbstraction(String user, boolean enabled)` | User-side DEX abstraction (user-signed) |
| `UserSetAbstractionResponse userSetAbstraction(String user, UserAbstractionMode mode)` | User abstraction (`signUserSetAbstractionAction`) |
| `UserSetAbstractionResponse userSetAbstraction(String user, UserAbstractionMode mode, String signatureChainId)` | Optional EIP-712 `signatureChainId` hex string |

## Spot deploy (`spotDeploy`)

All use `type: spotDeploy` with different inner keys; return `DefaultResponse`.

| Method | Purpose |
|--------|---------|
| `spotDeployRegisterToken(...)` | Register token |
| `spotDeployUserGenesis(...)` | Genesis allocation |
| `spotDeployEnableFreezePrivilege(int token)` | Enable freeze privilege |
| `spotDeployRevokeFreezePrivilege(int token)` | Revoke freeze privilege |
| `spotDeployFreezeUser(int token, String user, boolean freeze)` | Freeze/unfreeze user |
| `spotDeployEnableQuoteToken(int token)` | Enable as quote token |
| `spotDeployGenesis(int token, String maxSupply, boolean noHyperliquidity)` | Finalize genesis |
| `spotDeployRegisterSpot(int baseToken, int quoteToken)` | Register pair |
| `spotDeployRegisterHyperliquidity(...)` | Hyperliquidity |
| `spotDeploySetDeployerTradingFeeShare(int token, String share)` | Deployer fee share |

## Perp deploy

| Method | Description |
|--------|-------------|
| `DefaultResponse perpDeployRegisterAsset(String dex, Integer maxGas, String coin, int szDecimals, String oraclePx, int marginTableId, boolean onlyIsolated, Map<String, Object> schema)` | Register perp asset; optional `schema` keys `fullName`, `collateralToken`, `oracleUpdater` |
| `DefaultResponse perpDeploySetOracle(String dex, Map<String, String> oraclePxs, List<Map<String, String>> allMarkPxs, Map<String, String> externalPerpPxs)` | Oracle update; maps sorted by key when wired |

## Multisig, governance, and misc

| Method | Description |
|--------|-------------|
| `DefaultResponse multiSig(String multiSigUser, Map<String, Object> innerAction, List<Map<String, Object>> signatures, long nonce, String vaultAddress)` | Multisig execution |
| `DefaultResponse multiSig(String multiSigUser, Map<String, Object> innerAction, List<Map<String, Object>> signatures, long nonce)` | Uses current `vaultAddress` |
| `DefaultResponse useBigBlocks(boolean enable)` | `evmUserModify` / `usingBigBlocks` |
| `DefaultResponse noop(long nonce)` | No-op test with custom nonce L1 signature |
| `DefaultResponse splitOutcome(int outcome, String amount)` | Split outcome shares (`userOutcome`) |
| `DefaultResponse mergeOutcome(int outcome, String amount)` | Merge outcome shares (`userOutcome`) |
| `DefaultResponse mergeQuestion(int question, String amount)` | Merge question (`userOutcome`) |
| `DefaultResponse negateOutcome(int question, int outcome, String amount)` | Negate outcome (`userOutcome`) |
| `DefaultResponse reserveRequestWeight(long weight, String destination)` | Reserve rate limit weight; null `destination` omits the key |
| `DefaultResponse validatorL1Stream(String riskFreeRate)` | Vote on risk-free rate for the aligned quote asset (validators only) |
| `DefaultResponse authorizeAqav2Role(int token, String role)` | Authorize an AQAv2 role (e.g. `token=0` = USDC) |
| `DefaultResponse claimRewards()` | Claim referral/staking rewards |
| `DefaultResponse gossipPriorityBid(int slotId, String ip, int maxGas)` | Gossip priority bid |

## C Validator / C Signer (advanced)

| Method | Description |
|--------|-------------|
| `DefaultResponse cValidatorRegister(String nodeIp, String name, String description, boolean delegationsDisabled, int commissionBps, String signer, boolean unjailed, long initialWei)` | Validator registration |
| `DefaultResponse cValidatorChangeProfile(String nodeIp, String name, String description, boolean unjailed, Boolean disableDelegations, Integer commissionBps, String signer)` | Update validator profile |
| `DefaultResponse cValidatorUnregister()` | Unregister |
| `DefaultResponse cSignerJailSelf()` | `CSignerAction` / `jailSelf` |
| `DefaultResponse cSignerUnjailSelf()` | `unjailSelf` |

## Asset ID resolution

- Perp / general: `ensureAssetId` accepts **positive integer strings** as raw ids, or resolves names via `Info.nameToAsset` (including `dex:COIN`).
- Spot orders: `resolveSpotAssetId` accepts numeric strings or symbols (e.g. `WETH/USDC`); id must be **≥ 10000**.
