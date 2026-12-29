package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.utils.HypeError;

import java.util.List;
import java.util.Objects;

/**
 * Protocol-level bulk order action.
 *
 * @param orders           fully specified orders
 * @param grouping         official string grouping, or null for {@code na}
 * @param priorityGrouping optional gossip priority grouping; cannot be combined with {@code grouping}
 * @param builderFee       optional builder fee in tenths of basis points
 */
public record BulkPlaceOrderRequest(
        List<PlaceOrderRequest> orders,
        GroupingType grouping,
        PriorityGrouping priorityGrouping,
        BuilderFee builderFee
) {
    public BulkPlaceOrderRequest {
        if (orders == null || orders.isEmpty()) {
            throw new HypeError("BulkPlaceOrderRequest.orders cannot be null or empty.");
        }
        if (orders.stream().anyMatch(Objects::isNull)) {
            throw new HypeError("BulkPlaceOrderRequest.orders cannot contain null entries.");
        }
        orders = List.copyOf(orders);
        if (grouping != null && priorityGrouping != null) {
            throw new HypeError("BulkPlaceOrderRequest cannot set both grouping and priorityGrouping.");
        }
    }

    public static BulkPlaceOrderRequest of(List<PlaceOrderRequest> orders) {
        return new BulkPlaceOrderRequest(orders, null, null, null);
    }

    public static BulkPlaceOrderRequest of(List<PlaceOrderRequest> orders, GroupingType grouping) {
        return new BulkPlaceOrderRequest(orders, grouping, null, null);
    }

    public BulkPlaceOrderRequest withBuilderFee(BuilderFee builderFee) {
        return new BulkPlaceOrderRequest(orders, grouping, priorityGrouping, builderFee);
    }
}
