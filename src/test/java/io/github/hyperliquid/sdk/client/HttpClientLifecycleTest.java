package io.github.hyperliquid.sdk.client;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.utils.HypeError;
import io.github.hyperliquid.sdk.utils.HypeHttpClient;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.MediaType;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * HTTP client lifecycle and User-Agent tests.
 */
class HttpClientLifecycleTest {

    @Test
    void sendsSdkUserAgent() {
        AtomicReference<String> userAgent = new AtomicReference<>();
        OkHttpClient okHttp = new OkHttpClient.Builder().addInterceptor(chain -> {
            userAgent.set(chain.request().header("User-Agent"));
            Request request = chain.request();
            return new Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ResponseBody.create("{\"universe\":[]}", MediaType.parse("application/json")))
                    .build();
        }).build();

        try (HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .okHttpClient(okHttp)
                .skipWs(true)
                .disableAutoWarmUpCache()
                .build()) {
            client.getInfo().queryMeta();
        }
        assertEquals("hyperliquid-java-sdk/0.3.0", userAgent.get());
    }

    @Test
    void closeDoesNotShutDownUserProvidedHttpClient() {
        OkHttpClient okHttp = new OkHttpClient();
        HyperliquidClient client = HyperliquidClient.builder()
                .testNetUrl()
                .okHttpClient(okHttp)
                .skipWs(true)
                .disableAutoWarmUpCache()
                .build();
        client.close();
        assertFalse(okHttp.dispatcher().executorService().isShutdown());
    }

    @Test
    void hypeHttpClientCloseReleasesOwnedResources() {
        OkHttpClient okHttp = new OkHttpClient();
        HypeHttpClient httpClient = new HypeHttpClient("https://api.hyperliquid-testnet.xyz", okHttp);
        httpClient.close();
        assertTrue(okHttp.dispatcher().executorService().isShutdown());
    }

    @Test
    void nullLogModeIsRejected() {
        assertThrows(HypeError.class,
                () -> new HypeHttpClient("https://api.hyperliquid-testnet.xyz", new OkHttpClient(), null));
    }
}
