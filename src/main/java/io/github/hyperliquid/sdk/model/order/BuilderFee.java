package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.error.HypeError;

import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.Map;

/**
 * Typed builder fee attached to an order action.
 *
 * @param builder builder address ({@code 0x} prefix)
 * @param fee     builder fee as a non-negative integer
 */
public record BuilderFee(String builder, long fee) {
    public BuilderFee {
        if (builder == null || builder.isBlank()) {
            throw new HypeError("BuilderFee.builder cannot be null or empty.");
        }
        if (fee < 0) {
            throw new HypeError("BuilderFee.fee cannot be negative.");
        }
        if (fee > 1_000_000L) {
            throw new HypeError("BuilderFee.fee is too large; verify the unit and value range.");
        }
    }

    /**
     * @return wire representation accepted by {@code POST /exchange}
     */
    public Map<String, Object> toWireMap() {
        Map<String, Object> wire = new LinkedHashMap<>();
        wire.put("b", builder.toLowerCase());
        wire.put("f", fee);
        return Collections.unmodifiableMap(wire);
    }
}
