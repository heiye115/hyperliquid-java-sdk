package io.github.hyperliquid.sdk.examples.exchange.orders;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.order.BuilderFee;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderOptions;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.PlaceOrderResponse;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.Tif;

/**
 * Demonstrates Hyperliquid Builder Codes.
 *
 * <p>Set BUILDER_ADDRESS to a funded builder address. The user must first
 * approve the builder with {@code approveBuilderFee}; this action is signed by
 * the main wallet, not an agent/API wallet. The order fee is expressed in
 * tenths of basis points: {@code 1} means 0.1 basis point (0.001%).</p>
 */
public final class BuilderFeeOrderExample {
    private BuilderFeeOrderExample() {
    }

    public static void main(String[] args) {
        String builder = System.getenv("BUILDER_ADDRESS");
        if (builder == null || builder.isBlank()) {
            throw new IllegalStateException("Set BUILDER_ADDRESS to a 0x-prefixed builder address.");
        }
        String builderAddress = builder.toLowerCase();

        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addPrivateKey(System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY"))
                .skipWs(true)
                .disableAutoWarmUpCache()
                .build()) {
            Exchange exchange = client.getExchange();
            Info info = client.getInfo();
            String user = client.getSingleAddress();

            // Approve up to 0.1%. Exchange rejects the call if the builder is not eligible.
            exchange.approveBuilderFee(builderAddress, "0.001%");

            // Optional: verify the approved maximum before placing the order.
            Long approvedMaxFee = info.queryMaxBuilderFee(user, builderAddress);
            System.out.println("Approved max builder fee: " + approvedMaxFee);

            PlaceOrderRequest request = PlaceOrderRequest.limit(
                    InstrumentType.PERP, "ETH", Side.BUY, "0.01", "1800.0", Tif.GTC
            );
            // f=1 is 0.1 basis point (0.001%), matching the approval above.
            PlaceOrderResponse response = exchange.placeOrder(
                    request,
                    PlaceOrderOptions.of(new BuilderFee(builderAddress, 1))
            );
            System.out.println(response);
        }
    }
}
