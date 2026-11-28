package io.github.hyperliquid.sdk.model.info;

import java.util.Map;

/**
 * One non-funding ledger update entry ({@code userNonFundingLedgerUpdates}
 * endpoint) — deposits, withdrawals, transfers, liquidations, etc.
 */
public class LedgerUpdate {

    /**
     * Unix timestamp (milliseconds).
     */
    private Long time;

    /**
     * Transaction hash.
     */
    private String hash;

    /**
     * Update delta details (type-specific fields).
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
        return "LedgerUpdate{time=" + time + ", hash='" + hash + "', delta=" + delta + '}';
    }
}
