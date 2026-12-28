package io.github.hyperliquid.sdk;

import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.approve.ApproveAgentSignRequest;
import io.github.hyperliquid.sdk.model.info.*;
import io.github.hyperliquid.sdk.model.order.*;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import io.github.hyperliquid.sdk.utils.Signing;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.web3j.crypto.Credentials;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Manual live-trading test suite.
 * <p>
 * These methods intentionally place, modify and cancel orders on testnet, and
 * many use placeholder order ids. They are disabled from ordinary CI because
 * execution depends on a funded account and would create real testnet state.
 * Remove {@code @Disabled} locally after configuring a test key.
 * </p>
 */
@Disabled("manual live-trading suite; requires HYPERLIQUID_TEST_PRIVATE_KEY and funded testnet account")
public class OrderTest {

    /**
     * Private key (testnet), read from the environment for local manual runs.
     */
    String privateKey = System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY");

    /**
     * Unified client (testnet)
     */
    HyperliquidClient client = HyperliquidClient.builder()
            .testNetUrl()
            .addPrivateKey(privateKey)
            .skipWs(true)
            .disableAutoWarmUpCache()
            .build();

    /**
     * Market order placement
     **/
    @Test
    public void testMarketOrder() throws JacksonException {
        Cloid auto = Cloid.auto();
        System.out.println("auto:" + auto);
        OrderRequest req = OrderRequest.Open.market("ETH", true, "0.02", auto);
        Order order = client.getExchange().order(req);
        System.out.println(JSONUtil.writeValueAsString(order));
    }

    /**
     * Market close position
     **/
    @Test
    public void testMarketCloseOrder() throws JacksonException {
        OrderRequest req = OrderRequest.Close.market("ETH", "0.01", Cloid.auto());
        Order order = client.getExchange().order(req);
        System.out.println(JSONUtil.writeValueAsString(order));
    }

    /**
     * Close all positions at market price
     **/
    @Test
    public void testMarketCloseAllOrder() {
        Order order = client.getExchange().closePositionMarket("ETH");
        System.out.println(order);
    }

    /**
     * Limit order placement
     **/
    @Test
    public void testLimitOrder() {
        Cloid auto = Cloid.auto();
        System.out.println("auto:" + auto);
        OrderRequest req = OrderRequest.Open.limit("BTC", true, "0.001", "81000.0", auto);
        Order order = client.getExchange().order(req);
        System.out.println(order);
    }

    /**
     * Limit close position
     **/
    @Test
    public void testLimitCloseOrder() {
        OrderRequest req = OrderRequest.Close.limit("ETH", "0.01", "3500.0", Cloid.auto());
        Order order = client.getExchange().order(req);
        System.out.println(order);
    }

    /**
     * Close all positions at limit price
     **/
    @Test
    public void testClosePositionLimit() {
//        Order order = client.getExchange().closePositionLimit(Tif.GTC, "BTC", "90000.0", Cloid.auto());
//        System.out.println(order);

        OrderRequest req = OrderRequest.Close.limit(Tif.GTC, "BTC", true, "0.001", "85000.0", Cloid.auto());
        Order order = client.getExchange().order(req);
        System.out.println(order);
    }

    /**
     * Test order cancellation by coin and order ID.
     */
    @Test
    public void testCancel() {
        CancelResponse eth = client.getExchange().cancel("ETH", 0000L);
        System.out.println(eth);
    }

    @Test
    public void testCancels() {
        List<CancelRequest> requests = List.of(
                new CancelRequest("ETH", 0000L),
                new CancelRequest("ETH", 0000L)
        );
        CancelResponse cancelOrders = client.getExchange().cancelOrders(requests);
        System.out.println(cancelOrders);
    }

    @Test
    public void testCancelByCloids() {
        List<CancelByCloidRequest> requests = List.of(
                CancelByCloidRequest.of("BTC", Cloid.fromStr("0x...")),
                CancelByCloidRequest.of("BTC", Cloid.fromStr("0x..."))
        );
        CancelResponse cancelOrders = client.getExchange().cancelByCloids(requests);
        System.out.println(cancelOrders);
    }

    /**
     * Test placing a market order and then immediately closing the position.
     */
    @Test
    public void testMarketOrderALL() {
        OrderRequest req = OrderRequest.Open.market("ETH", true, "0.01");
        Order order = client.getExchange().order(req);
        System.out.println(order);
        Order closeOrder = client.getExchange().closePositionMarket("ETH");
        System.out.println(closeOrder);
    }

    /**
     * Test placing a trigger order (breakout above).
     * <p>
     * Uses breakoutAbove instead of the removed trigger method.
     * </p>
     */
    @Test
    public void testTriggerOrderALL() {
        // Use breakoutAbove instead of the removed trigger method
        OrderRequest req = OrderRequest.Open.breakoutAbove("ETH", "0.01", "4000.0");
        Order order = client.getExchange().order(req);
        System.out.println(order);
    }

    /**
     * Market order placement with explicit Cloid.
     */
    @Test
    public void testMarketOrderWithCloid() {
        OrderRequest req = OrderRequest.Open.market("ETH", true, "0.01", Cloid.auto());
        Order order = client.getExchange().order(req);
        System.out.println(order);
    }

    /**
     * Limit order placement using builder pattern.
     */
    @Test
    public void testBuilderLimitOrder() {
        OrderRequest req = OrderRequest.builder()
                .perp("ETH")
                .buy("0.01")
                .limitPrice("3500.0")
                .build();
        Order order = client.getExchange().order(req);
        System.out.println(order);
    }

    /**
     * Trigger order (breakout above) using builder pattern.
     */
    @Test
    public void testBuilderTriggerOrder() {
        OrderRequest req = OrderRequest.builder()
                .perp("ETH")
                .buy("0.01")
                .stopAbove("2950.0")
                .limitPrice("3000.0")
                .build();
        Order order = client.getExchange().order(req);
        System.out.println(order);
    }

    /**
     * Combined order: open position with take-profit and stop-loss using
     * bulkOrders.
     */
    @Test
    public void testBulkNormalTpsl() throws JacksonException {
        OrderWithTpSlBuilder builder = OrderRequest.entryWithTpSl()
                .cloid(Cloid.auto())
                .perp("BTC")
                .buy("0.002")
                .takeProfit("90000.0")
                .stopLoss("90000.0");
//        BulkOrderResponse bulkOrder = client.getExchange().bulkOrders(builder.buildNormalTpsl());
//        System.out.println(JSONUtil.writeValueAsString(bulkOrder));

        List<OrderRequest> orders = new ArrayList<>();
        orders.add(OrderRequest.Open.market("BTC", true, "0.002"));
        orders.add(OrderRequest.builder().perp("BTC").sell("0.001").limitPrice("93000.0").orderType(TriggerOrderType.tp("92000.0", false)).reduceOnly().build());
        orders.add(OrderRequest.builder().perp("BTC").sell("0").limitPrice("90000.0").orderType(TriggerOrderType.sl("90000.0", true)).reduceOnly().build());
        OrderGroup orderGroup = new OrderGroup(orders, GroupingType.NORMAL_TPSL);
        BulkOrderResponse bulkOrder2 = client.getExchange().bulkOrders(orderGroup);
        System.out.println(JSONUtil.writeValueAsString(bulkOrder2));

    }

    /**
     * Combined order: add position-level take-profit/stop-loss using bulkOrders.
     */
    @Test
    public void testBulkPositionTpsl() throws JacksonException {
        OrderWithTpSlBuilder builder = OrderRequest.entryWithTpSl()
                .perp("ETH")
                .closePosition("0.01", true)
                .takeProfit("3600.0")
                .stopLoss("3400.0");
        BulkOrderResponse bulkOrder = client.getExchange().bulkOrders(builder.buildPositionTpsl());
        System.out.println(bulkOrder);
    }

    @Test
    public void testBulkPositionTpsl2() throws JacksonException {
        List<OrderRequest> orders = new ArrayList<>();
        orders.add(OrderRequest.builder().perp("BTC").sell("0.001").limitPrice("93000.0").orderType(TriggerOrderType.tp("93000.0", false)).reduceOnly().build());
        orders.add(OrderRequest.builder().perp("BTC").sell("0").limitPrice("90000.0").orderType(TriggerOrderType.sl("90000.0", true)).reduceOnly().build());
        OrderGroup orderGroup = new OrderGroup(orders, GroupingType.POSITION_TPSL);
        BulkOrderResponse bulkOrder = client.getExchange().bulkOrders(orderGroup);
        System.out.println(JSONUtil.writeValueAsString(bulkOrder));
    }

    /**
     * Batch order placement using normal grouping (na) with a list of orders.
     */
    @Test
    public void testBulkNormalOrdersList() {
        OrderRequest buyOrder = OrderRequest.builder()
                .perp("ETH")
                .buy("0.01")
                .limitPrice("3500.0")
                .build();

        OrderRequest sellOrder = OrderRequest.builder()
                .perp("ETH")
                .sell("0.01")
                .limitPrice("3600.0")
                .build();

        BulkOrderResponse bulkOrder = client.getExchange().bulkOrders(List.of(buyOrder, sellOrder));
        System.out.println(bulkOrder);
    }

    /**
     * Test stop loss close position
     */
    @Test
    public void testStopLoss() throws JacksonException {
        OrderRequest req = OrderRequest.Close.stopLoss("ETH", true, "0.01", "3500.0");
        Order order = client.getExchange().order(req);
        System.out.println(JSONUtil.writeValueAsString(order));
    }

    /**
     * Test take profit close position
     */
    @Test
    public void testTakeProfit() throws JacksonException {
        OrderRequest req = OrderRequest.Close.takeProfit("ETH", true, "0.01", "3000.0");
        Order order = client.getExchange().order(req);
        System.out.println(JSONUtil.writeValueAsString(order));
    }

    /**
     * Convenience factories: takeProfitForLong/Short and stopLossForLong/Short.
     */
    @Test
    public void testTpSlConvenienceFactories() {
        OrderRequest tpLong = OrderRequest.Close.takeProfitForLong("ETH", "0.01", "3600.0");
        OrderRequest tpShort = OrderRequest.Close.takeProfitForShort("ETH", "0.01", "3000.0");
        OrderRequest slLong = OrderRequest.Close.stopLossForLong("ETH", "0.01", "3400.0");
        OrderRequest slShort = OrderRequest.Close.stopLossForShort("ETH", "0.01", "3200.0");

        assertTrue(tpLong.getReduceOnly());
        assertTrue(tpShort.getReduceOnly());
        assertTrue(slLong.getReduceOnly());
        assertTrue(slShort.getReduceOnly());

        assertEquals(Boolean.FALSE, tpLong.getIsBuy());
        assertEquals(Boolean.TRUE, tpShort.getIsBuy());
        assertEquals(Boolean.FALSE, slLong.getIsBuy());
        assertEquals(Boolean.TRUE, slShort.getIsBuy());
    }

    /**
     * Test querying order status by address and order ID.
     */
    @Test
    public void testOrderStatus() throws JacksonException {
        Info info = client.getInfo();
        OrderStatus orderStatus = info.orderStatus("0x...", 000L);
        System.out.println(JSONUtil.writeValueAsString(orderStatus));
    }

    /**
     * Test take profit orders.
     * <p>
     * Includes both regular limit take profit and conditional limit take profit.
     * </p>
     */
    @Test
    public void testTakeProfit2() throws JacksonException {
        // Conditional limit take profit order
        OrderRequest req2 = OrderRequest.builder()
                .perp("ETH")
                .sell("0.01") // or .buy("0.01")
                .limitPrice("3000.0") // Take profit price
                .stopAbove("3000.0") // Trigger price
                .reduceOnly() // Reduce only
                .build();
        Order order2 = client.getExchange().order(req2);
        System.out.println(JSONUtil.writeValueAsString(order2));
    }

    /**
     * Test stop loss orders.
     * <p>
     * Specifically tests conditional limit stop loss orders.
     * </p>
     */
    @Test
    public void testStopLoss2() throws JacksonException {
        // Conditional limit stop loss order
        OrderRequest req2 = OrderRequest.builder()
                .perp("ETH")
                .sell("0.01") // or .buy("0.01")
                .limitPrice("2900.0") // Stop loss price
                .stopBelow("2900.0") // Trigger price
                .reduceOnly() // Reduce only
                .build();
        Order order2 = client.getExchange().order(req2);
        System.out.println(JSONUtil.writeValueAsString(order2));
    }

    @Test
    public void testClearinghouseState() throws JacksonException {
        ClearinghouseState clearinghouseState = client.getInfo().clearinghouseState("0x...");
        System.out.println(JSONUtil.writeValueAsString(clearinghouseState));

    }

    @Test
    public void testFrontendOpenOrders() throws JacksonException {
        List<FrontendOpenOrder> frontendOpenOrders = client.getInfo().frontendOpenOrders("0x...");
        System.out.println(JSONUtil.writeValueAsString(frontendOpenOrders));
    }

    @Test
    public void testModifyOrder() {
        //{"status":"err","response":"Cannot modify canceled or filled order"}
        //{"status":"ok","response":{"type":"default"}}
        ModifyOrderRequest req = ModifyOrderRequest.byOid("BTC", 000L);
        req.setBuy(false);
        req.setLimitPx("91000.0");
        req.setSz("0");
        req.setReduceOnly(true);
        req.setOrderType(TriggerOrderType.sl("91000.0", true));

        ModifyOrderResponse modifyOrder = client.getExchange().modifyOrder(req);
        System.out.println(modifyOrder);
    }

    @Test
    public void testModifyOrders() {
        ModifyOrderRequest req1 = ModifyOrderRequest.byOid("BTC", 0000L);
        req1.setBuy(Boolean.FALSE);
        req1.setLimitPx("85100.0");
        req1.setSz("0.001");
        req1.setReduceOnly(Boolean.TRUE);
        req1.setOrderType(TriggerOrderType.sl("85100.0", Boolean.TRUE));

        ModifyOrderRequest req2 = ModifyOrderRequest.byOid("BTC", 0000L);
        req2.setBuy(Boolean.FALSE);
        req2.setLimitPx("89100.0");
        req2.setSz("0.001");
        req2.setReduceOnly(Boolean.TRUE);
        req2.setOrderType(TriggerOrderType.tp("89100.0", Boolean.TRUE));
        ModifyOrderResponse modifyOrder = client.getExchange().modifyOrders(List.of(req1, req2));
        System.out.println(modifyOrder);
    }


    @Test
    public void testSpotLimitBuy() throws JacksonException {
        OrderRequest spotLimitBuy = OrderRequest.Open.spotLimitBuy("10000", "10000", "0.055");
        Order order = client.getExchange().order(spotLimitBuy);
        System.out.println(JSONUtil.writeValueAsString(order));
    }

    @Test
    public void testSpotMeta() throws JacksonException {
        SpotMeta spotMeta = client.getInfo().spotMeta();
        System.out.println(JSONUtil.writeValueAsString(spotMeta));
    }

    @Test
    public void testMeta() throws JacksonException {
        Meta meta = client.getInfo().meta();
        System.out.println(JSONUtil.writeValueAsString(meta));
    }

    @Test
    public void testCandleSnapshotLatest() throws JacksonException {
        Candle candle = client.getInfo().candleSnapshotLatest("@1270", CandleInterval.MINUTE_1);
        System.out.println(JSONUtil.writeValueAsString(candle));
    }

    @Test
    public void testl2Book() throws JacksonException {
        L2Book l2Book = client.getInfo().l2Book("BTC");
        System.out.println(JSONUtil.writeValueAsString(l2Book));
    }

    @Test
    public void testUpdateLeverage() throws JacksonException {
        UpdateLeverageResponse updateLeverage = client.getExchange().updateLeverage("xyz:SILVER", false, 3);
        System.out.println(JSONUtil.writeValueAsString(updateLeverage));
    }

    @Test
    public void testComputeSlippagePrice() throws JacksonException {
        String price = client.getExchange().computeSlippagePrice("xyz:SILVER", true, "0.055");
        System.out.println(price);
    }

    /**
     * Two-step external signing flow on live testnet:
     * backend builds the EIP-712 request with a wallet-less client,
     * a simulated OneKey frontend signs the typed data JSON,
     * the backend submits the signature.
     * <p>
     * Set the master private key in the {@code privateKey} field (or the
     * {@code PRIVATE_KEY} environment variable) before running.
     */
    @Test
    public void testExternalSigningWithSimulatedOneKey() throws JacksonException {
        String masterKey = System.getenv("PRIVATE_KEY") != null ? System.getenv("PRIVATE_KEY") : privateKey;
        if ("your_private_key_here".equals(masterKey)) {
            throw new IllegalStateException(
                    "Set your master private key: OrderTest.privateKey field or the PRIVATE_KEY env var");
        }
        Credentials master = Credentials.create(masterKey);
        String masterAddress = master.getAddress();

        // Backend: wallet-less client — the master key never enters the SDK.
        HyperliquidClient backend = HyperliquidClient.builder()
                .testNetUrl()
                .skipWs(true)
                .build();

        // Step 1: backend builds the sign request (SDK generates a fresh agent key).
        ApproveAgentSignRequest req = backend.buildApproveAgentSignRequest("onekey-demo");
        System.out.println("==== Step 1: sign request built by backend ====");
        System.out.println("agentAddress (approved): " + req.getAgentAddress());
        System.out.println("agentPrivateKey (persist it!): " + req.getAgentPrivateKey());
        System.out.println("typedDataJson for OneKey: " + req.getTypedDataJson());

        // Step 2: simulated OneKey frontend — eth_signTypedData_v4 on the typed
        // data JSON with the master key held outside the SDK.
        Map<String, Object> signature = Signing.signTypedData(master, req.getTypedDataJson());
        String recovered = Signing.recoverFromTypedData(req.getTypedDataJson(), signature);
        System.out.println("==== Step 2: simulated OneKey signature ====");
        System.out.println("recovered signer: " + recovered);
        assertEquals(masterAddress, recovered);

        // Step 3: backend submits the signature.
        JsonNode resp = backend.postSignedAction(req.getAction(), req.getNonce(), signature);
        System.out.println("==== Step 3: submitted response ====");
        System.out.println(JSONUtil.writeValueAsString(resp));
        assertEquals("ok", resp.path("status").asString());
    }
}
