package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One user funding history entry ({@code userFunding} endpoint).
 */
public class UserFundingEntry {

    /**
     * Unix timestamp (milliseconds).
     */
    private Long time;

    /**
     * Transaction hash.
     */
    private String hash;

    /**
     * Funding delta details.
     */
    private FundingDelta delta;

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

    public FundingDelta getDelta() {
        return delta;
    }

    public void setDelta(FundingDelta delta) {
        this.delta = delta;
    }

    @Override
    public String toString() {
        return "UserFundingEntry{time=" + time + ", hash='" + hash + "', delta=" + delta + '}';
    }

    /**
     * Funding delta of a single entry.
     */
    public static class FundingDelta {

        /**
         * Delta type (e.g. {@code "funding"}).
         */
        private String type;

        /**
         * Coin the funding applies to.
         */
        private String coin;

        /**
         * Funding amount in USDC (string).
         */
        private String usdc;

        /**
         * Signed position size (string).
         */
        private String szi;

        /**
         * Funding rate (string).
         */
        private String fundingRate;

        /**
         * Number of funding samples.
         */
        @JsonProperty("nSamples")
        private Integer nSamples;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getCoin() {
            return coin;
        }

        public void setCoin(String coin) {
            this.coin = coin;
        }

        public String getUsdc() {
            return usdc;
        }

        public void setUsdc(String usdc) {
            this.usdc = usdc;
        }

        public String getSzi() {
            return szi;
        }

        public void setSzi(String szi) {
            this.szi = szi;
        }

        public String getFundingRate() {
            return fundingRate;
        }

        public void setFundingRate(String fundingRate) {
            this.fundingRate = fundingRate;
        }

        public Integer getNSamples() {
            return nSamples;
        }

        public void setNSamples(Integer nSamples) {
            this.nSamples = nSamples;
        }

        @Override
        public String toString() {
            return "FundingDelta{type='" + type + "', coin='" + coin + "', usdc='" + usdc + "', szi='" + szi
                    + "', fundingRate='" + fundingRate + "', nSamples=" + nSamples + '}';
        }
    }
}
