package io.github.hyperliquid.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * WebData3 subscription (aggregate frontend user state).
 */
public class WebData3Subscription extends Subscription {

    @JsonProperty("type")
    private final String type = "webData3";

    @JsonProperty("user")
    private final String user;

    public WebData3Subscription(String user) {
        this.user = user;
    }

    public static WebData3Subscription of(String user) {
        return new WebData3Subscription(user);
    }

    public String getUser() {
        return user;
    }

    @Override
    public String getType() {
        return type;
    }

    @Override
    public String toIdentifier() {
        return type + ":" + (user == null ? "" : user.toLowerCase());
    }
}
