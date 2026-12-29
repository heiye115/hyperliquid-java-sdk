package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.utils.HypeError;

/**
 * Protocol-level request for one Hyperliquid order.
 *
 * <p>This type intentionally has no strategy helpers, position inference, or
 * implicit slippage handling. Market-like orders must be represented
 * explicitly as an IOC limit order with a caller-selected price.</p>
 *
 * @param instrumentType PERP or SPOT
 * @param coin           perp symbol or spot pair/asset identifier
 * @param side           buy or sell
 * @param size           base-asset quantity as a decimal string
 * @param limitPx        limit price; for trigger orders this is the limit price used after triggering
 * @param orderType      protocol order type (limit TIF or trigger TP/SL)
 * @param reduceOnly     true when the order may only reduce an existing position
 * @param cloid          optional client order id
 */
public record PlaceOrderRequest(
        InstrumentType instrumentType,
        String coin,
        Side side,
        String size,
        String limitPx,
        OrderType orderType,
        boolean reduceOnly,
        Cloid cloid
) {
    public PlaceOrderRequest {
        if (instrumentType == null) {
            throw new HypeError("PlaceOrderRequest.instrumentType cannot be null.");
        }
        if (coin == null || coin.isBlank()) {
            throw new HypeError("PlaceOrderRequest.coin cannot be null or empty.");
        }
        if (side == null) {
            throw new HypeError("PlaceOrderRequest.side cannot be null.");
        }
        if (size == null || size.isBlank()) {
            throw new HypeError("PlaceOrderRequest.size cannot be null or empty.");
        }
        if (limitPx == null || limitPx.isBlank()) {
            throw new HypeError("PlaceOrderRequest.limitPx cannot be null or empty.");
        }
        if (orderType == null || (orderType.getLimit() == null && orderType.getTrigger() == null)) {
            throw new HypeError("PlaceOrderRequest.orderType must contain a limit or trigger order type.");
        }
        if (orderType.getLimit() != null && orderType.getTrigger() != null) {
            throw new HypeError("PlaceOrderRequest.orderType cannot contain both limit and trigger types.");
        }
        try {
            new java.math.BigDecimal(size);
        } catch (NumberFormatException e) {
            throw new HypeError("PlaceOrderRequest.size must be a decimal number: " + size, e);
        }
        try {
            new java.math.BigDecimal(limitPx);
        } catch (NumberFormatException e) {
            throw new HypeError("PlaceOrderRequest.limitPx must be a decimal number: " + limitPx, e);
        }
    }

    /**
     * Create a limit order.
     */
    public static PlaceOrderRequest limit(
            InstrumentType instrumentType,
            String coin,
            Side side,
            String size,
            String limitPx,
            Tif tif
    ) {
        if (tif == null) {
            throw new HypeError("PlaceOrderRequest.limit TIF cannot be null.");
        }
        return new PlaceOrderRequest(
                instrumentType,
                coin,
                side,
                size,
                limitPx,
                new OrderType(new LimitOrderType(tif)),
                false,
                null
        );
    }

    /**
     * Create a reduce-only limit order.
     */
    public static PlaceOrderRequest reduceOnlyLimit(
            InstrumentType instrumentType,
            String coin,
            Side side,
            String size,
            String limitPx,
            Tif tif
    ) {
        return limit(instrumentType, coin, side, size, limitPx, tif).withReduceOnly(true);
    }

    /**
     * Create a trigger order using the trigger price as the post-trigger limit price.
     */
    public static PlaceOrderRequest trigger(
            InstrumentType instrumentType,
            String coin,
            Side side,
            String size,
            String triggerPx,
            boolean isMarketTrigger,
            TriggerOrderType.TpslType tpsl,
            boolean reduceOnly
    ) {
        if (triggerPx == null || triggerPx.isBlank()) {
            throw new HypeError("PlaceOrderRequest.trigger triggerPx cannot be null or empty.");
        }
        if (tpsl == null) {
            throw new HypeError("PlaceOrderRequest.trigger tpsl cannot be null.");
        }
        return new PlaceOrderRequest(
                instrumentType,
                coin,
                side,
                size,
                triggerPx,
                new OrderType(new TriggerOrderType(triggerPx, isMarketTrigger, tpsl)),
                reduceOnly,
                null
        );
    }

    /**
     * Create a trigger order with an explicit post-trigger limit price.
     */
    public static PlaceOrderRequest triggerWithLimit(
            InstrumentType instrumentType,
            String coin,
            Side side,
            String size,
            String triggerPx,
            String limitPx,
            boolean isMarketTrigger,
            TriggerOrderType.TpslType tpsl,
            boolean reduceOnly
    ) {
        if (triggerPx == null || triggerPx.isBlank()) {
            throw new HypeError("PlaceOrderRequest.trigger triggerPx cannot be null or empty.");
        }
        if (limitPx == null || limitPx.isBlank()) {
            throw new HypeError("PlaceOrderRequest.trigger limitPx cannot be null or empty.");
        }
        if (tpsl == null) {
            throw new HypeError("PlaceOrderRequest.trigger tpsl cannot be null.");
        }
        return new PlaceOrderRequest(
                instrumentType,
                coin,
                side,
                size,
                limitPx,
                new OrderType(new TriggerOrderType(triggerPx, isMarketTrigger, tpsl)),
                reduceOnly,
                null
        );
    }

    /**
     * Attach a client order id.
     */
    public PlaceOrderRequest withCloid(Cloid cloid) {
        return new PlaceOrderRequest(instrumentType, coin, side, size, limitPx, orderType, reduceOnly, cloid);
    }

    /**
     * Change the reduce-only flag.
     */
    public PlaceOrderRequest withReduceOnly(boolean reduceOnly) {
        return new PlaceOrderRequest(instrumentType, coin, side, size, limitPx, orderType, reduceOnly, cloid);
    }

    /**
     * Change order size.
     */
    public PlaceOrderRequest withSize(String size) {
        return new PlaceOrderRequest(instrumentType, coin, side, size, limitPx, orderType, reduceOnly, cloid);
    }

    /**
     * Change limit price.
     */
    public PlaceOrderRequest withLimitPx(String limitPx) {
        return new PlaceOrderRequest(instrumentType, coin, side, size, limitPx, orderType, reduceOnly, cloid);
    }

    /**
     * Change protocol order type.
     */
    public PlaceOrderRequest withOrderType(OrderType orderType) {
        return new PlaceOrderRequest(instrumentType, coin, side, size, limitPx, orderType, reduceOnly, cloid);
    }

    /**
     * @return wire-compatible buy/sell flag
     */
    public boolean isBuy() {
        return side.isBuy();
    }
}
