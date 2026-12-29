package io.github.hyperliquid.sdk.api.info;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.info.*;
import io.github.hyperliquid.sdk.utils.HypeError;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Live testnet coverage for the 0.3.0 Info endpoints.
 * <p>
 * Gated by {@code HYPERLIQUID_TEST_PRIVATE_KEY}. Read-only calls only.
 * </p>
 */
class LiveInfoAdvancedIntegrationTest {

    private static HyperliquidClient client;
    private static Info info;
    private static String address;

    @BeforeAll
    static void setUp() {
        String privateKey = System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY");
        Assumptions.assumeTrue(privateKey != null && !privateKey.isBlank(),
                "HYPERLIQUID_TEST_PRIVATE_KEY is required for live testnet tests");
        client = HyperliquidClient.builder()
                .testNetUrl()
                .skipWs(true)
                .disableAutoWarmUpCache()
                .addPrivateKey(privateKey)
                .build();
        info = client.getInfo();
        address = client.getSingleAddress();
    }

    @AfterAll
    static void tearDown() {
        if (client != null) {
            client.close();
        }
    }

    @Test
    void userAuthStateAndActiveAssetData() {
        UserAuthStateResponse auth = info.queryUserAuthState(address);
        assertNotNull(auth);
        assertNotNull(info.queryActiveAssetData(address, "ETH"));
    }

    @Test
    void perpMetadataAndAnnotations() {
        List<MetaResponse> metas = info.queryAllPerpMetas();
        assertFalse(metas.isEmpty());
        assertTrue(metas.stream().allMatch(m -> m.getUniverse() != null && !m.getUniverse().isEmpty()));

        PerpAnnotationResponse annotation = info.queryPerpAnnotation("birb:PENGU");
        assertNotNull(annotation);
        assertNotNull(annotation.getCategory());

        List<PerpCategory> categories = info.queryPerpCategories();
        assertFalse(categories.isEmpty());
        assertNotNull(categories.getFirst().getCoin());

        List<PerpConciseAnnotation> concise = info.queryPerpConciseAnnotations();
        assertFalse(concise.isEmpty());
        assertNotNull(concise.getFirst().getAnnotation());
        assertNotNull(concise.getFirst().getAnnotation().getCategory());
    }

    @Test
    void dexLimitsOpenInterestCapAndPredictedFundings() {
        PerpDexLimitsResponse limits = info.queryPerpDexLimits("test");
        assertNotNull(limits);
        assertNotNull(limits.getTotalOiCap());

        List<String> atCap = info.queryPerpsAtOpenInterestCap();
        assertNotNull(atCap);

        List<PredictedFunding> predicted = info.queryPredictedFundings();
        assertFalse(predicted.isEmpty());
        assertNotNull(predicted.getFirst().getCoin());
        assertFalse(predicted.getFirst().getVenues().isEmpty());
        assertNotNull(predicted.getFirst().getVenues().getFirst().getVenue());
        assertNotNull(predicted.getFirst().getVenues().getFirst().getRate().getFundingRate());
    }

    @Test
    void tokenAndSpotPairAuction() {
        TokenDetailsResponse usdc = info.queryTokenDetails("0xeb62eee3685fc4c43992febcd9e75443");
        assertNotNull(usdc);
        assertEquals("USDC", usdc.getName());
        assertNotNull(usdc.getSzDecimals());

        SpotPairDeployAuctionStatusResponse auction = info.querySpotPairDeployAuctionStatus();
        assertNotNull(auction);
        assertNotNull(auction.getStartTimeSeconds());
    }

    @Test
    void outcomeEndpoints() {
        OutcomeMetaResponse meta = info.queryOutcomeMeta();
        assertNotNull(meta);
        assertNotNull(meta.getOutcomes());
        assertFalse(meta.getOutcomes().isEmpty());
        assertNotNull(meta.getOutcomes().getFirst().getOutcome());

        List<OutcomeTemplate> templates = info.queryOutcomeTemplates();
        assertFalse(templates.isEmpty());
        assertNotNull(templates.getFirst().getId());
        assertNotNull(templates.getFirst().getRole());

        SettledOutcomeResponse settled = info.querySettledOutcome(20116);
        assertNotNull(settled);
        assertNotNull(settled.getSpec());
        assertNotNull(settled.getSpec().getOutcome());

        OutcomeDeployerLimitsResponse limits = info.queryOutcomeDeployerLimits("ao");
        assertNotNull(limits);
        assertNotNull(limits.getNDailyOutcomesRemaining());
    }

    @Test
    void fullInfoSurface() {
        assertNotNull(info.queryAllMids());
        assertNotNull(info.queryAllMids(""));
        assertNotNull(info.getCachedAllMids());
        assertNotNull(info.getCachedAllMids(""));
        assertNotNull(info.queryMeta());
        assertNotNull(info.queryMeta(""));
        assertNotNull(info.queryMetaAndAssetCtxs());
        assertNotNull(info.querySpotMeta());
        assertNotNull(info.querySpotMetaAndAssetCtxs());
        assertNotNull(info.queryPerpDexs());
        assertNotNull(info.queryPerpDexStatus(""));
        assertNotNull(info.queryL2Book("BTC"));
        try {
            assertNotNull(info.queryL2Book("BTC", 5, 1));
        } catch (HypeError.ServerHypeError expected) {
            // Some testnet deployments return 500 for aggressive aggregation; the default works.
        }
        assertNotNull(info.queryCandleSnapshot("BTC", CandleInterval.MINUTE_1,
                System.currentTimeMillis() - 3_600_000L, System.currentTimeMillis()));
        assertNotNull(info.queryCandleSnapshotLatest("BTC", CandleInterval.MINUTE_1));
        assertNotNull(info.queryCandleSnapshotByCount("BTC", CandleInterval.MINUTE_1, 10));
        assertNotNull(info.queryCandleSnapshotByDays("BTC", CandleInterval.MINUTE_1, 1));
        assertNotNull(info.queryCandleSnapshotCurrent("BTC", CandleInterval.MINUTE_1));
        assertNotNull(info.queryOpenOrders(address));
        assertNotNull(info.queryOpenOrders(address, ""));
        assertNotNull(info.queryFrontendOpenOrders(address));
        assertNotNull(info.queryUserFills(address));
        assertNotNull(info.queryUserFills(address, false));
        assertNotNull(info.queryUserFillsByTime(address, System.currentTimeMillis() - 86_400_000L));
        assertNotNull(info.queryUserFees(address));
        assertNotNull(info.queryFundingHistory("BTC", System.currentTimeMillis() - 86_400_000L,
                System.currentTimeMillis()));
        assertNotNull(info.queryUserFundingHistory(address, System.currentTimeMillis() - 86_400_000L, null));
        assertNotNull(info.queryUserNonFundingLedgerUpdates(address,
                System.currentTimeMillis() - 86_400_000L, System.currentTimeMillis()));
        assertNotNull(info.queryHistoricalOrders(address));
        assertNotNull(info.queryUserTwapSliceFills(address));
        assertNotNull(info.queryTwapHistory(address));
        assertNotNull(info.queryClearinghouseState(address));
        assertNotNull(info.queryClearinghouseState(address, ""));
        assertNotNull(info.querySpotClearinghouseState(address));
        assertNotNull(info.querySpotDeployState(address));
        assertNotNull(info.queryPortfolio(address));
        assertNotNull(info.queryUserRole(address));
        assertNotNull(info.queryUserRateLimit(address));
        assertNotNull(info.queryReferral(address));
        assertNotNull(info.querySubAccounts(address));
        assertNotNull(info.queryUserToMultiSigSigners(address));
        assertNotNull(info.queryPerpDeployAuctionStatus());
        assertNotNull(info.queryUserAbstraction(address));
        assertNotNull(info.queryBorrowLendUserState(address));
        assertNotNull(info.queryBorrowLendReserveState(0));
        assertNotNull(info.queryAllBorrowLendReserveStates());
        assertNotNull(info.queryUserVaultEquities(address));
        assertNotNull(info.queryUserAuthState(address));
        assertNotNull(info.queryActiveAssetData(address, "ETH"));
        assertNotNull(info.queryAllPerpMetas());
        assertNotNull(info.queryPerpAnnotation("birb:PENGU"));
        assertNotNull(info.queryPerpCategories());
        assertNotNull(info.queryPerpConciseAnnotations());
        assertNotNull(info.queryPerpDexLimits("test"));
        assertNotNull(info.queryPerpsAtOpenInterestCap());
        assertNotNull(info.queryPerpsAtOpenInterestCap(""));
        assertNotNull(info.queryPredictedFundings());
        assertNotNull(info.queryTokenDetails("0xeb62eee3685fc4c43992febcd9e75443"));
        assertNotNull(info.querySpotPairDeployAuctionStatus());
        assertNotNull(info.queryOutcomeMeta());
        assertNotNull(info.queryOutcomeTemplates());
        assertNotNull(info.querySettledOutcome(20116));
        assertNotNull(info.queryOutcomeDeployerLimits("ao"));
        assertNotNull(info.queryDelegatorSummary(address));
        assertNotNull(info.queryDelegations(address));
        assertNotNull(info.queryDelegatorRewards(address));
        assertNotNull(info.queryDelegatorHistory(address));
        assertNotNull(info.queryApprovedBuilders(address));
        assertNotNull(info.queryMaxBuilderFee(address, "0x0000000000000000000000000000000000000000"));
        assertNotNull(info.findVaultDetails("0x0000000000000000000000000000000000000000", null));
        assertNotNull(info.findLatestCandle("BTC", CandleInterval.MINUTE_1));
        assertNotNull(info.getMetaUniverse("BTC"));
        assertNotNull(info.getSzDecimals("BTC"));
        assertNotNull(info.getMetaCacheStats());
        assertNotNull(info.getSpotMetaCacheStats());
        info.refreshMetaCache();
        info.refreshSpotMetaCache();
        info.clearMetaCache();
        info.clearSpotMetaCache();
        info.warmUpCache();
    }
}
