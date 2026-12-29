package io.github.hyperliquid.sdk.api.exchange;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.model.order.BulkPlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.BuilderFee;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderOptions;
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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Offline wire tests for builder-code fields on order actions. */
class OrderActionWireTest {
    private static final String PRIVATE_KEY =
            "0x0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String BUILDER = "0xabcdef0123456789abcdef0123456789abcdef01";

    static class RoutingInterceptor implements Interceptor {
        final List<String> bodies = new ArrayList<>();

        @Override
        public Response intercept(Chain chain) throws IOException {
            Request request = chain.request();
            okio.Buffer buffer = new okio.Buffer();
            if (request.body() != null) request.body().writeTo(buffer);
            String body = buffer.readUtf8();
            bodies.add(body);
            String type = JSONUtil.readTree(body).path("type").asString("");
            if ("meta".equals(type)) {
                return response(request, "{\"universe\":[{\"name\":\"ETH\",\"szDecimals\":2}]}");
            }
            if ("allMids".equals(type)) {
                return response(request, "{\"ETH\":\"1800\"}");
            }
            return response(request, "{\"status\":\"ok\",\"response\":{\"type\":\"order\",\"data\":{\"statuses\":[]}}}");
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

    private static PlaceOrderRequest request() {
        return PlaceOrderRequest.limit(InstrumentType.PERP, "ETH", Side.BUY, "0.01", "1800.0", Tif.GTC);
    }

    @Test
    void singleOrderCarriesOfficialBuilderWireFields() {
        RoutingInterceptor interceptor = new RoutingInterceptor();
        try (HyperliquidClient client = client(interceptor)) {
            client.getExchange().placeOrder(request(), PlaceOrderOptions.of(new BuilderFee(BUILDER, 10)));
        }

        JsonNode action = JSONUtil.readTree(interceptor.bodies.getLast()).path("action");
        assertEquals("order", action.path("type").asString());
        assertEquals(BUILDER, action.path("builder").path("b").asString());
        assertEquals(10, action.path("builder").path("f").asInt());
    }

    @Test
    void bulkOrderCarriesOfficialBuilderWireFields() {
        RoutingInterceptor interceptor = new RoutingInterceptor();
        try (HyperliquidClient client = client(interceptor)) {
            client.getExchange().placeOrders(BulkPlaceOrderRequest.of(List.of(request()))
                    .withBuilderFee(new BuilderFee(BUILDER, 10)));
        }

        JsonNode action = JSONUtil.readTree(interceptor.bodies.getLast()).path("action");
        assertEquals("order", action.path("type").asString());
        assertEquals(BUILDER, action.path("builder").path("b").asString());
        assertEquals(10, action.path("builder").path("f").asInt());
    }

    @Test
    void builderWirePreservesProtocolKeyOrder() {
        Map<String, Object> wire = new BuilderFee(BUILDER, 1).toWireMap();

        assertEquals(List.of("b", "f"), List.copyOf(wire.keySet()));
        assertTrue(JSONUtil.writeValueAsString(wire).startsWith("{\"b\":"),
                "builder key order must match the official action wire order");
    }

    @Test
    void immutableOrderListIsValidatedWithoutContainsNullNpe() {
        assertThrows(HypeError.class, () -> BulkPlaceOrderRequest.of(List.of()));

        List<PlaceOrderRequest> mutableOrders = new ArrayList<>();
        mutableOrders.add(request());
        mutableOrders.add(null);
        assertThrows(HypeError.class, () -> BulkPlaceOrderRequest.of(mutableOrders));
    }
}
