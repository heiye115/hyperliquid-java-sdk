package io.github.hyperliquid.sdk.model.order;

/**
 * Generic /exchange success response whose body carries no payload beyond its
 * type ({@code {"status":"ok","response":{"type":"default"}}}).
 */
public class ExchangeActionResponse {

    /**
     * Top-level status (e.g. "ok").
     */
    private String status;

    /**
     * Response body, contains the response type.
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
        return "ExchangeActionResponse{status='" + status + "', response=" + response + '}';
    }

    /**
     * Response body of a default response.
     */
    public static class Response {

        /**
         * Response type (e.g. "default").
         */
        private String type;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        @Override
        public String toString() {
            return "Response{type='" + type + "'}";
        }
    }
}
