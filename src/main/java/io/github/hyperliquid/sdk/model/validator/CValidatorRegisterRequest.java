package io.github.hyperliquid.sdk.model.validator;

import io.github.hyperliquid.sdk.error.HypeError;

/**
 * Register a Hyperliquid consensus validator.
 */
public record CValidatorRegisterRequest(
        String nodeIp,
        String name,
        String description,
        boolean delegationsDisabled,
        int commissionBps,
        String signer,
        boolean unjailed,
        long initialWei
) {
    public CValidatorRegisterRequest {
        if (nodeIp == null || nodeIp.isBlank()) {
            throw new HypeError("CValidatorRegisterRequest.nodeIp cannot be null or empty.");
        }
        if (name == null || name.isBlank()) {
            throw new HypeError("CValidatorRegisterRequest.name cannot be null or empty.");
        }
        if (signer == null || signer.isBlank()) {
            throw new HypeError("CValidatorRegisterRequest.signer cannot be null or empty.");
        }
        if (initialWei <= 0) {
            throw new HypeError("CValidatorRegisterRequest.initialWei must be positive.");
        }
    }
}
