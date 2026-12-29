package io.github.hyperliquid.sdk.model.order;

import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import io.github.hyperliquid.sdk.error.HypeError;

/**
 * Represents a bulk order response.
 */
public class BulkPlaceOrderResponse {

    /**
     * The status of the bulk order. (ok)
     */
    private String status;

    /**
     * The response of the bulk order.
     */
    private Response response;

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Response getResponse() {
        return response;
    }

    /**
     * Returns whether the batch action succeeded and no returned status contains
     * an error.
     * <p>
     * Hyperliquid returns HTTP 200 for batch actions even when one or more
     * child orders are rejected.
     * </p>
     *
     * @return true when top-level status is ok and every child status is successful
     */
    public boolean isSuccess() {
        if (!"ok".equalsIgnoreCase(status)) {
            return false;
        }
        List<JsonNode> statuses = statuses();
        if (statuses.isEmpty()) {
            return false;
        }
        return statuses.stream().noneMatch(BulkPlaceOrderResponse::isErrorStatus);
    }

    /**
     * Returns the first child-order error, if present.
     *
     * @return error text, or null when all child statuses succeeded
     */
    public String getFirstError() {
        for (JsonNode item : statuses()) {
            if (isErrorStatus(item)) {
                JsonNode error = item.get("error");
                if (error != null && !error.isNull()) {
                    return error.asString();
                }
                if (item.isTextual() && !"success".equalsIgnoreCase(item.asString())) {
                    return item.asString();
                }
            }
        }
        return null;
    }

    /**
     * Throws when the batch action or any child order failed.
     *
     * @throws HypeError when the batch action is missing, rejected, or a child
     *                   status contains an error
     */
    public void requireSuccess() {
        if (!"ok".equalsIgnoreCase(status)) {
            String error = getFirstError();
            throw new HypeError("Exchange returned bulk order status " + status
                    + (error == null ? "" : ": " + error));
        }
        String error = getFirstError();
        if (error != null) {
            throw new HypeError("Bulk order rejected: " + error);
        }
        if (statuses().isEmpty()) {
            throw new HypeError("Exchange returned no bulk order statuses.");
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
        return !item.has("resting") && !item.has("filled") && !item.has("waiting");
    }

    private static final Set<String> ACCEPTED_STATUSES = Set.of(
            "waitingForTrigger", "waitingForFill"
    );

    private List<JsonNode> statuses() {
        if (response == null || response.getData() == null || response.getData().getStatuses() == null) {
            return new ArrayList<>();
        }
        return response.getData().getStatuses();
    }

    public void setResponse(Response response) {
        this.response = response;
    }

    public static class Response {

        private String type;

        private Data data;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public Data getData() {
            return data;
        }

        public void setData(Data data) {
            this.data = data;
        }

        public static class Data {
            /**
             * The statuses of the orders.
             */
            private List<JsonNode> statuses;

            public List<JsonNode> getStatuses() {
                return statuses;
            }

            public void setStatuses(List<JsonNode> statuses) {
                this.statuses = statuses;
            }

            @Override
            public String toString() {
                return "Data{" +
                        "statuses=" + statuses +
                        '}';
            }
        }

        @Override
        public String toString() {
            return "Response{" +
                    "type='" + type + '\'' +
                    ", data=" + data +
                    '}';
        }
    }

    @Override
    public String toString() {
        return "BulkPlaceOrderResponse{" +
                "status='" + status + '\'' +
                ", response=" + response +
                '}';
    }
}
