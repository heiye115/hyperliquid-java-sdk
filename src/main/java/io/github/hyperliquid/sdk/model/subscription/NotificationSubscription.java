package io.github.hyperliquid.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Notification subscription.
 * <p>
 * Messages are {@code {"channel":"notification","data":{"notification":"..."}}}
 * and do not carry the user address, so this subscription uses a dedicated
 * per-user connection.
 * </p>
 */
public class NotificationSubscription extends Subscription {

    @JsonProperty("type")
    private final String type = "notification";

    @JsonProperty("user")
    private final String user;

    public NotificationSubscription(String user) {
        this.user = user;
    }

    public static NotificationSubscription of(String user) {
        return new NotificationSubscription(user);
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
