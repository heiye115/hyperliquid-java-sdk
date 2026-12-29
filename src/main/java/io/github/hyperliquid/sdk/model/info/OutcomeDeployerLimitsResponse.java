package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Deployer limits for a venue ({@code outcomeDeployerLimits} endpoint).
 */
public class OutcomeDeployerLimitsResponse {

    @JsonProperty("nDailyOutcomesRemaining")
    private Integer nDailyOutcomesRemaining;

    @JsonProperty("nActiveOutcomesRemaining")
    private Integer nActiveOutcomesRemaining;

    public Integer getNDailyOutcomesRemaining() {
        return nDailyOutcomesRemaining;
    }

    public void setNDailyOutcomesRemaining(Integer nDailyOutcomesRemaining) {
        this.nDailyOutcomesRemaining = nDailyOutcomesRemaining;
    }

    public Integer getNActiveOutcomesRemaining() {
        return nActiveOutcomesRemaining;
    }

    public void setNActiveOutcomesRemaining(Integer nActiveOutcomesRemaining) {
        this.nActiveOutcomesRemaining = nActiveOutcomesRemaining;
    }

    @Override
    public String toString() {
        return "OutcomeDeployerLimitsResponse{nDailyOutcomesRemaining=" + nDailyOutcomesRemaining
                + ", nActiveOutcomesRemaining=" + nActiveOutcomesRemaining + '}';
    }
}
