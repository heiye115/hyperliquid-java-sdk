package io.github.hyperliquid.sdk.model.deploy;

import io.github.hyperliquid.sdk.error.HypeError;

/**
 * New-token genesis allocation.
 */
public record SpotGenesisAllocation(String user, String wei) {
    public SpotGenesisAllocation {
        if (user == null || user.isBlank()) {
            throw new HypeError("SpotGenesisAllocation.user cannot be null or empty.");
        }
        if (wei == null || wei.isBlank()) {
            throw new HypeError("SpotGenesisAllocation.wei cannot be null or empty.");
        }
    }
}
