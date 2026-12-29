package io.github.hyperliquid.sdk.websocket;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.subscription.*;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Live testnet WebSocket coverage for the 0.3.0 subscriptions.
 * <p>
 * Gated by {@code HYPERLIQUID_TEST_PRIVATE_KEY}.
 * </p>
 */
class LiveWebSocketSubscriptionIntegrationTest {

    @Test
    void newSubscriptionsReceiveDataOrRegister() throws Exception {
        String privateKey = System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY");
        Assumptions.assumeTrue(privateKey != null && !privateKey.isBlank(),
                "HYPERLIQUID_TEST_PRIVATE_KEY is required for live testnet tests");

        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addPrivateKey(privateKey)
                .build()) {
            Info info = client.getInfo();
            String address = client.getSingleAddress();

            CountDownLatch l2Latch = new CountDownLatch(1);
            CountDownLatch fastLatch = new CountDownLatch(1);
            CountDownLatch pacLatch = new CountDownLatch(1);
            CountDownLatch sacLatch = new CountDownLatch(1);
            CountDownLatch webDataLatch = new CountDownLatch(1);
            CountDownLatch clearinghouseLatch = new CountDownLatch(1);

            AtomicReference<JsonNode> l2Data = new AtomicReference<>();
            info.subscribeTyped(L2Subscription.of("BTC"), JsonNode.class, data -> {
                l2Data.set(data);
                l2Latch.countDown();
            });
            info.subscribeWithHandle(FastAssetCtxsSubscription.of(), msg -> fastLatch.countDown());
            info.subscribeWithHandle(PacSubscription.of(), msg -> pacLatch.countDown());
            info.subscribeWithHandle(SacSubscription.of(), msg -> sacLatch.countDown());
            info.subscribeWithHandle(WebData3Subscription.of(address), msg -> webDataLatch.countDown());
            info.subscribeWithHandle(AllDexsClearinghouseStateSubscription.of(address),
                    msg -> clearinghouseLatch.countDown());

            // Sparse user channels: assert they register and route without error.
            info.subscribeWithHandle(UserTwapSliceFillsSubscription.of(address), msg -> { });
            info.subscribeWithHandle(UserTwapHistorySubscription.of(address), msg -> { });
            info.subscribeWithHandle(NotificationSubscription.of(address), msg -> { });
            info.subscribeWithHandle(OutcomeMetaUpdatesSubscription.of(), msg -> { });

            assertTrue(l2Latch.await(15, TimeUnit.SECONDS), "l2 snapshot did not arrive");
            assertNotNull(l2Data.get());
            assertTrue(l2Data.get().has("s") || l2Data.get().has("u") || l2Data.get().has("c"));
            assertTrue(fastLatch.await(15, TimeUnit.SECONDS), "fastAssetCtxs snapshot did not arrive");
            assertTrue(pacLatch.await(15, TimeUnit.SECONDS), "pac snapshot did not arrive");
            assertTrue(sacLatch.await(15, TimeUnit.SECONDS), "sac snapshot did not arrive");
            assertTrue(webDataLatch.await(15, TimeUnit.SECONDS), "webData3 snapshot did not arrive");
            assertTrue(clearinghouseLatch.await(15, TimeUnit.SECONDS), "allDexsClearinghouseState snapshot did not arrive");

            assertFalse(info.getSubscriptions().isEmpty());
        }
    }
}
