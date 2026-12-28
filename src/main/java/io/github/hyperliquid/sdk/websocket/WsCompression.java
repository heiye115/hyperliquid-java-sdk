package io.github.hyperliquid.sdk.websocket;

import io.github.hyperliquid.sdk.utils.HypeError;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Decoder for Hyperliquid's compressed WebSocket payloads.
 * <p>
 * {@code fastAssetCtxs}, compressed {@code l2} diffs, {@code pac} and {@code sac}
 * send a base64 string whose bytes are a raw DEFLATE stream (RFC 1951, without a
 * zlib or gzip wrapper).
 * </p>
 */
public final class WsCompression {

    private static final int BUFFER_SIZE = 8192;

    private WsCompression() {
    }

    /**
     * Inflate a raw DEFLATE stream.
     *
     * @param data compressed bytes
     * @return decompressed bytes
     * @throws HypeError If the data is not a valid raw DEFLATE stream
     */
    public static byte[] inflateRawDeflate(byte[] data) {
        if (data == null || data.length == 0) {
            throw new HypeError("Compressed payload must not be null or empty.");
        }
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(data);
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, data.length * 4));
            byte[] buffer = new byte[BUFFER_SIZE];
            while (!inflater.finished()) {
                int count = inflater.inflate(buffer);
                if (count == 0 && inflater.needsInput()) {
                    break;
                }
                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        } catch (DataFormatException e) {
            throw new HypeError("Invalid raw DEFLATE WebSocket payload: " + e.getMessage(), e);
        } finally {
            inflater.end();
        }
    }

    /**
     * Decode a base64-encoded raw DEFLATE payload into a JSON tree.
     *
     * @param base64 base64 string (may be null)
     * @return parsed JSON, or {@code null} when the input is null/blank
     * @throws HypeError If decoding or JSON parsing fails
     */
    public static JsonNode decodeBase64RawDeflate(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        byte[] compressed;
        try {
            compressed = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new HypeError("Invalid base64 WebSocket payload: " + e.getMessage(), e);
        }
        byte[] json = inflateRawDeflate(compressed);
        return JSONUtil.readTree(new String(json, StandardCharsets.UTF_8));
    }

    /**
     * Convenience overload for a JSON string node.
     *
     * @param node JSON node containing a base64 string
     * @return parsed JSON, or {@code null} when the node is missing/null
     */
    public static JsonNode decodeBase64RawDeflate(JsonNode node) {
        return node == null || node.isNull() || !node.isTextual() ? null : decodeBase64RawDeflate(node.asString());
    }
}
