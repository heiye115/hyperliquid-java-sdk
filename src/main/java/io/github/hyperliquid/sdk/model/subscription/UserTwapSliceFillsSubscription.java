package io.github.hyperliquid.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * User TWAP slice fills subscription.
 */
public class UserTwapSliceFillsSubscription extends Subscription {

    @JsonProperty("type")
    private final String type = "userTwapSliceFills";

    @JsonProperty("user")
    private final String user;

    public UserTwapSliceFillsSubscription(String user) {
        this.user = user;
    }

    public static UserTwapSliceFillsSubscription of(String user) {
        return new UserTwapSliceFillsSubscription(user);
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
