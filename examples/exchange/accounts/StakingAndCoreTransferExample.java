package io.github.hyperliquid.sdk.examples.exchange.accounts;

import io.github.hyperliquid.sdk.model.transfer.SendAssetRequest;
import io.github.hyperliquid.sdk.model.transfer.SendToEvmRequest;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.utils.HypeError;

/**
 * Demonstrates staking and Core transfer actions.
 * Requires HYPERLIQUID_TEST_PRIVATE_KEY; uses testnet.
 */
public class StakingAndCoreTransferExample {

    public static void main(String[] args) {
        String privateKey = System.getenv("HYPERLIQUID_TEST_PRIVATE_KEY");
        if (privateKey == null || privateKey.isBlank()) {
            throw new IllegalStateException("Set HYPERLIQUID_TEST_PRIVATE_KEY to a funded testnet key.");
        }
        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .addPrivateKey(privateKey)
                .build()) {
            Exchange exchange = client.getExchange();
            String address = client.getSingleAddress();

            // cDeposit/cWithdraw: user-signed. The exchange rejects if the account
            // has no staking balance; that still proves the signing/request path.
            try {
                System.out.println("cDeposit = " + exchange.cDeposit(1L));
            } catch (HypeError e) {
                System.out.println("cDeposit rejected: " + e.getMessage());
            }
            try {
                System.out.println("cWithdraw = " + exchange.cWithdraw(1L));
            } catch (HypeError e) {
                System.out.println("cWithdraw rejected: " + e.getMessage());
            }

            // Agent-signed cross-DEX send. Requires an API wallet to succeed.
            try {
                System.out.println("agentSendAsset = " + exchange.agentSendAsset(new SendAssetRequest(address, "spot", "spot", "USDC", "0.000001", "")));
            } catch (HypeError e) {
                System.out.println("agentSendAsset rejected: " + e.getMessage());
            }

            // Core -> EVM transfer with calldata. Requires a linked contract.
            try {
                System.out.println("sendToEvmWithData = " + exchange.sendToEvmWithData(new SendToEvmRequest("USDC", "0.000001", "spot", "0x1111111111111111111111111111111111111111", "hex", 42161, 21_000L, "0x")));
            } catch (HypeError e) {
                System.out.println("sendToEvmWithData rejected: " + e.getMessage());
            }
        }
    }
}
