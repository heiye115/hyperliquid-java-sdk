package io.github.hyperliquid.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Spot asset contexts subscription.
 * <p>
 * Payloads are base64-encoded raw DEFLATE JSON. Decode with
 * {@link io.github.hyperliquid.sdk.websocket.WsCompression#decodeBase64RawDeflate(String)}.
 * </p>
 */
public class SacSubscription extends Subscription {

    @JsonProperty("type")
    private final String type = "sac";

    public SacSubscription() {
    }

    public static SacSubscription of() {
        return new SacSubscription();
    }

    @Override
    public String getType() {
        return type;
    }
}
