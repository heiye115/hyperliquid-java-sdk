package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.utils.JSONUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hyperliquid returns trigger statuses as bare strings, especially for OCO
 * batches. These states are accepted placements, not order errors.
 */
public class OrderResponseStatusTest {

    @Test
    void singleTriggerStringStatusIsSuccessful() {
        PlaceOrderResponse response = JSONUtil.readValue("""
                {"status":"ok","response":{"type":"order","data":{"statuses":["waitingForTrigger"]}}}
                """, PlaceOrderResponse.class);

        assertTrue(response.isSuccess());
        assertNull(response.getFirstError());
        assertEquals("waitingForTrigger", response.getResponse().getData().getStatuses().get(0).getWaiting());
    }

    @Test
    void bulkTriggerStringStatusIsSuccessful() {
        BulkPlaceOrderResponse response = JSONUtil.readValue("""
                {"status":"ok","response":{"type":"order","data":{"statuses":["waitingForTrigger","waitingForFill"]}}}
                """, BulkPlaceOrderResponse.class);

        assertTrue(response.isSuccess());
        assertNull(response.getFirstError());
    }

    @Test
    void mixedBulkStatusesSeparateAcceptedAndErrorStates() {
        BulkPlaceOrderResponse response = JSONUtil.readValue("""
                {"status":"ok","response":{"type":"order","data":{"statuses":[{"filled":{"totalSz":"0.01"}},"waitingForTrigger"]}}}
                """, BulkPlaceOrderResponse.class);

        assertTrue(response.isSuccess());
        assertNull(response.getFirstError());
    }

    @Test
    void unknownBulkStringStatusIsRejected() {
        BulkPlaceOrderResponse response = JSONUtil.readValue("""
                {"status":"ok","response":{"type":"order","data":{"statuses":["unexpected"]}}}
                """, BulkPlaceOrderResponse.class);

        assertFalse(response.isSuccess());
        assertEquals("unexpected", response.getFirstError());
    }
}
