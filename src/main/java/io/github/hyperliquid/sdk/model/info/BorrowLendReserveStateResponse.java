package io.github.hyperliquid.sdk.model.info;

/**
 * Reserve state of a single borrow/lend token ({@code borrowLendReserveState}
 * endpoint).
 */
public class BorrowLendReserveStateResponse {

    /**
     * Current borrow yearly interest rate.
     */
    private String borrowYearlyRate;

    /**
     * Current supply yearly interest rate.
     */
    private String supplyYearlyRate;

    /**
     * Reserve balance.
     */
    private String balance;

    /**
     * Reserve utilization ratio.
     */
    private String utilization;

    /**
     * Oracle price of the token.
     */
    private String oraclePx;

    /**
     * Loan-to-value ratio.
     */
    private String ltv;

    /**
     * Total supplied amount.
     */
    private String totalSupplied;

    /**
     * Total borrowed amount.
     */
    private String totalBorrowed;

    public String getBorrowYearlyRate() {
        return borrowYearlyRate;
    }

    public void setBorrowYearlyRate(String borrowYearlyRate) {
        this.borrowYearlyRate = borrowYearlyRate;
    }

    public String getSupplyYearlyRate() {
        return supplyYearlyRate;
    }

    public void setSupplyYearlyRate(String supplyYearlyRate) {
        this.supplyYearlyRate = supplyYearlyRate;
    }

    public String getBalance() {
        return balance;
    }

    public void setBalance(String balance) {
        this.balance = balance;
    }

    public String getUtilization() {
        return utilization;
    }

    public void setUtilization(String utilization) {
        this.utilization = utilization;
    }

    public String getOraclePx() {
        return oraclePx;
    }

    public void setOraclePx(String oraclePx) {
        this.oraclePx = oraclePx;
    }

    public String getLtv() {
        return ltv;
    }

    public void setLtv(String ltv) {
        this.ltv = ltv;
    }

    public String getTotalSupplied() {
        return totalSupplied;
    }

    public void setTotalSupplied(String totalSupplied) {
        this.totalSupplied = totalSupplied;
    }

    public String getTotalBorrowed() {
        return totalBorrowed;
    }

    public void setTotalBorrowed(String totalBorrowed) {
        this.totalBorrowed = totalBorrowed;
    }

    @Override
    public String toString() {
        return "BorrowLendReserveStateResponse{borrowYearlyRate='" + borrowYearlyRate
                + "', supplyYearlyRate='" + supplyYearlyRate + "', balance='" + balance
                + "', utilization='" + utilization + "', oraclePx='" + oraclePx + "', ltv='" + ltv
                + "', totalSupplied='" + totalSupplied + "', totalBorrowed='" + totalBorrowed + "'}";
    }
}
