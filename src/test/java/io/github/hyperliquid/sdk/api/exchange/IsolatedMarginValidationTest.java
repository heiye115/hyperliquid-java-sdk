package io.github.hyperliquid.sdk.api.exchange;

import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.utils.HypeError;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertThrows;

/** Validation that happens before asset resolution or network use. */
class IsolatedMarginValidationTest {
    @Test
    void amountIsValidatedBeforeAssetResolution() {
        Exchange exchange = new Exchange(null, null, null);
        assertThrows(HypeError.class, () -> exchange.updateIsolatedMargin("BTC", new BigDecimal("0.1234567")));
        assertThrows(HypeError.class, () -> exchange.updateIsolatedMargin("BTC", (BigDecimal) null));
    }
}
