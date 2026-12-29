package io.github.hyperliquid.sdk.model.info;

import java.util.List;

/**
 * A user's active asset data ({@code activeAssetData} endpoint).
 */
public class ActiveAssetDataResponse {

    private String user;
    private String coin;
    private Leverage leverage;
    private List<String> maxTradeSzs;
    private List<String> availableToTrade;
    private String markPx;

    public String getUser() {
        return user;
    }

    public void setUser(String user) {
        this.user = user;
    }

    public String getCoin() {
        return coin;
    }

    public void setCoin(String coin) {
        this.coin = coin;
    }

    public Leverage getLeverage() {
        return leverage;
    }

    public void setLeverage(Leverage leverage) {
        this.leverage = leverage;
    }

    public List<String> getMaxTradeSzs() {
        return maxTradeSzs;
    }

    public void setMaxTradeSzs(List<String> maxTradeSzs) {
        this.maxTradeSzs = maxTradeSzs;
    }

    public List<String> getAvailableToTrade() {
        return availableToTrade;
    }

    public void setAvailableToTrade(List<String> availableToTrade) {
        this.availableToTrade = availableToTrade;
    }

    public String getMarkPx() {
        return markPx;
    }

    public void setMarkPx(String markPx) {
        this.markPx = markPx;
    }

    @Override
    public String toString() {
        return "ActiveAssetDataResponse{user='" + user + "', coin='" + coin + "', leverage=" + leverage
                + ", maxTradeSzs=" + maxTradeSzs + ", availableToTrade=" + availableToTrade
                + ", markPx='" + markPx + "'}";
    }

    /**
     * Leverage configuration of the active asset.
     */
    public static class Leverage {
        private String type;
        private Integer value;
        private String rawUsd;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public Integer getValue() {
            return value;
        }

        public void setValue(Integer value) {
            this.value = value;
        }

        public String getRawUsd() {
            return rawUsd;
        }

        public void setRawUsd(String rawUsd) {
            this.rawUsd = rawUsd;
        }

        @Override
        public String toString() {
            return "Leverage{type='" + type + "', value=" + value + ", rawUsd='" + rawUsd + "'}";
        }
    }
}
