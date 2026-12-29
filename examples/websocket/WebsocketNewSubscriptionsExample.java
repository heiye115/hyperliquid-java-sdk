package io.github.hyperliquid.sdk.examples.websocket;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.subscription.FastAssetCtxsSubscription;
import io.github.hyperliquid.sdk.model.subscription.L2Subscription;
import io.github.hyperliquid.sdk.model.subscription.WebData3Subscription;
import io.github.hyperliquid.sdk.websocket.WsCompression;
import tools.jackson.databind.JsonNode;

/**
 * Demonstrates the WebSocket subscriptions added in 0.3.0.
 * Set HYPERLIQUID_TEST_PRIVATE_KEY for the user-scoped subscriptions; otherwise
 * only the public subscriptions run. Uses testnet.
 */
public class WebsocketNewSubscriptionsExample {

    public static void main(String[] args) throws InterruptedException {
        String privateKey = System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY");
        HyperliquidClient.Builder builder = HyperliquidClient.builder().testNetUrl();
        if (privateKey != null && !privateKey.isBlank()) {
            builder.addPrivateKey(privateKey);
        }
        try (HyperliquidClient client = builder.build()) {
            Info info = client.getInfo();

            info.subscribeWithHandle(L2Subscription.of("BTC"), msg ->
                    System.out.println("l2: " + msg.path("data").path("s").path("coin").asString(null)));

            info.subscribeWithHandle(FastAssetCtxsSubscription.of(), msg -> {
                JsonNode data = WsCompression.decodeBase64RawDeflate(msg.path("data"));
                System.out.println("fastAssetCtxs coins: " + data.size());
            });

            info.subscribeWithHandle(new io.github.hyperliquid.sdk.model.subscription.PacSubscription(), msg ->
                    System.out.println("pac update received"));

            info.subscribeWithHandle(new io.github.hyperliquid.sdk.model.subscription.SacSubscription(), msg ->
                    System.out.println("sac update received"));

            info.subscribeWithHandle(
                    new io.github.hyperliquid.sdk.model.subscription.OutcomeMetaUpdatesSubscription(),
                    msg -> System.out.println("outcomeMetaUpdates received"));

            if (privateKey != null && !privateKey.isBlank()) {
                String address = client.getSingleAddress();
                info.subscribeWithHandle(WebData3Subscription.of(address), msg ->
                        System.out.println("webData3 update received"));
            }

            Thread.sleep(15_000);
        }
    }
}
