package io.github.hyperliquid.sdk.model.order;

/**
 * Optional execution metadata for a single place-order action.
 *
 * @param builderFee  optional builder fee in tenths of basis points
 * @param expiresAfter optional action expiration in milliseconds
 */
public record PlaceOrderOptions(BuilderFee builderFee, Long expiresAfter) {
    public static PlaceOrderOptions of(BuilderFee builderFee) {
        return new PlaceOrderOptions(builderFee, null);
    }

    public static PlaceOrderOptions expiresAfter(Long expiresAfter) {
        return new PlaceOrderOptions(null, expiresAfter);
    }
}
