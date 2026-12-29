package io.github.hyperliquid.sdk.model.info;

/**
 * A user's authentication state ({@code userAuthState} endpoint).
 * <p>
 * Returns the keys that can sign actions in addition to the user's address.
 * {@code slhPubKey} is the SLH-DSA-SHA2-128s public key (32 bytes, hex), or
 * {@code null} when the user has not configured one.
 * </p>
 */
public class UserAuthStateResponse {

    private String slhPubKey;

    public String getSlhPubKey() {
        return slhPubKey;
    }

    public void setSlhPubKey(String slhPubKey) {
        this.slhPubKey = slhPubKey;
    }

    @Override
    public String toString() {
        return "SERAUTHSTATERESPONSE{slhPubKey='" + slhPubKey + "'}";
    }
}
