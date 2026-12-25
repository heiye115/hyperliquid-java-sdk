package io.github.hyperliquid.sdk;

import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.order.BulkOrder;
import io.github.hyperliquid.sdk.model.order.MarketOrderResult;
import io.github.hyperliquid.sdk.model.order.Order;
import io.github.hyperliquid.sdk.utils.HypeError;
import io.github.hyperliquid.sdk.utils.HypeHttpClient;
import io.github.hyperliquid.sdk.utils.HttpLogMode;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import io.github.hyperliquid.sdk.model.info.CandleInterval;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Offline compatibility and usability tests for the first API-ergonomics pass.
 */
public class UsabilityApiTest {

    @Test
    void orderHelpersExposeNestedOrderErrors() {
        Order order = new Order();
        order.setStatus("ok");
        Order.Statuses status = new Order.Statuses();
        status.setError("Order price cannot be more than 80% away from the reference price");
        order.setResponse(new Order.Response());
        order.getResponse().setData(new Order.Data());
        order.getResponse().getData().setStatuses(List.of(status));

        assertFalse(order.isSuccess());
        assertNotNull(order.getFirstError());
        HypeError error = assertThrows(HypeError.class, order::requireSuccess);
        assertTrue(error.getMessage().contains("80%"));
    }

    @Test
    void orderHelpersAcceptRestingAndFilledSuccess() {
        Order order = new Order();
        order.setStatus("ok");

        Order.Resting resting = new Order.Resting();
        resting.setOid(123L);
        resting.setCloid("0xc");
        Order.Statuses status = new Order.Statuses();
        status.setResting(resting);
        Order.Response response = new Order.Response();
        Order.Data data = new Order.Data();
        data.setStatuses(List.of(status));
        response.setData(data);
        order.setResponse(response);

        assertTrue(order.isSuccess());
        assertNull(order.getFirstError());
        assertDoesNotThrow(order::requireSuccess);
    }

    @Test
    void bulkHelpersExposeChildStatusErrors() {
        BulkOrder bulk = new BulkOrder();
        bulk.setStatus("ok");
        JsonNode status = JSONUtil.readTree("{\"error\":\"Order was never placed\"}");
        bulk.setResponse(new BulkOrder.Response());
        bulk.getResponse().setData(new BulkOrder.Response.Data());
        bulk.getResponse().getData().setStatuses(List.of(status));

        assertFalse(bulk.isSuccess());
        assertEquals("Order was never placed", bulk.getFirstError());
        assertThrows(HypeError.class, bulk::requireSuccess);
    }

    @Test
    void marketOrderResultIdentifiesPartialFill() {
        Order order = new Order();
        order.setStatus("ok");
        Order.Filled filled = new Order.Filled();
        filled.setTotalSz("107");
        filled.setAvgPx("4.5795");
        filled.setOid(9L);
        Order.Statuses status = new Order.Statuses();
        status.setFilled(filled);
        Order.Response response = new Order.Response();
        Order.Data data = new Order.Data();
        data.setStatuses(List.of(status));
        response.setData(data);
        order.setResponse(response);

        MarketOrderResult result = MarketOrderResult.from(order, "300");
        assertFalse(result.fullyFilled());
        assertFalse(result.hasError());
        assertEquals("107", result.filledSz());
        assertEquals("4.5795", result.avgPx());
    }

    @Test
    void isolatedMarginAmountIsValidatedBeforeAssetResolution() {
        Exchange exchange = new Exchange(null, null, null);
        assertThrows(HypeError.class, () -> exchange.updateIsolatedMargin("BTC", new BigDecimal("0.1234567")));
        assertThrows(HypeError.class, () -> exchange.updateIsolatedMargin("BTC", (BigDecimal) null));
        assertThrows(HypeError.class, () -> exchange.updateIsolatedMargin("not-a-number", "BTC"));
    }

    @Test
    void httpLogModesStillParseSuccessfulResponses() throws IOException {
        for (HttpLogMode mode : HttpLogMode.values()) {
            OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
                Request request = chain.request();
                return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body(ResponseBody.create("{\"type\":\"meta\"}", MediaType.parse("application/json")))
                        .build();
            }).build();
            HypeHttpClient httpClient = new HypeHttpClient("https://api.hyperliquid-testnet.xyz", client, mode);
            JsonNode response = httpClient.post("/info", JSONUtil.readTree("{\"type\":\"meta\"}"));
            assertEquals("meta", response.get("type").asText(), "mode=" + mode);
        }
    }

    @Test
    void builderRejectsNullHttpLogMode() {
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().httpLogMode(null));
    }

    @Test
    void builderValidatesConfigurationBeforeNetworkUse() {
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().baseUrl(null));
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().timeout(0));
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().okHttpClient(null));
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().addApiWallet((io.github.hyperliquid.sdk.model.wallet.ApiWallet) null));
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().addPerpDex(" "));
        assertThrows(HypeError.class, () -> HyperliquidClient.builder().timeout(0).build());
        assertDoesNotThrow(() -> HyperliquidClient.builder().mainNetUrl().autoWarmUpCache(false));
    }

    @Test
    void findQueriesExposeOptionalContracts() throws IOException {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            Request request = chain.request();
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ResponseBody.create("null", MediaType.parse("application/json"))).build();
        }).build();
        Info info = new Info("https://api.hyperliquid-testnet.xyz",
                new HypeHttpClient("https://api.hyperliquid-testnet.xyz", client), true);

        assertTrue(info.findVaultDetails("0x0000000000000000000000000000000000000000", null).isEmpty());
        assertTrue(info.findLatestCandle("BTC", CandleInterval.MINUTE_1).isEmpty());
        assertThrows(HypeError.class, () -> info.findVaultDetails(" ", null));
    }
}
