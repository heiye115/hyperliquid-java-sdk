package io.github.hyperliquid.sdk.api.exchange;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.model.transfer.SendAssetRequest;
import io.github.hyperliquid.sdk.model.transfer.SendToEvmRequest;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.utils.HypeError;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Live testnet coverage for the new Exchange actions.
 * <p>
 * Gated by {@code HYPERLIQUID_TEST_PRIVATE_KEY}. The test account may not have
 * HYPE staking balance or an agent wallet, so the exchange is allowed to reject
 * the action; the test asserts that the SDK signed and sent it (no
 * {@code NotSentHypeError}).
 * </p>
 */
class LiveExchangeActionIntegrationTest {

    private static HyperliquidClient client;
    private static Exchange exchange;
    private static String address;

    @BeforeAll
    static void setUp() {
        String privateKey = System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY");
        Assumptions.assumeTrue(privateKey != null && !privateKey.isBlank(),
                "HYPERLIQUID_TEST_PRIVATE_KEY is required for live testnet tests");
        client = HyperliquidClient.builder()
                .testNetUrl()
                .skipWs(true)
                .disableAutoWarmUpCache()
                .addPrivateKey(privateKey)
                .build();
        exchange = client.getExchange();
        address = client.getSingleAddress();
    }

    @AfterAll
    static void tearDown() {
        if (client != null) {
            client.close();
        }
    }

    private void assertSent(Runnable action) {
        try {
            action.run();
        } catch (HypeError e) {
            assertFalse(e instanceof HypeError.NotSentHypeError,
                    "action was not sent; SDK preparation failed: " + e.getMessage());
            System.out.println("[testnet] action rejected by exchange (expected for unfunded/agent-less account): "
                    + e.getMessage());
        }
    }

    @Test
    void cDepositAndCWithdrawAreSignedAndSent() {
        assertSent(() -> exchange.cDeposit(1L));
        assertSent(() -> exchange.cWithdraw(1L));
    }

    @Test
    void agentSendAssetIsSignedAndSent() {
        assertSent(() -> exchange.agentSendAsset(new SendAssetRequest(address, "spot", "spot", "USDC", "0.000001", "")));
    }

    @Test
    void sendToEvmWithDataIsSignedAndSent() {
        assertSent(() -> exchange.sendToEvmWithData(new SendToEvmRequest("USDC", "0.000001", "spot", "0x1111111111111111111111111111111111111111", "hex", 42161, 21_000L, "0x")));
    }

    @Test
    void usdSendIsSignedAndSent() {
        assertSent(() -> exchange.usdSend("0.000001", address));
    }
}
