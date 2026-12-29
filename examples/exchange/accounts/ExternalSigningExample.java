package io.github.hyperliquid.sdk.examples.exchange.accounts;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.model.approve.ApproveAgentSignRequest;
import io.github.hyperliquid.sdk.model.sign.SignRequest;
import io.github.hyperliquid.sdk.model.userabstraction.UserAbstractionMode;
import io.github.hyperliquid.sdk.utils.Signing;
import org.web3j.crypto.Credentials;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * External Signing Example: run authenticated actions (approveAgent, transfers,
 * userSetAbstraction, approveBuilderFee, ...) without ever putting the master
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
 *
 * <p><b>Execution modes:</b></p>
 * <ul>
 * <li><b>Dry run (default)</b>: every action is built and its typedDataJson is
 * printed; nothing is signed or submitted. Safe to run without any keys.</li>
 * <li><b>{@code EXECUTE=true}</b>: requires {@code PRIVATE_KEY} (the master
 * key; in production it stays in the frontend/hardware wallet). This example
 * simulates the frontend locally with {@code Signing.signTypedData} and
 * submits every action to <b>testnet for real</b> — including transfers, so
 * set {@code DESTINATION_ADDRESS} to an address you control.</li>
 * </ul>
 */
public class ExternalSigningExample {
    public static void main(String[] args) {
        boolean execute = Boolean.parseBoolean(System.getenv("EXECUTE"));
        Credentials master = null;
        String user = "0xYourAddress";
        if (execute) {
            String masterKey = System.getenv("PRIVATE_KEY");
            if (masterKey == null) {
                throw new IllegalStateException("EXECUTE=true requires PRIVATE_KEY (the master key)");
            }
            master = Credentials.create(masterKey);
            user = master.getAddress();
        }
        String destination = System.getenv("DESTINATION_ADDRESS");
        if (destination == null) {
            destination = execute
                    ? null
                    : "0xDestinationAddress";
        }
        if (execute && destination == null) {
            throw new IllegalStateException("EXECUTE=true requires DESTINATION_ADDRESS for transfer actions");
        }

        System.out.println("External signing example — mode: " + (execute ? "EXECUTE (testnet, real)" : "DRY RUN"));

        // Wallet-less client — the master key never enters the SDK.
        // skipWs(true): REST-only, so the JVM exits when main() completes.
        HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .skipWs(true)
                .build();

        // ---- 1. approveAgent: SDK generates a fresh agent key ----
        ApproveAgentSignRequest agentReq = client.buildApproveAgentSignRequest("java-agent-demo");
        System.out.println("==== 1. approveAgent (SDK-generated agent key) ====");
        System.out.println("agentAddress (approved): " + agentReq.getAgentAddress());
        System.out.println("agentPrivateKey (persist it!): " + agentReq.getAgentPrivateKey());
        submit(client, agentReq, simulateFrontend(agentReq, master, execute), execute);

        // ---- 2. approveAgent: approve an existing agent address ----
        String existingAgent = System.getenv("AGENT_ADDRESS");
        if (execute && existingAgent == null) {
            System.out.println("==== 2. approveAgent (existing agent) skipped — set AGENT_ADDRESS ====");
        } else {
            ApproveAgentSignRequest existingReq = client.buildApproveAgentSignRequest(
                    "java-agent-demo", existingAgent != null ? existingAgent : "0xExistingAgentAddress");
            System.out.println("==== 2. approveAgent (existing agent address) ====");
            System.out.println("agentAddress (approved): " + existingReq.getAgentAddress());
            submit(client, existingReq, simulateFrontend(existingReq, master, execute), execute);
        }

        // ---- 3. approveBuilderFee: cap a builder's fee rate ----
        SignRequest feeReq = client.buildApproveBuilderFeeSignRequest("0xBuilderAddress", "0.0001%");
        System.out.println("==== 3. approveBuilderFee ====");
        submit(client, feeReq, simulateFrontend(feeReq, master, execute), execute);

        // ---- 4. userSetAbstraction: default EIP-712 signature chain ID ----
        SignRequest absReq = client.buildUserSetAbstractionSignRequest(user, UserAbstractionMode.UNIFIED_ACCOUNT);
        System.out.println("==== 4. userSetAbstraction (default signatureChainId) ====");
        submit(client, absReq, simulateFrontend(absReq, master, execute), execute);

        // ---- 5. userSetAbstraction: custom signatureChainId overload ----
        SignRequest absCustomReq = client.buildUserSetAbstractionSignRequest(
                user, UserAbstractionMode.UNIFIED_ACCOUNT, "0x66eee");
        System.out.println("==== 5. userSetAbstraction (custom signatureChainId) ====");
        submit(client, absCustomReq, simulateFrontend(absCustomReq, master, execute), execute);

        // ---- 6. usdSend: USDC transfer (usdSend family uses the time field) ----
        SignRequest usdReq = client.buildUsdSendSignRequest(destination, "1.0");
        System.out.println("==== 6. usdSend ====");
        submit(client, usdReq, simulateFrontend(usdReq, master, execute), execute);

        // ---- 7. spotSend: spot token transfer ----
        SignRequest spotReq = client.buildSpotSendSignRequest(destination, "USDC", "1.0");
        System.out.println("==== 7. spotSend ====");
        submit(client, spotReq, simulateFrontend(spotReq, master, execute), execute);

        // ---- 8. withdraw3: bridge withdrawal ----
        SignRequest withdrawReq = client.buildWithdraw3SignRequest(destination, "1.0");
        System.out.println("==== 8. withdraw3 ====");
        submit(client, withdrawReq, simulateFrontend(withdrawReq, master, execute), execute);

        // ---- 9. Generic builder: user-signed type without a dedicated method
        // (userDexAbstraction) — routed to the user-signed path automatically.
        Map<String, Object> dexAction = new LinkedHashMap<>();
        dexAction.put("type", "userDexAbstraction");
        dexAction.put("user", user);
        dexAction.put("enabled", true);
        dexAction.put("nonce", Signing.getTimestampMs());
        SignRequest dexReq = client.buildSignRequest(dexAction);
        System.out.println("==== 9. buildSignRequest(action): user-signed auto-routing ====");
        submit(client, dexReq, simulateFrontend(dexReq, master, execute), execute);

        // ---- 10. Generic builder for L1 actions (noop) + the 5-arg submit
        // overload. vaultAddress/expiresAfter participate in the L1 action
        // hash, so they must match the values used at build time (null here —
        // buildSignRequest signs with null vault/expires).
        Map<String, Object> noopAction = new LinkedHashMap<>();
        noopAction.put("type", "noop");
        SignRequest noopReq = client.buildSignRequest(noopAction, System.currentTimeMillis());
        System.out.println("==== 10. buildSignRequest(action, nonce): L1 + 5-arg submit ====");
        Map<String, Object> noopSig = simulateFrontend(noopReq, master, execute);
        if (execute) {
            System.out.println("response: " + client.postSignedAction(
                    noopReq.getAction(), noopReq.getNonce(), noopSig, null, null));
        } else {
            System.out.println("(dry run — set EXECUTE=true to sign and submit)");
        }
    }

    /**
     * Simulate the frontend signing step.
     * <p>
     * Dry run: only print the typed data JSON the browser would receive.
     * Execute: sign it locally with the master key — the real frontend calls
     * {@code eth_signTypedData_v4} instead, then verifies that
     * {@code Signing.recoverFromTypedData} equals the expected master address
     * before returning {@code {r, s, v}} to the backend.
     */
    private static Map<String, Object> simulateFrontend(SignRequest req, Credentials master, boolean execute) {
        System.out.println("typedDataJson for OneKey: " + req.getTypedDataJson());
        if (!execute) {
            return null;
        }
        Map<String, Object> signature = Signing.signTypedData(master, req.getTypedDataJson());
        String recovered = Signing.recoverFromTypedData(req.getTypedDataJson(), signature);
        if (!master.getAddress().equals(recovered)) {
            throw new IllegalStateException("Signature does not recover to the master address: " + recovered);
        }
        System.out.println("recovered signer: " + recovered);
        return signature;
    }

    private static void submit(HyperliquidClient client, SignRequest req, Map<String, Object> signature,
                               boolean execute) {
        if (!execute) {
            System.out.println("(dry run — set EXECUTE=true to sign and submit)");
            return;
        }
        System.out.println("response: " + client.postSignedAction(req.getAction(), req.getNonce(), signature));
    }
}
