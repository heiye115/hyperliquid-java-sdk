package io.github.hyperliquid.sdk.model.wallet;

/**
 * A freshly generated secp256k1 wallet.
 *
 * @param privateKey 0x-prefixed private key; persist it before discarding
 * @param address    0x-prefixed derived address
 */
public record GeneratedWallet(String privateKey, String address) {
}
