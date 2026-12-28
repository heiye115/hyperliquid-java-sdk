package io.github.hyperliquid.sdk;

import io.github.hyperliquid.sdk.model.subscription.*;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import io.github.hyperliquid.sdk.websocket.WsCompression;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Offline tests for the 0.3.0 WebSocket subscriptions and compressed payload decoding.
 */
class WebSocketNewSubscriptionsTest {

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

    @Test
    void compressionRoundTrip() {
        String payload = "{\"BTC\":{\"markPx\":\"100.5\",\"midPx\":\"100.4\"}}";
        byte[] raw = payload.getBytes(StandardCharsets.UTF_8);
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        try {
            deflater.setInput(raw);
            deflater.finish();
            byte[] buffer = new byte[256];
            int count = deflater.deflate(buffer);
            String base64 = Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(buffer, count));

            JsonNode decoded = WsCompression.decodeBase64RawDeflate(base64);
            assertNotNull(decoded);
            assertEquals("100.5", decoded.path("BTC").path("markPx").asString());
        } finally {
            deflater.end();
        }
    }

    @Test
    void compressionRejectsInvalidPayload() {
        assertThrows(io.github.hyperliquid.sdk.utils.HypeError.class,
                () -> WsCompression.inflateRawDeflate("not-base64".getBytes(StandardCharsets.UTF_8)));
        assertThrows(io.github.hyperliquid.sdk.utils.HypeError.class,
                () -> WsCompression.decodeBase64RawDeflate("!!!"));
        assertNull(WsCompression.decodeBase64RawDeflate(""));
    }
}
