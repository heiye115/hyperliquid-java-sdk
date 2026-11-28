package io.github.hyperliquid.sdk.model.info;

import java.util.Map;

/**
 * One entry of the delegator history ({@code delegatorHistory} endpoint) —
 * a delegation/undelegation event with its delta details.
 */
public class DelegatorHistoryEntry {

    /**
     * Unix timestamp (milliseconds).
     */
    private Long time;

    /**
     * Transaction hash.
     */
    private String hash;

    /**
     * Event delta details (delegation/undelegation amounts etc.).
     */
    private Map<String, Object> delta;

    public Long getTime() {
        return time;
    }

    public void setTime(Long time) {
        this.time = time;
    }

    public String getHash() {
        return hash;
    }

    public void setHash(String hash) {
        this.hash = hash;
    }

    public Map<String, Object> getDelta() {
        return delta;
    }

    public void setDelta(Map<String, Object> delta) {
        this.delta = delta;
    }

    @Override
    public String toString() {
        return "DelegatorHistoryEntry{time=" + time + ", hash='" + hash + "', delta=" + delta + '}';
    }
}
