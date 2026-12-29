package io.github.hyperliquid.sdk.examples.exchange.orders;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.model.order.BulkPlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.BulkPlaceOrderResponse;
import io.github.hyperliquid.sdk.model.order.GroupingType;
import io.github.hyperliquid.sdk.model.order.Cloid;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.TriggerOrderType;

import java.util.List;

/**
 * Demonstrates reduce-only SL/TP triggers for an existing ETH long position.
 */
public final class StopLossTakeProfitExample {
    private StopLossTakeProfitExample() {
    }

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addPrivateKey(System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY"))
                .skipWs(true)
                .disableAutoWarmUpCache()
                .build()) {
            PlaceOrderRequest stopLoss = PlaceOrderRequest.trigger(
                    InstrumentType.PERP,
                    "ETH",
                    Side.SELL,
                    "0.01",
                    "3400.0",
                    true,
                    TriggerOrderType.TpslType.SL,
                    true
            ).withCloid(Cloid.auto());

            PlaceOrderRequest takeProfit = PlaceOrderRequest.trigger(
                    InstrumentType.PERP,
                    "ETH",
                    Side.SELL,
                    "0.01",
                    "3600.0",
                    true,
                    TriggerOrderType.TpslType.TP,
                    true
            ).withCloid(Cloid.auto());

            // normalTpsl links the two child orders so filling one cancels the other.
            BulkPlaceOrderRequest request = BulkPlaceOrderRequest.of(
                    List.of(stopLoss, takeProfit),
                    GroupingType.NORMAL_TPSL
            );
            BulkPlaceOrderResponse response = client.getExchange().placeOrders(request);
            System.out.println(response);
        }
    }
}
