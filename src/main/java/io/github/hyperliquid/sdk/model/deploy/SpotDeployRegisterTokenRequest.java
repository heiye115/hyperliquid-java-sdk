package io.github.hyperliquid.sdk.model.deploy;

import io.github.hyperliquid.sdk.error.HypeError;

/**
 * Register a new spot token.
 */
public record SpotDeployRegisterTokenRequest(
        String tokenName,
        int szDecimals,
        int weiDecimals,
        int maxGas,
        String fullName
) {
    public SpotDeployRegisterTokenRequest {
        if (tokenName == null || tokenName.isBlank()) {
            throw new HypeError("SpotDeployRegisterTokenRequest.tokenName cannot be null or empty.");
        }
        if (szDecimals < 0 || weiDecimals < 0) {
            throw new HypeError("SpotDeployRegisterTokenRequest decimals cannot be negative.");
        }
        if (maxGas < 0) {
            throw new HypeError("SpotDeployRegisterTokenRequest.maxGas cannot be negative.");
        }
    }
}
