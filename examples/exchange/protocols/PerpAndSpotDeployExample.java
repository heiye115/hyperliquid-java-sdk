package io.github.hyperliquid.sdk.examples.protocols;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.model.order.BuilderFee;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderOptions;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.Tif;

import java.util.LinkedHashMap;
import java.util.Map;

/** Demonstrates builder-deployed DEX flows. */
public class PerpAndSpotDeployExample {
    public static void main(String[] args) {
        String primaryWalletAddress = System.getenv("PRIMARY_WALLET_ADDRESS");
        String apiWalletPrivateKey = System.getenv("API_WALLET_PRIVATE_KEY");
        String deployDex = System.getenv("DEPLOY_DEX");
        if (primaryWalletAddress == null || apiWalletPrivateKey == null || deployDex == null) {
            throw new IllegalStateException("Set PRIMARY_WALLET_ADDRESS, API_WALLET_PRIVATE_KEY, DEPLOY_DEX");
        }

        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addApiWallet(primaryWalletAddress, apiWalletPrivateKey)
                .build()) {
            Exchange exchange = client.getExchange();

            Map<String, Object> schema = new LinkedHashMap<>();
            schema.put("fullName", "Demo Perp");
            schema.put("collateralToken", null);
            schema.put("oracleUpdater", null);
            System.out.println(exchange.perpDeployRegisterAsset(
                    deployDex, null, "DEMO", 2, "1", 0, false, schema));

            System.out.println(exchange.spotDeployRegisterToken("DEMOSPOT", 2, 6, 1_000_000, null));
            System.out.println(exchange.spotDeployRegisterSpot(0, 1));

            PlaceOrderRequest request = PlaceOrderRequest.limit(
                    InstrumentType.PERP, "ETH", Side.BUY, "0.01", "1500.0", Tif.GTC
            );
            PlaceOrderOptions options = PlaceOrderOptions.of(new BuilderFee(deployDex, 1));
            System.out.println(exchange.placeOrder(request, options));
        }
    }
}
