package io.github.hyperliquid.sdk.model.deploy;

import io.github.hyperliquid.sdk.error.HypeError;

import java.util.List;

/**
 * Set genesis allocation for a deployed spot token.
 */
public record SpotDeployUserGenesisRequest(
        int token,
        List<SpotGenesisAllocation> userAllocations,
        List<SpotGenesisExistingAllocation> existingTokenAllocations
) {
    public SpotDeployUserGenesisRequest {
        userAllocations = userAllocations == null ? List.of() : List.copyOf(userAllocations);
        existingTokenAllocations = existingTokenAllocations == null
                ? List.of()
                : List.copyOf(existingTokenAllocations);
        if (userAllocations.isEmpty() && existingTokenAllocations.isEmpty()) {
            throw new HypeError("SpotDeployUserGenesisRequest requires at least one allocation.");
        }
    }
}
