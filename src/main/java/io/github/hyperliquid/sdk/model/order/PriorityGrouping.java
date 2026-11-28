package io.github.hyperliquid.sdk.model.order;

import java.util.Map;

/**
 * Priority grouping for bulk orders.
 * <p>
 * Wire format: {@code {"p": <priorityBidId>}}. Used together with
 * {@link io.github.hyperliquid.sdk.apis.Exchange#gossipPriorityBid} to place orders
 * carrying a gossip priority fee, mirroring the Python SDK's
 * {@code grouping={"p": 12345}}.
 * </p>
 */
public class PriorityGrouping {

    /**
     * Gossip priority bid ID the order group pays for.
     */
    private final int p;

    /**
     * @param p Gossip priority bid ID
     */
    public PriorityGrouping(int p) {
        this.p = p;
    }

    /**
     * @return Gossip priority bid ID
     */
    public int getP() {
        return p;
    }

    /**
     * @return Wire representation sent in the {@code grouping} field
     */
    public Map<String, Object> toWireMap() {
        return Map.of("p", p);
    }
}
