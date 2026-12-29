package io.github.hyperliquid.sdk.model.deploy;

import io.github.hyperliquid.sdk.utils.HypeError;

/**
 * Register one asset in a builder-deployed perp dex.
 */
public record PerpDeployRegisterAssetRequest(
        String dex,
        Integer maxGas,
        String coin,
        int szDecimals,
        String oraclePx,
        int marginTableId,
        boolean onlyIsolated,
        PerpDeployAssetSchema schema
) {
    public PerpDeployRegisterAssetRequest {
        if (dex == null || dex.isBlank()) {
            throw new HypeError("PerpDeployRegisterAssetRequest.dex cannot be null or empty.");
        }
        if (coin == null || coin.isBlank()) {
            throw new HypeError("PerpDeployRegisterAssetRequest.coin cannot be null or empty.");
        }
        if (oraclePx == null || oraclePx.isBlank()) {
            throw new HypeError("PerpDeployRegisterAssetRequest.oraclePx cannot be null or empty.");
        }
        if (szDecimals < 0) {
            throw new HypeError("PerpDeployRegisterAssetRequest.szDecimals cannot be negative.");
        }
    }
}
