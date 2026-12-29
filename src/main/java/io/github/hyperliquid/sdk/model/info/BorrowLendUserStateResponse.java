package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Borrow/lend state of a user ({@code borrowLendUserState} endpoint).
 */
public class BorrowLendUserStateResponse {

    /**
     * Per-token borrow/supply state, serialized as {@code [tokenId, state]} array tuples.
     */
    private List<TokenStateEntry> tokenToState;

    /**
     * Account health (e.g. "healthy").
     */
    private String health;

    /**
     * Health factor (null when the account is healthy).
     */
    private String healthFactor;

    public List<TokenStateEntry> getTokenToState() {
        return tokenToState;
    }

    public void setTokenToState(List<TokenStateEntry> tokenToState) {
        this.tokenToState = tokenToState;
    }

    public String getHealth() {
        return health;
    }

    public void setHealth(String health) {
        this.health = health;
    }

    public String getHealthFactor() {
        return healthFactor;
    }

    public void setHealthFactor(String healthFactor) {
        this.healthFactor = healthFactor;
    }

    @Override
    public String toString() {
        return "BorrowLendUserStateResponse{tokenToState=" + tokenToState + ", health='" + health
                + "', healthFactor='" + healthFactor + "'}";
    }

    /**
     * One {@code [tokenId, state]} tuple.
     */
    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    public static class TokenStateEntry {

        /**
         * Index 0: token index.
         */
        @JsonProperty(index = 0)
        private int token;

        /**
         * Index 1: borrow/supply state of the token.
         */
        @JsonProperty(index = 1)
        private TokenState state;

        public int getToken() {
            return token;
        }

        public void setToken(int token) {
            this.token = token;
        }

        public TokenState getState() {
            return state;
        }

        public void setState(TokenState state) {
            this.state = state;
        }

        @Override
        public String toString() {
            return "TokenStateEntry{token=" + token + ", state=" + state + '}';
        }
    }

    /**
     * Borrow/supply state of a single token.
     */
    public static class TokenState {

        /**
         * Borrowed amount.
         */
        private AmountState borrow;

        /**
         * Supplied amount.
         */
        private AmountState supply;

        public AmountState getBorrow() {
            return borrow;
        }

        public void setBorrow(AmountState borrow) {
            this.borrow = borrow;
        }

        public AmountState getSupply() {
            return supply;
        }

        public void setSupply(AmountState supply) {
            this.supply = supply;
        }

        @Override
        public String toString() {
            return "TokenState{borrow=" + borrow + ", supply=" + supply + '}';
        }
    }

    /**
     * Amount in basis and value terms.
     */
    public static class AmountState {

        /**
         * Amount at entry basis.
         */
        private String basis;

        /**
         * Current value.
         */
        private String value;

        public String getBasis() {
            return basis;
        }

        public void setBasis(String basis) {
            this.basis = basis;
        }

        public String getValue() {
            return value;
        }

        public void setValue(String value) {
            this.value = value;
        }

        @Override
        public String toString() {
            return "AmountState{basis='" + basis + "', value='" + value + "'}";
        }
    }
}
