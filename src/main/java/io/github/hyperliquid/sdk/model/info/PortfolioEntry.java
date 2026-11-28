package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * One portfolio entry ({@code portfolio} endpoint), serialized as an
 * {@code [period, data]} array tuple by the API.
 */
@JsonFormat(shape = JsonFormat.Shape.ARRAY)
public class PortfolioEntry {

    /**
     * Index 0: time period label.
     */
    @JsonProperty(index = 0)
    private String period;

    /**
     * Index 1: portfolio data for the period.
     */
    @JsonProperty(index = 1)
    private PortfolioData data;

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public PortfolioData getData() {
        return data;
    }

    public void setData(PortfolioData data) {
        this.data = data;
    }

    @Override
    public String toString() {
        return "PortfolioEntry{period='" + period + "', data=" + data + '}';
    }

    /**
     * Portfolio data of a single period.
     */
    public static class PortfolioData {

        /**
         * Account value history, {@code [timestamp, value]} tuples.
         */
        private List<List<Object>> accountValueHistory;

        /**
         * PnL history, {@code [timestamp, pnl]} tuples.
         */
        private List<List<Object>> pnlHistory;

        /**
         * Volume (string).
         */
        private String vlm;

        public List<List<Object>> getAccountValueHistory() {
            return accountValueHistory;
        }

        public void setAccountValueHistory(List<List<Object>> accountValueHistory) {
            this.accountValueHistory = accountValueHistory;
        }

        public List<List<Object>> getPnlHistory() {
            return pnlHistory;
        }

        public void setPnlHistory(List<List<Object>> pnlHistory) {
            this.pnlHistory = pnlHistory;
        }

        public String getVlm() {
            return vlm;
        }

        public void setVlm(String vlm) {
            this.vlm = vlm;
        }

        @Override
        public String toString() {
            return "PortfolioData{accountValueHistory=" + accountValueHistory + ", pnlHistory=" + pnlHistory
                    + ", vlm='" + vlm + "'}";
        }
    }
}
