package io.github.hyperliquid.sdk.examples.exchange.accounts;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.model.approve.ApproveAgentSignRequest;
import io.github.hyperliquid.sdk.model.sign.SignRequest;

import java.util.Map;

/**
 * External Signing Example: run authenticated actions (agent approval,
 * transfers, builder-fee approval, ...) without ever putting the master
 * private key into this JVM — the master account signs on an external device.
 *
 * <p>Two-step flow (backend build → frontend/hardware sign → backend submit):</p>
 * <ol>
 * <li>Build the EIP-712 request with a wallet-less client;</li>
 * <li>Send {@code req.getTypedDataJson()} to the external signer. Browser
 * wallet plugins (OneKey/MetaMask) sign it via {@code eth_signTypedData_v4};
 * hardware wallets / KMS sign the same standard EIP-712 JSON;</li>
 * <li>Submit the returned {@code {r, s, v}} back through the SDK.</li>
 * </ol>
 */
public class ExternalSigningExample {
    public static void main(String[] args) {
        String agentAddress = System.getenv("AGENT_ADDRESS");

        // Wallet-less client — no private key, nothing registered.
        HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .build();

        // ---- approveAgent: SDK can also generate the agent key for you ----
        ApproveAgentSignRequest approveReq = client.buildApproveAgentSignRequest("agent-demo", agentAddress);
        Map<String, Object> approveSig = signWithOneKeyFrontend(approveReq); // typed data → frontend → wallet
        client.postSignedAction(approveReq.getAction(), approveReq.getNonce(), approveSig);

        // ---- approveBuilderFee (builder fee cap) ----
        SignRequest builderFeeReq = client.buildApproveBuilderFeeSignRequest("0xBuilderAddress", "0.0001");
        client.postSignedAction(builderFeeReq.getAction(), builderFeeReq.getNonce(),
                signWithOneKeyFrontend(builderFeeReq));

        // ---- userSetAbstraction ----
        SignRequest abstractionReq = client.buildUserSetAbstractionSignRequest(
                "0xUserAddress", io.github.hyperliquid.sdk.model.userabstraction.UserAbstractionMode.UNIFIED_ACCOUNT);
        client.postSignedAction(abstractionReq.getAction(), abstractionReq.getNonce(),
                signWithOneKeyFrontend(abstractionReq));

        // ---- USDC transfer (usdSend family uses the time field internally) ----
        SignRequest usdReq = client.buildUsdSendSignRequest("0xDestinationAddress", "10.0");
        client.postSignedAction(usdReq.getAction(), usdReq.getNonce(), signWithOneKeyFrontend(usdReq));

        // ---- any other action: generic builder routes user-signed types and L1 automatically ----
        Map<String, Object> noopAction = Map.of("type", "noop");
        SignRequest noopReq = client.buildSignRequest(noopAction, System.currentTimeMillis());
        client.postSignedAction(noopReq.getAction(), noopReq.getNonce(), signWithOneKeyFrontend(noopReq));
    }

    /**
     * Forward the typed data JSON to the browser frontend, which triggers the
     * wallet plugin's eth_signTypedData_v4 (OneKey shows the Hyperliquid domain
     * and chainId for the user to audit), and parse its {r, s, v} response.
     * <p>
     * Verify the signer before submitting:
     * {@code Signing.recoverFromTypedData(typedDataJson, signature)} must equal
     * the expected master address.
     */
    private static Map<String, Object> signWithOneKeyFrontend(SignRequest request) {
        String typedDataJson = request.getTypedDataJson();
        // sendToFrontend(typedDataJson); Map<String, Object> sig = receiveFromFrontend();
        throw new UnsupportedOperationException("Wire your OneKey frontend signing here");
    }
}
