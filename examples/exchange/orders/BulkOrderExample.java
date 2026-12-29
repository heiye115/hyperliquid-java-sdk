package io.github.hyperliquid.sdk.examples.exchange.orders;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.model.order.BulkPlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.BulkPlaceOrderResponse;
import io.github.hyperliquid.sdk.model.order.GroupingType;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.Tif;

import java.util.List;

/** Demonstrates bulk order submission with official grouping. */
public final class BulkOrderExample {
    private BulkOrderExample() {
    }

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addPrivateKey(System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY"))
                .skipWs(true)
                .disableAutoWarmUpCache()
                .build()) {
            Exchange exchange = client.getExchange();
            BulkPlaceOrderRequest request = BulkPlaceOrderRequest.of(
                    List.of(
                            PlaceOrderRequest.limit(InstrumentType.PERP, "BTC", Side.BUY, "0.001", "95000.0", Tif.GTC),
                            PlaceOrderRequest.limit(InstrumentType.PERP, "ETH", Side.SELL, "0.01", "3500.0", Tif.GTC)
                    ),
                    GroupingType.NA
            );
            BulkPlaceOrderResponse response = exchange.placeOrders(request);
            System.out.println(response);
        }
    }
}
