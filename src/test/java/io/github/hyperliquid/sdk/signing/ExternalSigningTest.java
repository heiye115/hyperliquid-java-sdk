package io.github.hyperliquid.sdk.signing;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.model.approve.ApproveAgentSignRequest;
import io.github.hyperliquid.sdk.model.sign.SignRequest;
import io.github.hyperliquid.sdk.model.userabstraction.UserAbstractionMode;
import io.github.hyperliquid.sdk.utils.Signing;
import okhttp3.*;
import org.junit.jupiter.api.Test;
import org.web3j.crypto.Credentials;
import org.web3j.utils.Numeric;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the two-step external-signing flow: build the EIP-712 sign
 * request with a wallet-less client, sign it externally (simulated hardware
 * wallet), submit it back — and verify the posted payload is byte-identical to
 * the in-process signing path (modulo nonce and ECDSA randomness).
 * <p>
 * No network access: an OkHttp interceptor captures the /exchange payloads.
 */
public class ExternalSigningTest {

    private static final String MASTER_PRIVATE_KEY =
            "0x0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String MASTER_ADDRESS = Credentials.create(MASTER_PRIVATE_KEY).getAddress();
    private static final String AGENT_ADDRESS = "0x1111111111111111111111111111111111111111";

    /**
     * OkHttp interceptor that records every request body and answers with a
     * canned success response instead of hitting the network.
     */
    static class CaptureInterceptor implements Interceptor {
        final List<String> bodies = new ArrayList<>();

        @Override
        public Response intercept(Chain chain) throws IOException {
            Request request = chain.request();
            okio.Buffer buffer = new okio.Buffer();
            if (request.body() != null) {
                request.body().writeTo(buffer);
            }
            bodies.add(buffer.readUtf8());
            return new Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ResponseBody.create(
                            "{\"status\":\"ok\",\"response\":{\"type\":\"default\"}}",
                            MediaType.parse("application/json")))
                    .build();
        }
    }

    /**
     * In-process reference client (private key held by the SDK).
     */
    private static HyperliquidClient inProcessClient(CaptureInterceptor interceptor) {
        return HyperliquidClient.builder()
                .testNetUrl()
                .skipWs(true)
                .disableAutoWarmUpCache()
                .okHttpClient(new OkHttpClient.Builder().addInterceptor(interceptor).build())
                .addPrivateKey("master", MASTER_PRIVATE_KEY)
                .build();
    }

    /**
     * Wallet-less client: nothing but the two-step API is available.
     */
    private static HyperliquidClient externalClient(CaptureInterceptor interceptor) {
        return HyperliquidClient.builder()
                .testNetUrl()
                .skipWs(true)
                .disableAutoWarmUpCache()
                .okHttpClient(new OkHttpClient.Builder().addInterceptor(interceptor).build())
                .build();
    }

    /**
     * Simulates a hardware wallet: signs the exact EIP-712 JSON the SDK produced.
     */
    private static Map<String, Object> signExternally(String typedDataJson) {
        return Signing.signTypedData(Credentials.create(MASTER_PRIVATE_KEY), typedDataJson);
    }

    /**
     * Normalize payload fields that legitimately differ between two otherwise
     * identical flows (fresh timestamp, random ECDSA k).
     */
    private static JsonNode normalize(JsonNode payload) {
        ObjectNode node = (ObjectNode) payload;
        ObjectNode action = (ObjectNode) node.get("action");
        if (action.has("nonce")) {
            action.put("nonce", "NONCE");
        }
        if (action.has("time")) {
            action.put("time", "TIME");
        }
        node.put("nonce", -1L);
        node.put("signature", "SIGNATURE");
        return node;
    }

    private static void assertPayloadsEqual(String inProcess, String external) {
        assertEquals(normalize(io.github.hyperliquid.sdk.utils.JSONUtil.readTree(inProcess)),
                normalize(io.github.hyperliquid.sdk.utils.JSONUtil.readTree(external)));
    }

    @Test
    public void testApproveAgentTwoStepMatchesInProcess() {
        CaptureInterceptor interceptor = new CaptureInterceptor();

        inProcessClient(interceptor).getExchange().approveAgent("agent-demo", AGENT_ADDRESS);

        HyperliquidClient client = externalClient(interceptor);
        ApproveAgentSignRequest req = client.buildApproveAgentSignRequest("agent-demo", AGENT_ADDRESS);
        assertNull(req.getAgentPrivateKey());
        assertEquals(AGENT_ADDRESS, req.getAgentAddress());
        assertEquals("HyperliquidTransaction:ApproveAgent", req.getPrimaryType());

        Map<String, Object> signature = signExternally(req.getTypedDataJson());
        // The signature must recover to the expected master account.
        assertEquals(MASTER_ADDRESS, Signing.recoverFromTypedData(req.getTypedDataJson(), signature));

        client.postSignedAction(req.getAction(), req.getNonce(), signature);

        assertEquals(2, interceptor.bodies.size());
        assertPayloadsEqual(interceptor.bodies.get(0), interceptor.bodies.get(1));
    }

    @Test
    public void testApproveAgentNullNameSignedWithEmptyAgentName() {
        CaptureInterceptor interceptor = new CaptureInterceptor();

        inProcessClient(interceptor).getExchange().approveAgent(null, AGENT_ADDRESS);

        HyperliquidClient client = externalClient(interceptor);
        ApproveAgentSignRequest req = client.buildApproveAgentSignRequest(null, AGENT_ADDRESS);

        // The signed message carries agentName as the empty string (Python SDK
        // parity), while the submitted action drops the field.
        assertEquals("", io.github.hyperliquid.sdk.utils.JSONUtil.readTree(req.getTypedDataJson())
                .at("/message/agentName").asString());
        assertFalse(req.getAction().containsKey("agentName"));

        // Independent reference check: the typed data must equal a manually
        // built EIP-712 document for HyperliquidTransaction:ApproveAgent.
        Map<String, Object> referenceMessage = new LinkedHashMap<>();
        referenceMessage.put("type", "approveAgent");
        referenceMessage.put("agentAddress", AGENT_ADDRESS);
        referenceMessage.put("agentName", "");
        referenceMessage.put("nonce", req.getNonce());
        referenceMessage.put("signatureChainId", "0x66eee");
        referenceMessage.put("hyperliquidChain", "Testnet");
        List<Map<String, Object>> referenceTypes = List.of(
                Map.of("name", "hyperliquidChain", "type", "string"),
                Map.of("name", "agentAddress", "type", "address"),
                Map.of("name", "agentName", "type", "string"),
                Map.of("name", "nonce", "type", "uint64"));
        assertEquals(Signing.userSignedPayloadJson("HyperliquidTransaction:ApproveAgent",
                referenceTypes, referenceMessage), req.getTypedDataJson());

        Map<String, Object> signature = signExternally(req.getTypedDataJson());
        assertEquals(MASTER_ADDRESS, Signing.recoverFromTypedData(req.getTypedDataJson(), signature));
        client.postSignedAction(req.getAction(), req.getNonce(), signature);

        assertEquals(2, interceptor.bodies.size());
        assertPayloadsEqual(interceptor.bodies.get(0), interceptor.bodies.get(1));
    }

    @Test
    public void testApproveAgentGeneratedKey() {
        CaptureInterceptor interceptor = new CaptureInterceptor();
        HyperliquidClient client = externalClient(interceptor);

        ApproveAgentSignRequest req = client.buildApproveAgentSignRequest("agent-demo");
        String agentKey = req.getAgentPrivateKey();
        assertNotNull(agentKey);
        assertTrue(agentKey.startsWith("0x") && agentKey.length() == 66);
        assertEquals(Credentials.create(agentKey).getAddress(), req.getAgentAddress());
    }

    @Test
    public void testUserSetAbstractionCustomChainIdMatchesInProcess() {
        CaptureInterceptor interceptor = new CaptureInterceptor();

        inProcessClient(interceptor).getExchange()
                .userSetAbstraction(AGENT_ADDRESS, UserAbstractionMode.UNIFIED_ACCOUNT, "0x66eee");

        HyperliquidClient client = externalClient(interceptor);
        SignRequest req = client.buildUserSetAbstractionSignRequest(
                AGENT_ADDRESS, UserAbstractionMode.UNIFIED_ACCOUNT, "0x66eee");

        // The custom signatureChainId must be part of the signed + submitted action.
        assertEquals("0x66eee", req.getAction().get("signatureChainId"));

        Map<String, Object> signature = signExternally(req.getTypedDataJson());
        assertEquals(MASTER_ADDRESS, Signing.recoverFromTypedData(req.getTypedDataJson(), signature));
        client.postSignedAction(req.getAction(), req.getNonce(), signature);

        assertEquals(2, interceptor.bodies.size());
        assertPayloadsEqual(interceptor.bodies.get(0), interceptor.bodies.get(1));
    }

    @Test
    public void testApproveBuilderFeeTwoStepMatchesInProcess() {
        CaptureInterceptor interceptor = new CaptureInterceptor();

        inProcessClient(interceptor).getExchange().approveBuilderFee(AGENT_ADDRESS, "0.0001%");

        HyperliquidClient client = externalClient(interceptor);
        SignRequest req = client.buildApproveBuilderFeeSignRequest(AGENT_ADDRESS, "0.0001%");

        Map<String, Object> signature = signExternally(req.getTypedDataJson());
        assertEquals(MASTER_ADDRESS, Signing.recoverFromTypedData(req.getTypedDataJson(), signature));
        client.postSignedAction(req.getAction(), req.getNonce(), signature);

        assertEquals(2, interceptor.bodies.size());
        assertPayloadsEqual(interceptor.bodies.get(0), interceptor.bodies.get(1));
    }

    @Test
    public void testUsdSendTwoStepMatchesInProcess() {
        CaptureInterceptor interceptor = new CaptureInterceptor();

        inProcessClient(interceptor).getExchange().usdSend("10.5", AGENT_ADDRESS);

        HyperliquidClient client = externalClient(interceptor);
        SignRequest req = client.buildUsdSendSignRequest(AGENT_ADDRESS, "10.5");
        assertTrue(req.getAction().containsKey("time"), "usdSend signs the time field, not nonce");

        Map<String, Object> signature = signExternally(req.getTypedDataJson());
        assertEquals(MASTER_ADDRESS, Signing.recoverFromTypedData(req.getTypedDataJson(), signature));
        client.postSignedAction(req.getAction(), req.getNonce(), signature);

        assertEquals(2, interceptor.bodies.size());
        assertPayloadsEqual(interceptor.bodies.get(0), interceptor.bodies.get(1));
    }

    @Test
    public void testNoopL1TwoStepMatchesInProcess() {
        CaptureInterceptor interceptor = new CaptureInterceptor();

        inProcessClient(interceptor).getExchange().noop(12345L);

        HyperliquidClient client = externalClient(interceptor);
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "noop");
        SignRequest req = client.buildSignRequest(action, 12345L);
        assertEquals(12345L, req.getNonce());
        assertEquals("Agent", req.getPrimaryType());

        // connectionId in the typed data must equal the independently computed
        // action hash (MessagePack + keccak pipeline).
        byte[] expectedHash = Signing.actionHash(action, 12345L, null, null);
        assertEquals(Numeric.toHexString(expectedHash),
                io.github.hyperliquid.sdk.utils.JSONUtil.readTree(req.getTypedDataJson())
                        .at("/message/connectionId").asString());

        Map<String, Object> signature = signExternally(req.getTypedDataJson());
        assertEquals(MASTER_ADDRESS, Signing.recoverFromTypedData(req.getTypedDataJson(), signature));
        client.postSignedAction(req.getAction(), req.getNonce(), signature);

        assertEquals(2, interceptor.bodies.size());
        assertPayloadsEqual(interceptor.bodies.get(0), interceptor.bodies.get(1));
    }
}
