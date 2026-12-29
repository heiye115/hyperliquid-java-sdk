package io.github.hyperliquid.sdk.examples.exchange.orders;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.model.order.Cloid;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.PlaceOrderResponse;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.TriggerOrderType;

/**
 * Demonstrates a trigger order that executes as a limit after activation.
 */
public final class TriggerLimitOrderExample {
    private TriggerLimitOrderExample() {
    }

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addPrivateKey(System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY"))
                .skipWs(true)
                .disableAutoWarmUpCache()
                .build()) {
            PlaceOrderRequest request = PlaceOrderRequest.triggerWithLimit(
                    InstrumentType.PERP,
                    "ETH",
                    Side.SELL,
                    "0.01",
                    "3400.0",
                    "3395.0",
                    false,
                    TriggerOrderType.TpslType.SL,
                    true
            ).withCloid(Cloid.auto());
            PlaceOrderResponse response = client.getExchange().placeOrder(request);
            System.out.println(response);
        }
    }
}
