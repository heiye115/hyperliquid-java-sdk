package io.github.hyperliquid.sdk.model.info;

import java.util.List;

/**
 * Details of a spot token ({@code tokenDetails} endpoint).
 */
public class TokenDetailsResponse {

    private String name;
    private String maxSupply;
    private String totalSupply;
    private String circulatingSupply;
    private Integer szDecimals;
    private Integer weiDecimals;
    private String midPx;
    private String markPx;
    private String prevDayPx;
    private TokenGenesis genesis;
    private String deployer;
    private String deployGas;
    private String deployTime;
    private String seededUsdc;
    private List<List<Object>> nonCirculatingUserBalances;
    private String futureEmissions;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getMaxSupply() {
        return maxSupply;
    }

    public void setMaxSupply(String maxSupply) {
        this.maxSupply = maxSupply;
    }

    public String getTotalSupply() {
        return totalSupply;
    }

    public void setTotalSupply(String totalSupply) {
        this.totalSupply = totalSupply;
    }

    public String getCirculatingSupply() {
        return circulatingSupply;
    }

    public void setCirculatingSupply(String circulatingSupply) {
        this.circulatingSupply = circulatingSupply;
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

    public String getMidPx() {
        return midPx;
    }

    public void setMidPx(String midPx) {
        this.midPx = midPx;
    }

    public String getMarkPx() {
        return markPx;
    }

    public void setMarkPx(String markPx) {
        this.markPx = markPx;
    }

    public String getPrevDayPx() {
        return prevDayPx;
    }

    public void setPrevDayPx(String prevDayPx) {
        this.prevDayPx = prevDayPx;
    }

    public TokenGenesis getGenesis() {
        return genesis;
    }

    public void setGenesis(TokenGenesis genesis) {
        this.genesis = genesis;
    }

    public String getDeployer() {
        return deployer;
    }

    public void setDeployer(String deployer) {
        this.deployer = deployer;
    }

    public String getDeployGas() {
        return deployGas;
    }

    public void setDeployGas(String deployGas) {
        this.deployGas = deployGas;
    }

    public String getDeployTime() {
        return deployTime;
    }

    public void setDeployTime(String deployTime) {
        this.deployTime = deployTime;
    }

    public String getSeededUsdc() {
        return seededUsdc;
    }

    public void setSeededUsdc(String seededUsdc) {
        this.seededUsdc = seededUsdc;
    }

    public List<List<Object>> getNonCirculatingUserBalances() {
        return nonCirculatingUserBalances;
    }

    public void setNonCirculatingUserBalances(List<List<Object>> nonCirculatingUserBalances) {
        this.nonCirculatingUserBalances = nonCirculatingUserBalances;
    }

    public String getFutureEmissions() {
        return futureEmissions;
    }

    public void setFutureEmissions(String futureEmissions) {
        this.futureEmissions = futureEmissions;
    }

    @Override
    public String toString() {
        return "TokenDetailsResponse{name='" + name + "', maxSupply='" + maxSupply + "', totalSupply='" + totalSupply
                + "', circulatingSupply='" + circulatingSupply + "', szDecimals=" + szDecimals
                + ", weiDecimals=" + weiDecimals + ", midPx='" + midPx + "', markPx='" + markPx
                + "', prevDayPx='" + prevDayPx + "', genesis=" + genesis + ", deployer='" + deployer
                + "', deployGas='" + deployGas + "', deployTime='" + deployTime + "', seededUsdc='" + seededUsdc
                + "', nonCirculatingUserBalances=" + nonCirculatingUserBalances
                + ", futureEmissions='" + futureEmissions + "'}";
    }

    /**
     * Genesis allocation of a token.
     */
    public static class TokenGenesis {
        private List<List<Object>> userBalances;
        private List<List<Object>> existingTokenBalances;

        public List<List<Object>> getUserBalances() {
            return userBalances;
        }

        public void setUserBalances(List<List<Object>> userBalances) {
            this.userBalances = userBalances;
        }

        public List<List<Object>> getExistingTokenBalances() {
            return existingTokenBalances;
        }

        public void setExistingTokenBalances(List<List<Object>> existingTokenBalances) {
            this.existingTokenBalances = existingTokenBalances;
        }

        @Override
        public String toString() {
            return "TokenGenesis{userBalances=" + userBalances + ", existingTokenBalances="
                    + existingTokenBalances + '}';
        }
    }
}
