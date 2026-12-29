package io.github.hyperliquid.sdk.model.order;

/**
 * Protocol-neutral order side.
 *
 * <p>Hyperliquid's wire format represents this as the boolean {@code isBuy};
 * the SDK uses the enum at the public API boundary to prevent accidental
 * argument order mistakes.</p>
 */
public enum Side {
    BUY(true),
    SELL(false);

    private final boolean buy;

    Side(boolean buy) {
        this.buy = buy;
    }

    /**
     * @return value used by the Hyperliquid wire format
     */
    public boolean isBuy() {
        return buy;
    }

    static Side fromWire(boolean buy) {
        return buy ? BUY : SELL;
    }
}
