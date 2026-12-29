package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Builder-deployed perp DEX limits ({@code perpDexLimits} endpoint).
 */
public class PerpDexLimitsResponse {

    private String totalOiCap;
    private String oiSzCapPerPerp;
    private String maxTransferNtl;
    private List<CoinToOiCap> coinToOiCap;

    public String getTotalOiCap() {
        return totalOiCap;
    }

    public void setTotalOiCap(String totalOiCap) {
        this.totalOiCap = totalOiCap;
    }

    public String getOiSzCapPerPerp() {
        return oiSzCapPerPerp;
    }

    public void setOiSzCapPerPerp(String oiSzCapPerPerp) {
        this.oiSzCapPerPerp = oiSzCapPerPerp;
    }

    public String getMaxTransferNtl() {
        return maxTransferNtl;
    }

    public void setMaxTransferNtl(String maxTransferNtl) {
        this.maxTransferNtl = maxTransferNtl;
    }

    public List<CoinToOiCap> getCoinToOiCap() {
        return coinToOiCap;
    }

    public void setCoinToOiCap(List<CoinToOiCap> coinToOiCap) {
        this.coinToOiCap = coinToOiCap;
    }

    @Override
    public String toString() {
        return "PerpDexLimitsResponse{totalOiCap='" + totalOiCap + "', oiSzCapPerPerp='" + oiSzCapPerPerp
                + "', maxTransferNtl='" + maxTransferNtl + "', coinToOiCap=" + coinToOiCap + '}';
    }

    /**
     * One {@code [coin, openInterestCap]} tuple.
     */
    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    public static class CoinToOiCap {
        @JsonProperty(index = 0)
        private String coin;
        @JsonProperty(index = 1)
        private String openInterestCap;

        public String getCoin() {
            return coin;
        }

        public void setCoin(String coin) {
            this.coin = coin;
        }

        public String getOpenInterestCap() {
            return openInterestCap;
        }

        public void setOpenInterestCap(String openInterestCap) {
            this.openInterestCap = openInterestCap;
        }

        @Override
        public String toString() {
            return "CoinToOiCap{coin='" + coin + "', openInterestCap='" + openInterestCap + "'}";
        }
    }
}
