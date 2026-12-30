package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.Tif;
import io.github.hyperliquid.sdk.error.HypeError;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Wire-compatibility tests for BigDecimal-based position inference. The server
 * value, not a double, must drive the closing size while the signed wire keeps
 * canonical trailing-zero stripping.
 */
public class CloseAllPositionsWireTest {

    private static final String PRIVATE_KEY =
            "0x0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    static class RoutingInterceptor implements Interceptor {
        final List<String> bodies = new ArrayList<>();

        @Override
        public Response intercept(Chain chain) throws IOException {
            Request request = chain.request();
            String body = requestBody(request);
            bodies.add(body);
            JsonNode json = JSONUtil.readTree(body);
            String type = json.path("type").asString("");

            if ("/exchange".equals(request.url().encodedPath())) {
                return response(request, "{\"status\":\"ok\",\"response\":{\"type\":\"order\",\"data\":{\"statuses\":[]}}}");
            }
            if ("meta".equals(type)) {
                return response(request, "{\"universe\":[{\"name\":\"BTC\",\"szDecimals\":3}]}");
            }
            if ("allMids".equals(type)) {
                return response(request, "{\"BTC\":\"50000\"}");
            }
            if ("clearinghouseState".equals(type)) {
                return response(request, """
                        {"assetPositions":[{"position":{
                          "coin":"BTC","szi":"100000.000000","entryPx":"49000",
                          "leverage":{"type":"cross","value":5}
                        }}]}""");
            }
            return response(request, "{\"status\":\"ok\"}");
        }

        private String requestBody(Request request) throws IOException {
            okio.Buffer buffer = new okio.Buffer();
            if (request.body() != null) request.body().writeTo(buffer);
            return buffer.readUtf8();
        }

        private Response response(Request request, String body) {
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ResponseBody.create(body, MediaType.parse("application/json"))).build();
        }
    }

    private HyperliquidClient client(RoutingInterceptor interceptor) {
        return HyperliquidClient.builder()
                .testNetUrl()
                .skipWs(true)
                .disableAutoWarmUpCache()
                .okHttpClient(new OkHttpClient.Builder().addInterceptor(interceptor).build())
                .addPrivateKey(PRIVATE_KEY)
                .build();
    }

    @Test
    void closeAllPositionsUsesExactPositionTextAndCanonicalWire() {
        RoutingInterceptor interceptor = new RoutingInterceptor();
        try (HyperliquidClient client = client(interceptor)) {
                        client.getExchange().closeAllPositions();
        }

        String exchangePayload = interceptor.bodies.stream()
                .filter(body -> body.contains("\"type\":\"order\""))
                .findFirst()
                .orElseThrow();
        JsonNode action = JSONUtil.readTree(exchangePayload).path("action");
        assertEquals("order", action.path("type").asString());
        assertEquals(0, action.path("orders").get(0).path("a").asInt());
        assertFalse(action.path("orders").get(0).path("b").asBoolean());
        // 100000.000000 must not become 1.0E8 or another double-derived representation.
        assertEquals("100000", action.path("orders").get(0).path("s").asString());
        assertEquals("47500", action.path("orders").get(0).path("p").asString());
        assertTrue(action.path("orders").get(0).path("r").asBoolean());
    }

    @Test
    void closeAllPositionsUsesCallerSlippage() {
        RoutingInterceptor interceptor = new RoutingInterceptor();
        try (HyperliquidClient client = client(interceptor)) {
            client.getExchange().closeAllPositions("0.01");
        }

        JsonNode order = interceptor.bodies.stream()
                .filter(body -> body.contains("\"type\":\"order\""))
                .map(JSONUtil::readTree)
                .map(body -> body.path("action").path("orders").get(0))
                .findFirst()
                .orElseThrow();
        assertEquals("49500", order.path("p").asString());
        assertTrue(order.path("r").asBoolean());
    }

    @Test
    void closeAllPositionsRejectsInvalidSlippage() {
        RoutingInterceptor interceptor = new RoutingInterceptor();
        try (HyperliquidClient client = client(interceptor)) {
            assertThrows(HypeError.class, () -> client.getExchange().closeAllPositions("-0.01"));
        }
        assertEquals(0, interceptor.bodies.size());
    }

    @Test
    void reduceOnlyLimitRequestUsesExplicitSideAndCanonicalWire() {
        PlaceOrderRequest request = PlaceOrderRequest.reduceOnlyLimit(
                InstrumentType.PERP, "BTC", Side.SELL, "100000.000000", "50000", Tif.GTC
        );

        assertEquals(Side.SELL, request.side());
        assertTrue(request.reduceOnly());
        assertEquals("100000.000000", request.size());
        assertEquals("50000", request.limitPx());
    }
}
