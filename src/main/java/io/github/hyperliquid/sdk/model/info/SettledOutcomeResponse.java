package io.github.hyperliquid.sdk.model.info;

/**
 * A settled outcome ({@code settledOutcome} endpoint).
 */
public class SettledOutcomeResponse {

    private OutcomeSpec spec;
    private String settleFraction;
    private String details;

    public OutcomeSpec getSpec() {
        return spec;
    }

    public void setSpec(OutcomeSpec spec) {
        this.spec = spec;
    }

    public String getSettleFraction() {
        return settleFraction;
    }

    public void setSettleFraction(String settleFraction) {
        this.settleFraction = settleFraction;
    }

    public String getDetails() {
        return details;
    }

    public void setDetails(String details) {
        this.details = details;
    }

    @Override
    public String toString() {
        return "SettledOutcomeResponse{spec=" + spec + ", settleFraction='" + settleFraction
                + "', details='" + details + "'}";
    }
}
