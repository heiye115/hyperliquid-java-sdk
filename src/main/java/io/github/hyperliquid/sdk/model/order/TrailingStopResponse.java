package io.github.hyperliquid.sdk.model.order;

/**
 * Trailing stop order response
 * ({@code {"status":"ok","response":{"type":"trailingStop","data":{"oid":...}}}}).
 */
public class TrailingStopResponse {

    /**
     * Top-level status (e.g. "ok").
     */
    private String status;

    /**
     * Response body, contains type and data.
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

    public void setResponse(Response response) {
        this.response = response;
    }

    @Override
    public String toString() {
        return "TrailingStopResponse{status='" + status + "', response=" + response + '}';
    }

    /**
     * Response body of a trailing stop placement.
     */
    public static class Response {

        /**
         * Response type ("trailingStop").
         */
        private String type;

        /**
         * Response data.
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
            return "Response{type='" + type + "', data=" + data + '}';
        }
    }

    /**
     * Trailing stop data.
     */
    public static class Data {

        /**
         * Trailing stop order ID.
         */
        private long oid;

        public long getOid() {
            return oid;
        }

        public void setOid(long oid) {
            this.oid = oid;
        }

        @Override
        public String toString() {
            return "Data{oid=" + oid + '}';
        }
    }
}
