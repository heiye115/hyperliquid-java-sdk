package io.github.hyperliquid.sdk.apis;

import io.github.hyperliquid.sdk.utils.JSONUtil;
import io.github.hyperliquid.sdk.utils.Signing;
import org.junit.jupiter.api.Test;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.StructuredDataEncoder;
import org.web3j.utils.Numeric;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Cross-language golden tests: EIP-712 digests, msgpack action hashes and
 * ECDSA signatures must be byte-identical to the official Python SDK
 * (eth_account + msgpack).
 * <p>
 * Vectors generated with hyperliquid-python-sdk 0.24.1, eth-account
 * {@literal >=}0.10.0, key {@code 0x1111...11} (address
 * {@code 0x19E7E376E7C213B7E7e7e46cc70A5dD086DAff2A}).
 * </p>
 */
class SigningParityGoldenTest {

    private static final Credentials CRED = Credentials.create("0x" + "11".repeat(32));

    private static String digestOf(String typedJson) throws Exception {
        return Numeric.toHexString(new StructuredDataEncoder(typedJson).hashStructuredData());
    }

    @Test
    void usdSendMatchesPython() throws Exception {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "usdSend");
        action.put("destination", "0x2222222222222222222222222222222222222222");
        action.put("amount", "12.5");
        action.put("time", 1760000000000L);
        Map<String, Object> sig = Signing.signKnownUserSignedAction(CRED, action, false);
        String typedJson = JSONUtil.writeValueAsString(buildUserTyped(
                "HyperliquidTransaction:UsdSend",
                List.of(
                        Map.of("name", "hyperliquidChain", "type", "string"),
                        Map.of("name", "destination", "type", "string"),
                        Map.of("name", "amount", "type", "string"),
                        Map.of("name", "time", "type", "uint64")),
                action));
        assertEquals("0xae186336c0029e7d56abce2166899a2699054d356a7505e7c9cdc850ac41dbe5", digestOf(typedJson), "usdSend digest");
        assertEquals("0x8063a2f24916b5acf7c508eec16f4f47c8741fe48d39a068eee8382d688af3d0", sig.get("r"), "r");
        assertEquals("0x7c343add75ed1a1847e46a12cdcaba3919f80ea86171015d4d32a43e066d29da", sig.get("s"), "s");
        assertEquals(28, sig.get("v"), "v");
    }

    @Test
    void l1OrderActionMatchesPython() throws Exception {
        Map<String, Object> wire = new LinkedHashMap<>();
        wire.put("a", 4);
        wire.put("b", true);
        wire.put("p", "100.5");
        wire.put("s", "1");
        wire.put("r", false);
        wire.put("t", Map.of("limit", Map.of("tif", "Gtc")));
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "order");
        action.put("orders", List.of(wire));
        action.put("grouping", "na");

        byte[] hash = Signing.actionHash(action, 1760000000000L, null, null);
        assertEquals("0x8a3602dddccb787727db0cf2c0d7944046374bdd93921d17e67fec3ff5254487",
                "0x" + Numeric.toHexStringNoPrefix(hash), "actionHash");

        Map<String, Object> agent = Signing.constructPhantomAgent(hash, false);
        String typedJson = Signing.l1PayloadJson(agent);
        assertEquals("0x2d5e67d0ee92c992041dda2fd5f91deeb122d7647cbdaaa0ce229f23864388c0", digestOf(typedJson), "l1 digest");

        Map<String, Object> sig = Signing.signL1Action(CRED, action, null, 1760000000000L, null, false);
        assertEquals("0xdae892b1aea524a5a707d8382724067e44c59b7405e0a1809933a47a7a850cb9", sig.get("r"), "r");
        assertEquals("0x09cb774db3df8633863928a85f5256a83d344e8333c751862a2da8c71f868a13", sig.get("s"), "s");
        assertEquals(27, sig.get("v"), "v");
    }

    @Test
    void multiSigMatchesPython() throws Exception {
        Map<String, Object> multiSigAction = new LinkedHashMap<>();
        multiSigAction.put("type", "multiSig");
        multiSigAction.put("signatureChainId", "0x66eee");
        Map<String, Object> sigMap = new LinkedHashMap<>();
        sigMap.put("r", "0xaa");
        sigMap.put("s", "0xbb");
        sigMap.put("v", 27);
        multiSigAction.put("signatures", List.of(sigMap));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("multiSigUser", "0x3333333333333333333333333333333333333333");
        payload.put("outerSigner", "0x19e7e376e7c213b7e7e46cc70a5dd086daff2a");
        payload.put("action", Map.of("type", "noop"));
        multiSigAction.put("payload", payload);

        Map<String, Object> sig = Signing.signMultiSigAction(CRED, multiSigAction, false, null, 1760000000001L, null);
        Map<String, Object> actionWithoutType = new LinkedHashMap<>(multiSigAction);
        actionWithoutType.remove("type");
        byte[] hash = Signing.actionHash(actionWithoutType, 1760000000001L, null, null);
        assertEquals("0x1343a0dfc16522755c13a9db5d14e48e4a78d331b125e2ca72caa06462f14b87",
                "0x" + Numeric.toHexStringNoPrefix(hash), "multiSig actionHash");
        assertEquals("0x23ac51484747724b3bf183eecd63cb7822ccdf12a6c93edd6e7003dfe3ec0eda", sig.get("r"), "r");
        assertEquals("0x078b94e3e0652a1bb58275d20d4a9be4018cf53a2b432866067a883ae86a438a", sig.get("s"), "s");
        assertEquals(27, sig.get("v"), "v");
    }

    private static Map<String, Object> buildUserTyped(String primaryType, List<Map<String, Object>> payloadTypes,
                                                      Map<String, Object> action) {
        Map<String, Object> domain = new LinkedHashMap<>();
        domain.put("name", "HyperliquidSignTransaction");
        domain.put("version", "1");
        domain.put("chainId", new java.math.BigInteger(
                String.valueOf(action.get("signatureChainId")).replace("0x", ""), 16).intValue());
        domain.put("verifyingContract", "0x0000000000000000000000000000000000000000");
        Map<String, Object> types = new LinkedHashMap<>();
        types.put(primaryType, payloadTypes);
        types.put("EIP712Domain", List.of(
                Map.of("name", "name", "type", "string"),
                Map.of("name", "version", "type", "string"),
                Map.of("name", "chainId", "type", "uint256"),
                Map.of("name", "verifyingContract", "type", "address")));
        Map<String, Object> full = new LinkedHashMap<>();
        full.put("domain", domain);
        full.put("types", types);
        full.put("primaryType", primaryType);
        full.put("message", action);
        return full;
    }
}
