package io.github.hyperliquid.sdk.api.info;

import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.info.CandleInterval;
import io.github.hyperliquid.sdk.utils.HypeError;
import io.github.hyperliquid.sdk.utils.HypeHttpClient;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Optional result contracts for queries that may return no data. */
class OptionalQueryContractTest {
    @Test
    void findQueriesReturnEmptyForMissingData() throws IOException {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            Request request = chain.request();
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ResponseBody.create("null", MediaType.parse("application/json")))
                    .build();
        }).build();
        Info info = new Info("https://api.hyperliquid-testnet.xyz",
                new HypeHttpClient("https://api.hyperliquid-testnet.xyz", client), true);

        assertTrue(info.findVaultDetails("0x0000000000000000000000000000000000000000", null).isEmpty());
        assertTrue(info.findLatestCandle("BTC", CandleInterval.MINUTE_1).isEmpty());
        assertThrows(HypeError.class, () -> info.findVaultDetails(" ", null));
    }
}
