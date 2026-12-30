package io.github.hyperliquid.sdk.examples.exchange.orders;

import io.github.hyperliquid.sdk.HyperliquidClient;

/** Demonstrates the one retained position convenience: closing all positions. */
public final class CloseAllPositionsExample {
    private CloseAllPositionsExample() {
    }

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addPrivateKey(System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY"))
                .skipWs(true)
                .disableAutoWarmUpCache()
                .build()) {
            System.out.println(client.getExchange().closeAllPositions("0.01"));
        }
    }
}
