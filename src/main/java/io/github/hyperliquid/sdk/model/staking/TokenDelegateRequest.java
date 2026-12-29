package io.github.hyperliquid.sdk.model.staking;

import io.github.hyperliquid.sdk.error.HypeError;

/**
 * Delegate or undelegate HYPE to a validator.
 */
public record TokenDelegateRequest(String validator, long wei, boolean undelegate) {
    public TokenDelegateRequest {
        if (validator == null || validator.isBlank()) {
            throw new HypeError("TokenDelegateRequest.validator cannot be null or empty.");
        }
        if (wei <= 0) {
            throw new HypeError("TokenDelegateRequest.wei must be positive.");
        }
    }
}
