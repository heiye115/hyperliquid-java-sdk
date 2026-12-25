package io.github.hyperliquid.sdk.utils;

import tools.jackson.databind.JsonNode;
import tools.jackson.core.JacksonException;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Map;

/**
 * Thin HTTP client for Hyperliquid REST endpoints ({@code /info}, {@code /exchange}).
 * <p>
 * Uses the provided {@link OkHttpClient} for connection pooling and timeouts; serializes JSON bodies
 * with {@link JSONUtil}.
 * </p>
 */
public class HypeHttpClient {

    private static final Logger log = LoggerFactory.getLogger(HypeHttpClient.class);

    private final String baseUrl;

    private final OkHttpClient client;

    /**
     * Amount of HTTP traffic written to SLF4J.
     */
    private final HttpLogMode logMode;

    private static final MediaType JSON_MEDIA_TYPE = MediaType.parse("application/json; charset=utf-8");

    /**
     * @param baseUrl API root URL (e.g. {@link io.github.hyperliquid.sdk.utils.Constants#MAINNET_API_URL}), without trailing slash
     * @param client  Configured OkHttp client (timeouts, etc.)
     */
    public HypeHttpClient(String baseUrl, OkHttpClient client) {
        this(baseUrl, client, HttpLogMode.FULL);
    }

    /**
     * @param baseUrl API root URL (e.g. {@link io.github.hyperliquid.sdk.utils.Constants#MAINNET_API_URL}), without trailing slash
     * @param client Configured OkHttp client (timeouts, etc.)
     * @param logMode HTTP logging mode; null means the legacy {@link HttpLogMode#FULL}
     */
    public HypeHttpClient(String baseUrl, OkHttpClient client, HttpLogMode logMode) {
        this.baseUrl = baseUrl;
        this.client = client;
        this.logMode = logMode == null ? HttpLogMode.FULL : logMode;
    }

    /**
     * Get base URL.
     *
     * @return Base URL
     */
    public String getBaseUrl() {
        return baseUrl;
    }

    /**
     * Send POST request to specified path and return JSON result.
     *
     * @param path    Relative path, e.g., "/info", "/exchange"
     * @param payload JSON serializable object (will be serialized by ObjectMapper)
     * @return Returned JSON node
     * @throws HypeError.ClientHypeError When response is 4xx
     * @throws HypeError.ServerHypeError When response is 5xx
     */
    public JsonNode post(String path, Object payload) {
        String url = baseUrl + path;
        String requestJson = "";
        long startedAt = System.nanoTime();
        try {
            requestJson = JSONUtil.writeValueAsString(payload);
            logRequest(path, payload, requestJson);
            RequestBody body = RequestBody.create(requestJson, JSON_MEDIA_TYPE);
            Request request = new Request.Builder()
                    .url(url)
                    .addHeader("Accept", "application/json")
                    .post(body)
                    .build();

            try (Response response = client.newCall(request).execute()) {
                ResponseBody responseBodyObj = response.body();
                String responseBody = responseBodyObj.string();
                int statusCode = response.code();
                long elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L;
                if (!response.isSuccessful()) {
                    String errorMsg = String.format("HTTP %d: %s", statusCode, responseBody);

                    if (statusCode >= 400 && statusCode < 500) {
                        throw new HypeError.ClientHypeError(statusCode, errorMsg);
                    } else {
                        throw new HypeError.ServerHypeError(statusCode, errorMsg);
                    }
                }
                logSuccess(path, payload, statusCode, elapsedMs, responseBody);
                try {
                    return JSONUtil.readTree(responseBody);
                } catch (JacksonException e) {
                    throw new HypeError("Invalid JSON response from POST " + path
                            + ": " + e.getMessage(), e);
                }
            }
        } catch (IOException e) {
            throw new HypeError("Network error for POST " + path + ": " + e.getMessage(), e);
        }
    }

    private void logRequest(String path, Object payload, String requestJson) {
        switch (logMode) {
            case OFF -> {
            }
            case BASIC -> log.debug("POST {} (started)", path);
            case SUMMARY -> log.debug("POST {} request type={}", path, requestType(payload));
            case FULL -> {
                log.debug("POST: {} ", baseUrl + path);
                log.debug("Request: {}", requestJson);
            }
        }
    }

    private void logSuccess(String path, Object payload, int statusCode, long elapsedMs, String responseBody) {
        switch (logMode) {
            case OFF -> {
            }
            case BASIC -> log.debug("POST {} -> HTTP {} ({} ms)", path, statusCode, elapsedMs);
            case SUMMARY -> log.debug("POST {} type={} -> HTTP {} actionStatus={} ({} ms)",
                    path, requestType(payload), statusCode, actionStatus(responseBody), elapsedMs);
            case FULL -> log.debug("Response: {}", responseBody);
        }
    }

    private Object requestType(Object payload) {
        if (payload instanceof Map<?, ?> map) {
            Object type = map.get("type");
            if (type != null) {
                return type;
            }
            Object action = map.get("action");
            if (action instanceof Map<?, ?> actionMap && actionMap.get("type") != null) {
                return actionMap.get("type");
            }
        }
        if (payload instanceof JsonNode node) {
            if (node.hasNonNull("type")) {
                return node.get("type").asText();
            }
            if (node.hasNonNull("action") && node.get("action").hasNonNull("type")) {
                return node.get("action").get("type").asText();
            }
        }
        return "unknown";
    }

    private String actionStatus(String responseBody) {
        try {
            return JSONUtil.readTree(responseBody).path("status").asText("ok");
        } catch (Exception e) {
            return "invalid-json";
        }
    }
}
