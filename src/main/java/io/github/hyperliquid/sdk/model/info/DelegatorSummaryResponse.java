package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Staking summary of a user ({@code delegatorSummary} endpoint).
 */
public class DelegatorSummaryResponse {

    /**
     * Currently delegated amount (string).
     */
    private String delegated;

    /**
     * Currently undelegated amount (string).
     */
    private String undelegated;

    /**
     * Total pending withdrawal amount (string).
     */
    private String totalPendingWithdrawal;

    /**
     * Number of pending withdrawals.
     */
    @JsonProperty("nPendingWithdrawals")
    private Integer nPendingWithdrawals;

    public String getDelegated() {
        return delegated;
    }

    public void setDelegated(String delegated) {
        this.delegated = delegated;
    }

    public String getUndelegated() {
        return undelegated;
    }

    public void setUndelegated(String undelegated) {
        this.undelegated = undelegated;
    }

    public String getTotalPendingWithdrawal() {
        return totalPendingWithdrawal;
    }

    public void setTotalPendingWithdrawal(String totalPendingWithdrawal) {
        this.totalPendingWithdrawal = totalPendingWithdrawal;
    }

    public Integer getNPendingWithdrawals() {
        return nPendingWithdrawals;
    }

    public void setNPendingWithdrawals(Integer nPendingWithdrawals) {
        this.nPendingWithdrawals = nPendingWithdrawals;
    }

    @Override
    public String toString() {
        return "DelegatorSummaryResponse{delegated='" + delegated + "', undelegated='" + undelegated
                + "', totalPendingWithdrawal='" + totalPendingWithdrawal
                + "', nPendingWithdrawals=" + nPendingWithdrawals + '}';
    }
}
