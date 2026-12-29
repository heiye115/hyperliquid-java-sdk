package io.github.hyperliquid.sdk.model.transfer;

import io.github.hyperliquid.sdk.error.HypeError;

/**
 * HIP-3 asset-transfer request used by {@code sendAsset} and
 * {@code agentSendAsset}.
 *
 * @param destination    destination address
 * @param sourceDex      empty for default perp dex, {@code spot} for spot
 * @param destinationDex empty for default perp dex, {@code spot} for spot
 * @param token          token identifier
 * @param amount         human-readable amount
 * @param fromSubAccount source subaccount; empty means main account
 */
public record SendAssetRequest(
        String destination,
        String sourceDex,
        String destinationDex,
        String token,
        String amount,
        String fromSubAccount
) {
    public SendAssetRequest {
        if (destination == null || destination.isBlank()) {
            throw new HypeError("SendAssetRequest.destination cannot be null or empty.");
        }
        if (sourceDex == null || destinationDex == null) {
            throw new HypeError(
                    "SendAssetRequest dexes cannot be null; use an empty string for the default DEX.");
        }
        if (token == null || token.isBlank()) {
            throw new HypeError("SendAssetRequest.token cannot be null or empty.");
        }
        if (amount == null || amount.isBlank()) {
            throw new HypeError("SendAssetRequest.amount cannot be null or empty.");
        }
    }
}
