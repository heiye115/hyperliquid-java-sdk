package io.github.hyperliquid.sdk.model.validator;

/**
 * Update selected validator profile fields.
 */
public record CValidatorChangeProfileRequest(
        String nodeIp,
        String name,
        String description,
        boolean unjailed,
        Boolean disableDelegations,
        Integer commissionBps,
        String signer
) {
}
