package io.github.hyperliquid.sdk.error;

import io.github.hyperliquid.sdk.*;

import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.order.Cloid;
import io.github.hyperliquid.sdk.model.order.ModifyOrderRequest;
import io.github.hyperliquid.sdk.model.order.BulkPlaceOrderRequest;
import io.github.hyperliquid.sdk.model.order.PlaceOrderRequest;
import io.github.hyperliquid.sdk.utils.HypeError;
import io.github.hyperliquid.sdk.utils.HypeHttpClient;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Offline tests for argument validation, error normalization and resource
 * contracts. These tests deliberately do not touch Hyperliquid endpoints.
 */
public class HttpAndValidationErrorTest {

    @Test
    void cloidAccepts128BitHexOnly() {
        assertDoesNotThrow(() -> Cloid.fromStr("0x1234567890abcdef1234567890abcdef"));
        assertThrows(HypeError.class, () -> Cloid.fromStr("0x1234567890abcdef1234567890abcdeg"));
        assertThrows(HypeError.class, () -> Cloid.fromStr("0x1234567890abcdef"));
        assertThrows(HypeError.class, () -> Cloid.fromInt(null));
        assertThrows(HypeError.class, () -> Cloid.fromLong(null));
    }

    @Test
    void symbolInputRejectsNullBeforeNetworkMapping() {
        Info info = new Info("https://api.hyperliquid-testnet.xyz",
                new HypeHttpClient("https://api.hyperliquid-testnet.xyz", new OkHttpClient()),
                true);
        HypeError error = assertThrows(HypeError.class, () -> info.nameToAsset(null));
        assertEquals("Coin name cannot be null or empty.", error.getMessage());
    }

    @Test
    void orderAndBulkValidationNeverSendAction() {
        Exchange exchange = new Exchange(
                new HypeHttpClient("https://api.hyperliquid-testnet.xyz", new OkHttpClient()), null,
                new Info("https://api.hyperliquid-testnet.xyz",
                        new HypeHttpClient("https://api.hyperliquid-testnet.xyz", new OkHttpClient()), true));

        HypeError nullRequest = assertThrows(HypeError.class, () -> exchange.placeOrder(null));
        assertTrue(nullRequest.getMessage().contains("PlaceOrderRequest cannot be null"));

        assertThrows(HypeError.class, () -> exchange.placeOrders(null));
        assertThrows(HypeError.class, () -> exchange.placeOrders(new BulkPlaceOrderRequest(
                java.util.Arrays.asList((PlaceOrderRequest) null), null, null, null)));
        assertThrows(HypeError.class, () -> exchange.modifyOrder(null));
        assertThrows(HypeError.class, () -> exchange.modifyOrders(null));
    }

    @Test
    void malformedHttp200BodyIsWrappedAsHypeError() throws IOException {
        okhttp3.OkHttpClient client = new okhttp3.OkHttpClient.Builder().addInterceptor(chain -> {
            Request request = chain.request();
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ResponseBody.create("<html>unexpected</html>", MediaType.parse("text/html"))).build();
        }).build();
        HypeHttpClient http = new HypeHttpClient("https://api.hyperliquid-testnet.xyz", client);
        HypeError error = assertThrows(HypeError.class, () -> http.post("/info", JSONUtil.readTree("{}")));
        assertTrue(error.getMessage().startsWith("Invalid JSON response from POST /info"));
    }

    @Test
    void clientSupportsTryWithResourcesWithoutWebSocketLeak() {
        assertDoesNotThrow(() -> {
            try (HyperliquidClient ignored = HyperliquidClient.builder().skipWs(true).disableAutoWarmUpCache().build()) {
                assertNotNull(ignored.getInfo());
            }
        });
    }
}
