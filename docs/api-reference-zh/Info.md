# Info

**类：** `io.github.hyperliquid.sdk.apis.Info`

对应 Hyperliquid `POST /info`。通过 `HyperliquidClient.getInfo()` 获取实例。
WebSocket 辅助方法委托给 `WebsocketManager`；使用 `skipWs(true)` 时不可用。

## 命名规则

- 公共查询方法使用 `queryXxx`。
- 核心查询响应用 `XxxResponse`。
- 缓存方法使用 `load`、`refresh`、`clear`、`warmUp`。
- Optional 辅助查找使用 `findXxx`，返回 `java.util.Optional`。
- `postInfo(payload)` 是 raw escape hatch。

## 行情数据

| 方法 | 说明 |
|---|---|
| `Map<String, String> queryAllMids()` / `queryAllMids(String dex)` | 全部 mid price |
| `Map<String, String> getCachedAllMids()` / `getCachedAllMids(String dex)` | 缓存 all-mids |
| `MetaResponse queryMeta()` / `queryMeta(String dex)` | Perp 元数据 |
| `List<MetaResponse> queryAllPerpMetas()` | 所有 perp DEX 元数据 |
| `MetaAndAssetCtxsResponse queryMetaAndAssetCtxs()` | Perp 元数据与资产上下文 |
| `SpotMetaResponse querySpotMeta()` | Spot 元数据 |
| `SpotMetaAndAssetCtxsResponse querySpotMetaAndAssetCtxs()` | Spot 元数据与资产上下文 |
| `L2BookResponse queryL2Book(String coin)` / `queryL2Book(String coin, Integer nSigFigs, Integer mantissa)` | L2 订单簿 |
| `List<Candle> queryCandleSnapshot(String coin, CandleInterval interval, Long startTime, Long endTime)` | K 线区间 |
| `Candle queryCandleSnapshotLatest(String coin, CandleInterval interval)` | 最新 K 线 |
| `List<Candle> queryCandleSnapshotByCount(String coin, CandleInterval interval, int count)` | 按 count 查询 |
| `List<Candle> queryCandleSnapshotByDays(String coin, CandleInterval interval, int days)` | 按天数查询 |
| `List<Candle> queryCandleSnapshotByDate(String coin, CandleInterval interval, int year, int month, int day)` | 按日期查询 |
| `Candle queryCandleSnapshotCurrent(String coin, CandleInterval interval)` | 当前 K 线 |
| `List<PerpDex> queryPerpDexs()` | 可用 perp DEX |
| `PerpDexStatusResponse queryPerpDexStatus(String dex)` | Perp DEX 状态 |

## 账户与持仓

| 方法 | 说明 |
|---|---|
| `ClearinghouseStateResponse queryClearinghouseState(String address)` / `queryClearinghouseState(String address, String dex)` | Perp 账户/持仓 |
| `SpotClearinghouseStateResponse querySpotClearinghouseState(String user)` | Spot 余额 |
| `List<OpenOrder> queryOpenOrders(String address)` / `queryOpenOrders(String address, String dex)` | 当前订单 |
| `List<FrontendOpenOrder> queryFrontendOpenOrders(String address)` / `queryFrontendOpenOrders(String address, String dex)` | Frontend 当前订单 |
| `List<HistoricalOrder> queryHistoricalOrders(String address)` | 历史订单 |
| `OrderStatusResponse queryOrderStatus(String address, Long oid)` | 按 OID 查询 |
| `OrderStatusResponse queryOrderStatusByCloid(String address, Cloid cloid)` / `queryOrderStatusByCloid(String address, String cloid)` | 按 CLOID 查询 |
| `List<UserFill> queryUserFills(String address)` / `queryUserFills(String address, Boolean aggregateByTime)` | 成交记录 |
| `List<UserFill> queryUserFillsByTime(...)` | 按时间过滤成交；重载支持 start/end/aggregate |
| `UserFeesResponse queryUserFees(String address)` | 费率状态 |
| `UserRateLimitResponse queryUserRateLimit(String address)` | API 限频状态 |
| `List<FundingHistory> queryFundingHistory(String coin, long startMs, long endMs)` / `queryFundingHistory(String coin, long startMs, Long endMs)` | Funding 历史 |
| `List<UserFundingEntry> queryUserFundingHistory(String address, long startMs, Long endMs)` | 用户 funding 历史 |
| `List<LedgerUpdate> queryUserNonFundingLedgerUpdates(...)` | 非 funding 账本更新；重载支持严格/可空 end |
| `List<PortfolioEntry> queryPortfolio(String address)` | Portfolio 汇总 |

## 订单与 TWAP 历史

| 方法 | 说明 |
|---|---|
| `List<TwapSliceFill> queryUserTwapSliceFills(String address)` / `queryUserTwapSliceFills(String address, long startMs, long endMs)` | TWAP 切片成交 |
| `List<TwapHistoryEntry> queryTwapHistory(String address)` | TWAP 历史 |

## 质押、Vault、推荐与子账户

| 方法 | 说明 |
|---|---|
| `DelegatorSummaryResponse queryDelegatorSummary(String address)` | Delegator 汇总 |
| `List<Delegation> queryDelegations(String address)` | 当前委托 |
| `List<DelegatorReward> queryDelegatorRewards(String address)` | 委托奖励 |
| `List<DelegatorHistoryEntry> queryDelegatorHistory(String user)` | 奖励历史 |
| `VaultDetailsResponse queryVaultDetails(String vaultAddress, String user)` | Vault 详情 |
| `Optional<VaultDetailsResponse> findVaultDetails(String vaultAddress, String user)` | Optional Vault 查找 |
| `Optional<Candle> findLatestCandle(String coin, CandleInterval interval)` | Optional 最新 K 线查找 |
| `List<VaultEquity> queryUserVaultEquities(String address)` | Vault 权益 |
| `ReferralStateResponse queryReferral(String address)` | 推荐状态 |
| `List<SubAccount> querySubAccounts(String address)` | 子账户 |
| `List<String> queryUserToMultiSigSigners(String address)` | Multisig signers |
| `UserRoleResponse queryUserRole(String address)` | 用户角色 |
| `UserAuthStateResponse queryUserAuthState(String user)` | API wallet/auth 状态 |
| `String queryUserAbstraction(String user)` | User abstraction 模式 |
| `List<String> queryApprovedBuilders(String user)` | 已授权 Builder |
| `Long queryMaxBuilderFee(String user, String builder)` | 最大已授权 Builder fee |

## HIP-3、部署、借贷与 Outcome

| 方法 | 说明 |
|---|---|
| `ActiveAssetDataResponse queryActiveAssetData(String user, String coin)` | Active asset data |
| `DeployAuctionStatusResponse queryPerpDeployAuctionStatus()` | Perp 部署拍卖 |
| `SpotDeployStateResponse querySpotDeployState(String address)` | Spot 部署状态 |
| `SpotPairDeployAuctionStatusResponse querySpotPairDeployAuctionStatus()` | Spot 交易对拍卖 |
| `TokenDetailsResponse queryTokenDetails(String tokenId)` | Token 详情 |
| `PerpAnnotationResponse queryPerpAnnotation(String coin)` | Perp annotation |
| `List<PerpCategory> queryPerpCategories()` | Perp category |
| `List<PerpConciseAnnotation> queryPerpConciseAnnotations()` | Concise annotation |
| `PerpDexLimitsResponse queryPerpDexLimits(String dex)` | 部署 perp 限制 |
| `List<String> queryPerpsAtOpenInterestCap()` / `queryPerpsAtOpenInterestCap(String dex)` | 达到 OI cap 的市场 |
| `List<PredictedFunding> queryPredictedFundings()` | 跨 venue 预测 funding |
| `BorrowLendUserStateResponse queryBorrowLendUserState(String user)` | 借贷用户状态 |
| `BorrowLendReserveStateResponse queryBorrowLendReserveState(int token)` | 单个 reserve 状态 |
| `List<BorrowLendReserveStateEntry> queryAllBorrowLendReserveStates()` | 所有 reserve 状态 |
| `OutcomeMetaResponse queryOutcomeMeta()` | Outcome 元数据 |
| `List<OutcomeTemplate> queryOutcomeTemplates()` | Outcome 模板 |
| `SettledOutcomeResponse querySettledOutcome(int outcome)` | 已结算 Outcome |
| `OutcomeDeployerLimitsResponse queryOutcomeDeployerLimits(String venue)` | Outcome deployer 限制 |

## 元数据与缓存辅助

| 方法 | 说明 |
|---|---|
| `MetaResponse loadMetaCache()` / `loadMetaCache(String dex)` | 加载或查询 perp 缓存 |
| `MetaResponse refreshMetaCache()` / `refreshMetaCache(String dex)` | 刷新 perp 缓存 |
| `void clearMetaCache()` | 清空 perp 缓存 |
| `CacheStats getMetaCacheStats()` | Caffeine 缓存统计 |
| `SpotMetaResponse loadSpotMetaCache()` / `refreshSpotMetaCache()` | 加载或刷新 spot 缓存 |
| `void clearSpotMetaCache()` | 清空 spot 缓存 |
| `CacheStats getSpotMetaCacheStats()` | Spot 缓存统计 |
| `void warmUpCache()` / `warmUpCache(List<String> dexList)` | 预热缓存 |
| `MetaResponse.Universe getMetaUniverse(String coinName)` | 缓存 universe 条目 |
| `Integer nameToAsset(String coinName)` | 缓存中的 coin -> asset ID |
| `Integer getSzDecimals(String coinName)` | 缓存中的 size decimals |

## WebSocket 辅助方法

这些方法是对 `getWsManager()` 的便捷封装；`skipWs(true)` 时抛 `HypeError`。

| 方法 | 说明 |
|---|---|
| `void subscribe(Subscription subscription, MessageCallback callback)` | 订阅并丢弃 handle |
| `ActiveSubscription subscribeWithHandle(Subscription subscription, MessageCallback callback)` | 类型安全订阅并返回 handle |
| `ActiveSubscription subscribeWithHandle(JsonNode subscription, MessageCallback callback)` | raw 订阅并返回 handle |
| `<T> ActiveSubscription subscribeTyped(Subscription subscription, Class<T> type, Consumer<T> callback)` | 类型化 `data` 回调 |
| `<T> ActiveSubscription subscribeTyped(Subscription subscription, TypeReference<T> type, Consumer<T> callback)` | 泛型类型化回调 |
| `Map<String, ActiveSubscription> getSubscriptions()` | 当前订阅 |
| `void unsubscribe(Subscription subscription)` | 按相等性退订 |
| `boolean unsubscribe(ActiveSubscription activeSub)` / `unsubscribe(long subscriptionId)` | 按 handle/id 退订 |
| `void closeWs()` | 停止 WebSocket manager |
| `void addConnectionListener(...)` / `removeConnectionListener(...)` | 主连接生命周期监听器 |
| `void addCallbackErrorListener(...)` / `removeCallbackErrorListener(...)` | 回调异常监听器 |
| `void setNetworkCheckIntervalSeconds(int seconds)` | 网络探测间隔 |
| `void setReconnectBackoffMs(long initialMs, long maxMs)` | 重连 backoff |
| `void setNetworkProbeUrl(String url)` / `setNetworkProbeDisabled(boolean disabled)` | 探测配置 |
| `WebsocketManager getWsManager()` | 直接访问 WebSocket manager |

## Raw escape hatch

```java
JsonNode raw = info.postInfo(Map.of("type", "meta"));
```

仅用于尚未有类型化 `queryXxx` 封装的端点。
