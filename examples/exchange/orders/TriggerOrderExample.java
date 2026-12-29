package io.github.hyperliquid.sdk.examples.exchange.orders;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.model.order.Cloid;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.PlaceOrderResponse;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.TriggerOrderType;

/** Demonstrates a reduce-only market trigger order. */
public final class TriggerOrderExample {
    private TriggerOrderExample() {
    }

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addPrivateKey(System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY"))
                .skipWs(true)
                .disableAutoWarmUpCache()
                .build()) {
            PlaceOrderRequest request = PlaceOrderRequest.trigger(
                    InstrumentType.PERP, "ETH", Side.SELL, "0.01", "92000.0", true,
                    TriggerOrderType.TpslType.TP, true
            ).withCloid(Cloid.auto());
            PlaceOrderResponse response = client.getExchange().placeOrder(request);
            System.out.println(response);
        }
    }
}
