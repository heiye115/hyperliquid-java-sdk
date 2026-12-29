package io.github.hyperliquid.sdk.api.exchange;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.model.order.*;
import io.github.hyperliquid.sdk.utils.HypeError;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Manual live-trading suite for the protocol-level order API.
 */
@Disabled("manual live-trading suite; requires HYPERLIQUID_TEST_PRIVATE_KEY and funded testnet account")
public class LiveOrderLifecycleTest {
    private final String privateKey = System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY");
    private final HyperliquidClient client = HyperliquidClient.builder()
            .testNetUrl()
            .addPrivateKey(privateKey)
            .skipWs(true)
            .disableAutoWarmUpCache()
            .build();

    @Test
    public void limitOrderLifecycle() {
        PlaceOrderRequest request = PlaceOrderRequest.limit(
                InstrumentType.PERP, "ETH", Side.BUY, "0.001", "1.0", Tif.GTC
        ).withCloid(Cloid.auto());
        PlaceOrderResponse response = client.getExchange().placeOrder(request);
        System.out.println(JSONUtil.writeValueAsString(response));

        PlaceOrderResponse.Resting resting = response.getResponse().getData().getStatuses().get(0).getResting();
        if (resting != null) {
            client.getExchange().cancel("ETH", resting.getOid());
        }
    }

    @Test
    public void marketLikeIocOrder() {
        Exchange exchange = client.getExchange();
        String price = exchange.computeSlippagePrice("ETH", true, "0.05");
        PlaceOrderRequest request = PlaceOrderRequest.limit(
                InstrumentType.PERP, "ETH", Side.BUY, "0.001", price, Tif.IOC
        );
        System.out.println(JSONUtil.writeValueAsString(exchange.placeOrder(request)));
    }

    @Test
    public void triggerOrderLifecycle() {
        PlaceOrderRequest request = PlaceOrderRequest.trigger(
                InstrumentType.PERP, "ETH", Side.SELL, "0.001", "1.0", true,
                TriggerOrderType.TpslType.SL, true
        ).withCloid(Cloid.auto());
        PlaceOrderResponse response = client.getExchange().placeOrder(request);
        System.out.println(JSONUtil.writeValueAsString(response));
        PlaceOrderResponse.Resting resting = response.getResponse().getData().getStatuses().get(0).getResting();
        if (resting != null) {
            client.getExchange().cancel("ETH", resting.getOid());
        }
    }

    @Test
    public void bulkOrdersAndCancelAll() {
        Exchange exchange = client.getExchange();
        BulkPlaceOrderRequest request = BulkPlaceOrderRequest.of(List.of(
                PlaceOrderRequest.limit(InstrumentType.PERP, "ETH", Side.BUY, "0.001", "1.0", Tif.GTC),
                PlaceOrderRequest.limit(InstrumentType.PERP, "ETH", Side.SELL, "0.001", "9999", Tif.GTC)
        ));
        System.out.println(JSONUtil.writeValueAsString(exchange.placeOrders(request)));
        System.out.println(JSONUtil.writeValueAsString(exchange.closeAllPositions()));
    }

    @Test
    public void requestValidationIsLocal() {
        assertThrows(HypeError.class, () -> new PlaceOrderRequest(
                null, "ETH", Side.BUY, "0.01", "1.0", new OrderType(LimitOrderType.gtc()), false, null
        ));
        assertThrows(HypeError.class, () -> PlaceOrderRequest.limit(
                InstrumentType.PERP, "ETH", null, "0.01", "1.0", Tif.GTC
        ));
    }
}
