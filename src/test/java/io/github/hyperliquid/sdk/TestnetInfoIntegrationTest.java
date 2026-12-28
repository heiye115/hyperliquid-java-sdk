package io.github.hyperliquid.sdk;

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
class TestnetInfoIntegrationTest {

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
        UserAuthState auth = info.userAuthState(address);
        assertNotNull(auth);
        assertNotNull(info.activeAssetData(address, "ETH"));
    }

    @Test
    void perpMetadataAndAnnotations() {
        List<Meta> metas = info.allPerpMetas();
        assertFalse(metas.isEmpty());
        assertTrue(metas.stream().allMatch(m -> m.getUniverse() != null && !m.getUniverse().isEmpty()));

        PerpAnnotation annotation = info.perpAnnotation("birb:PENGU");
        assertNotNull(annotation);
        assertNotNull(annotation.getCategory());

        List<PerpCategory> categories = info.perpCategories();
        assertFalse(categories.isEmpty());
        assertNotNull(categories.getFirst().getCoin());

        List<PerpConciseAnnotation> concise = info.perpConciseAnnotations();
        assertFalse(concise.isEmpty());
        assertNotNull(concise.getFirst().getAnnotation());
        assertNotNull(concise.getFirst().getAnnotation().getCategory());
    }

    @Test
    void dexLimitsOpenInterestCapAndPredictedFundings() {
        PerpDexLimits limits = info.perpDexLimits("test");
        assertNotNull(limits);
        assertNotNull(limits.getTotalOiCap());

        List<String> atCap = info.perpsAtOpenInterestCap();
        assertNotNull(atCap);

        List<PredictedFunding> predicted = info.predictedFundings();
        assertFalse(predicted.isEmpty());
        assertNotNull(predicted.getFirst().getCoin());
        assertFalse(predicted.getFirst().getVenues().isEmpty());
        assertNotNull(predicted.getFirst().getVenues().getFirst().getVenue());
        assertNotNull(predicted.getFirst().getVenues().getFirst().getRate().getFundingRate());
    }

    @Test
    void tokenAndSpotPairAuction() {
        TokenDetails usdc = info.tokenDetails("0xeb62eee3685fc4c43992febcd9e75443");
        assertNotNull(usdc);
        assertEquals("USDC", usdc.getName());
        assertNotNull(usdc.getSzDecimals());

        SpotPairDeployAuctionStatus auction = info.spotPairDeployAuctionStatus();
        assertNotNull(auction);
        assertNotNull(auction.getStartTimeSeconds());
    }

    @Test
    void outcomeEndpoints() {
        OutcomeMeta meta = info.outcomeMeta();
        assertNotNull(meta);
        assertNotNull(meta.getOutcomes());
        assertFalse(meta.getOutcomes().isEmpty());
        assertNotNull(meta.getOutcomes().getFirst().getOutcome());

        List<OutcomeTemplate> templates = info.outcomeTemplates();
        assertFalse(templates.isEmpty());
        assertNotNull(templates.getFirst().getId());
        assertNotNull(templates.getFirst().getRole());

        SettledOutcome settled = info.settledOutcome(20116);
        assertNotNull(settled);
        assertNotNull(settled.getSpec());
        assertNotNull(settled.getSpec().getOutcome());

        OutcomeDeployerLimits limits = info.outcomeDeployerLimits("ao");
        assertNotNull(limits);
        assertNotNull(limits.getNDailyOutcomesRemaining());
    }

    @Test
    void fullInfoSurface() {
        assertNotNull(info.allMids());
        assertNotNull(info.allMids(""));
        assertNotNull(info.getCachedAllMids());
        assertNotNull(info.getCachedAllMids(""));
        assertNotNull(info.meta());
        assertNotNull(info.meta(""));
        assertNotNull(info.metaAndAssetCtxs());
        assertNotNull(info.spotMeta());
        assertNotNull(info.spotMetaAndAssetCtxs());
        assertNotNull(info.perpDexs());
        assertNotNull(info.perpDexStatus(""));
        assertNotNull(info.l2Book("BTC"));
        try {
            assertNotNull(info.l2Book("BTC", 5, 1));
        } catch (HypeError.ServerHypeError expected) {
            // Some testnet deployments return 500 for aggressive aggregation; the default works.
        }
        assertNotNull(info.candleSnapshot("BTC", CandleInterval.MINUTE_1,
                System.currentTimeMillis() - 3_600_000L, System.currentTimeMillis()));
        assertNotNull(info.candleSnapshotLatest("BTC", CandleInterval.MINUTE_1));
        assertNotNull(info.candleSnapshotByCount("BTC", CandleInterval.MINUTE_1, 10));
        assertNotNull(info.candleSnapshotByDays("BTC", CandleInterval.MINUTE_1, 1));
        assertNotNull(info.candleSnapshotCurrent("BTC", CandleInterval.MINUTE_1));
        assertNotNull(info.openOrders(address));
        assertNotNull(info.openOrders(address, ""));
        assertNotNull(info.frontendOpenOrders(address));
        assertNotNull(info.userFills(address));
        assertNotNull(info.userFills(address, false));
        assertNotNull(info.userFillsByTime(address, System.currentTimeMillis() - 86_400_000L));
        assertNotNull(info.userFees(address));
        assertNotNull(info.fundingHistory("BTC", System.currentTimeMillis() - 86_400_000L,
                System.currentTimeMillis()));
        assertNotNull(info.userFundingHistory(address, System.currentTimeMillis() - 86_400_000L, null));
        assertNotNull(info.userNonFundingLedgerUpdates(address,
                System.currentTimeMillis() - 86_400_000L, System.currentTimeMillis()));
        assertNotNull(info.historicalOrders(address));
        assertNotNull(info.userTwapSliceFills(address));
        assertNotNull(info.twapHistory(address));
        assertNotNull(info.clearinghouseState(address));
        assertNotNull(info.clearinghouseState(address, ""));
        assertNotNull(info.spotClearinghouseState(address));
        assertNotNull(info.spotDeployState(address));
        assertNotNull(info.portfolio(address));
        assertNotNull(info.userRole(address));
        assertNotNull(info.userRateLimit(address));
        assertNotNull(info.referral(address));
        assertNotNull(info.subAccounts(address));
        assertNotNull(info.userToMultiSigSigners(address));
        assertNotNull(info.perpDeployAuctionStatus());
        assertNotNull(info.userAbstraction(address));
        assertNotNull(info.borrowLendUserState(address));
        assertNotNull(info.borrowLendReserveState(0));
        assertNotNull(info.allBorrowLendReserveStates());
        assertNotNull(info.userVaultEquities(address));
        assertNotNull(info.userAuthState(address));
        assertNotNull(info.activeAssetData(address, "ETH"));
        assertNotNull(info.allPerpMetas());
        assertNotNull(info.perpAnnotation("birb:PENGU"));
        assertNotNull(info.perpCategories());
        assertNotNull(info.perpConciseAnnotations());
        assertNotNull(info.perpDexLimits("test"));
        assertNotNull(info.perpsAtOpenInterestCap());
        assertNotNull(info.perpsAtOpenInterestCap(""));
        assertNotNull(info.predictedFundings());
        assertNotNull(info.tokenDetails("0xeb62eee3685fc4c43992febcd9e75443"));
        assertNotNull(info.spotPairDeployAuctionStatus());
        assertNotNull(info.outcomeMeta());
        assertNotNull(info.outcomeTemplates());
        assertNotNull(info.settledOutcome(20116));
        assertNotNull(info.outcomeDeployerLimits("ao"));
        assertNotNull(info.delegatorSummary(address));
        assertNotNull(info.delegations(address));
        assertNotNull(info.delegatorRewards(address));
        assertNotNull(info.delegatorHistory(address));
        assertNotNull(info.approvedBuilders(address));
        assertNotNull(info.maxBuilderFee(address, "0x0000000000000000000000000000000000000000"));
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
