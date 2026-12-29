package io.github.hyperliquid.sdk.model.order;

import java.util.List;

/**
 * PlaceOrderResponse group, containing order list and grouping type information.
 * <p>
 * Used to automatically infer the grouping parameter of bulkOrders, simplifying API calls.
 * </p>
 */
public class OrderGroup {
    /**
     * PlaceOrderResponse list
     */
    private final List<PlaceOrderRequest> orders;

    /**
     * Grouping type
     */
    private final GroupingType groupingType;

    public OrderGroup(List<PlaceOrderRequest> orders, GroupingType groupingType) {
        this.orders = orders;
        this.groupingType = groupingType;
    }

    public List<PlaceOrderRequest> getOrders() {
        return orders;
    }

    public GroupingType getGroupingType() {
        return groupingType;
    }
}
