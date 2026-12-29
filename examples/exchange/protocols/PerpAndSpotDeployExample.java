
package io.github.hyperliquid.sdk.examples.exchange.protocols;

import io.github.hyperliquid.sdk.model.deploy.SpotDeployRegisterTokenRequest;

import io.github.hyperliquid.sdk.model.deploy.PerpDeployRegisterAssetRequest;
import io.github.hyperliquid.sdk.model.deploy.PerpDeployAssetSchema;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.model.order.BuilderFee;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderOptions;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.Tif;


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

            System.out.println(exchange.perpDeployRegisterAsset(new PerpDeployRegisterAssetRequest(
                    deployDex,
                    null,
                    "DEMO",
                    2,
                    "1",
                    0,
                    false,
                    new PerpDeployAssetSchema("Demo Perp", null, null)
            )));

            System.out.println(exchange.spotDeployRegisterToken(new SpotDeployRegisterTokenRequest("DEMOSPOT", 2, 6, 1_000_000, null)));
            System.out.println(exchange.spotDeployRegisterSpot(0, 1));

            PlaceOrderRequest request = PlaceOrderRequest.limit(
                    InstrumentType.PERP, "ETH", Side.BUY, "0.01", "1500.0", Tif.GTC
            );
            PlaceOrderOptions options = PlaceOrderOptions.of(new BuilderFee(deployDex, 1));
            System.out.println(exchange.placeOrder(request, options));
        }
    }
}
