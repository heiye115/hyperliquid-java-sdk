package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.utils.HypeError;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Bulk order request validation, including immutable-list safe null checks. */
class BulkPlaceOrderRequestTest {
    private static PlaceOrderRequest request() {
        return PlaceOrderRequest.limit(
                InstrumentType.PERP, "ETH", Side.BUY, "0.01", "1800.0", Tif.GTC
        );
    }

    @Test
    void immutableOrderListIsValidatedWithoutContainsNullNpe() {
        assertDoesNotThrow(() -> BulkPlaceOrderRequest.of(List.of(request())));
    }

    @Test
    void rejectsEmptyOrNullEntries() {
        assertThrows(HypeError.class, () -> BulkPlaceOrderRequest.of(List.of()));
        assertThrows(HypeError.class, () -> BulkPlaceOrderRequest.of(
                java.util.Arrays.asList((PlaceOrderRequest) null)));
    }
}
