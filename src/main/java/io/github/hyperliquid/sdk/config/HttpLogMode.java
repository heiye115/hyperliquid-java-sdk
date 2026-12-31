package io.github.hyperliquid.sdk.config;

/**
 * Controls how much HTTP request/response detail the SDK logs.
 * <p>
 * All modes emit through SLF4J at DEBUG level. Configure the SLF4J binding to
 * enable them. Secrets such as private keys are never logged in any mode.
 * </p>
 */
public enum HttpLogMode {
    /**
     * Do not log HTTP traffic.
     */
    OFF,

    /**
     * Log method, path, HTTP status and duration without request/response bodies.
     */
    BASIC,

    /**
     * Log the Hyperliquid action/request type and result status without full bodies.
     */
    SUMMARY,

    /**
     * Log complete request and response details, including URL, headers,
     * bodies, HTTP status and duration. Opt in explicitly; this may expose
     * account activity and signed action payloads in logs.
     */
    FULL
}
