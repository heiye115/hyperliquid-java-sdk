package io.github.hyperliquid.sdk.examples.exchange.orders;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.model.order.Cloid;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.PlaceOrderResponse;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.Tif;

/** Demonstrates a fully specified GTC limit order. */
public final class LimitOrderExample {
    private LimitOrderExample() {
    }

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addPrivateKey(System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY"))
                .skipWs(true)
                .disableAutoWarmUpCache()
                .build()) {
            Exchange exchange = client.getExchange();
            PlaceOrderRequest request = PlaceOrderRequest.limit(
                    InstrumentType.PERP, "ETH", Side.BUY, "0.01", "1800.0", Tif.GTC
            ).withCloid(Cloid.auto());
            PlaceOrderResponse response = exchange.placeOrder(request);
            System.out.println(response);
        }
    }
}
