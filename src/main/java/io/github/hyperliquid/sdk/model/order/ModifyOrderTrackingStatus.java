package io.github.hyperliquid.sdk.model.order;

/**
 * Lifecycle of a modify operation tracked through the replacement order's Cloid.
 */
public enum ModifyOrderTrackingStatus {
    /**
     * The modify action was accepted, but the replacement order has not yet been observed.
     */
    PENDING,

    /**
     * The replacement order is currently open.
     */
    OPEN,

    /**
     * The replacement order has been filled.
     */
    FILLED,

    /**
     * The replacement order has been canceled.
     */
    CANCELED,

    /**
     * The exchange returned an order state that this SDK version does not recognize.
     */
    UNKNOWN,

    /**
     * The modify action succeeded, but polling did not observe the replacement order in time.
     * The Cloid remains usable for a later manual lookup.
     */
    TIMEOUT
}
