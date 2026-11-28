package io.github.hyperliquid.sdk.model.info;

/**
 * A single staking delegation entry ({@code delegations} endpoint).
 */
public class Delegation {

    /**
     * Validator address the stake is delegated to.
     */
    private String validator;

    /**
     * Delegated amount (string).
     */
    private String amount;

    /**
     * Unix timestamp (milliseconds) until which the delegation is locked.
     */
    private Long lockedUntilTimestamp;

    public String getValidator() {
        return validator;
    }

    public void setValidator(String validator) {
        this.validator = validator;
    }

    public String getAmount() {
        return amount;
    }

    public void setAmount(String amount) {
        this.amount = amount;
    }

    public Long getLockedUntilTimestamp() {
        return lockedUntilTimestamp;
    }

    public void setLockedUntilTimestamp(Long lockedUntilTimestamp) {
        this.lockedUntilTimestamp = lockedUntilTimestamp;
    }

    @Override
    public String toString() {
        return "Delegation{validator='" + validator + "', amount='" + amount
                + "', lockedUntilTimestamp=" + lockedUntilTimestamp + '}';
    }
}
