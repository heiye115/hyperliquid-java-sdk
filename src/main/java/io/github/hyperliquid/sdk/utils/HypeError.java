package io.github.hyperliquid.sdk.utils;

/**
 * Base exception type for SDK-specific failures.
 */
public class HypeError extends RuntimeException {

    /**
     * Construct base error.
     *
     * @param message Error message
     */
    public HypeError(String message) {
        super(message);
    }

    /**
     * Constructs a base error with message and cause.
     *
     * @param message Error message
     * @param e       Root cause
     */
    public HypeError(String message, Throwable e) {
        super(message, e);
    }

    /**
     * Client-side error category (HTTP 4xx).
     */
    public static class ClientHypeError extends HypeError {
        /**
         * Get HTTP status code.
         */
        private final int statusCode;

        /**
         * Constructs a client error.
         *
         * @param statusCode HTTP status code
         * @param message    Error message
         */
        public ClientHypeError(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }

        /**
         * Get HTTP status code.
         *
         * @return HTTP status code
         */
        public int getStatusCode() {
            return statusCode;
        }
    }

    /**
     * Server-side error category (HTTP 5xx).
     */
    public static class ServerHypeError extends HypeError {
        /**
         * Get HTTP status code.
         */
        private final int statusCode;

        /**
         * Constructs a server error.
         *
         * @param statusCode HTTP status code
         * @param message    Error message
         */
        public ServerHypeError(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }

        /**
         * Get HTTP status code.
         *
         * @return HTTP status code
         */
        public int getStatusCode() {
            return statusCode;
        }
    }

    /**
     * The action failed before anything was sent to {@code /exchange} (e.g. a
     * network error while fetching mids for a market order's slippage price, an
     * unknown asset). Unlike a plain {@link HypeError}, the exchange provably
     * never saw it — retry logic can act on this safely.
     */
    public static class NotSentHypeError extends HypeError {

        /**
         * Constructs a not-sent error.
         *
         * @param message Error message
         * @param cause   Root cause
         */
        public NotSentHypeError(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * The exchange answered HTTP 200 with {@code {"status":"err","response":"<text>"}} —
     * the whole action was turned down (bad signer, nonce, rate limit, ...), as
     * opposed to an order-level error nested under {@code data.statuses[].error}.
     * Carries the exchange's error text verbatim so callers can classify it.
     */
    public static class ActionRejectedHypeError extends HypeError {

        /**
         * Exchange error text.
         */
        private final String errorText;

        /**
         * Constructs an action-rejected error.
         *
         * @param errorText Exchange error text
         */
        public ActionRejectedHypeError(String errorText) {
            super("Exchange rejected action: " + errorText);
            this.errorText = errorText;
        }

        /**
         * @return Exchange error text
         */
        public String getErrorText() {
            return errorText;
        }
    }
}
