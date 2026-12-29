package io.github.hyperliquid.sdk.api.exchange;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.model.info.OrderStatusResponse;
import io.github.hyperliquid.sdk.model.order.CancelOrdersResponse;
import io.github.hyperliquid.sdk.model.order.Cloid;
import io.github.hyperliquid.sdk.model.order.LimitOrderType;
import io.github.hyperliquid.sdk.model.order.ModifyOrderReceipt;
import io.github.hyperliquid.sdk.model.order.ModifyOrderRequest;
import io.github.hyperliquid.sdk.model.order.ModifyOrderTrackingOptions;
import io.github.hyperliquid.sdk.model.order.ModifyOrderTrackingStatus;
import io.github.hyperliquid.sdk.model.order.OrderType;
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
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Offline tests for tracked modifications and wire-value normalization.
 */
public class ModifyOrderActionTest {

    private static final String PRIVATE_KEY =
            "0x0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    static class RoutingInterceptor implements Interceptor {
        final List<String> bodies = new ArrayList<>();
        final AtomicBoolean modifyAccepted = new AtomicBoolean();
        boolean returnOpen = true;

        @Override
        public Response intercept(Chain chain) throws IOException {
            Request request = chain.request();
            String body = requestBody(request);
            bodies.add(body);
            JsonNode json = JSONUtil.readTree(body);
            String payloadType = json.path("type").asString("");

            if ("/exchange".equals(request.url().encodedPath())) {
                modifyAccepted.set(true);
                return response(request, "{\"status\":\"ok\",\"response\":{\"type\":\"default\"}}");
            }
            if ("meta".equals(payloadType)) {
                return response(request, "{\"universe\":[{\"name\":\"TEST\",\"szDecimals\":2}]}");
            }
            if ("orderStatus".equals(payloadType) && returnOpen) {
                String cloid = modifyAccepted.get() ? "0x1234567890abcdef1234567890abcdef" : "";
                return response(request, """
                        {"status":"ok","order":{"status":"open","order":{
                          "coin":"TEST","side":"B","limitPx":"12.346","sz":"0.12",
                          "oid":99,"timestamp":1,"origSz":"0.12","tif":"Gtc","cloid":"%s"
                        }}}""".formatted(cloid));
            }
            return response(request, "{\"status\":\"ok\"}");
        }

        private String requestBody(Request request) throws IOException {
            okio.Buffer buffer = new okio.Buffer();
            if (request.body() != null) {
                request.body().writeTo(buffer);
            }
            return buffer.readUtf8();
        }

        private Response response(Request request, String body) {
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ResponseBody.create(body, MediaType.parse("application/json"))).build();
        }
    }

    private Exchange exchange(RoutingInterceptor interceptor) {
        HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .skipWs(true)
                .disableAutoWarmUpCache()
                .okHttpClient(new OkHttpClient.Builder().addInterceptor(interceptor).build())
                .addPrivateKey(PRIVATE_KEY)
                .build();
        return client.getExchange();
    }

    private JsonNode lastBody(RoutingInterceptor interceptor) {
        return JSONUtil.readTree(interceptor.bodies.getLast());
    }

    private ModifyOrderRequest request() {
        ModifyOrderRequest request = ModifyOrderRequest.byOid("TEST", 42L);
        request.setBuy(true);
        request.setSz("0.123456");
        request.setLimitPx("12.34567");
        request.setReduceOnly(false);
        request.setOrderType(LimitOrderType.gtc());
        return request;
    }

    @Test
    void trackedModifyTracksReplacementWithoutMutatingCallerRequest() {
        RoutingInterceptor interceptor = new RoutingInterceptor();
        ModifyOrderRequest request = request();
        Cloid supplied = Cloid.fromStr("0x1234567890abcdef1234567890abcdef");
        request.setCloid(supplied);

        ModifyOrderReceipt receipt = exchange(interceptor)
                .modifyOrderTracked(request, null, new ModifyOrderTrackingOptions(Duration.ofMillis(1), Duration.ofMillis(50)));

        assertEquals(ModifyOrderTrackingStatus.OPEN, receipt.status());
        assertTrue(receipt.isTracked());
        assertFalse(receipt.timedOut());
        assertEquals(supplied, receipt.cloid());
        assertEquals("open", receipt.serverOrderStatus());
        assertNotNull(receipt.orderDetail());
        assertEquals(99L, receipt.replacementOid());
        assertEquals("0.12", receipt.orderDetail().getSz());
        assertEquals(1, receipt.attempts());
        assertNull(receipt.lastError());

        // The original public request object remains caller-owned and unformatted.
        assertEquals("0.123456", request.getSz());
        assertEquals("12.34567", request.getLimitPx());

        JsonNode exchangePayload = JSONUtil.readTree(interceptor.bodies.stream()
                .filter(body -> body.contains("\"type\":\"modify\""))
                .findFirst()
                .orElseThrow());
        assertEquals("12.346", exchangePayload.path("action").path("order").path("p").asString());
        assertEquals("0.12", exchangePayload.path("action").path("order").path("s").asString());
    }

    @Test
    void timeoutUsesTimeoutStatusAndKeepsLastErrorContract() {
        RoutingInterceptor interceptor = new RoutingInterceptor();
        interceptor.returnOpen = false;
        ModifyOrderRequest request = request();
        request.setCloid(null);

        ModifyOrderReceipt receipt = exchange(interceptor)
                .modifyOrderTracked(request, null, new ModifyOrderTrackingOptions(Duration.ofMillis(1), Duration.ofMillis(10)));

        assertEquals(ModifyOrderTrackingStatus.TIMEOUT, receipt.status());
        assertTrue(receipt.timedOut());
        assertFalse(receipt.isTracked());
        assertNotNull(receipt.cloid());
        assertTrue(receipt.attempts() > 0);
        assertNull(request.getCloid());
    }

    @Test
    void trackingOptionsAreValidated() {
        assertThrows(HypeError.class, () -> new ModifyOrderTrackingOptions(null, Duration.ofSeconds(1)));
        assertThrows(HypeError.class, () -> new ModifyOrderTrackingOptions(Duration.ZERO, Duration.ofSeconds(1)));
        assertThrows(HypeError.class, () -> new ModifyOrderTrackingOptions(Duration.ofSeconds(2), Duration.ofSeconds(1)));
        assertEquals(Duration.ofMillis(200), ModifyOrderTrackingOptions.defaults().pollInterval());
        assertEquals(Duration.ofSeconds(5), ModifyOrderTrackingOptions.defaults().timeout());
    }

    @Test
    void receiptMapsServerOrderStates() {
        OrderStatusResponse.PlaceOrderResponse order = new OrderStatusResponse.PlaceOrderResponse();
        OrderStatusResponse.PlaceOrderResponse.OrderDetail detail = new OrderStatusResponse.PlaceOrderResponse.OrderDetail();
        detail.setOid(99L);
        order.setOrder(detail);
        order.setStatus("resting");

        OrderStatusResponse resting = new OrderStatusResponse();
        resting.setOrder(order);
        assertEquals(ModifyOrderTrackingStatus.OPEN, ModifyOrderReceipt.fromOrderStatus(resting));

        order.setStatus("filled");
        assertEquals(ModifyOrderTrackingStatus.FILLED, ModifyOrderReceipt.fromOrderStatus(resting));

        order.setStatus("cancelled");
        assertEquals(ModifyOrderTrackingStatus.CANCELED, ModifyOrderReceipt.fromOrderStatus(resting));

        order.setStatus("some-new-state");
        assertEquals(ModifyOrderTrackingStatus.UNKNOWN, ModifyOrderReceipt.fromOrderStatus(resting));

        assertEquals(ModifyOrderTrackingStatus.PENDING, ModifyOrderReceipt.fromOrderStatus(null));
        assertEquals(ModifyOrderTrackingStatus.PENDING, ModifyOrderReceipt.fromOrderStatus(new OrderStatusResponse()));
    }

    @Test
    void modifyRequiresCompleteReplaceOrderFields() {
        ModifyOrderRequest missingOrderType = request();
        missingOrderType.setOrderType((OrderType) null);
        RoutingInterceptor interceptor = new RoutingInterceptor();
        Exchange exchange = exchange(interceptor);

        HypeError error = assertThrows(HypeError.class, () -> exchange.modifyOrder(missingOrderType));
        assertTrue(error.getMessage().contains("orderType"));
        assertTrue(interceptor.bodies.stream().noneMatch(body -> body.contains("\"type\":\"modify\"")));
    }

    @Test
    void cancelActionUsesOfficialCancelsField() {
        RoutingInterceptor cancelInterceptor = new RoutingInterceptor();
        CancelOrdersResponse response = exchange(cancelInterceptor).cancel("TEST", 99L);

        assertEquals("ok", response.getStatus());
        JsonNode body = lastBody(cancelInterceptor);
        JsonNode action = body.path("action");
        assertEquals("cancel", action.path("type").asString());
        assertTrue(action.has("cancels"), action.toString());
        assertFalse(action.has("cancelOrders"));
        assertEquals(0, action.path("cancels").path(0).path("a").asInt());
        assertEquals(99L, action.path("cancels").path(0).path("o").asLong());
    }

    @Test
    void cancelByCloidActionUsesOfficialCancelsField() {
        RoutingInterceptor cancelCloidInterceptor = new RoutingInterceptor();
        Cloid cloid = Cloid.fromStr("0x1234567890abcdef1234567890abcdef");
        CancelOrdersResponse response = exchange(cancelCloidInterceptor)
                .cancelByCloids(List.of(new io.github.hyperliquid.sdk.model.order.CancelOrderByCloidRequest("TEST", cloid)));

        assertEquals("ok", response.getStatus());
        JsonNode action = lastBody(cancelCloidInterceptor).path("action");
        assertEquals("cancelByCloid", action.path("type").asString());
        assertTrue(action.has("cancels"), action.toString());
        assertFalse(action.has("cancelOrders"));
        assertEquals(0, action.path("cancels").path(0).path("asset").asInt());
        assertEquals("0x1234567890abcdef1234567890abcdef",
                action.path("cancels").path(0).path("cloid").asString());
    }

    @Test
    void modifyWireDefaultsMissingReduceOnlyToFalse() {
        ModifyOrderRequest request = ModifyOrderRequest.byOid("ETH", 42L);
        request.setBuy(true);
        request.setSz("0.01");
        request.setLimitPx("1080.5");
        request.setOrderType(LimitOrderType.gtc());
        assertNull(request.getReduceOnly());

        var wire = io.github.hyperliquid.sdk.utils.Signing.orderRequestToOrderActionWire(1, request);
        assertEquals(Boolean.FALSE, wire.get("r"));
    }

    @Test
    void modifyAlwaysPlaceUsesOfficialWireKeyOnlyWhenTrue() {
        RoutingInterceptor trueInterceptor = new RoutingInterceptor();
        ModifyOrderRequest alwaysPlace = request().withAlwaysPlace(true);
        exchange(trueInterceptor).modifyOrder(alwaysPlace);

        JsonNode trueAction = lastBody(trueInterceptor).path("action");
        assertTrue(trueAction.has("a"), "always_place must use official key a");
        assertTrue(trueAction.path("a").asBoolean());

        RoutingInterceptor falseInterceptor = new RoutingInterceptor();
        ModifyOrderRequest neverPlace = request().withAlwaysPlace(false);
        exchange(falseInterceptor).modifyOrder(neverPlace);

        JsonNode falseAction = lastBody(falseInterceptor).path("action");
        assertFalse(falseAction.has("a"), "false must be omitted from modify action");
    }

    @Test
    void batchModifyAlwaysPlaceUsesOfficialWireKeyOnlyWhenTrue() {
        RoutingInterceptor trueInterceptor = new RoutingInterceptor();
        ModifyOrderRequest alwaysPlace = request().withAlwaysPlace(true);
        exchange(trueInterceptor).modifyOrders(List.of(alwaysPlace));

        JsonNode trueAction = lastBody(trueInterceptor).path("action");
        assertTrue(trueAction.has("a"), "batch always_place must use official key a");
        assertTrue(trueAction.path("a").asBoolean());

        RoutingInterceptor falseInterceptor = new RoutingInterceptor();
        ModifyOrderRequest neverPlace = request().withAlwaysPlace(false);
        exchange(falseInterceptor).modifyOrders(List.of(neverPlace));

        JsonNode falseAction = lastBody(falseInterceptor).path("action");
        assertFalse(falseAction.has("a"), "batch false must be omitted from action");
    }

    @Test
    void trackedModifyPreservesAlwaysPlace() {
        RoutingInterceptor interceptor = new RoutingInterceptor();
        ModifyOrderRequest request = request().withAlwaysPlace(true);

        exchange(interceptor).modifyOrderTracked(request, null,
                new ModifyOrderTrackingOptions(Duration.ofMillis(1), Duration.ofMillis(10)));

        JsonNode action = JSONUtil.readTree(interceptor.bodies.stream()
                .filter(body -> body.contains("\"type\":\"modify\""))
                .findFirst().orElseThrow()).path("action");
        assertTrue(action.path("a").asBoolean());
    }
}
