package io.github.hyperliquid.sdk.utils;

import io.github.hyperliquid.sdk.error.HypeError;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Compression helpers used by compressed WebSocket payloads. */
class WsCompressionTest {
    @Test
    void roundTripDecodesBase64RawDeflate() {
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
    void rejectsInvalidPayloads() {
        assertThrows(HypeError.class,
                () -> WsCompression.inflateRawDeflate("not-base64".getBytes(StandardCharsets.UTF_8)));
        assertThrows(HypeError.class, () -> WsCompression.decodeBase64RawDeflate("!!!"));
        assertNull(WsCompression.decodeBase64RawDeflate(""));
    }
}
