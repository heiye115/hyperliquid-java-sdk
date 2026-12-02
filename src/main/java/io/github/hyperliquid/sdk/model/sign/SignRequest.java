package io.github.hyperliquid.sdk.model.sign;

import java.util.Map;

/**
 * A ready-to-sign request produced by the SDK's external-signing pipeline.
 * <p>
 * It carries everything needed for the two-step hardware-wallet workflow:
 * </p>
 * <ol>
 * <li>Hand {@link #getTypedDataJson()} to an external signer (hardware wallet,
 * KMS, browser-wallet frontend) to obtain {@code {r, s, v}};</li>
 * <li>Submit with
 * {@link io.github.hyperliquid.sdk.HyperliquidClient#postSignedAction(Map, long, Map)}
 * using {@link #getAction()} and {@link #getNonce()}.</li>
 * </ol>
 * <p>
 * <b>Important:</b> {@link #getAction()} is the action map in its final submit
 * shape. For most actions it is also the signed message, but it may differ from
 * the message embedded in {@link #getTypedDataJson()} (e.g. {@code approveAgent}
 * signs {@code agentName: ""} when no name is given, then drops the field from
 * the submitted action). Always submit {@link #getAction()} as returned — do not
 * rebuild the action map yourself.
 * </p>
 */
public class SignRequest {

    /**
     * Action map in final submit shape.
     */
    private final Map<String, Object> action;

    /**
     * Nonce bound to this request (millisecond timestamp by default).
     */
    private final long nonce;

    /**
     * Standard EIP-712 TypedData JSON for the external signer.
     */
    private final String typedDataJson;

    /**
     * EIP-712 primary type of {@link #typedDataJson} (for auditing/logging).
     */
    private final String primaryType;

    /**
     * Construct a sign request.
     *
     * @param action        Action map in final submit shape
     * @param nonce         Nonce bound to the request
     * @param typedDataJson EIP-712 TypedData JSON for the external signer
     * @param primaryType   EIP-712 primary type of the typed data
     */
    public SignRequest(Map<String, Object> action, long nonce, String typedDataJson, String primaryType) {
        this.action = action;
        this.nonce = nonce;
        this.typedDataJson = typedDataJson;
        this.primaryType = primaryType;
    }

    /**
     * Action map in final submit shape. Never rebuild it before submitting.
     *
     * @return Action map
     */
    public Map<String, Object> getAction() {
        return action;
    }

    /**
     * Nonce bound to this request. Pass it to the submit step unchanged.
     *
     * @return Nonce (millisecond timestamp by default)
     */
    public long getNonce() {
        return nonce;
    }

    /**
     * Standard EIP-712 TypedData JSON to sign externally.
     *
     * @return EIP-712 TypedData JSON string
     */
    public String getTypedDataJson() {
        return typedDataJson;
    }

    /**
     * EIP-712 primary type of {@link #getTypedDataJson()}.
     *
     * @return Primary type name (e.g. {@code HyperliquidTransaction:ApproveAgent})
     */
    public String getPrimaryType() {
        return primaryType;
    }
}
