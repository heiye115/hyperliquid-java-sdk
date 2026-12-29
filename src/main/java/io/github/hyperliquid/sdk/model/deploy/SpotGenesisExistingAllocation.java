package io.github.hyperliquid.sdk.model.deploy;

import io.github.hyperliquid.sdk.error.HypeError;

/**
 * Existing-token genesis allocation.
 */
public record SpotGenesisExistingAllocation(int token, String wei) {
    public SpotGenesisExistingAllocation {
        if (wei == null || wei.isBlank()) {
            throw new HypeError("SpotGenesisExistingAllocation.wei cannot be null or empty.");
        }
    }
}
