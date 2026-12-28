package io.github.hyperliquid.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Outcome metadata updates subscription.
 */
public class OutcomeMetaUpdatesSubscription extends Subscription {

    @JsonProperty("type")
    private final String type = "outcomeMetaUpdates";

    public OutcomeMetaUpdatesSubscription() {
    }

    public static OutcomeMetaUpdatesSubscription of() {
        return new OutcomeMetaUpdatesSubscription();
    }

    @Override
    public String getType() {
        return type;
    }
}
