package io.github.hyperliquid.sdk.model.info;

/**
 * One TWAP slice fill entry ({@code userTwapSliceFills} endpoint).
 */
public class TwapSliceFill {

    /**
     * The slice's fill details (same shape as a regular user fill).
     */
    private UserFill fill;

    /**
     * TWAP order ID the slice belongs to.
     */
    private Integer twapId;

    public UserFill getFill() {
        return fill;
    }

    public void setFill(UserFill fill) {
        this.fill = fill;
    }

    public Integer getTwapId() {
        return twapId;
    }

    public void setTwapId(Integer twapId) {
        this.twapId = twapId;
    }

    @Override
    public String toString() {
        return "TwapSliceFill{fill=" + fill + ", twapId=" + twapId + '}';
    }
}
