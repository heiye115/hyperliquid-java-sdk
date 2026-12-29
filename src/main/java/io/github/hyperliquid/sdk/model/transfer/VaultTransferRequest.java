package io.github.hyperliquid.sdk.model.transfer;

import io.github.hyperliquid.sdk.error.HypeError;

/**
 * Vault deposit/withdrawal request.
 *
 * @param vaultAddress vault address
 * @param deposit      true to deposit, false to withdraw
 * @param usdMicro     amount in micro-USDC
 */
public record VaultTransferRequest(String vaultAddress, boolean deposit, long usdMicro) {
    public VaultTransferRequest {
        if (vaultAddress == null || vaultAddress.isBlank()) {
            throw new HypeError("VaultTransferRequest.vaultAddress cannot be null or empty.");
        }
        if (usdMicro <= 0) {
            throw new HypeError("VaultTransferRequest.usdMicro must be positive.");
        }
    }
}
