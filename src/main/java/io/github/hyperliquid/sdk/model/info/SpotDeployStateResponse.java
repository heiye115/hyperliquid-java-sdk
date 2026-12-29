package io.github.hyperliquid.sdk.model.info;

import java.util.List;

/**
 * Spot token deploy state and gas auction information
 * ({@code spotDeployState} endpoint).
 */
public class SpotDeployStateResponse {

    /**
     * Per-token deploy states.
     */
    private List<TokenDeployState> states;

    /**
     * Gas auction status.
     */
    private DeployAuctionStatusResponse gasAuction;

    public List<TokenDeployState> getStates() {
        return states;
    }

    public void setStates(List<TokenDeployState> states) {
        this.states = states;
    }

    public DeployAuctionStatusResponse getGasAuction() {
        return gasAuction;
    }

    public void setGasAuction(DeployAuctionStatusResponse gasAuction) {
        this.gasAuction = gasAuction;
    }

    @Override
    public String toString() {
        return "SpotDeployStateResponse{states=" + states + ", gasAuction=" + gasAuction + '}';
    }

    /**
     * Deploy state of a single token.
     */
    public static class TokenDeployState {

        /**
         * Token ID.
         */
        private Integer token;

        /**
         * Token spec.
         */
        private TokenSpec spec;

        /**
         * Full token name.
         */
        private String fullName;

        /**
         * Spot market indexes registered for this token.
         */
        private List<Integer> spots;

        /**
         * Maximum supply (string).
         */
        private String maxSupply;

        /**
         * Hyperliquidity genesis balance (string).
         */
        private String hyperliquidityGenesisBalance;

        /**
         * Total genesis balance in wei (string).
         */
        private String totalGenesisBalanceWei;

        /**
         * Deployer trading fee share (string).
         */
        private String deployerTradingFeeShare;

        public Integer getToken() {
            return token;
        }

        public void setToken(Integer token) {
            this.token = token;
        }

        public TokenSpec getSpec() {
            return spec;
        }

        public void setSpec(TokenSpec spec) {
            this.spec = spec;
        }

        public String getFullName() {
            return fullName;
        }

        public void setFullName(String fullName) {
            this.fullName = fullName;
        }

        public List<Integer> getSpots() {
            return spots;
        }

        public void setSpots(List<Integer> spots) {
            this.spots = spots;
        }

        public String getMaxSupply() {
            return maxSupply;
        }

        public void setMaxSupply(String maxSupply) {
            this.maxSupply = maxSupply;
        }

        public String getHyperliquidityGenesisBalance() {
            return hyperliquidityGenesisBalance;
        }

        public void setHyperliquidityGenesisBalance(String hyperliquidityGenesisBalance) {
            this.hyperliquidityGenesisBalance = hyperliquidityGenesisBalance;
        }

        public String getTotalGenesisBalanceWei() {
            return totalGenesisBalanceWei;
        }

        public void setTotalGenesisBalanceWei(String totalGenesisBalanceWei) {
            this.totalGenesisBalanceWei = totalGenesisBalanceWei;
        }

        public String getDeployerTradingFeeShare() {
            return deployerTradingFeeShare;
        }

        public void setDeployerTradingFeeShare(String deployerTradingFeeShare) {
            this.deployerTradingFeeShare = deployerTradingFeeShare;
        }

        @Override
        public String toString() {
            return "TokenDeployState{token=" + token + ", spec=" + spec + ", fullName='" + fullName
                    + "', spots=" + spots + ", maxSupply='" + maxSupply
                    + "', hyperliquidityGenesisBalance='" + hyperliquidityGenesisBalance
                    + "', totalGenesisBalanceWei='" + totalGenesisBalanceWei
                    + "', deployerTradingFeeShare='" + deployerTradingFeeShare + "'}";
        }
    }

    /**
     * Spot token spec.
     */
    public static class TokenSpec {

        /**
         * Short token name.
         */
        private String name;

        /**
         * Size decimals.
         */
        private Integer szDecimals;

        /**
         * Wei decimals.
         */
        private Integer weiDecimals;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Integer getSzDecimals() {
            return szDecimals;
        }

        public void setSzDecimals(Integer szDecimals) {
            this.szDecimals = szDecimals;
        }

        public Integer getWeiDecimals() {
            return weiDecimals;
        }

        public void setWeiDecimals(Integer weiDecimals) {
            this.weiDecimals = weiDecimals;
        }

        @Override
        public String toString() {
            return "TokenSpec{name='" + name + "', szDecimals=" + szDecimals + ", weiDecimals=" + weiDecimals + '}';
        }
    }
}
