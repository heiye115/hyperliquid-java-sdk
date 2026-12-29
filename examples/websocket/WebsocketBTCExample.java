package io.github.hyperliquid.sdk.examples.websocket;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.subscription.BboSubscription;
import io.github.hyperliquid.sdk.model.subscription.CandleSubscription;
import io.github.hyperliquid.sdk.model.subscription.L2BookSubscription;
import io.github.hyperliquid.sdk.model.subscription.TradesSubscription;
import io.github.hyperliquid.sdk.websocket.WebsocketManager;
import tools.jackson.databind.JsonNode;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * WebSocket BTC market data subscription example.
 */
public class WebsocketBTCExample {

    public static void main(String[] args) throws InterruptedException {
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .build()) {
            Info info = client.getInfo();

            info.addConnectionListener(new WebsocketManager.ConnectionListener() {
                @Override
                public void onConnecting(String url) {
                    System.out.println("[Connecting] " + url);
                }

                @Override
                public void onConnected(String url) {
                    System.out.println("[Connected] " + url);
                }

                @Override
                public void onDisconnected(String url, int code, String reason, Throwable cause) {
                    System.out.printf("[Disconnected] %s code=%d reason=%s%n", url, code, reason);
                    if (cause != null) {
                        System.out.println("[Disconnect cause] " + cause.getMessage());
                    }
                }

                @Override
                public void onReconnecting(String url, int attempt, long nextDelayMs) {
                    System.out.printf("[Reconnecting] attempt=%d delay=%dms%n", attempt, nextDelayMs);
                }

                @Override
                public void onReconnectFailed(String url, int attempted, Throwable lastError) {
                    System.out.printf("[Reconnect failed] attempts=%d%n", attempted);
                }

                @Override
                public void onNetworkUnavailable(String url) {
                    System.out.println("[Network unavailable] " + url);
                }

                @Override
                public void onNetworkAvailable(String url) {
                    System.out.println("[Network available] " + url);
                }
            });

            info.subscribe(new L2BookSubscription("BTC"), msg -> {
                JsonNode levels = msg.path("data").path("levels");
                if (levels.isArray() && levels.size() >= 2) {
                    JsonNode bids = levels.get(0);
                    JsonNode asks = levels.get(1);
                    if (!bids.isEmpty() && !asks.isEmpty()) {
                        System.out.printf("[L2] best bid=%s best ask=%s%n",
                                bids.get(0).path("px").asString(),
                                asks.get(0).path("px").asString());
                    }
                }
            });

            info.subscribe(new TradesSubscription("BTC"), msg -> {
                JsonNode data = msg.path("data");
                for (JsonNode trade : data) {
                    System.out.printf("[Trade] %s price=%s size=%s time=%d%n",
                            trade.path("side").asString(),
                            trade.path("px").asString(),
                            trade.path("sz").asString(),
                            trade.path("time").asLong());
                }
            });

            info.subscribe(new CandleSubscription("BTC", "1m"), msg -> {
                JsonNode candle = msg.path("data");
                System.out.printf("[Candle] o=%s h=%s l=%s c=%s v=%s t=%d%n",
                        candle.path("o").asString(),
                        candle.path("h").asString(),
                        candle.path("l").asString(),
                        candle.path("c").asString(),
                        candle.path("v").asString(),
                        candle.path("t").asLong());
            });

            var bboHandle = info.subscribeWithHandle(new BboSubscription("BTC"), msg -> {
                JsonNode data = msg.path("data");
                System.out.printf("[BBO] bid=%s@%s ask=%s@%s%n",
                        data.path("bid").path("px").asString(),
                        data.path("bid").path("sz").asString(),
                        data.path("ask").path("px").asString(),
                        data.path("ask").path("sz").asString());
            });

            CountDownLatch latch = new CountDownLatch(1);
            latch.await(30, TimeUnit.SECONDS);
            info.unsubscribe(bboHandle);
            latch.await(30, TimeUnit.SECONDS);
        }
        System.out.println("WebSocket closed, program exiting.");
    }
}
