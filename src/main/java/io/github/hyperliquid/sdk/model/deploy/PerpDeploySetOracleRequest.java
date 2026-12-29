package io.github.hyperliquid.sdk.model.deploy;

import io.github.hyperliquid.sdk.utils.HypeError;

import java.util.List;
import java.util.Map;

/**
 * Set oracle prices for a builder-deployed perp dex.
 */
public record PerpDeploySetOracleRequest(
        String dex,
        Map<String, String> oraclePxs,
        List<Map<String, String>> allMarkPxs,
        Map<String, String> externalPerpPxs
) {
    public PerpDeploySetOracleRequest {
        if (dex == null || dex.isBlank()) {
            throw new HypeError("PerpDeploySetOracleRequest.dex cannot be null or empty.");
        }
    }
}
