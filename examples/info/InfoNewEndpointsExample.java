package io.github.hyperliquid.sdk.examples.info;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.info.*;

import java.util.List;

/**
 * Demonstrates the Info endpoints added in 0.3.0.
 * Read-only; no private key required. Uses testnet by default.
 */
public class InfoNewEndpointsExample {

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .skipWs(true)
                .build()) {
            Info info = client.getInfo();
            String user = "0x0000000000000000000000000000000000000000";

            UserAuthStateResponse auth = info.queryUserAuthState(user);
            System.out.println("userAuthState.slhPubKey = " + auth.getSlhPubKey());

            List<MetaResponse> allPerpMetas = info.queryAllPerpMetas();
            System.out.println("allPerpMetas DEX count = " + allPerpMetas.size());

            PerpAnnotationResponse annotation = info.queryPerpAnnotation("birb:PENGU");
            System.out.println("perpAnnotation.category = " + annotation.getCategory());

            List<PerpCategory> categories = info.queryPerpCategories();
            System.out.println("perpCategories count = " + categories.size());

            List<PerpConciseAnnotation> concise = info.queryPerpConciseAnnotations();
            System.out.println("perpConciseAnnotations count = " + concise.size());

            PerpDexLimitsResponse limits = info.queryPerpDexLimits("test");
            System.out.println("perpDexLimits.totalOiCap = " + limits.getTotalOiCap());

            List<String> atCap = info.queryPerpsAtOpenInterestCap();
            System.out.println("perpsAtOpenInterestCap = " + atCap);

            List<PredictedFunding> predicted = info.queryPredictedFundings();
            System.out.println("predictedFundings count = " + predicted.size());

            TokenDetailsResponse usdc = info.queryTokenDetails("0xeb62eee3685fc4c43992febcd9e75443");
            System.out.println("tokenDetails.name = " + usdc.getName());

            SpotPairDeployAuctionStatusResponse auction = info.querySpotPairDeployAuctionStatus();
            System.out.println("spotPairDeployAuctionStatus.startGas = " + auction.getStartGas());

            OutcomeMetaResponse outcomeMeta = info.queryOutcomeMeta();
            System.out.println("outcomeMeta.outcomes = " + outcomeMeta.getOutcomes().size());

            List<OutcomeTemplate> templates = info.queryOutcomeTemplates();
            System.out.println("outcomeTemplates = " + templates.size());

            SettledOutcomeResponse settled = info.querySettledOutcome(20116);
            System.out.println("settledOutcome.settleFraction = " + settled.getSettleFraction());

            OutcomeDeployerLimitsResponse deployerLimits = info.queryOutcomeDeployerLimits("ao");
            System.out.println("outcomeDeployerLimits.nDailyOutcomesRemaining = "
                    + deployerLimits.getNDailyOutcomesRemaining());
        }
    }
}
