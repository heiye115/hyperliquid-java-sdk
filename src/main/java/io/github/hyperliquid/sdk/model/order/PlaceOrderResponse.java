package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.error.HypeError;
import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * PlaceOrderResponse response encapsulation (contains resting/filled/error status)
 */
public class PlaceOrderResponse {

    /**
     * Top-level status (e.g., "ok"/"error")
     */
    private String status;

    /**
     * Response body, contains type and data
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
     * Returns whether every returned order status is successful.
     * <p>
     * An HTTP 200 response may still contain an order-level error, so callers
     * should not rely solely on {@link #getStatus()}.
     * </p>
     *
     * @return true when top-level status is ok and no nested order error exists
     */
    public boolean isSuccess() {
        if (!"ok".equalsIgnoreCase(status)) {
            return false;
        }
        List<Statuses> statuses = statuses();
        for (Statuses item : statuses) {
            if (item.getError() != null && !item.getError().isBlank()) {
                return false;
            }
            if (!isAcceptedStatus(item)) {
                return false;
            }
        }
        return !statuses.isEmpty();
    }

    private static boolean isAcceptedStatus(Statuses item) {
        if (item == null) {
            return false;
        }
        return item.getResting() != null
                || item.getFilled() != null
                || (item.getWaiting() != null
                    && ACCEPTED_WAITING_STATUSES.contains(item.getWaiting()));
    }

    private static final Set<String> ACCEPTED_WAITING_STATUSES = Set.of(
            "waitingForTrigger", "waitingForFill"
    );

    /**
     * Returns the first order-level error text, if present.
     *
     * @return nested exchange error text, or null when successful
     */
    public String getFirstError() {
        for (Statuses item : statuses()) {
            if (item.getError() != null && !item.getError().isBlank()) {
                return item.getError();
            }
        }
        return null;
    }

    /**
     * Throws if the exchange rejected this order at the order level.
     *
     * @throws HypeError when the response is missing, top-level status is not ok,
     *                   or a nested order status contains an error
     */
    public void requireSuccess() {
        if (!"ok".equalsIgnoreCase(status)) {
            throw new HypeError("Exchange returned order status " + status
                    + (getFirstError() == null ? "" : ": " + getFirstError()));
        }
        String error = getFirstError();
        if (error != null) {
            throw new HypeError("PlaceOrderResponse rejected: " + error);
        }
        if (statuses().isEmpty()) {
            throw new HypeError("Exchange returned no order status.");
        }
    }

    private List<Statuses> statuses() {
        if (response == null || response.getData() == null || response.getData().getStatuses() == null) {
            return new ArrayList<>();
        }
        return response.getData().getStatuses();
    }

    public void setResponse(Response response) {
        this.response = response;
    }

    @Override
    public String toString() {
        return "PlaceOrderResponse{" +
                "status='" + status + '\'' +
                ", response=" + response +
                '}';
    }

    public static class Resting {
        /**
         * Resting order ID
         */
        private long oid;

        /**
         * Client order ID
         */
        private String cloid;

        public long getOid() {
            return oid;
        }

        public void setOid(long oid) {
            this.oid = oid;
        }

        public String getCloid() {
            return cloid;
        }

        public void setCloid(String cloid) {
            this.cloid = cloid;
        }

        @Override
        public String toString() {
            return "Resting{" +
                    "oid=" + oid +
                    ", cloid='" + cloid + '\'' +
                    '}';
        }
    }

    public static class Statuses {
        /**
         * Unfilled resting order information
         */
        private Resting resting;
        /**
         * Filled order information
         */
        private Filled filled;
        /**
         * Accepted trigger order status (e.g. waitingForTrigger).
         */
        private String waiting;
        /**
         * Error description (if any)
         */
        private String error;

        /**
         * Creates a trigger-order status returned as a bare JSON string.
         */
        @JsonCreator
        public Statuses(String waiting) {
            this.waiting = waiting;
        }

        public Statuses() {
        }

        public Resting getResting() {
            return resting;
        }

        public void setResting(Resting resting) {
            this.resting = resting;
        }

        public Filled getFilled() {
            return filled;
        }

        public void setFilled(Filled filled) {
            this.filled = filled;
        }

        public String getWaiting() {
            return waiting;
        }

        public String getError() {
            return error;
        }

        public void setError(String error) {
            this.error = error;
        }

        @Override
        public String toString() {
            return "Statuses{" +
                    "resting=" + resting +
                    ", filled=" + filled +
                    ", error='" + error + '\'' +
                    '}';
        }
    }


    public static class Filled {
        /**
         * Total filled quantity (string)
         */
        private String totalSz;
        /**
         * Average filled price (string)
         */
        private String avgPx;
        /**
         * PlaceOrderResponse ID
         */
        private Long oid;
        /**
         * Client order ID
         */
        private String cloid;

        public String getTotalSz() {
            return totalSz;
        }

        public void setTotalSz(String totalSz) {
            this.totalSz = totalSz;
        }

        public String getAvgPx() {
            return avgPx;
        }

        public void setAvgPx(String avgPx) {
            this.avgPx = avgPx;
        }

        public Long getOid() {
            return oid;
        }

        public void setOid(Long oid) {
            this.oid = oid;
        }

        public String getCloid() {
            return cloid;
        }

        public void setCloid(String cloid) {
            this.cloid = cloid;
        }

        @Override
        public String toString() {
            return "Filled{" +
                    "totalSz='" + totalSz + '\'' +
                    ", avgPx='" + avgPx + '\'' +
                    ", oid=" + oid +
                    ", cloid='" + cloid + '\'' +
                    '}';
        }
    }

    public static class Data {
        /**
         * List of order statuses
         */
        private List<Statuses> statuses;

        public List<Statuses> getStatuses() {
            return statuses;
        }

        public void setStatuses(List<Statuses> statuses) {
            this.statuses = statuses;
        }

        @Override
        public String toString() {
            return "Data{" +
                    "statuses=" + statuses +
                    '}';
        }
    }

    public static class Response {
        /**
         * Response type (e.g., "order")
         */
        private String type;
        /**
         * PlaceOrderResponse status data
         */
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

        @Override
        public String toString() {
            return "Response{" +
                    "type='" + type + '\'' +
                    ", data=" + data +
                    '}';
        }
    }
}
