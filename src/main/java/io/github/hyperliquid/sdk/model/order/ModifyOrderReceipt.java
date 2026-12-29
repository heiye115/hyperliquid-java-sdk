package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.model.info.OrderStatusResponse;

import java.util.Locale;

/**
 * Result of a modify operation with tracking metadata for the replacement order.
 *
 * @param oldOid            oid supplied to the modify action
 * @param cloid             Cloid attached to the replacement order
 * @param exchangeResponse  raw typed response from {@code /exchange}
 * @param status            tracked lifecycle of the replacement order
 * @param orderStatus       latest {@code orderStatusByCloid} response, or null before first observation
 * @param timedOut          true when polling ended before the replacement order was observed
 * @param attempts          number of order-status polls performed
 * @param lastError         last transient polling error, or null
 */
public record ModifyOrderReceipt(
        Long oldOid,
        Cloid cloid,
        ModifyOrderResponse exchangeResponse,
        ModifyOrderTrackingStatus status,
        OrderStatusResponse orderStatus,
        boolean timedOut,
        int attempts,
        String lastError
) {

    /**
     * @return true when the replacement order was observed via its Cloid
     */
    public boolean isTracked() {
        return status == ModifyOrderTrackingStatus.OPEN
                || status == ModifyOrderTrackingStatus.FILLED
                || status == ModifyOrderTrackingStatus.CANCELED;
    }

    /**
     * @return the replacement order detail from the latest order-status query, or null
     */
    public OrderStatusResponse.PlaceOrderResponse.OrderDetail orderDetail() {
        return orderStatus == null || orderStatus.getOrder() == null
                ? null : orderStatus.getOrder().getOrder();
    }

    /**
     * @return server order state (open/filled/canceled), or null
     */
    public String serverOrderStatus() {
        return orderStatus == null || orderStatus.getOrder() == null
                ? null : orderStatus.getOrder().getStatus();
    }

    /**
     * @return replacement exchange order ID, or null before it has been observed
     */
    public Long replacementOid() {
        return orderDetail() == null ? null : orderDetail().getOid();
    }

    /**
     * Map an order-status response to a tracking state.
     *
     * @param orderStatus latest response
     * @return mapped state; {@code PENDING} when the response has no detail yet
     */
    public static ModifyOrderTrackingStatus fromOrderStatus(OrderStatusResponse orderStatus) {
        if (orderStatus == null
                || orderStatus.getOrder() == null
                || orderStatus.getOrder().getStatus() == null
                || orderStatus.getOrder().getStatus().isBlank()) {
            return ModifyOrderTrackingStatus.PENDING;
        }
        String server = orderStatus.getOrder().getStatus().toLowerCase(Locale.ROOT).trim();
        return switch (server) {
            case "open", "resting" -> ModifyOrderTrackingStatus.OPEN;
            case "filled" -> ModifyOrderTrackingStatus.FILLED;
            case "canceled", "cancelled" -> ModifyOrderTrackingStatus.CANCELED;
            default -> ModifyOrderTrackingStatus.UNKNOWN;
        };
    }
}
