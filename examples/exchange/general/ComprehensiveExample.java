package io.github.hyperliquid.sdk.examples.exchange.general;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.info.ClearinghouseStateResponse;
import io.github.hyperliquid.sdk.model.info.L2BookResponse;
import io.github.hyperliquid.sdk.model.order.BulkPlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.BulkPlaceOrderResponse;
import io.github.hyperliquid.sdk.model.order.GroupingType;
import io.github.hyperliquid.sdk.model.order.InstrumentType;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.Side;
import io.github.hyperliquid.sdk.model.order.Tif;
import io.github.hyperliquid.sdk.error.HypeError;
import io.github.hyperliquid.sdk.utils.JSONUtil;

import java.util.List;

/** Comprehensive low-level SDK tour. */
public class ComprehensiveExample {
    public static void main(String[] args) {
        String primaryWalletAddress = System.getenv("PRIMARY_WALLET_ADDRESS");
        String apiWalletPrivateKey = System.getenv("API_WALLET_PRIVATE_KEY");
        if (primaryWalletAddress == null || apiWalletPrivateKey == null) {
            throw new IllegalStateException(
                    "Please set PRIMARY_WALLET_ADDRESS and API_WALLET_PRIVATE_KEY environment variables");
        }

        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addApiWallet(primaryWalletAddress, apiWalletPrivateKey)
                .timeout(15)
                .build()) {
            Info info = client.getInfo();
            Exchange exchange = client.getExchange();
            String address = client.getSingleAddress().toLowerCase();
            System.out.println("=== Hyperliquid Java SDK Comprehensive Example ===");
            System.out.println("Wallet address: " + address + "\n");

            L2BookResponse book = info.queryL2Book("ETH");
            if (book.getLevels() != null && !book.getLevels().isEmpty()) {
                System.out.println("ETH best bid/ask: "
                        + book.getLevels().get(0).getFirst().getPx() + " / "
                        + book.getLevels().get(1).getFirst().getPx());
            }

            ClearinghouseStateResponse state = info.queryClearinghouseState(address);
            if (state != null && state.getMarginSummary() != null) {
                System.out.println("Account value: " + state.getMarginSummary().getAccountValue());
            }

            String marketPrice = exchange.computeSlippagePrice("ETH", true, "0.05");
            PlaceOrderRequest marketLike = PlaceOrderRequest.limit(
                    InstrumentType.PERP, "ETH", Side.BUY, "0.01", marketPrice, Tif.IOC
            );
            System.out.println("Market-like IOC: " + exchange.placeOrder(marketLike).getStatus());

            BulkPlaceOrderRequest bulk = BulkPlaceOrderRequest.of(
                    List.of(
                            PlaceOrderRequest.limit(InstrumentType.PERP, "BTC", Side.BUY, "0.001", "95000.0", Tif.GTC),
                            PlaceOrderRequest.limit(InstrumentType.PERP, "ETH", Side.SELL, "0.01", "3500.0", Tif.GTC)
                    ),
                    GroupingType.NA
            );
            BulkPlaceOrderResponse bulkResult = exchange.placeOrders(bulk);
            System.out.println("Bulk orders: " + JSONUtil.writeValueAsString(bulkResult));

            exchange.updateLeverage("ETH", true, 10);
            System.out.println("Leverage set to 10x cross.");
            System.out.println("\n=== ComprehensiveExample execution completed ===");
        } catch (HypeError e) {
            System.err.println("Hyperliquid action failed: " + e.getMessage());
        }
    }
}
