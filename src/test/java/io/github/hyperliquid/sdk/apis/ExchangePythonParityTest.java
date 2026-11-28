package io.github.hyperliquid.sdk.apis;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.model.info.TwapHistoryEntry;
import io.github.hyperliquid.sdk.model.order.BulkOrder;
import io.github.hyperliquid.sdk.model.order.Order;
import io.github.hyperliquid.sdk.model.order.OrderRequest;
import io.github.hyperliquid.sdk.model.order.PriorityGrouping;
import io.github.hyperliquid.sdk.model.order.TwapCancelResult;
import io.github.hyperliquid.sdk.model.order.TwapOrder;
import io.github.hyperliquid.sdk.model.order.TwapOrderRequest;
import io.github.hyperliquid.sdk.model.userabstraction.UserAbstractionMode;
import io.github.hyperliquid.sdk.utils.HypeError;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Parity tests for features synced from the official Python SDK 0.24.1
 * (see docs/sync-python-sdk-tracking.md, items 1/2/5/6).
 * <p>
 * A local JDK {@link HttpServer} emulates the {@code /info} and {@code /exchange}
 * endpoints so the wire payloads can be captured and asserted without a live API
 * connection.
 * </p>
 */
public class ExchangePythonParityTest {

    /**
     * Valid 32-byte testnet private key (used only for local signing, never sent anywhere).
     */
    private static final String TEST_PRIVATE_KEY =
            "0x0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    /**
     * Fake vault address used to verify the vault fallback of close helpers.
     */
    private static final String VAULT_ADDRESS = "0x" + "A".repeat(40);

    private HttpServer server;
    private int port;
    private final Queue<JsonNode> infoRequests = new ConcurrentLinkedQueue<>();
    private final Queue<JsonNode> exchangeRequests = new ConcurrentLinkedQueue<>();
    private HyperliquidClient client;
    private Exchange exchange;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handleRequest);
        server.start();
        port = server.getAddress().getPort();

        client = HyperliquidClient.builder()
                .baseUrl("http://127.0.0.1:" + port)
                .skipWs(true)
                .disableAutoWarmUpCache()
                .addPrivateKey(TEST_PRIVATE_KEY)
                .build();
        exchange = client.getExchange();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    /**
     * Route and answer every request: record it, then return a canned response
     * based on the /info request type.
     */
    private void handleRequest(com.sun.net.httpserver.HttpExchange httpExchange) throws IOException {
        String body = new String(httpExchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        JsonNode request = JSONUtil.readTree(body);
        String path = httpExchange.getRequestURI().getPath();
        String response;
        if ("/info".equals(path)) {
            infoRequests.add(request);
            response = infoResponse(request);
        } else if ("/exchange".equals(path)) {
            exchangeRequests.add(request);
            response = "{\"status\":\"ok\",\"response\":{\"type\":\"order\","
                    + "\"data\":{\"statuses\":[{\"resting\":{\"oid\":12345}}]}}}";
        } else {
            response = "{\"error\":\"not found\"}";
        }
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        httpExchange.getResponseHeaders().set("Content-Type", "application/json");
        httpExchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = httpExchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    /**
     * Canned /info responses keyed by request type (and dex when present).
     */
    private String infoResponse(JsonNode request) {
        String dex = request.has("dex") && !request.get("dex").isNull() ? request.get("dex").asText() : "";
        switch (request.get("type").asText()) {
            case "meta":
                if ("xyz".equals(dex)) {
                    return "{\"universe\":[{\"name\":\"SP500\",\"szDecimals\":2}]}";
                }
                return "{\"universe\":[{\"name\":\"ETH\",\"szDecimals\":4},{\"name\":\"BTC\",\"szDecimals\":5}]}";
            case "allMids":
                if ("xyz".equals(dex)) {
                    return "{\"SP500\":\"1000.0\"}";
                }
                return "{\"ETH\":\"3000.12345\"}";
            case "clearinghouseState":
                return "{\"assetPositions\":[{\"position\":{\"coin\":\"ETH\",\"szi\":\"1.5\"}}]}";
            case "twapHistory":
                return "[{\"time\":1755432100,\"twapId\":999,\"status\":{\"status\":\"finished\"},"
                        + "\"state\":{\"coin\":\"ETH\",\"executedSz\":\"1.5\",\"executedNtl\":\"4500\","
                        + "\"minutes\":10,\"side\":\"B\",\"sz\":\"2\",\"user\":\"0x" + "D".repeat(40) + "\"}}]";
            default:
                return "{}";
        }
    }

    private JsonNode lastExchangeAction() {
        JsonNode request = exchangeRequests.poll();
        assertNotNull(request, "expected an /exchange request to be sent");
        return request.get("action");
    }

    // ==================== Item 5: slippage rounding ====================

    @Test
    void testRoundSlippagePricePerp() {
        // BTC perp (assetId 1, szDecimals 5): 5 sig figs, then 6 - 5 = 1 decimal
        assertEquals("105130.0", Exchange.roundSlippagePrice(105129.62962845, 1, 5));
    }

    @Test
    void testRoundSlippagePriceHip3PerpUsesPerpDecimals() {
        // HIP-3 perp (assetId >= 110000, szDecimals 2): 6 - 2 = 4 decimals.
        // Before the Python fix #350 these were wrongly treated as spot (8 - 2 = 6).
        String px = Exchange.roundSlippagePrice(1050.0, 110000, 2);
        assertEquals(0, new BigDecimal(px).compareTo(new BigDecimal("1050.0")));
        assertEquals(4, new BigDecimal(px).scale());
    }

    @Test
    void testRoundSlippagePriceSpot() {
        // Spot asset (10000..109999, szDecimals 8): 8 - 8 = 0 decimals
        String px = Exchange.roundSlippagePrice(129.629619, 10000, 8);
        assertEquals(0, new BigDecimal(px).compareTo(new BigDecimal("130")));
    }

    @Test
    void testRoundSlippagePriceSpotBoundary() {
        // 109999 is still spot (8 decimals); 110000 starts the HIP-3 perp range (6 decimals)
        assertEquals(8, new BigDecimal(Exchange.roundSlippagePrice(1.234567891, 109999, 0)).scale());
        assertEquals(6, new BigDecimal(Exchange.roundSlippagePrice(1.234567891, 110000, 0)).scale());
    }

    @Test
    void testComputeSlippagePriceEndToEnd() {
        // ETH mid 3000.12345 * 1.05 = 3150.1296225 -> 5 sig figs 3150.1 -> 6 - 4 = 2 decimals
        String px = exchange.computeSlippagePrice("ETH", true, "0.05");
        assertEquals(0, new BigDecimal(px).compareTo(new BigDecimal("3150.10")));
    }

    @Test
    void testComputeSlippagePriceWithReferencePx() {
        // Explicit reference price bypasses the mid-price lookup entirely
        // 3000 * 0.99 = 2970 -> 2 decimals (no /info allMids request is required)
        String px = exchange.computeSlippagePrice("ETH", false, "0.01", "3000");
        assertEquals(0, new BigDecimal(px).compareTo(new BigDecimal("2970.00")));
        assertTrue(infoRequests.stream().noneMatch(r -> "allMids".equals(r.get("type").asText())));
    }

    // ==================== Item 2: multiSig userSetAbstraction ====================

    @Test
    void testUserAbstractionModeWireValues() {
        assertEquals("i", UserAbstractionMode.fromValue("disabled").getWireValue());
        assertEquals("u", UserAbstractionMode.fromValue("unifiedAccount").getWireValue());
        assertEquals("p", UserAbstractionMode.fromValue("portfolioMargin").getWireValue());
        assertNull(UserAbstractionMode.fromValue("unknown"));
    }

    @Test
    void testMultiSigRewritesUserSetAbstractionToWireValue() {
        Map<String, Object> innerAction = new LinkedHashMap<>();
        innerAction.put("type", "userSetAbstraction");
        innerAction.put("user", "0x" + "B".repeat(40));
        innerAction.put("abstraction", "unifiedAccount");
        innerAction.put("nonce", System.currentTimeMillis());

        exchange.multiSig("0x" + "C".repeat(40), innerAction, List.of(), 123L);

        JsonNode payload = lastExchangeAction().get("payload");
        assertEquals("userSetAbstraction", payload.get("action").get("type").asText());
        assertEquals("u", payload.get("action").get("abstraction").asText());
        // The caller's map must not be mutated by the rewrite
        assertEquals("unifiedAccount", innerAction.get("abstraction"));
    }

    @Test
    void testMultiSigLeavesOtherActionsUnchanged() {
        Map<String, Object> innerAction = new LinkedHashMap<>();
        innerAction.put("type", "noop");

        exchange.multiSig("0x" + "C".repeat(40), innerAction, List.of(), 123L);

        JsonNode payloadAction = lastExchangeAction().get("payload").get("action");
        assertEquals("noop", payloadAction.get("type").asText());
        assertFalse(payloadAction.has("abstraction"));
    }

    // ==================== Item 1: gossipPriorityBid ====================

    @Test
    void testGossipPriorityBid() {
        JsonNode response = exchange.gossipPriorityBid(0, "8.8.8.8", 1);
        assertEquals("ok", response.get("status").asText());

        JsonNode action = lastExchangeAction();
        assertEquals("gossipPriorityBid", action.get("type").asText());
        assertEquals(0, action.get("slotId").asInt());
        assertEquals("8.8.8.8", action.get("ip").asText());
        assertEquals(1, action.get("maxGas").asInt());
    }

    // ==================== Item 6: vault fallback + dex pass-through ====================

    @Test
    void testClosePositionMarketUsesVaultAddress() {
        exchange.setVaultAddress(VAULT_ADDRESS);

        Order order = exchange.closePositionMarket("ETH");
        assertEquals("ok", order.getStatus());

        JsonNode stateRequest = infoRequests.stream()
                .filter(r -> "clearinghouseState".equals(r.get("type").asText()))
                .findFirst().orElseThrow();
        assertEquals(VAULT_ADDRESS.toLowerCase(), stateRequest.get("user").asText());
        assertFalse(stateRequest.has("dex"));
    }

    @Test
    void testClosePositionPassesDexToClearinghouseState() {
        // The local universe only reports the default-dex coin "ETH", so a HIP-3
        // close must fail after the position lookup; the point of this test is the
        // dex=xyz carried by the clearinghouseState request (Python user_state(address, dex))
        HypeError error = assertThrows(HypeError.class, () -> exchange.closePositionMarket("xyz:SP500"));
        assertTrue(error.getMessage().contains("xyz:SP500"));

        JsonNode stateRequest = infoRequests.stream()
                .filter(r -> "clearinghouseState".equals(r.get("type").asText()))
                .findFirst().orElseThrow();
        assertEquals("xyz", stateRequest.get("dex").asText());
    }

    // ==================== Item 3: priority grouping ====================

    @Test
    void testBulkOrdersPriorityGrouping() {
        OrderRequest req = OrderRequest.Open.limit("ETH", true, "1", "3000", null);
        BulkOrder result = exchange.bulkOrders(List.of(req), null, new PriorityGrouping(12345));
        assertEquals("ok", result.getStatus());

        JsonNode grouping = lastExchangeAction().get("grouping");
        assertTrue(grouping.isObject());
        assertEquals(12345, grouping.get("p").asInt());
    }

    @Test
    void testBulkOrdersStringGroupingStillWorks() {
        OrderRequest req = OrderRequest.Open.limit("ETH", true, "1", "3000", null);
        BulkOrder result = exchange.bulkOrders(List.of(req), null, "normalTpsl");
        assertEquals("ok", result.getStatus());
        assertEquals("normalTpsl", lastExchangeAction().get("grouping").asText());
    }

    // ==================== Fork sync: TWAP orders ====================

    @Test
    void testTwapOrderPlainWire() {
        TwapOrderRequest req = TwapOrderRequest.of("ETH", true, "2", 10, null);
        TwapOrder result = exchange.twapOrder(req);
        assertEquals("ok", result.getStatus());

        JsonNode action = lastExchangeAction();
        assertEquals("twapOrder", action.get("type").asText());
        JsonNode twap = action.get("twap");
        assertEquals(0, twap.get("a").asInt()); // ETH is index 0 in the canned universe
        assertTrue(twap.get("b").asBoolean());
        assertEquals("2", twap.get("s").asText()); // canonical form, no trailing zeros
        assertEquals(10, twap.get("m").asInt());
        assertFalse(action.has("details")); // no trigger/stop -> details omitted entirely
    }

    @Test
    void testTwapOrderDetailsPairedNulls() {
        // Trigger present, stop absent -> t object + explicit s:null (the backend's
        // Rust Option serialization requires both keys when hashing)
        TwapOrderRequest triggerOnly = TwapOrderRequest.of("ETH", false, "1", 5, null);
        triggerOnly.setTriggerPx("3000.50");
        exchange.twapOrder(triggerOnly);
        JsonNode details = lastExchangeAction().get("details");
        assertEquals("3000.5", details.get("t").get("p").asText()); // canonical trigger px
        assertTrue(details.get("t").get("a").asBoolean()); // triggerAbove defaults to true
        assertTrue(details.get("s").isNull());

        // Stop present, trigger absent -> explicit t:null + s value
        TwapOrderRequest stopOnly = TwapOrderRequest.of("ETH", false, "1", 5, "2800.0");
        exchange.twapOrder(stopOnly);
        JsonNode details2 = lastExchangeAction().get("details");
        assertTrue(details2.get("t").isNull());
        assertEquals("2800", details2.get("s").asText()); // canonical stop px
    }

    @Test
    void testTwapCancelWire() {
        TwapCancelResult result = exchange.twapCancel("ETH", 999L);
        assertEquals("ok", result.getStatus());

        JsonNode action = lastExchangeAction();
        assertEquals("twapCancel", action.get("type").asText());
        assertEquals(0, action.get("a").asInt());
        assertEquals(999L, action.get("t").asLong());
    }

    @Test
    void testTwapHistoryParses() {
        List<TwapHistoryEntry> history = client.getInfo().twapHistory("0x" + "D".repeat(40));
        assertEquals(1, history.size());
        assertEquals(999L, history.get(0).getTwapId());
        assertTrue(history.get(0).getStatus().isTerminal());
        assertEquals("ETH", history.get(0).getState().getCoin());
        assertEquals("1.5", history.get(0).getState().getExecutedSz());
    }

    // ==================== Item 7: convertToMultiSigUser overload ====================

    @Test
    void testConvertToMultiSigUserOverloadSortsAndSerializesSigners() throws Exception {
        exchange.convertToMultiSigUser(
                List.of("0x" + "B".repeat(40), "0x" + "A".repeat(40)), 2);

        JsonNode action = lastExchangeAction();
        assertEquals("convertToMultiSigUser", action.get("type").asText());
        JsonNode signers = JSONUtil.readTree(action.get("signers").asText());
        assertEquals("0x" + "A".repeat(40), signers.get("authorizedUsers").get(0).asText());
        assertEquals("0x" + "B".repeat(40), signers.get("authorizedUsers").get(1).asText());
        assertEquals(2, signers.get("threshold").asInt());
    }
}
