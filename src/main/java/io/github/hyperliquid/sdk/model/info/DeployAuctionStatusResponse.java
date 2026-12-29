package io.github.hyperliquid.sdk.model.info;

/**
 * Gas auction status of a deploy ({@code perpDeployAuctionStatus} endpoint).
 */
public class DeployAuctionStatusResponse {

    /**
     * Auction start time (Unix seconds).
     */
    private Long startTimeSeconds;

    /**
     * Auction duration (seconds).
     */
    private Long durationSeconds;

    /**
     * Starting gas (string).
     */
    private String startGas;

    /**
     * Current gas (string).
     */
    private String currentGas;

    /**
     * Ending gas (string).
     */
    private String endGas;

    public Long getStartTimeSeconds() {
        return startTimeSeconds;
    }

    public void setStartTimeSeconds(Long startTimeSeconds) {
        this.startTimeSeconds = startTimeSeconds;
    }

    public Long getDurationSeconds() {
        return durationSeconds;
    }

    public void setDurationSeconds(Long durationSeconds) {
        this.durationSeconds = durationSeconds;
    }

    public String getStartGas() {
        return startGas;
    }

    public void setStartGas(String startGas) {
        this.startGas = startGas;
    }

    public String getCurrentGas() {
        return currentGas;
    }

    public void setCurrentGas(String currentGas) {
        this.currentGas = currentGas;
    }

    public String getEndGas() {
        return endGas;
    }

    public void setEndGas(String endGas) {
        this.endGas = endGas;
    }

    @Override
    public String toString() {
        return "DeployAuctionStatusResponse{startTimeSeconds=" + startTimeSeconds + ", durationSeconds=" + durationSeconds
                + ", startGas='" + startGas + "', currentGas='" + currentGas + "', endGas='" + endGas + "'}";
    }
}
