package io.github.hyperliquid.sdk.model.info;

/**
 * One staking reward record ({@code delegatorRewards} endpoint).
 */
public class DelegatorReward {

    /**
     * Unix timestamp (milliseconds).
     */
    private Long time;

    /**
     * Reward source description.
     */
    private String source;

    /**
     * Total reward amount (string).
     */
    private String totalAmount;

    public Long getTime() {
        return time;
    }

    public void setTime(Long time) {
        this.time = time;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(String totalAmount) {
        this.totalAmount = totalAmount;
    }

    @Override
    public String toString() {
        return "DelegatorReward{time=" + time + ", source='" + source + "', totalAmount='" + totalAmount + "'}";
    }
}
