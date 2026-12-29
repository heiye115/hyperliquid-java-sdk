package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.error.HypeError;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ModifyResponseStatusTest {

    @Test
    void defaultAndRestingStatusesAreSuccessful() {
        ModifyOrderResponse defaultValue = JSONUtil.readValue(
                "{\"status\":\"ok\",\"response\":{\"type\":\"default\"}}", ModifyOrderResponse.class);
        ModifyOrderResponse batchValue = JSONUtil.readValue("""
                {"status":"ok","response":{"type":"order","data":{"statuses":[{"resting":{"oid":1}}]}}}
                """, ModifyOrderResponse.class);

        assertTrue(defaultValue.isSuccess());
        assertTrue(batchValue.isSuccess());
        assertNull(defaultValue.getFirstError());
        assertNull(batchValue.getFirstError());
    }

    @Test
    void nestedModifyErrorIsRejected() {
        ModifyOrderResponse response = JSONUtil.readValue("""
                {"status":"ok","response":{"type":"order","data":{"statuses":[{"error":"Attempted to modify to invalid new order"}]}}}
                """, ModifyOrderResponse.class);

        assertFalse(response.isSuccess());
        assertEquals("Attempted to modify to invalid new order", response.getFirstError());
        assertThrows(HypeError.class, response::requireSuccess);
    }
}
