package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.utils.HypeError;

import java.math.BigDecimal;

/**
 * Normalized view of an IOC market order response.
 * <p>
 * Hyperliquid expresses market orders as IOC limit orders. A request can be
 * partially filled or rejected, so callers must never assume that the requested
 * size was filled.
 * </p>
 *
 * @param requestedSz normalized size submitted to the exchange
 * @param filledSz    executed size, or {@code null} when not filled
 * @param avgPx       average execution price, or {@code null}
 * @param oid         exchange order id, when assigned
 * @param cloid       client order id, when assigned
 * @param error       exchange order-level error, or {@code null}
 * @param fullyFilled true when {@code filledSz} numerically equals {@code requestedSz}
 */
public record MarketOrderResult(
        String requestedSz,
        String filledSz,
        String avgPx,
        Long oid,
        String cloid,
        String error,
        boolean fullyFilled
) {

    /**
     * Create a normalized result from a raw order response.
     *
     * @param order       raw exchange response
     * @param requestedSz normalized size actually submitted
     * @return normalized market-order result
     * @throws HypeError if the request size or response size is not numeric
     */
    public static MarketOrderResult from(PlaceOrderResponse order, String requestedSz) {
        if (order == null) {
            throw new HypeError("PlaceOrderResponse response cannot be null.");
        }
        BigDecimal requested = parseSize("requestedSz", requestedSz);
        PlaceOrderResponse.Statuses status = firstStatus(order);
        if (status == null) {
            return new MarketOrderResult(requested.toPlainString(), null, null, null, null,
                    "Exchange returned no order status", false);
        }
        if (status.getError() != null && !status.getError().isBlank()) {
            return new MarketOrderResult(requested.toPlainString(), null, null, null, null,
                    status.getError(), false);
        }

        PlaceOrderResponse.Filled filled = status.getFilled();
        if (filled != null) {
            BigDecimal executed = parseSize("filled totalSz", filled.getTotalSz());
            return new MarketOrderResult(
                    requested.toPlainString(),
                    filled.getTotalSz(),
                    filled.getAvgPx(),
                    filled.getOid(),
                    filled.getCloid(),
                    null,
                    executed.compareTo(requested) == 0);
        }

        PlaceOrderResponse.Resting resting = status.getResting();
        if (resting != null) {
            return new MarketOrderResult(requested.toPlainString(), null, null,
                    resting.getOid(), resting.getCloid(), null, false);
        }

        return new MarketOrderResult(requested.toPlainString(), null, null, null, null,
                "Exchange returned neither a fill nor a resting order", false);
    }

    /**
     * @return true when an exchange order-level error is present
     */
    public boolean hasError() {
        return error != null && !error.isBlank();
    }

    private static PlaceOrderResponse.Statuses firstStatus(PlaceOrderResponse order) {
        PlaceOrderResponse.Response response = order.getResponse();
        if (response == null || response.getData() == null
                || response.getData().getStatuses() == null || response.getData().getStatuses().isEmpty()) {
            return null;
        }
        return response.getData().getStatuses().getFirst();
    }

    private static BigDecimal parseSize(String field, String value) {
        if (value == null || value.isBlank()) {
            throw new HypeError(field + " cannot be null or empty.");
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw new HypeError(field + " is not a valid number: " + value, e);
        }
    }
}
