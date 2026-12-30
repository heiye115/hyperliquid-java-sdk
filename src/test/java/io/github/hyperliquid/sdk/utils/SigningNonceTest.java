package io.github.hyperliquid.sdk.utils;

import io.github.hyperliquid.sdk.error.HypeError;
import io.github.hyperliquid.sdk.model.wallet.ApiWallet;
import org.junit.jupiter.api.Test;
import org.web3j.crypto.Credentials;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies signer-scoped monotonic nonces used by Exchange actions. */
class SigningNonceTest {

    private static ApiWallet wallet(String privateKey) {
        ApiWallet wallet = new ApiWallet(privateKey);
        wallet.setCredentials(Credentials.create(privateKey));
        return wallet;
    }

    @Test
    void sequentialNoncesAreMonotonicForOneSigner() {
        ApiWallet wallet = wallet("0x" + "11".repeat(32));
        long first = Signing.nextNonce(wallet);
        long second = Signing.nextNonce(wallet);

        assertTrue(second > first);
    }

    @Test
    void concurrentNoncesAreUniqueForOneSigner() throws Exception {
        ApiWallet wallet = wallet("0x" + "22".repeat(32));
        int count = 1_000;
        ExecutorService executor = Executors.newFixedThreadPool(16);
        try {
            List<Callable<Long>> tasks = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                tasks.add(() -> Signing.nextNonce(wallet));
            }

            Set<Long> nonces = new HashSet<>();
            for (Future<Long> future : executor.invokeAll(tasks)) {
                nonces.add(future.get());
            }
            assertEquals(count, nonces.size());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsMissingSigner() {
        assertThrows(HypeError.class, () -> Signing.nextNonce((ApiWallet) null));
        assertThrows(HypeError.class, () -> Signing.nextNonce(""));
    }
}
