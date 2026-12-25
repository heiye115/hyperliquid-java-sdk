package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.utils.HypeError;

import java.time.Duration;

/**
 * Tuning for a tracked modify operation.
 *
 * @param pollInterval interval between {@code orderStatusByCloid} lookups
 * @param timeout      maximum amount of time to wait for the replacement order to appear
 */
public record ModifyOrderTrackingOptions(Duration pollInterval, Duration timeout) {
    public static final Duration DEFAULT_POLL_INTERVAL = Duration.ofMillis(200);
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(5);

    public ModifyOrderTrackingOptions {
        if (pollInterval == null || pollInterval.isZero() || pollInterval.isNegative()) {
            throw new HypeError("Modify tracking pollInterval must be positive.");
        }
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new HypeError("Modify tracking timeout must be positive.");
        }
        if (timeout.compareTo(pollInterval) < 0) {
            throw new HypeError("Modify tracking timeout cannot be shorter than pollInterval.");
        }
    }

    /**
     * @return default options using 200ms polling and a 5s timeout
     */
    public static ModifyOrderTrackingOptions defaults() {
        return new ModifyOrderTrackingOptions(DEFAULT_POLL_INTERVAL, DEFAULT_TIMEOUT);
    }
}
