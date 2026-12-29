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

            UserAuthState auth = info.userAuthState(user);
            System.out.println("userAuthState.slhPubKey = " + auth.getSlhPubKey());

            List<Meta> allPerpMetas = info.allPerpMetas();
            System.out.println("allPerpMetas DEX count = " + allPerpMetas.size());

            PerpAnnotation annotation = info.perpAnnotation("birb:PENGU");
            System.out.println("perpAnnotation.category = " + annotation.getCategory());

            List<PerpCategory> categories = info.perpCategories();
            System.out.println("perpCategories count = " + categories.size());

            List<PerpConciseAnnotation> concise = info.perpConciseAnnotations();
            System.out.println("perpConciseAnnotations count = " + concise.size());

            PerpDexLimits limits = info.perpDexLimits("test");
            System.out.println("perpDexLimits.totalOiCap = " + limits.getTotalOiCap());

            List<String> atCap = info.perpsAtOpenInterestCap();
            System.out.println("perpsAtOpenInterestCap = " + atCap);

            List<PredictedFunding> predicted = info.predictedFundings();
            System.out.println("predictedFundings count = " + predicted.size());

            TokenDetails usdc = info.tokenDetails("0xeb62eee3685fc4c43992febcd9e75443");
            System.out.println("tokenDetails.name = " + usdc.getName());

            SpotPairDeployAuctionStatus auction = info.spotPairDeployAuctionStatus();
            System.out.println("spotPairDeployAuctionStatus.startGas = " + auction.getStartGas());

            OutcomeMeta outcomeMeta = info.outcomeMeta();
            System.out.println("outcomeMeta.outcomes = " + outcomeMeta.getOutcomes().size());

            List<OutcomeTemplate> templates = info.outcomeTemplates();
            System.out.println("outcomeTemplates = " + templates.size());

            SettledOutcome settled = info.settledOutcome(20116);
            System.out.println("settledOutcome.settleFraction = " + settled.getSettleFraction());

            OutcomeDeployerLimits deployerLimits = info.outcomeDeployerLimits("ao");
            System.out.println("outcomeDeployerLimits.nDailyOutcomesRemaining = "
                    + deployerLimits.getNDailyOutcomesRemaining());
        }
    }
}
