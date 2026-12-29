# Info

**Class:** `io.github.hyperliquid.sdk.apis.Info`

对应 Hyperliquid `POST /info`；当 `skipWs == false` 时还提供 WebSocket
辅助方法。通常通过 `HyperliquidClient.getInfo()` 获取实例。

## 命名规则

- 公开读方法统一为 `queryXxx`。
- 核心查询响应使用 `XxxResponse`。
- 缓存方法保留 `load/refresh/clear/warmUp` 命名。
- `postInfo(payload)` 是 raw escape hatch。

## 市场元数据与快照

| 方法 | 说明 |
|---|---|
| `MetaResponse queryMeta()` / `queryMeta(String dex)` | 永续元数据 |
| `List<MetaResponse> queryAllPerpMetas()` | 所有 perp dex 元数据 |
| `MetaAndAssetCtxsResponse queryMetaAndAssetCtxs()` | 元数据和资产上下文 |
| `SpotMetaResponse querySpotMeta()` | 现货元数据 |
| `SpotMetaAndAssetCtxsResponse querySpotMetaAndAssetCtxs()` | 现货元数据/上下文 |
| `L2BookResponse queryL2Book(String coin, Integer nSigFigs, Integer mantissa)` | L2 盘口 |
| `List<Candle> queryCandleSnapshot(...)` | K 线快照 |
| `Candle queryCandleSnapshotLatest(...)` | 最新 K 线 |
| `Candle queryCandleSnapshotCurrent(...)` | 当前 K 线 |
| `PerpDexStatusResponse queryPerpDexStatus(String dex)` | Perp dex 状态 |
| `List<PerpDex> queryPerpDexs()` | 可用 perp dex |

## 账户与持仓查询

| 方法 | 说明 |
|---|---|
| `ClearinghouseStateResponse queryClearinghouseState(String address, String dex)` | 永续状态 |
| `SpotClearinghouseStateResponse querySpotClearinghouseState(String user)` | 现货状态 |
| `List<OpenOrder> queryOpenOrders(String address, String dex)` | 挂单 |
| `List<FrontendOpenOrder> queryFrontendOpenOrders(String address, String dex)` | 前端挂单 |
| `List<HistoricalOrder> queryHistoricalOrders(String address)` | 历史订单 |
| `OrderStatusResponse queryOrderStatus(String address, Long oid)` | 按 OID 查询 |
| `OrderStatusResponse queryOrderStatusByCloid(String address, Cloid cloid)` | 按 cloid 查询 |
| `List<UserFill> queryUserFills(...)` / `queryUserFillsByTime(...)` | 成交记录 |
| `UserFeesResponse queryUserFees(String address)` | 费率状态 |
| `UserRateLimitResponse queryUserRateLimit(String address)` | 限频状态 |
| `List<UserFundingEntry> queryUserFundingHistory(...)` | 资金费历史 |
| `List<PortfolioEntry> queryPortfolio(String address)` | Portfolio |

## 质押、Vault、推荐与子账户

| 方法 | 说明 |
|---|---|
| `List<Delegation> queryDelegations(String user)` | 委托 |
| `DelegatorSummaryResponse queryDelegatorSummary(String user, String validator)` | 委托摘要 |
| `List<DelegatorReward> queryDelegatorRewards(String user)` | 奖励 |
| `List<DelegatorHistoryEntry> queryDelegatorHistory(String user)` | 奖励历史 |
| `VaultDetailsResponse queryVaultDetails(String vaultAddress, String user)` | Vault 详情 |
| `List<VaultEquity> queryUserVaultEquities(String address)` | Vault 权益 |
| `ReferralStateResponse queryReferral(String address)` | 推荐状态 |
| `List<SubAccount> querySubAccounts(String address)` | 子账户 |
| `List<String> queryUserToMultiSigSigners(String address)` | 多签 signer |
| `UserRoleResponse queryUserRole(String address)` | 用户角色 |
| `UserAuthStateResponse queryUserAuthState(String address)` | API Wallet/认证状态 |

## 高级端点

| 方法 | 说明 |
|---|---|
| `ActiveAssetDataResponse queryActiveAssetData(...)` | Active asset data |
| `BorrowLendUserStateResponse queryBorrowLendUserState(String user)` | 借贷用户状态 |
| `BorrowLendReserveStateResponse queryBorrowLendReserveState(int token)` | 单个 reserve 状态 |
| `List<BorrowLendReserveStateEntry> queryAllBorrowLendReserveStates()` | 所有 reserve 状态 |
| `List<PredictedFunding> queryPredictedFundings(String coin)` | 预测资金费 |
| `List<FundingHistory> queryFundingHistory(...)` | 资金费历史 |
| `DeployAuctionStatusResponse queryPerpDeployAuctionStatus()` | 部署拍卖 |
| `SpotDeployStateResponse querySpotDeployState(String address)` | Spot deploy 状态 |
| `SpotPairDeployAuctionStatusResponse querySpotPairDeployAuctionStatus(String token)` | Spot pair 拍卖 |
| `TokenDetailsResponse queryTokenDetails(String token)` | Token 详情 |
| `PerpAnnotationResponse` / `PerpCategory` / `PerpConciseAnnotation` 查询 | Perp 注释/分类 |
| `OutcomeMetaResponse` / `OutcomeTemplate` / `SettledOutcomeResponse` / `OutcomeDeployerLimitsResponse` 查询 | Outcome 端点 |
| `List<String> queryApprovedBuilders(String user)` | 已授权 builder |
| `Long queryMaxBuilderFee(String user)` | 最大 builder fee |
| `String queryUserAbstraction(String user)` | abstraction 模式 |

## 缓存辅助

| 方法 | 说明 |
|---|---|
| `MetaResponse loadMetaCache()` / `refreshMetaCache()` | Perp 元数据缓存 |
| `SpotMetaResponse loadSpotMetaCache()` / `refreshSpotMetaCache()` | Spot 元数据缓存 |
| `void clearMetaCache()` / `clearSpotMetaCache()` | 清空缓存 |
| `CacheStats getMetaCacheStats()` / `getSpotMetaCacheStats()` | 缓存统计 |
| `void warmUpCache()` / `warmUpCache(List<String> dexList)` | 预热缓存 |
| `Integer nameToAsset(String coinName)` | 本地 coin -> asset 映射 |
| `Integer getSzDecimals(String coinName)` | 本地数量精度 |

## Raw escape hatch

```java
JsonNode raw = info.postInfo(Map.of("type", "meta"));
```

仅在 `queryXxx` 未覆盖或需要实验官方 schema 时使用。
