package io.github.hyperliquid.sdk.examples.websocket;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.subscription.ActiveAssetCtxSub;
import io.github.hyperliquid.sdk.model.subscription.ActiveAssetDataSub;
import io.github.hyperliquid.sdk.model.subscription.BboSubscription;
import io.github.hyperliquid.sdk.model.subscription.CandleSubscription;
import io.github.hyperliquid.sdk.model.subscription.FastAssetCtxsSubscription;
import io.github.hyperliquid.sdk.model.subscription.L2BookSubscription;
import io.github.hyperliquid.sdk.model.subscription.OrderUpdatesSubscription;
import io.github.hyperliquid.sdk.model.subscription.TradesSubscription;
import io.github.hyperliquid.sdk.model.subscription.UserEventsSubscription;
import io.github.hyperliquid.sdk.model.subscription.UserFillsSubscription;
import io.github.hyperliquid.sdk.model.subscription.UserFundingsSub;
import io.github.hyperliquid.sdk.model.subscription.UserLedgerUpdateSub;
import io.github.hyperliquid.sdk.model.subscription.WebData3Subscription;
import io.github.hyperliquid.sdk.websocket.WsCompression;
import tools.jackson.databind.JsonNode;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Demonstrates type-safe WebSocket subscriptions and the compressed fast asset payload.
 */
public class WebsocketTypeSafeExample {

    public static void main(String[] args) throws InterruptedException {
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .build()) {
            Info info = client.getInfo();
            String userAddress = System.getenv("HL_USER_ADDRESS");
            if (userAddress == null || userAddress.isBlank()) {
                userAddress = "0x0000000000000000000000000000000000000000";
            }

            info.subscribe(new L2BookSubscription("BTC"), msg -> {
                JsonNode bids = msg.path("data").path("levels").path(0);
                JsonNode asks = msg.path("data").path("levels").path(1);
                if (!bids.isEmpty() && !asks.isEmpty()) {
                    System.out.printf("[L2] best bid=%s best ask=%s%n",
                            bids.path(0).path("px").asString(),
                            asks.path(0).path("px").asString());
                }
            });

            info.subscribe(TradesSubscription.of("ETH"), msg -> {
                for (JsonNode trade : msg.path("data")) {
                    System.out.printf("[Trade] %s price=%s size=%s%n",
                            trade.path("side").asString(),
                            trade.path("px").asString(),
                            trade.path("sz").asString());
                }
            });

            info.subscribe(CandleSubscription.of("BTC", "1m"), msg -> {
                JsonNode candle = msg.path("data");
                System.out.printf("[Candle] o=%s h=%s l=%s c=%s v=%s%n",
                        candle.path("o").asString(),
                        candle.path("h").asString(),
                        candle.path("l").asString(),
                        candle.path("c").asString(),
                        candle.path("v").asString());
            });

            info.subscribe(BboSubscription.of("ETH"), msg -> {
                JsonNode data = msg.path("data");
                System.out.printf("[BBO] bid=%s@%s ask=%s@%s%n",
                        data.path("bid").path("px").asString(),
                        data.path("bid").path("sz").asString(),
                        data.path("ask").path("px").asString(),
                        data.path("ask").path("sz").asString());
            });

            info.subscribe(FastAssetCtxsSubscription.of(), msg -> {
                JsonNode data = WsCompression.decodeBase64RawDeflate(msg.path("data"));
                if (data != null && data.isObject()) {
                    int count = 0;
                    for (Map.Entry<String, JsonNode> entry : data.properties()) {
                        System.out.printf("[FastAssetCtx] %s=%s%n", entry.getKey(),
                                entry.getValue().path("markPx").asString());
                        if (++count == 3) {
                            break;
                        }
                    }
                }
            });

            info.subscribe(UserEventsSubscription.of(userAddress),
                    msg -> System.out.println("[userEvents] update"));
            info.subscribe(OrderUpdatesSubscription.of(userAddress),
                    msg -> System.out.println("[orderUpdates] update"));
            info.subscribe(UserFillsSubscription.of(userAddress),
                    msg -> System.out.println("[userFills] update"));
            info.subscribe(UserFundingsSub.of(userAddress),
                    msg -> System.out.println("[userFundings] update"));
            info.subscribe(UserLedgerUpdateSub.of(userAddress),
                    msg -> System.out.println("[userLedgerUpdates] update"));
            info.subscribe(WebData3Subscription.of(userAddress),
                    msg -> System.out.println("[webData3] update"));
            info.subscribe(ActiveAssetCtxSub.of("BTC"),
                    msg -> System.out.println("[activeAssetCtx:BTC] update"));
            info.subscribe(ActiveAssetCtxSub.of("@1"),
                    msg -> System.out.println("[activeAssetCtx:@1] update"));
            info.subscribe(ActiveAssetDataSub.of("BTC", userAddress),
                    msg -> System.out.println("[activeAssetData:BTC] update"));

            TradesSubscription btcTrades = TradesSubscription.of("BTC");
            var handleA = info.subscribeWithHandle(btcTrades,
                    msg -> System.out.println("[BTC trades callback A]"));
            var handleB = info.subscribeWithHandle(btcTrades,
                    msg -> System.out.println("[BTC trades callback B]"));

            CountDownLatch latch = new CountDownLatch(1);
            latch.await(20, TimeUnit.SECONDS);
            info.unsubscribe(handleA);
            latch.await(20, TimeUnit.SECONDS);
            info.unsubscribe(handleB.getSubscriptionId());
            latch.await(20, TimeUnit.SECONDS);
        }
    }
}
