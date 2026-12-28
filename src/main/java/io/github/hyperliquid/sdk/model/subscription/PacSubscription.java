package io.github.hyperliquid.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Perp asset contexts across all DEXs subscription.
 * <p>
 * Payloads are base64-encoded raw DEFLATE JSON. Decode with
 * {@link io.github.hyperliquid.sdk.websocket.WsCompression#decodeBase64RawDeflate(String)}.
 * Replaces the deprecated {@code allDexsAssetCtxs} subscription.
 * </p>
 */
public class PacSubscription extends Subscription {

    @JsonProperty("type")
    private final String type = "pac";

    public PacSubscription() {
    }

    public static PacSubscription of() {
        return new PacSubscription();
    }

    @Override
    public String getType() {
        return type;
    }
}
