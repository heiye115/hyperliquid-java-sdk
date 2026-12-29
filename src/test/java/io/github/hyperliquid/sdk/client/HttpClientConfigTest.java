package io.github.hyperliquid.sdk.client;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.error.HypeError;
import io.github.hyperliquid.sdk.http.HypeHttpClient;
import io.github.hyperliquid.sdk.config.HttpLogMode;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** HTTP logging and builder configuration validation. */
class HttpClientConfigTest {
    @Test
    void logModesStillParseSuccessfulResponses() throws IOException {
        for (HttpLogMode mode : HttpLogMode.values()) {
            OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
                Request request = chain.request();
                return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body(ResponseBody.create("{\"type\":\"meta\"}", MediaType.parse("application/json")))
                        .build();
            }).build();
            HypeHttpClient httpClient = new HypeHttpClient("https://api.hyperliquid-testnet.xyz", client, mode);
            JsonNode response = httpClient.post("/info", JSONUtil.readTree("{\"type\":\"meta\"}"));
            assertEquals("meta", response.get("type").asString(), "mode=" + mode);
        }
    }

    @Test
    void builderRejectsInvalidConfiguration() {
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().httpLogMode(null));
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().baseUrl(null));
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().timeout(0));
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().okHttpClient(null));
        assertThrows(HypeError.class,
                () -> HyperliquidClient.builder().addApiWallet((io.github.hyperliquid.sdk.model.wallet.ApiWallet) null));
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().addPerpDex(" "));
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().timeout(0).build());
        assertDoesNotThrow(() -> HyperliquidClient.builder().mainNetUrl().autoWarmUpCache(false));
    }

    private static void assertDoesNotThrow(Runnable action) {
        action.run();
    }
}
