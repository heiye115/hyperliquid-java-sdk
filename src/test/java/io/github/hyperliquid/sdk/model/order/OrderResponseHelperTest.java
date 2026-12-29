package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.utils.HypeError;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Nested status/error helpers on order responses. */
class OrderResponseHelperTest {
    @Test
    void orderResponseExposesNestedErrors() {
        PlaceOrderResponse order = new PlaceOrderResponse();
        order.setStatus("ok");
        PlaceOrderResponse.Statuses status = new PlaceOrderResponse.Statuses();
        status.setError("PlaceOrderResponse price cannot be more than 80% away from the reference price");
        order.setResponse(new PlaceOrderResponse.Response());
        order.getResponse().setData(new PlaceOrderResponse.Data());
        order.getResponse().getData().setStatuses(List.of(status));

        assertFalse(order.isSuccess());
        assertNotNull(order.getFirstError());
        HypeError error = assertThrows(HypeError.class, order::requireSuccess);
        assertTrue(error.getMessage().contains("80%"));
    }

    @Test
    void orderResponseAcceptsRestingAndFilledSuccess() {
        PlaceOrderResponse order = new PlaceOrderResponse();
        order.setStatus("ok");

        PlaceOrderResponse.Resting resting = new PlaceOrderResponse.Resting();
        resting.setOid(123L);
        resting.setCloid("0xc");
        PlaceOrderResponse.Statuses status = new PlaceOrderResponse.Statuses();
        status.setResting(resting);
        PlaceOrderResponse.Response response = new PlaceOrderResponse.Response();
        PlaceOrderResponse.Data data = new PlaceOrderResponse.Data();
        data.setStatuses(List.of(status));
        response.setData(data);
        order.setResponse(response);

        assertTrue(order.isSuccess());
        assertNull(order.getFirstError());
        assertDoesNotThrow(order::requireSuccess);
    }

    @Test
    void bulkResponseExposesChildStatusErrors() {
        BulkPlaceOrderResponse bulk = new BulkPlaceOrderResponse();
        bulk.setStatus("ok");
        JsonNode status = JSONUtil.readTree("{\"error\":\"PlaceOrderResponse was never placed\"}");
        bulk.setResponse(new BulkPlaceOrderResponse.Response());
        bulk.getResponse().setData(new BulkPlaceOrderResponse.Response.Data());
        bulk.getResponse().getData().setStatuses(List.of(status));

        assertFalse(bulk.isSuccess());
        assertEquals("PlaceOrderResponse was never placed", bulk.getFirstError());
        assertThrows(HypeError.class, bulk::requireSuccess);
    }
}
