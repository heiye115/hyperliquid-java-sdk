package io.github.hyperliquid.sdk.model.order;

import io.github.hyperliquid.sdk.utils.HypeError;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Builder code wire-value validation. */
class BuilderFeeTest {
    @Test
    void convertsToOfficialWireFields() {
        Map<String, Object> wire = new BuilderFee("0xABCDEF0123456789ABCDEF0123456789ABCDEF01", 10).toWireMap();
        assertEquals("0xabcdef0123456789abcdef0123456789abcdef01", wire.get("b"));
        assertEquals(10L, wire.get("f"));
    }

    @Test
    void rejectsInvalidFeeValues() {
        assertThrows(HypeError.class, () -> new BuilderFee("0xabc", -1));
        assertThrows(HypeError.class, () -> new BuilderFee("0xabc", 1_000_001L));
        assertThrows(HypeError.class, () -> new BuilderFee(" ", 10));
    }
}
