package io.github.hyperliquid.sdk.websocket;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.model.subscription.*;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;


import static org.junit.jupiter.api.Assertions.*;

/**
 * Offline tests for typed WebSocket subscriptions.
 */
class WebSocketSubscriptionModelTest {

    @Test
    void subscriptionTypesAndIdentifiers() {
        assertEquals("notification", NotificationSubscription.of("0xABC").getType());
        assertEquals("notification:0xabc", NotificationSubscription.of("0xABC").toIdentifier());
        assertEquals("webData3", WebData3Subscription.of("0xABC").getType());
        assertEquals("userTwapSliceFills", UserTwapSliceFillsSubscription.of("0xABC").getType());
        assertEquals("userTwapHistory", UserTwapHistorySubscription.of("0xABC").getType());
        assertEquals("allDexsClearinghouseState", AllDexsClearinghouseStateSubscription.of("0xABC").getType());
        assertEquals("outcomeMetaUpdates", OutcomeMetaUpdatesSubscription.of().getType());
        assertEquals("fastAssetCtxs", FastAssetCtxsSubscription.of().getType());
        assertEquals("pac", PacSubscription.of().getType());
        assertEquals("sac", SacSubscription.of().getType());
        assertEquals("l2", L2Subscription.of("BTC").getType());
        assertEquals("l2:btc", L2Subscription.of("BTC").toIdentifier());
    }

    @Test
    void l2SubscriptionSerializesCompactFields() {
        JsonNode json = JSONUtil.convertValue(L2Subscription.of("BTC", 5, 1), JsonNode.class);
        assertEquals("l2", json.path("type").asString());
        assertEquals("BTC", json.path("c").asString());
        assertEquals(5, json.path("s").asInt());
        assertEquals(1, json.path("m").asInt());
        assertFalse(json.has("coin"));
    }
}
