package io.github.hyperliquid.sdk.model.info;

import java.util.Objects;

/**
 * Sub-account entry ({@code subAccounts} endpoint).
 */
public class SubAccount {

    /**
     * Sub-account name.
     */
    private String name;

    /**
     * Sub-account user address (0x prefix).
     */
    private String subAccountUser;

    /**
     * Perp clearinghouse state of the sub-account.
     */
    private ClearinghouseStateResponse clearinghouseState;

    /**
     * Spot clearinghouse state of the sub-account.
     */
    private SpotClearinghouseStateResponse spotState;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSubAccountUser() {
        return subAccountUser;
    }

    public void setSubAccountUser(String subAccountUser) {
        this.subAccountUser = subAccountUser;
    }

    public ClearinghouseStateResponse getClearinghouseState() {
        return clearinghouseState;
    }

    public void setClearinghouseState(ClearinghouseStateResponse clearinghouseState) {
        this.clearinghouseState = clearinghouseState;
    }

    public SpotClearinghouseStateResponse getSpotState() {
        return spotState;
    }

    public void setSpotState(SpotClearinghouseStateResponse spotState) {
        this.spotState = spotState;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SubAccount that)) {
            return false;
        }
        return Objects.equals(name, that.name)
                && Objects.equals(subAccountUser, that.subAccountUser)
                && Objects.equals(clearinghouseState, that.clearinghouseState)
                && Objects.equals(spotState, that.spotState);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, subAccountUser, clearinghouseState, spotState);
    }

    @Override
    public String toString() {
        return "SubAccount{name='" + name + "', subAccountUser='" + subAccountUser
                + "', clearinghouseState=" + clearinghouseState + ", spotState=" + spotState + '}';
    }
}
