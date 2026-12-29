package io.github.hyperliquid.sdk.model.transfer;

import io.github.hyperliquid.sdk.utils.HypeError;

/**
 * Core-to-EVM transfer with calldata.
 *
 * @param token                token identifier
 * @param amount               human-readable amount
 * @param sourceDex            empty for default perp dex, {@code spot} for spot
 * @param destinationRecipient recipient in the selected encoding
 * @param addressEncoding      {@code hex} or {@code base58}
 * @param destinationChainId   destination EVM chain id
 * @param gasLimit             gas limit for the linked contract call
 * @param data                 0x-prefixed calldata
 */
public record SendToEvmRequest(
        String token,
        String amount,
        String sourceDex,
        String destinationRecipient,
        String addressEncoding,
        int destinationChainId,
        long gasLimit,
        String data
) {
    public SendToEvmRequest {
        if (token == null || token.isBlank()) {
            throw new HypeError("SendToEvmRequest.token cannot be null or empty.");
        }
        if (amount == null || amount.isBlank()) {
            throw new HypeError("SendToEvmRequest.amount cannot be null or empty.");
        }
        if (sourceDex == null) {
            throw new HypeError(
                    "SendToEvmRequest.sourceDex cannot be null; use an empty string for the default DEX.");
        }
        if (destinationRecipient == null || destinationRecipient.isBlank()) {
            throw new HypeError("SendToEvmRequest.destinationRecipient cannot be null or empty.");
        }
        if (!"hex".equals(addressEncoding) && !"base58".equals(addressEncoding)) {
            throw new HypeError("SendToEvmRequest.addressEncoding must be 'hex' or 'base58'.");
        }
        if (data == null || !data.startsWith("0x")) {
            throw new HypeError("SendToEvmRequest.data must be a 0x-prefixed hex string.");
        }
    }
}
