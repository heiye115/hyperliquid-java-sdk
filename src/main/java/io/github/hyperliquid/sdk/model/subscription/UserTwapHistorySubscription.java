package io.github.hyperliquid.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * User TWAP history subscription.
 */
public class UserTwapHistorySubscription extends Subscription {

    @JsonProperty("type")
    private final String type = "userTwapHistory";

    @JsonProperty("user")
    private final String user;

    public UserTwapHistorySubscription(String user) {
        this.user = user;
    }

    public static UserTwapHistorySubscription of(String user) {
        return new UserTwapHistorySubscription(user);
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
