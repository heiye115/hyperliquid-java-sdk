# Info

**Class:** `io.github.hyperliquid.sdk.apis.Info`

Maps to Hyperliquid `POST /info`. Obtain the instance with
`HyperliquidClient.getInfo()`. WebSocket helpers delegate to `WebsocketManager`
unless the client is built with `skipWs(true)`.

## Naming rules

- Public read methods use `queryXxx`.
- Core query responses use `XxxResponse`.
- Cache management uses `load`, `refresh`, `clear`, and `warmUp`.
- Optional lookup helpers use `findXxx` and return `java.util.Optional`.
- `postInfo(payload)` is the raw escape hatch.

## Market data

| Method | Description |
|---|---|
| `Map<String, String> queryAllMids()` / `queryAllMids(String dex)` | All mid prices |
| `Map<String, String> getCachedAllMids()` / `getCachedAllMids(String dex)` | Cached all-mids value |
| `MetaResponse queryMeta()` / `queryMeta(String dex)` | Perp metadata |
| `List<MetaResponse> queryAllPerpMetas()` | Metadata for all perp DEXes |
| `MetaAndAssetCtxsResponse queryMetaAndAssetCtxs()` | Perp metadata and contexts |
| `SpotMetaResponse querySpotMeta()` | Spot metadata |
| `SpotMetaAndAssetCtxsResponse querySpotMetaAndAssetCtxs()` | Spot metadata and contexts |
| `L2BookResponse queryL2Book(String coin)` / `queryL2Book(String coin, Integer nSigFigs, Integer mantissa)` | L2 order book |
| `List<Candle> queryCandleSnapshot(String coin, CandleInterval interval, Long startTime, Long endTime)` | Candle range |
| `Candle queryCandleSnapshotLatest(String coin, CandleInterval interval)` | Latest closed candle |
| `List<Candle> queryCandleSnapshotByCount(String coin, CandleInterval interval, int count)` | Candles by count |
| `List<Candle> queryCandleSnapshotByDays(String coin, CandleInterval interval, int days)` | Candles by days |
| `List<Candle> queryCandleSnapshotByDate(String coin, CandleInterval interval, int year, int month, int day)` | Candles by date |
| `Candle queryCandleSnapshotCurrent(String coin, CandleInterval interval)` | Current candle |
| `List<PerpDex> queryPerpDexs()` | Available perp DEXes |
| `PerpDexStatusResponse queryPerpDexStatus(String dex)` | Perp DEX status |

## Account and positions

| Method | Description |
|---|---|
| `ClearinghouseStateResponse queryClearinghouseState(String address)` / `queryClearinghouseState(String address, String dex)` | Perp account/position state |
| `SpotClearinghouseStateResponse querySpotClearinghouseState(String user)` | Spot token balances |
| `List<OpenOrder> queryOpenOrders(String address)` / `queryOpenOrders(String address, String dex)` | Open orders |
| `List<FrontendOpenOrder> queryFrontendOpenOrders(String address)` / `queryFrontendOpenOrders(String address, String dex)` | Frontend open orders |
| `List<HistoricalOrder> queryHistoricalOrders(String address)` | Historical orders |
| `OrderStatusResponse queryOrderStatus(String address, Long oid)` | Order by OID |
| `OrderStatusResponse queryOrderStatusByCloid(String address, Cloid cloid)` / `queryOrderStatusByCloid(String address, String cloid)` | Order by CLOID |
| `List<UserFill> queryUserFills(String address)` / `queryUserFills(String address, Boolean aggregateByTime)` | User fills |
| `List<UserFill> queryUserFillsByTime(...)` | Time-filtered fills; overloads accept start, end, and aggregate flags |
| `UserFeesResponse queryUserFees(String address)` | User fee state |
| `UserRateLimitResponse queryUserRateLimit(String address)` | API rate-limit state |
| `List<FundingHistory> queryFundingHistory(String coin, long startMs, long endMs)` / `queryFundingHistory(String coin, long startMs, Long endMs)` | Funding history |
| `List<UserFundingEntry> queryUserFundingHistory(String address, long startMs, Long endMs)` | User funding history |
| `List<LedgerUpdate> queryUserNonFundingLedgerUpdates(...)` | Non-funding ledger updates; overloads accept strict/nullable end time |
| `List<PortfolioEntry> queryPortfolio(String address)` | Portfolio summary |

## Orders and TWAP history

| Method | Description |
|---|---|
| `List<TwapSliceFill> queryUserTwapSliceFills(String address)` / `queryUserTwapSliceFills(String address, long startMs, long endMs)` | TWAP slice fills |
| `List<TwapHistoryEntry> queryTwapHistory(String address)` | TWAP history |

## Staking, vaults, referrals, and subaccounts

| Method | Description |
|---|---|
| `DelegatorSummaryResponse queryDelegatorSummary(String address)` | Delegator summary |
| `List<Delegation> queryDelegations(String address)` | Active delegations |
| `List<DelegatorReward> queryDelegatorRewards(String address)` | Delegator rewards |
| `List<DelegatorHistoryEntry> queryDelegatorHistory(String user)` | Reward history |
| `VaultDetailsResponse queryVaultDetails(String vaultAddress, String user)` | Vault details |
| `Optional<VaultDetailsResponse> findVaultDetails(String vaultAddress, String user)` | Empty-safe vault lookup |
| `Optional<Candle> findLatestCandle(String coin, CandleInterval interval)` | Empty-safe latest candle lookup |
| `List<VaultEquity> queryUserVaultEquities(String address)` | Vault equities |
| `ReferralStateResponse queryReferral(String address)` | Referral state |
| `List<SubAccount> querySubAccounts(String address)` | Subaccounts |
| `List<String> queryUserToMultiSigSigners(String address)` | Multisig signers |
| `UserRoleResponse queryUserRole(String address)` | User role |
| `UserAuthStateResponse queryUserAuthState(String user)` | API-wallet/auth state |
| `String queryUserAbstraction(String user)` | User abstraction mode |
| `List<String> queryApprovedBuilders(String user)` | Approved builder addresses |
| `Long queryMaxBuilderFee(String user, String builder)` | Maximum approved builder fee |

## HIP-3, deploy, borrow/lend, and outcomes

| Method | Description |
|---|---|
| `ActiveAssetDataResponse queryActiveAssetData(String user, String coin)` | Active asset data |
| `DeployAuctionStatusResponse queryPerpDeployAuctionStatus()` | Perp deploy auction |
| `SpotDeployStateResponse querySpotDeployState(String address)` | Spot deploy state |
| `SpotPairDeployAuctionStatusResponse querySpotPairDeployAuctionStatus()` | Spot pair auction |
| `TokenDetailsResponse queryTokenDetails(String tokenId)` | Token details |
| `PerpAnnotationResponse queryPerpAnnotation(String coin)` | Perp annotation |
| `List<PerpCategory> queryPerpCategories()` | Perp categories |
| `List<PerpConciseAnnotation> queryPerpConciseAnnotations()` | Concise annotations |
| `PerpDexLimitsResponse queryPerpDexLimits(String dex)` | Deployed perp limits |
| `List<String> queryPerpsAtOpenInterestCap()` / `queryPerpsAtOpenInterestCap(String dex)` | Markets at OI cap |
| `List<PredictedFunding> queryPredictedFundings()` | Predicted funding across venues |
| `BorrowLendUserStateResponse queryBorrowLendUserState(String user)` | Borrow/lend user state |
| `BorrowLendReserveStateResponse queryBorrowLendReserveState(int token)` | One reserve state |
| `List<BorrowLendReserveStateEntry> queryAllBorrowLendReserveStates()` | All reserve states |
| `OutcomeMetaResponse queryOutcomeMeta()` | Outcome market metadata |
| `List<OutcomeTemplate> queryOutcomeTemplates()` | Outcome templates |
| `SettledOutcomeResponse querySettledOutcome(int outcome)` | Settled outcome |
| `OutcomeDeployerLimitsResponse queryOutcomeDeployerLimits(String venue)` | Outcome deployer limits |

## Metadata and cache helpers

| Method | Description |
|---|---|
| `MetaResponse loadMetaCache()` / `loadMetaCache(String dex)` | Load or query perp metadata cache |
| `MetaResponse refreshMetaCache()` / `refreshMetaCache(String dex)` | Refresh perp metadata cache |
| `void clearMetaCache()` | Clear perp cache |
| `CacheStats getMetaCacheStats()` | Caffeine cache statistics |
| `SpotMetaResponse loadSpotMetaCache()` / `refreshSpotMetaCache()` | Load or refresh spot cache |
| `void clearSpotMetaCache()` | Clear spot cache |
| `CacheStats getSpotMetaCacheStats()` | Spot cache statistics |
| `void warmUpCache()` / `warmUpCache(List<String> dexList)` | Preload caches |
| `MetaResponse.Universe getMetaUniverse(String coinName)` | Cached universe entry |
| `Integer nameToAsset(String coinName)` | Coin-to-asset ID from cache |
| `Integer getSzDecimals(String coinName)` | Size decimals from cache |

## WebSocket helpers

These methods are convenience wrappers over `getWsManager()`. They throw
`HypeError` when `skipWs(true)` was used.

| Method | Description |
|---|---|
| `void subscribe(Subscription subscription, MessageCallback callback)` | Subscribe and discard the handle |
| `ActiveSubscription subscribeWithHandle(Subscription subscription, MessageCallback callback)` | Type-safe subscription with handle |
| `ActiveSubscription subscribeWithHandle(JsonNode subscription, MessageCallback callback)` | Raw subscription with handle |
| `<T> ActiveSubscription subscribeTyped(Subscription subscription, Class<T> type, Consumer<T> callback)` | Typed `data` callback |
| `<T> ActiveSubscription subscribeTyped(Subscription subscription, TypeReference<T> type, Consumer<T> callback)` | Generic typed callback |
| `Map<String, ActiveSubscription> getSubscriptions()` | Active subscriptions |
| `void unsubscribe(Subscription subscription)` | Unsubscribe by equality |
| `boolean unsubscribe(ActiveSubscription activeSub)` / `unsubscribe(long subscriptionId)` | Unsubscribe by handle/id |
| `void closeWs()` | Stop the WebSocket manager |
| `void addConnectionListener(...)` / `removeConnectionListener(...)` | Main connection lifecycle listeners |
| `void addCallbackErrorListener(...)` / `removeCallbackErrorListener(...)` | Callback exception listeners |
| `void setNetworkCheckIntervalSeconds(int seconds)` | Network probe interval |
| `void setReconnectBackoffMs(long initialMs, long maxMs)` | Reconnect backoff |
| `void setNetworkProbeUrl(String url)` / `setNetworkProbeDisabled(boolean disabled)` | Probe configuration |
| `WebsocketManager getWsManager()` | Direct WebSocket manager |

## Raw escape hatch

```java
JsonNode raw = info.postInfo(Map.of("type", "meta"));
```

Use only for an endpoint not covered by a typed `queryXxx` method.
