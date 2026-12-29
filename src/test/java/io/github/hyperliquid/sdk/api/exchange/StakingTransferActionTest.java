package io.github.hyperliquid.sdk.api.exchange;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.model.transfer.SendAssetRequest;
import io.github.hyperliquid.sdk.model.transfer.SendToEvmRequest;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.info.UpdateLeverageResponse;
import io.github.hyperliquid.sdk.model.sign.SignRequest;
import io.github.hyperliquid.sdk.model.wallet.ApiWallet;
import io.github.hyperliquid.sdk.utils.HypeHttpClient;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import io.github.hyperliquid.sdk.utils.Signing;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.web3j.crypto.Credentials;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Offline request/signing tests for the 0.3.0 Exchange actions.
 */
class StakingTransferActionTest {

    private static final String PRIVATE_KEY =
            "0x0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String ADDRESS = Credentials.create(PRIVATE_KEY).getAddress();

    private final List<String> bodies = new CopyOnWriteArrayList<>();
    private Exchange exchange;

    @BeforeEach
    void setUp() {
        OkHttpClient okHttp = new OkHttpClient.Builder().addInterceptor(chain -> {
            Request request = chain.request();
            Buffer buffer = new Buffer();
            request.body().writeTo(buffer);
            bodies.add(buffer.readUtf8());
            return new Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ResponseBody.create("{\"status\":\"ok\",\"response\":{\"type\":\"default\"}}",
                            MediaType.parse("application/json")))
                    .build();
        }).build();
        HypeHttpClient httpClient = new HypeHttpClient("https://api.hyperliquid-testnet.xyz", okHttp);
        Info info = new Info("https://api.hyperliquid-testnet.xyz", httpClient, true);
        ApiWallet wallet = new ApiWallet(ADDRESS, PRIVATE_KEY);
        wallet.setCredentials(Credentials.create(PRIVATE_KEY));
        wallet.setPrimaryWalletAddress(ADDRESS);
        exchange = new Exchange(httpClient, wallet, info);
    }

    private JsonNode lastBody() {
        return JSONUtil.readTree(bodies.getLast());
    }

    @Test
    void cDepositBuildsUserSignedAction() {
        exchange.cDeposit(1_000_000_000L);

        JsonNode body = lastBody();
        assertEquals("cDeposit", body.path("action").path("type").asString());
        assertEquals(1_000_000_000L, body.path("action").path("wei").asLong());
        assertEquals(body.path("nonce").asLong(), body.path("action").path("nonce").asLong());
        assertTrue(body.path("signature").has("r"));
        assertTrue(body.path("signature").has("s"));
        assertTrue(body.path("signature").has("v"));

        Map<String, Object> action = new java.util.LinkedHashMap<>();
        action.put("type", "cDeposit");
        action.put("wei", 1_000_000_000L);
        action.put("nonce", body.path("nonce").asLong());
        SignRequest signRequest = Signing.buildUserSignedSignRequest(action, false);
        assertEquals("HyperliquidTransaction:CDeposit", signRequest.getPrimaryType());
    }

    @Test
    void cWithdrawBuildsUserSignedAction() {
        exchange.cWithdraw(2_000_000_000L);

        JsonNode body = lastBody();
        assertEquals("cWithdraw", body.path("action").path("type").asString());
        assertEquals(2_000_000_000L, body.path("action").path("wei").asLong());
        assertEquals(body.path("nonce").asLong(), body.path("action").path("nonce").asLong());

        Map<String, Object> action = new java.util.LinkedHashMap<>();
        action.put("type", "cWithdraw");
        action.put("wei", 2_000_000_000L);
        action.put("nonce", body.path("nonce").asLong());
        SignRequest signRequest = Signing.buildUserSignedSignRequest(action, false);
        assertEquals("HyperliquidTransaction:CWithdraw", signRequest.getPrimaryType());
    }

    @Test
    void sendToEvmWithDataBuildsUserSignedAction() {
        exchange.sendToEvmWithData(new SendToEvmRequest("PURR:0xc4bf3f870c0e9465323c0b6ed28096c2", "1.5", "spot", "0x1111111111111111111111111111111111111111", "hex", 42161, 100_000L, "0xdeadbeef"));

        JsonNode body = lastBody();
        JsonNode action = body.path("action");
        assertEquals("sendToEvmWithData", action.path("type").asString());
        assertEquals("PURR:0xc4bf3f870c0e9465323c0b6ed28096c2", action.path("token").asString());
        assertEquals("1.5", action.path("amount").asString());
        assertEquals("spot", action.path("sourceDex").asString());
        assertEquals("hex", action.path("addressEncoding").asString());
        assertEquals(42161, action.path("destinationChainId").asInt());
        assertEquals(100_000L, action.path("gasLimit").asLong());
        assertEquals("0xdeadbeef", action.path("data").asString());
        assertEquals(body.path("nonce").asLong(), action.path("nonce").asLong());

        Map<String, Object> signAction = new java.util.LinkedHashMap<>();
        signAction.put("type", "sendToEvmWithData");
        signAction.put("token", "PURR:0xc4bf3f870c0e9465323c0b6ed28096c2");
        signAction.put("amount", "1.5");
        signAction.put("sourceDex", "spot");
        signAction.put("destinationRecipient", "0x1111111111111111111111111111111111111111");
        signAction.put("addressEncoding", "hex");
        signAction.put("destinationChainId", 42161);
        signAction.put("gasLimit", 100_000L);
        signAction.put("data", "0xdeadbeef");
        signAction.put("nonce", body.path("nonce").asLong());
        SignRequest signRequest = Signing.buildUserSignedSignRequest(signAction, false);
        assertEquals("HyperliquidTransaction:SendToEvmWithData", signRequest.getPrimaryType());
    }

    @Test
    void agentSendAssetBuildsL1ActionWithMatchingNonce() {
        exchange.agentSendAsset(new SendAssetRequest("0x1111111111111111111111111111111111111111", "", "spot", "USDC", "1.0", ""));

        JsonNode body = lastBody();
        JsonNode action = body.path("action");
        assertEquals("agentSendAsset", action.path("type").asString());
        assertEquals("", action.path("sourceDex").asString());
        assertEquals("spot", action.path("destinationDex").asString());
        assertEquals("USDC", action.path("token").asString());
        assertEquals("1.0", action.path("amount").asString());
        assertEquals(body.path("nonce").asLong(), action.path("nonce").asLong());
        assertTrue(body.path("signature").has("r"));
        assertTrue(body.path("signature").has("s"));
        assertTrue(body.path("signature").has("v"));
    }

    @Test
    void invalidArgumentsNeverSendAction() {
        assertThrows(io.github.hyperliquid.sdk.utils.HypeError.class, () -> exchange.cDeposit(0));
        assertThrows(io.github.hyperliquid.sdk.utils.HypeError.class, () -> exchange.cWithdraw(-1));
        assertThrows(io.github.hyperliquid.sdk.utils.HypeError.class,
                () -> exchange.agentSendAsset(new SendAssetRequest(null, "", "spot", "USDC", "1.0", "")));
        assertThrows(io.github.hyperliquid.sdk.utils.HypeError.class,
                () -> exchange.sendToEvmWithData(new SendToEvmRequest("PURR:0x1", "1.0", "", "0x1", "hex", 1, 1L, "nope")));
        assertTrue(bodies.isEmpty());
    }
}
