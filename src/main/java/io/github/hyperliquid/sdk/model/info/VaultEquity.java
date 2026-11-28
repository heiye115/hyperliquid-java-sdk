package io.github.hyperliquid.sdk.model.info;

/**
 * One user vault equity entry ({@code userVaultEquities} endpoint).
 */
public class VaultEquity {

    /**
     * Vault address.
     */
    private String vaultAddress;

    /**
     * User equity in the vault (string).
     */
    private String equity;

    /**
     * Unix timestamp (milliseconds) until which the equity is locked.
     */
    private Long lockedUntilTimestamp;

    public String getVaultAddress() {
        return vaultAddress;
    }

    public void setVaultAddress(String vaultAddress) {
        this.vaultAddress = vaultAddress;
    }

    public String getEquity() {
        return equity;
    }

    public void setEquity(String equity) {
        this.equity = equity;
    }

    public Long getLockedUntilTimestamp() {
        return lockedUntilTimestamp;
    }

    public void setLockedUntilTimestamp(Long lockedUntilTimestamp) {
        this.lockedUntilTimestamp = lockedUntilTimestamp;
    }

    @Override
    public String toString() {
        return "VaultEquity{vaultAddress='" + vaultAddress + "', equity='" + equity
                + "', lockedUntilTimestamp=" + lockedUntilTimestamp + '}';
    }
}
