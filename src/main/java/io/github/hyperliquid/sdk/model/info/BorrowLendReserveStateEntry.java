package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One {@code [tokenId, reserveState]} tuple ({@code allBorrowLendReserveStates}
 * endpoint).
 */
@JsonFormat(shape = JsonFormat.Shape.ARRAY)
public class BorrowLendReserveStateEntry {

    /**
     * Index 0: token index.
     */
    @JsonProperty(index = 0)
    private int token;

    /**
     * Index 1: reserve state of the token.
     */
    @JsonProperty(index = 1)
    private BorrowLendReserveStateResponse state;

    public int getToken() {
        return token;
    }

    public void setToken(int token) {
        this.token = token;
    }

    public BorrowLendReserveStateResponse getState() {
        return state;
    }

    public void setState(BorrowLendReserveStateResponse state) {
        this.state = state;
    }

    @Override
    public String toString() {
        return "BorrowLendReserveStateEntry{token=" + token + ", state=" + state + '}';
    }
}
