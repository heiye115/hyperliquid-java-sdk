package io.github.hyperliquid.sdk.model.order;

import tools.jackson.databind.JsonNode;
import io.github.hyperliquid.sdk.error.HypeError;

import java.util.Set;

/**
 * Response model for {@link io.github.hyperliquid.sdk.apis.Exchange#modifyOrder(ModifyOrderRequest)} and
 * {@link io.github.hyperliquid.sdk.apis.Exchange#modifyOrders(java.util.List)}.
 */
public class ModifyOrderResponse {

    /**
     * Top-level status string from the exchange (e.g. {@code "ok"} or {@code "err"}).
     */
    private String status;

    /**
     * Raw JSON payload returned by the API for the modify operation.
     */
    private JsonNode response;

    /**
     * @return Status field from the exchange response
     */
    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * @return Parsed JSON body of the response
     */
    public JsonNode getResponse() {
        return response;
    }

    public void setResponse(JsonNode response) {
        this.response = response;
    }

    /**
     * @return true when the action succeeded and every batch entry was accepted
     */
    public boolean isSuccess() {
        if (!"ok".equalsIgnoreCase(status) || response == null || response.isNull()) {
            return false;
        }
        if ("default".equals(response.path("type").asString())) {
            return true;
        }
        JsonNode statuses = response.path("data").path("statuses");
        if (!statuses.isArray() || statuses.isEmpty()) {
            return false;
        }
        for (JsonNode item : statuses) {
            if (isErrorStatus(item)) {
                return false;
            }
        }
        return true;
    }

    /**
     * @return first batch-entry error, or null when successful
     */
    public String getFirstError() {
        if (response == null || response.isNull()) {
            return null;
        }
        JsonNode statuses = response.path("data").path("statuses");
        if (!statuses.isArray()) {
            return null;
        }
        for (JsonNode item : statuses) {
            if (!isErrorStatus(item)) {
                continue;
            }
            JsonNode error = item.get("error");
            if (error != null && !error.isNull()) {
                return error.asString();
            }
            if (item.isTextual()) {
                return item.asString();
            }
        }
        return null;
    }

    /**
     * Throws when the top-level action or any batch entry failed.
     */
    public void requireSuccess() {
        if (!"ok".equalsIgnoreCase(status)) {
            throw new HypeError("Exchange returned modify status " + status
                    + (getFirstError() == null ? "" : ": " + getFirstError()));
        }
        String error = getFirstError();
        if (error != null) {
            throw new HypeError("Modify rejected: " + error);
        }
        if (response == null || response.isNull()
                || (!"default".equals(response.path("type").asString())
                    && response.path("data").path("statuses").isEmpty())) {
            throw new HypeError("Exchange returned no modify status.");
        }
    }

    private static boolean isErrorStatus(JsonNode item) {
        if (item == null || item.isNull()) {
            return true;
        }
        if (item.has("error") && !item.get("error").isNull()) {
            return true;
        }
        if (item.isTextual()) {
            return !ACCEPTED_STATUSES.contains(item.asString());
        }
        return !item.has("resting") && !item.has("filled");
    }

    private static final Set<String> ACCEPTED_STATUSES = Set.of(
            "success", "waitingForTrigger", "waitingForFill"
    );

    @Override
    public String toString() {
        return "ModifyOrderResponse{" +
                "status='" + status + '\'' +
                ", response=" + response +
                '}';
    }
}
