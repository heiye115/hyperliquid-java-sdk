package io.github.hyperliquid.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Fast asset contexts subscription.
 * <p>
 * Payloads are base64-encoded raw DEFLATE JSON. Decode with
 * {@link io.github.hyperliquid.sdk.websocket.WsCompression#decodeBase64RawDeflate(String)}.
 * Replaces the deprecated {@code allMids} subscription.
 * </p>
 */
public class FastAssetCtxsSubscription extends Subscription {

    @JsonProperty("type")
    private final String type = "fastAssetCtxs";

    public FastAssetCtxsSubscription() {
    }

    public static FastAssetCtxsSubscription of() {
        return new FastAssetCtxsSubscription();
    }

    @Override
    public String getType() {
        return type;
    }
}
