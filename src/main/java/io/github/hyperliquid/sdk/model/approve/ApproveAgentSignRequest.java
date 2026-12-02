package io.github.hyperliquid.sdk.model.approve;

import io.github.hyperliquid.sdk.model.sign.SignRequest;

import java.util.Map;

/**
 * A ready-to-sign {@code approveAgent} request for the external-signing
 * workflow, built by
 * {@link io.github.hyperliquid.sdk.HyperliquidClient#buildApproveAgentSignRequest(String)}.
 * <p>
 * Usage:
 * </p>
 * <pre>{@code
 * ApproveAgentSignRequest req = client.buildApproveAgentSignRequest("my-agent", agentAddress);
 * Map<String, Object> sig = hardwareWallet.sign(req.getTypedDataJson());
 * client.postSignedAction(req.getAction(), req.getNonce(), sig);
 * }</pre>
 */
public class ApproveAgentSignRequest extends SignRequest {

    /**
     * Newly generated agent private key (0x prefix); null when the caller
     * supplied the agent address.
     */
    private final String agentPrivateKey;

    /**
     * Agent address being approved (0x prefix).
     */
    private final String agentAddress;

    /**
     * Construct an approveAgent sign request.
     *
     * @param action          Action map in final submit shape
     * @param nonce           Nonce bound to the request
     * @param typedDataJson   EIP-712 TypedData JSON for the external signer
     * @param primaryType     EIP-712 primary type of the typed data
     * @param agentPrivateKey Generated agent private key, or null if the caller
     *                        supplied the agent address
     * @param agentAddress    Agent address being approved
     */
    public ApproveAgentSignRequest(Map<String, Object> action, long nonce, String typedDataJson,
                                   String primaryType, String agentPrivateKey, String agentAddress) {
        super(action, nonce, typedDataJson, primaryType);
        this.agentPrivateKey = agentPrivateKey;
        this.agentAddress = agentAddress;
    }

    /**
     * Newly generated agent private key (0x prefix).
     *
     * @return Agent private key, or null when the caller supplied the agent address
     */
    public String getAgentPrivateKey() {
        return agentPrivateKey;
    }

    /**
     * Agent address being approved (0x prefix).
     *
     * @return Agent address
     */
    public String getAgentAddress() {
        return agentAddress;
    }
}
