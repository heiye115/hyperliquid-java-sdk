package io.github.hyperliquid.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Clearinghouse state across all DEXs for a user.
 */
public class AllDexsClearinghouseStateSubscription extends Subscription {

    @JsonProperty("type")
    private final String type = "allDexsClearinghouseState";

    @JsonProperty("user")
    private final String user;

    public AllDexsClearinghouseStateSubscription(String user) {
        this.user = user;
    }

    public static AllDexsClearinghouseStateSubscription of(String user) {
        return new AllDexsClearinghouseStateSubscription(user);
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
