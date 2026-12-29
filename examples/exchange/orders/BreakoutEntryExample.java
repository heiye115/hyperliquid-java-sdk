package io.github.hyperliquid.sdk.examples.exchange.orders;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.model.order.Cloid;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.PlaceOrderResponse;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.TriggerOrderType;

/**
 * Demonstrates breakout entries with Hyperliquid trigger orders.
 *
 * <p>In the wire protocol, {@code TP} means trigger upward and {@code SL}
 * means trigger downward. For entry orders, {@code reduceOnly} is false.</p>
 */
public final class BreakoutEntryExample {
    private BreakoutEntryExample() {
    }

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addPrivateKey(System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY"))
                .skipWs(true)
                .disableAutoWarmUpCache()
                .build()) {
            Exchange exchange = client.getExchange();

            // Long entry when price rises through 3500.
            PlaceOrderRequest longBreakout = PlaceOrderRequest.trigger(
                    InstrumentType.PERP,
                    "ETH",
                    Side.BUY,
                    "0.01",
                    "3500.0",
                    true,
                    TriggerOrderType.TpslType.TP,
                    false
            ).withCloid(Cloid.auto());

            // Short entry when price falls through 3000.
            PlaceOrderRequest shortBreakdown = PlaceOrderRequest.trigger(
                    InstrumentType.PERP,
                    "ETH",
                    Side.SELL,
                    "0.01",
                    "3000.0",
                    true,
                    TriggerOrderType.TpslType.SL,
                    false
            ).withCloid(Cloid.auto());

            PlaceOrderResponse response = exchange.placeOrder(longBreakout);
            System.out.println("Long breakout: " + response);
            response = exchange.placeOrder(shortBreakdown);
            System.out.println("Short breakdown: " + response);
        }
    }
}
