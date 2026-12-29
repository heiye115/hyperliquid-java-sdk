# Info

**Class:** `io.github.hyperliquid.sdk.apis.Info`

Maps to Hyperliquid `POST /info`; WebSocket helpers are available when `skipWs`
is false. Obtain the instance with `HyperliquidClient.getInfo()`.

## Naming rules

- Public read methods use `queryXxx`.
- Core query responses use `XxxResponse`.
- Cache management methods keep `load/refresh/clear/warmUp` names.
- `postInfo(payload)` is the raw escape hatch.

## Market metadata and snapshots

| Method | Description |
|---|---|
| `MetaResponse queryMeta()` / `queryMeta(String dex)` | Perp metadata |
| `List<MetaResponse> queryAllPerpMetas()` | Metadata for all perp dexes |
| `MetaAndAssetCtxsResponse queryMetaAndAssetCtxs()` | Metadata and asset contexts |
| `SpotMetaResponse querySpotMeta()` | Spot metadata |
| `SpotMetaAndAssetCtxsResponse querySpotMetaAndAssetCtxs()` | Spot metadata/contexts |
| `L2BookResponse queryL2Book(String coin, Integer nSigFigs, Integer mantissa)` | L2 order book |
| `List<Candle> queryCandleSnapshot(...)` | Candle snapshots |
| `Candle queryCandleSnapshotLatest(...)` | Latest candle |
| `Candle queryCandleSnapshotCurrent(...)` | Current candle |
| `PerpDexStatus queryPerpDexStatus(String dex)` | Perp dex status |
| `List<PerpDex> queryPerpDexs()` | Available perp dexes |

## Account and position queries

| Method | Description |
|---|---|
| `ClearinghouseStateResponse queryClearinghouseState(String address, String dex)` | Perp state |
| `SpotClearinghouseStateResponse querySpotClearinghouseState(String user)` | Spot state |
| `List<OpenOrder> queryOpenOrders(String address, String dex)` | Open orders |
| `List<FrontendOpenOrder> queryFrontendOpenOrders(String address, String dex)` | Frontend open orders |
| `List<HistoricalOrder> queryHistoricalOrders(String address)` | Historical orders |
| `OrderStatusResponse queryOrderStatus(String address, Long oid)` | Order status by OID |
| `OrderStatusResponse queryOrderStatusByCloid(String address, Cloid cloid)` | Order status by cloid |
| `List<UserFill> queryUserFills(...)` / `queryUserFillsByTime(...)` | Fills |
| `UserFees queryUserFees(String address)` | Fee state |
| `UserRateLimit queryUserRateLimit(String address)` | Rate-limit state |
| `List<UserFundingEntry> queryUserFundingHistory(...)` | Funding history |
| `List<PortfolioEntry> queryPortfolio(String address)` | Portfolio |

## Staking, vaults, referrals, and subaccounts

| Method | Description |
|---|---|
| `List<Delegation> queryDelegations(String user)` | Delegations |
| `DelegatorSummary queryDelegatorSummary(String user, String validator)` | Delegator summary |
| `List<DelegatorReward> queryDelegatorRewards(String user)` | Rewards |
| `List<DelegatorHistoryEntry> queryDelegatorHistory(String user)` | Reward history |
| `VaultDetails queryVaultDetails(String vaultAddress, String user)` | Vault details |
| `List<VaultEquity> queryUserVaultEquities(String address)` | Vault equities |
| `ReferralState queryReferral(String address)` | Referral state |
| `List<SubAccount> querySubAccounts(String address)` | Subaccounts |
| `List<String> queryUserToMultiSigSigners(String address)` | Multisig signers |
| `UserRole queryUserRole(String address)` | User role |
| `UserAuthState queryUserAuthState(String address)` | API-wallet/auth state |

## Advanced endpoints

| Method | Description |
|---|---|
| `ActiveAssetData queryActiveAssetData(...)` | Active asset data |
| `BorrowLendUserState queryBorrowLendUserState(String user)` | Borrow/lend user state |
| `BorrowLendReserveState queryBorrowLendReserveState(int token)` | One reserve state |
| `List<BorrowLendReserveStateEntry> queryAllBorrowLendReserveStates()` | All reserve states |
| `List<PredictedFunding> queryPredictedFundings(String coin)` | Predicted funding |
| `List<FundingHistory> queryFundingHistory(...)` | Funding history |
| `DeployAuctionStatus queryPerpDeployAuctionStatus()` | Deploy auction |
| `SpotDeployState querySpotDeployState(String address)` | Spot deploy state |
| `SpotPairDeployAuctionStatus querySpotPairDeployAuctionStatus(String token)` | Spot pair auction |
| `TokenDetails queryTokenDetails(String token)` | Token details |
| `PerpAnnotation` / `PerpCategory` / `PerpConciseAnnotation` queries | Perp annotations/categories |
| `OutcomeMeta` / `OutcomeTemplate` / `SettledOutcome` / `OutcomeDeployerLimits` queries | Outcome endpoints |
| `List<String> queryApprovedBuilders(String user)` | Approved builders |
| `Long queryMaxBuilderFee(String user)` | Maximum approved fee |
| `String queryUserAbstraction(String user)` | Abstraction mode |

## Cache helpers

| Method | Description |
|---|---|
| `MetaResponse loadMetaCache()` / `refreshMetaCache()` | Perp metadata cache |
| `SpotMetaResponse loadSpotMetaCache()` / `refreshSpotMetaCache()` | Spot metadata cache |
| `void clearMetaCache()` / `clearSpotMetaCache()` | Clear caches |
| `CacheStats getMetaCacheStats()` / `getSpotMetaCacheStats()` | Cache statistics |
| `void warmUpCache()` / `warmUpCache(List<String> dexList)` | Preload caches |
| `Integer nameToAsset(String coinName)` | Local coin-to-asset mapping |
| `Integer getSzDecimals(String coinName)` | Local size precision lookup |

## Raw escape hatch

```java
JsonNode raw = info.postInfo(Map.of("type", "meta"));
```

Use this for an endpoint not yet covered by `queryXxx` or for schema experiments.
