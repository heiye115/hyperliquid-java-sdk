package io.github.hyperliquid.sdk.model.info;

/**
 * Status of the spot pair deploy Dutch auction ({@code spotPairDeployAuctionStatus} endpoint).
 */
public class SpotPairDeployAuctionStatusResponse {

    private Long startTimeSeconds;
    private Long durationSeconds;
    private String startGas;
    private String currentGas;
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
        return "SpotPairDeployAuctionStatusResponse{startTimeSeconds=" + startTimeSeconds
                + ", durationSeconds=" + durationSeconds + ", startGas='" + startGas
                + "', currentGas='" + currentGas + "', endGas='" + endGas + "'}";
    }
}
