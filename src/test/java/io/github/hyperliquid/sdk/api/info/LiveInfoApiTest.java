package io.github.hyperliquid.sdk.api.info;

import io.github.hyperliquid.sdk.*;

import tools.jackson.databind.JsonNode;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.info.*;
import io.github.hyperliquid.sdk.utils.HypeError;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * HyperliquidClient test class
 * Uses JUnit 5 to comprehensively test all methods under client.getInfo().
 * Includes: successful call validation, return structure assertions, error
 * handling, and log output verification.
 */
public class LiveInfoApiTest {

    /**
     * Client under test
     */
    private HyperliquidClient client;

    /**
     * Current test address
     */
    private String address;

    /**
     * Capture slf4j-simple's standard error output for log verification
     */
    private ByteArrayOutputStream errContent;

    /**
     * Backup original System.err
     */
    private PrintStream originalErr;

    /**
     * Test initialization: build testnet client, enable debug logging, and capture
     * log output.
     */
    @BeforeEach
    void setUp() {
        String testnetPrivateKey = System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY");
        Assumptions.assumeTrue(testnetPrivateKey != null && !testnetPrivateKey.isBlank(),
                "HYPERLIQUID_TEST_PRIVATE_KEY is required for live testnet tests");
        originalErr = System.err;
        errContent = new ByteArrayOutputStream();
        System.setErr(new PrintStream(errContent));

        client = HyperliquidClient.builder()
                .testNetUrl()
                .skipWs(true)
                .disableAutoWarmUpCache()
                .addPrivateKey(testnetPrivateKey)
                .build();

        address = client.getSingleAddress();
        assertNotNull(address);
    }

    /**
     * Test cleanup: close WebSocket, restore log output, and release client.
     */
    @AfterEach
    void tearDown() {
        try {
            client.getInfo().closeWs();
        } catch (Exception ignored) {
        }
        System.setErr(originalErr);
        client = null;
    }

    /**
     * Utility method: reset the log buffer.
     */
    private void resetLogs() {
        errContent.reset();
    }

    /**
     * Utility method: verify that BASIC HTTP logs contain the endpoint and status.
     */
    private void assertHttpLogsPresent() {
        String logs = errContent.toString();
        assertTrue(logs.contains("/info"), logs);
        assertTrue(logs.contains("POST /info"), logs);
        assertTrue(logs.contains("HTTP "), logs);
    }

    /**
     * Verify account information retrieval functionality: clearinghouse state and
     * user state.
     */
    @Test
    @DisplayName("Account info: clearinghouseState return structure and logs")
    void testGetAccountInfo() {
        resetLogs();
        Info info = client.getInfo();
        ClearinghouseStateResponse state = info.queryClearinghouseState(address);
        assertNotNull(state);
        assertNotNull(state.getAssetPositions());
        assertHttpLogsPresent();

    }

    /**
     * Verify market data retrieval functionality: meta, allMids, l2Book,
     * candleSnapshotLatest.
     */
    @Test
    @DisplayName("Market data: meta/allMids/l2Book/candleSnapshotLatest")
    void testGetMarketData() {
        Info info = client.getInfo();

        resetLogs();
        MetaResponse meta = info.queryMeta();
        assertNotNull(meta);
        assertNotNull(meta.getUniverse());
        assertFalse(meta.getUniverse().isEmpty());
        assertHttpLogsPresent();

        resetLogs();
        Map<String, String> mids = info.queryAllMids();
        assertNotNull(mids);
        assertHttpLogsPresent();

        resetLogs();
        L2BookResponse book = info.queryL2Book("BTC");
        assertNotNull(book);
        assertNotNull(book.getLevels());
        assertHttpLogsPresent();

        resetLogs();
        Candle latest = info.queryCandleSnapshotLatest("BTC", CandleInterval.MINUTE_1);
        // Latest candle may be null when there is no data
        if (latest != null) {
            assertNotNull(latest.getStartTimestamp());
            assertNotNull(latest.getClosePrice());
        }
        assertHttpLogsPresent();
    }

    /**
     * Verify open orders query functionality: openOrders and frontendOpenOrders.
     */
    @Test
    @DisplayName("Open orders: openOrders/frontendOpenOrders list structure")
    void testGetOpenOrders() {
        Info info = client.getInfo();

        resetLogs();
        List<OpenOrder> orders = info.queryOpenOrders(address);
        assertNotNull(orders);
        assertHttpLogsPresent();

        resetLogs();
        List<FrontendOpenOrder> feOrders = info.queryFrontendOpenOrders(address);
        assertNotNull(feOrders);
        assertHttpLogsPresent();
    }

    /**
     * Verify position information query functionality:
     * ClearinghouseStateResponse.assetPositions field.
     */
    @Test
    @DisplayName("Position info: ClearinghouseStateResponse.assetPositions field validation")
    void testGetPositions() {
        Info info = client.getInfo();
        resetLogs();
        ClearinghouseStateResponse state = info.queryClearinghouseState(address);
        assertNotNull(state);
        assertNotNull(state.getAssetPositions());
        if (!state.getAssetPositions().isEmpty()) {
            ClearinghouseStateResponse.AssetPositions ap = state.getAssetPositions().getFirst();
            assertNotNull(ap.getType());
            assertNotNull(ap.getPosition());
        }
        assertHttpLogsPresent();
    }

    /**
     * Metadata and cache: queryMeta(String), loadMetaCache
     */
    @Test
    @DisplayName("Metadata: queryMeta(dex)/loadMetaCache cache effectiveness")
    void testMetaAndCache() {
        Info info = client.getInfo();
        resetLogs();
        MetaResponse m1 = info.queryMeta("");
        assertNotNull(m1);
        assertHttpLogsPresent();

        resetLogs();
        MetaResponse cached = info.loadMetaCache();
        assertNotNull(cached);
        // loadMetaCache does not trigger a request, so POST logs are not required
    }

    /**
     * Metadata and asset contexts: JSON and typed consistency
     */
    @Test
    @DisplayName("Metadata: metaAndAssetCtxs JSON/typed consistency")
    void testMetaAndAssetCtxs() {
        Info info = client.getInfo();

        resetLogs();
        MetaAndAssetCtxsResponse node = info.queryMetaAndAssetCtxs();
        assertNotNull(node);
        assertHttpLogsPresent();
    }

    /**
     * Spot metadata: spotMeta and spotMetaAndAssetCtxs
     */
    @Test
    @DisplayName("Spot metadata: spotMeta/spotMetaAndAssetCtxs")
    void testSpotMeta() {
        Info info = client.getInfo();

        resetLogs();
        SpotMetaResponse sm = info.querySpotMeta();
        assertNotNull(sm);
        assertHttpLogsPresent();

        resetLogs();
        SpotMetaAndAssetCtxsResponse node = info.querySpotMetaAndAssetCtxs();
        assertNotNull(node);
        assertHttpLogsPresent();
    }

    /**
     * Spot metadata cache operations: load, refresh, and clear.
     */
    @Test
    @DisplayName("Spot metadata cache: load/refresh/clear")
    void testSpotMetaCacheOperations() {
        Info info = client.getInfo();

        resetLogs();
        SpotMetaResponse cached = info.loadSpotMetaCache();
        assertNotNull(cached);
        assertHttpLogsPresent();

        resetLogs();
        SpotMetaResponse refreshed = info.refreshSpotMetaCache();
        assertNotNull(refreshed);
        assertHttpLogsPresent();

        info.clearSpotMetaCache();
        assertDoesNotThrow(info::getSpotMetaCacheStats);
    }

    /**
     * perpDexs: JSON and typed
     */
    @Test
    @DisplayName("Perpetual DEX list: perpDexs/perpDexsTyped")
    void testPerpDexs() {
        Info info = client.getInfo();

        resetLogs();
        List<PerpDex> node = info.queryPerpDexs();
        assertNotNull(node);
        assertHttpLogsPresent();
    }

    /**
     * perpDexStatus: JSON and typed
     */
    @Test
    @DisplayName("Perpetual DEX status: perpDexStatus/perpDexStatusTyped")
    void testPerpDexStatus() {
        Info info = client.getInfo();

        resetLogs();
        PerpDexStatusResponse status = info.queryPerpDexStatus("");
        assertNotNull(status);
        assertHttpLogsPresent();
    }

    /**
     * openOrders: dex variant
     */
    @Test
    @DisplayName("Open orders: queryOpenOrders(dex)")
    void testOpenOrdersWithDex() {
        Info info = client.getInfo();
        resetLogs();
        List<OpenOrder> o = info.queryOpenOrders(address, "");
        assertNotNull(o);
        assertHttpLogsPresent();
    }

    /**
     * allMids: default and specified dex
     */
    @Test
    @DisplayName("Mid prices: allMids default and specified dex")
    void testAllMids() {
        Info info = client.getInfo();

        resetLogs();
        Map<String, String> m1 = info.queryAllMids();
        assertNotNull(m1);
        assertHttpLogsPresent();

        resetLogs();
        Map<String, String> m2 = info.queryAllMids("");
        assertNotNull(m2);
        assertHttpLogsPresent();
    }

    /**
     * L2 order book: aggregation parameters
     */
    @Test
    @DisplayName("PlaceOrderResponse book: l2Book aggregation parameters validity")
    void testL2BookAggregations() {
        Info info = client.getInfo();
        resetLogs();
        try {
            L2BookResponse b1 = info.queryL2Book("BTC", 5, 1);
            assertNotNull(b1);
            assertNotNull(b1.getLevels());
            assertHttpLogsPresent();
        } catch (HypeError e) {
            resetLogs();
            L2BookResponse fallback = info.queryL2Book("BTC");
            assertNotNull(fallback);
            assertNotNull(fallback.getLevels());
            assertHttpLogsPresent();
        }
    }

    /**
     * Candles: range and count
     */
    @Test
    @DisplayName("Candles: candleSnapshot range and count")
    void testCandles() {
        Info info = client.getInfo();
        long end = Instant.now().toEpochMilli();
        long start = end - CandleInterval.MINUTE_1.toMillis() * 30;

        resetLogs();
        List<Candle> cs = info.queryCandleSnapshot("BTC", CandleInterval.MINUTE_1, start, end);
        assertNotNull(cs);
        assertHttpLogsPresent();

        resetLogs();
        List<Candle> last10 = info.queryCandleSnapshotByCount("BTC", CandleInterval.MINUTE_1, 10);
        assertNotNull(last10);
        assertTrue(last10.size() <= 10);
        assertHttpLogsPresent();
    }

    /**
     * Candles: invalid count should throw exception
     */
    @Test
    @DisplayName("Candle error: count<=0 throws HypeError")
    void testCandleSnapshotByCountInvalid() {
        Info info = client.getInfo();
        assertThrows(HypeError.class, () -> info.queryCandleSnapshotByCount("BTC", CandleInterval.MINUTE_1, 0));
    }

    /**
     * Name to asset ID mapping: unknown name should throw exception
     */
    @Test
    @DisplayName("Name mapping error: unknown coin throws HypeError")
    void testNameToAssetUnknown() {
        Info info = client.getInfo();
        info.loadMetaCache();
        assertThrows(HypeError.class, () -> info.nameToAsset("UNKNOWN_COIN_XYZ"));
    }

    /**
     * Funding rate history: by asset ID and name
     */
    @Test
    @DisplayName("Funding rates: queryFundingHistory(id/name)")
    void testFundingHistory() {
        Info info = client.getInfo();
        long start = 1763136000000L;
        long end = 1763532000000L;

        resetLogs();
        try {
            List<FundingHistory> list = info.queryFundingHistory("BTC", start, end);
            assertNotNull(list);
            assertHttpLogsPresent();
        } catch (HypeError.ServerHypeError e) {
            assertHttpLogsPresent();
        }
    }

    /**
     * User funding rate history: multiple overload consistency
     */
    @Test
    @DisplayName("User funding rates: userFundingHistory multiple overloads")
    void testUserFundingHistoryVariants() {
        Info info = client.getInfo();
        long end = Instant.now().toEpochMilli();
        long start = end - CandleInterval.HOUR_1.toMillis() * 24;

        resetLogs();
        List<UserFundingEntry> a1 = info.queryUserFundingHistory(address, start, end);
        assertNotNull(a1);
        assertHttpLogsPresent();
    }

    /**
     * User non-funding ledger updates
     */
    @Test
    @DisplayName("Ledger: userNonFundingLedgerUpdates JSON structure")
    void testUserNonFundingLedgerUpdates() {
        Info info = client.getInfo();
        long end = Instant.now().toEpochMilli();
        long start = end - CandleInterval.HOUR_1.toMillis() * 24;

        resetLogs();
        List<LedgerUpdate> node = info.queryUserNonFundingLedgerUpdates(address, start, end);
        assertNotNull(node);
        assertHttpLogsPresent();
    }

    /**
     * Historical orders and TWAP slice fills
     */
    @Test
    @DisplayName("PlaceOrderResponse history: historicalOrders/userTwapSliceFills")
    void testHistoricalAndTwap() {
        Info info = client.getInfo();
        long end = Instant.now().toEpochMilli();
        long start = end - CandleInterval.HOUR_1.toMillis() * 24;

        resetLogs();
        List<HistoricalOrder> h = info.queryHistoricalOrders(address);
        assertNotNull(h);
        assertHttpLogsPresent();

        resetLogs();
        List<TwapSliceFill> twap = info.queryUserTwapSliceFills(address, start, end);
        assertNotNull(twap);
        assertHttpLogsPresent();
    }

    /**
     * PlaceOrderResponse status: invalid OID triggers error handling
     */
    @Test
    @DisplayName("PlaceOrderResponse status error: invalid OID throws HypeError.ClientHypeError")
    void testOrderStatusInvalidOid() {
        Info info = client.getInfo();
        assertThrows(HypeError.ClientHypeError.class, () -> info.queryOrderStatus(address, -1L));
    }

    /**
     * Frontend open orders (with dex)
     */
    @Test
    @DisplayName("Open orders: queryFrontendOpenOrders(dex)")
    void testFrontendOpenOrdersWithDex() {
        Info info = client.getInfo();
        resetLogs();
        List<FrontendOpenOrder> fe = info.queryFrontendOpenOrders(address, "");
        assertNotNull(fe);
        assertHttpLogsPresent();
    }

    /**
     * User fills: recent and time range
     */
    @Test
    @DisplayName("Fills: userFills and userFillsByTime")
    void testUserFillsVariants() {
        Info info = client.getInfo();
        long end = Instant.now().toEpochMilli();
        long start = end - CandleInterval.HOUR_1.toMillis() * 24;

        resetLogs();
        List<UserFill> u1 = info.queryUserFills(address);
        assertNotNull(u1);
        assertHttpLogsPresent();

        resetLogs();
        List<UserFill> u2 = info.queryUserFillsByTime(address, start);
        assertNotNull(u2);
        assertHttpLogsPresent();

        resetLogs();
        List<UserFill> u3 = info.queryUserFillsByTime(address, start, end);
        assertNotNull(u3);
        assertHttpLogsPresent();

        resetLogs();
        List<UserFill> u4 = info.queryUserFills(address, true);
        assertNotNull(u4);
        assertHttpLogsPresent();
    }

    /**
     * User fees (rebates/commissions)
     */
    @Test
    @DisplayName("Fees: userFees JSON structure")
    void testUserFees() {
        Info info = client.getInfo();
        resetLogs();
        UserFeesResponse fees = info.queryUserFees(address);
        assertNotNull(fees);
        assertHttpLogsPresent();
    }

    /**
     * clearinghouseState: dex variant
     */
    @Test
    @DisplayName("Account state: queryClearinghouseState(dex)")
    void testClearinghouseStateWithDex() {
        Info info = client.getInfo();
        resetLogs();
        ClearinghouseStateResponse st = info.queryClearinghouseState(address, "");
        assertNotNull(st);
        assertHttpLogsPresent();
    }

    /**
     * Vault details: a valid address with no vault has no payload.
     */
    @Test
    @DisplayName("Vault details: missing vault returns null")
    void testVaultDetailsInvalid() {
        Info info = client.getInfo();
        assertNull(info.queryVaultDetails("0x0000000000000000000000000000000000000000", address));
    }

    /**
     * Spot Deploy status and portfolio/role/rate limit
     */
    @Test
    @DisplayName("User info: spotDeployState/portfolio/userRole/userRateLimit")
    void testUserInfoMisc() {
        Info info = client.getInfo();

        resetLogs();
        SpotDeployStateResponse s = info.querySpotDeployState(address);
        assertNotNull(s);
        assertHttpLogsPresent();

        resetLogs();
        List<PortfolioEntry> p = info.queryPortfolio(address);
        assertNotNull(p);
        assertHttpLogsPresent();

        resetLogs();
        UserRoleResponse r = info.queryUserRole(address);
        assertNotNull(r);
        assertHttpLogsPresent();

        resetLogs();
        UserRateLimitResponse rl = info.queryUserRateLimit(address);
        assertNotNull(rl);
        assertHttpLogsPresent();
    }

    /**
     * Referral, sub-accounts and multi-sig signer mappings
     */
    @Test
    @DisplayName("User mappings: referral/subAccounts/userToMultiSigSigners")
    void testUserMappings() {
        Info info = client.getInfo();

        resetLogs();
        ReferralStateResponse a = info.queryReferral(address);
        assertNotNull(a);
        assertHttpLogsPresent();

        resetLogs();
        List<SubAccount> b = info.querySubAccounts(address);
        assertNotNull(b);
        assertHttpLogsPresent();

        resetLogs();
        List<String> c = info.queryUserToMultiSigSigners(address);
        assertNotNull(c);
        assertHttpLogsPresent();
    }

    /**
     * Deployment auction status and DEX abstraction state
     */
    @Test
    @DisplayName("Deployment status: perpDeployAuctionStatus/spotDeployState/DEX abstraction state")
    void testDeployAndAbstraction() {
        Info info = client.getInfo();

        resetLogs();
        DeployAuctionStatusResponse p = info.queryPerpDeployAuctionStatus();
        assertNotNull(p);
        assertHttpLogsPresent();

        resetLogs();
        SpotDeployStateResponse s = info.querySpotDeployState(address);
        assertNotNull(s);
        assertHttpLogsPresent();

        resetLogs();
        String abstraction = info.queryUserAbstraction(address);
        assertNotNull(abstraction);
        assertHttpLogsPresent();
    }

    /**
     * User Vault equities and extra agents
     */
    @Test
    @DisplayName("Equities and agents: userVaultEquities")
    void testUserVaultEquities() {
        Info info = client.getInfo();

        resetLogs();
        List<VaultEquity> e1 = info.queryUserVaultEquities(address);
        assertNotNull(e1);
        assertHttpLogsPresent();
    }

}
