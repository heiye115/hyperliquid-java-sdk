package io.github.hyperliquid.sdk;

import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.config.CacheConfig;
import io.github.hyperliquid.sdk.model.approve.ApproveAgentSignRequest;
import io.github.hyperliquid.sdk.model.sign.SignRequest;
import io.github.hyperliquid.sdk.model.userabstraction.UserAbstractionMode;
import io.github.hyperliquid.sdk.model.wallet.ApiWallet;
import io.github.hyperliquid.sdk.model.wallet.GeneratedWallet;
import io.github.hyperliquid.sdk.utils.Constants;
import io.github.hyperliquid.sdk.error.HypeError;
import io.github.hyperliquid.sdk.http.HypeHttpClient;
import io.github.hyperliquid.sdk.config.HttpLogMode;
import io.github.hyperliquid.sdk.utils.Signing;
import okhttp3.OkHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.ECKeyPair;
import org.web3j.utils.Numeric;
import tools.jackson.databind.JsonNode;

import java.math.BigInteger;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Unified Hyperliquid client facade for trading and query operations.
 * <p>
 * This client coordinates {@link Info} and one or more {@link Exchange}
 * instances, enabling multi-wallet management and alias-based routing.
 * </p>
 */
public class HyperliquidClient implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(HyperliquidClient.class);

    /**
     * Info service for read-only query operations.
     */
    private final Info info;

    /**
     * Shared HTTP client wrapper used by API services.
     */
    private final HypeHttpClient hypeHttpClient;

    /**
     * Mapping from wallet alias to bound Exchange instance.
     */
    private final Map<String, Exchange> exchangesByAlias;

    /**
     * Managed API wallet list.
     */
    private final List<ApiWallet> apiWallets;

    /**
     * Whether this client created the underlying OkHttpClient and therefore owns its lifecycle.
     */
    private final boolean ownsHttpClient;

    /**
     * Construct a HyperliquidClient instance.
     *
     * @param info             Info client for query operations
     * @param hypeHttpClient   Shared HTTP client wrapper
     * @param exchangesByAlias Wallet alias to Exchange mapping
     * @param apiWallets       Managed API wallet list
     * @param ownsHttpClient   Whether the SDK owns the underlying OkHttpClient lifecycle
     */
    public HyperliquidClient(Info info, HypeHttpClient hypeHttpClient, Map<String, Exchange> exchangesByAlias,
            List<ApiWallet> apiWallets, boolean ownsHttpClient) {
        this.info = info;
        this.hypeHttpClient = hypeHttpClient;
        this.exchangesByAlias = exchangesByAlias;
        this.apiWallets = apiWallets;
        this.ownsHttpClient = ownsHttpClient;
    }

    /**
     * Returns the Info service instance.
     *
     * @return Info service
     */
    public Info getInfo() {
        return info;
    }

    /**
     * Returns an immutable snapshot of alias-to-Exchange mappings.
     *
     * @return Alias-to-Exchange mapping snapshot
     */
    public synchronized Map<String, Exchange> getExchangesByAlias() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(exchangesByAlias));
    }

    /**
     * Returns an immutable snapshot of managed API wallets.
     *
     * @return API wallet list snapshot
     */
    public synchronized List<ApiWallet> getApiWallets() {
        return Collections.unmodifiableList(new ArrayList<>(apiWallets));
    }

    /**
     * Releases WebSocket resources owned by this client.
     * <p>
     * The client should not be used for subscriptions after this method is called.
     * REST calls may remain usable, but closing is the intended terminal operation.
     * </p>
     */
    @Override
    public void close() {
        info.closeWs();
        if (ownsHttpClient) {
            hypeHttpClient.close();
        }
    }

    /**
     * Returns one available Exchange instance.
     * <p>
     * If multiple exchanges are configured, this method returns the first one in
     * insertion order.
     * </p>
     *
     * @return Exchange instance
     * @throws HypeError If no exchange is configured
     */
    public synchronized Exchange getExchange() {
        if (exchangesByAlias.isEmpty()) {
            throw new HypeError("No exchange instances available.");
        }
        return exchangesByAlias.values().iterator().next();
    }

    /**
     * Returns an Exchange instance by wallet alias.
     *
     * @param alias Wallet alias
     * @return Matching Exchange instance
     * @throws HypeError If alias is blank or does not exist
     */
    public synchronized Exchange getExchange(String alias) {
        String normalizedAlias = requireCanonicalAlias(alias);
        Exchange ex = exchangesByAlias.get(normalizedAlias);
        if (ex == null) {
            String availableAliases = buildAvailableAliases(exchangesByAlias.keySet());
            throw new HypeError(String.format("Wallet alias '%s' not found. Available aliases: [%s]", alias, availableAliases));
        }
        return ex;
    }


    /**
     * Checks whether a wallet alias exists.
     *
     * @param alias Wallet alias
     * @return true if the alias exists; false otherwise
     */
    public synchronized boolean hasWallet(String alias) {
        if (alias == null || alias.trim().isEmpty()) {
            return false;
        }
        return exchangesByAlias.containsKey(canonicalizeAlias(alias));
    }

    /**
     * Returns all available primary wallet addresses as an immutable set.
     *
     * @return Primary wallet address set
     */
    public synchronized Set<String> getAvailableAddresses() {
        return apiWallets.stream().map(ApiWallet::getPrimaryWalletAddress).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Returns the number of managed wallets.
     *
     * @return Wallet count
     */
    public synchronized int getWalletCount() {
        return apiWallets.size();
    }

    /**
     * Returns the primary address of the first configured wallet.
     *
     * @return Primary wallet address
     * @throws HypeError If no wallet is configured
     */
    public synchronized String getSingleAddress() {
        if (apiWallets == null || apiWallets.isEmpty()) {
            throw new HypeError("No wallets available. Please add at least one wallet.");
        }
        return apiWallets.getFirst().getPrimaryWalletAddress();
    }

    // ==================== External Signing (Two-Step) ====================

    /**
     * Build a ready-to-sign request for the given action without signing it.
     * <p>
     * Known user-signed action types (approveAgent, usdSend, withdraw, ...) are
     * routed automatically; every other type goes the L1 path (orders, noop,
     * ...). The action map must already contain all required fields including
     * its timestamp field ({@code nonce}, or {@code time} for the usdSend /
     * spotSend / withdraw3 family) — exactly like the corresponding
     * {@link Exchange} methods build them.
     * </p>
     * <p>
     * Hand {@link SignRequest#getTypedDataJson()} to an external signer
     * (hardware wallet, KMS, browser-wallet frontend), then submit with
     * {@link #postSignedAction(Map, long, Map)}.
     * </p>
     *
     * @param action Action map (mutated in place for user-signed actions with
     *               the signature metadata fields)
     * @return Sign request ready for external signing
     */
    public SignRequest buildSignRequest(Map<String, Object> action) {
        return buildSignRequest(action, Signing.getTimestampMs());
    }

    /**
     * Build a ready-to-sign request with an explicit nonce (L1 actions).
     * <p>
     * For user-signed action types the action's own timestamp field is always
     * used; the nonce parameter only binds L1 actions (e.g. {@code noop} with a
     * custom nonce).
     * </p>
     *
     * @param action Action map
     * @param nonce  Nonce to bind for L1 actions (millisecond timestamp by convention)
     * @return Sign request ready for external signing
     */
    public SignRequest buildSignRequest(Map<String, Object> action, long nonce) {
        if (action == null) {
            throw new HypeError("Action cannot be null.");
        }
        String type = String.valueOf(action.getOrDefault("type", ""));
        if (Signing.supportsUserSignedActionType(type)) {
            return Signing.buildUserSignedSignRequest(action, isMainnet());
        }
        // L1: vault/expiry default to null — pass them explicitly when needed
        // (see postSignedAction overload).
        return Signing.buildL1SignRequest(action, null, nonce, null, isMainnet());
    }

    /**
     * Build a ready-to-sign approveAgent request for the external-signing
     * workflow, generating a fresh agent private key.
     * <p>
     * The generated agent key must be persisted by the caller:
     * {@link ApproveAgentSignRequest#getAgentPrivateKey()}.
     * </p>
     *
     * @param name Optional agent name (for display purposes), can be null
     * @return Sign request plus the generated agent private key/address
     */
    public ApproveAgentSignRequest buildApproveAgentSignRequest(String name) {
        return buildApproveAgentSignRequest(name, null);
    }

    /**
     * Build a ready-to-sign approveAgent request for the external-signing
     * workflow, approving the given agent address.
     *
     * @param name         Optional agent name (for display purposes), can be null
     * @param agentAddress Agent address to approve (0x prefix); null generates a
     *                     fresh agent key
     * @return Sign request plus the generated agent private key (null when the
     *         agent address was supplied) and agent address
     */
    public ApproveAgentSignRequest buildApproveAgentSignRequest(String name, String agentAddress) {
        String agentPrivateKey = null;
        String effectiveAgentAddress = agentAddress;
        if (effectiveAgentAddress == null || effectiveAgentAddress.trim().isEmpty()) {
            GeneratedWallet agent = Signing.generateWallet();
            agentPrivateKey = agent.privateKey();
            effectiveAgentAddress = agent.address();
        }
        long nonce = Signing.getTimestampMs();
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("type", "approveAgent");
        message.put("agentAddress", effectiveAgentAddress);
        // The agentName field participates in the signature as an empty string
        // when no name is given, and is dropped from the submitted action
        // afterwards (Python SDK parity).
        message.put("agentName", name != null ? name : "");
        message.put("nonce", nonce);

        SignRequest request = Signing.buildUserSignedSignRequest(message, isMainnet());
        if (name == null) {
            message.remove("agentName");
        }
        return new ApproveAgentSignRequest(message, nonce, request.getTypedDataJson(),
                request.getPrimaryType(), agentPrivateKey, effectiveAgentAddress);
    }

    /**
     * Build a ready-to-sign userSetAbstraction request (mirrors
     * {@link Exchange#userSetAbstraction(String, UserAbstractionMode)}).
     *
     * @param user User address (0x prefix)
     * @param mode Abstraction mode
     * @return Sign request ready for external signing
     */
    public SignRequest buildUserSetAbstractionSignRequest(String user, UserAbstractionMode mode) {
        return buildUserSetAbstractionSignRequest(user, mode, null);
    }

    /**
     * Build a ready-to-sign userSetAbstraction request with a custom EIP-712
     * signature chain ID (mirrors
     * {@link Exchange#userSetAbstraction(String, UserAbstractionMode, String)}).
     *
     * @param user              User address (0x prefix)
     * @param mode              Abstraction mode
     * @param signatureChainId  Optional EIP-712 chain ID in hexadecimal format; null uses the default
     * @return Sign request ready for external signing
     */
    public SignRequest buildUserSetAbstractionSignRequest(String user, UserAbstractionMode mode, String signatureChainId) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "userSetAbstraction");
        action.put("user", user == null ? null : user.toLowerCase());
        action.put("abstraction", mode.getValue());
        if (signatureChainId != null && !signatureChainId.trim().isEmpty()) {
            action.put("signatureChainId", signatureChainId);
        }
        action.put("nonce", Signing.getTimestampMs());
        return Signing.buildUserSignedSignRequest(action, isMainnet());
    }

    /**
     * Build a ready-to-sign approveBuilderFee request (mirrors
     * {@link Exchange#approveBuilderFee(String, String)}).
     *
     * @param builder    Builder address (0x prefix)
     * @param maxFeeRate Maximum fee rate as a percent string (for example, {@code "0.001%"})
     * @return Sign request ready for external signing
     */
    public SignRequest buildApproveBuilderFeeSignRequest(String builder, String maxFeeRate) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "approveBuilderFee");
        action.put("builder", builder == null ? null : builder.toLowerCase());
        action.put("maxFeeRate", maxFeeRate);
        action.put("nonce", Signing.getTimestampMs());
        return Signing.buildUserSignedSignRequest(action, isMainnet());
    }

    /**
     * Build a ready-to-sign usdSend (USDC transfer) request (mirrors
     * {@link Exchange#usdSend(String, String)}).
     *
     * @param destination Destination wallet address (0x prefix)
     * @param amount      Amount as a string (e.g. "10.0")
     * @return Sign request ready for external signing
     */
    public SignRequest buildUsdSendSignRequest(String destination, String amount) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "usdSend");
        action.put("destination", destination);
        action.put("amount", amount);
        action.put("time", Signing.getTimestampMs());
        return Signing.buildUserSignedSignRequest(action, isMainnet());
    }

    /**
     * Build a ready-to-sign spotSend (spot token transfer) request (mirrors
     * {@link Exchange#spotSend(String, String, String)}).
     *
     * @param destination Destination wallet address (0x prefix)
     * @param token       Spot token name (e.g. "USDC")
     * @param amount      Amount as a string
     * @return Sign request ready for external signing
     */
    public SignRequest buildSpotSendSignRequest(String destination, String token, String amount) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "spotSend");
        action.put("destination", destination);
        action.put("token", token);
        action.put("amount", amount);
        action.put("time", Signing.getTimestampMs());
        return Signing.buildUserSignedSignRequest(action, isMainnet());
    }

    /**
     * Build a ready-to-sign withdraw3 (bridge withdraw) request (mirrors
     * {@link Exchange#withdraw3(String, String)}).
     *
     * @param destination Destination wallet address (0x prefix)
     * @param amount      Amount as a string
     * @return Sign request ready for external signing
     */
    public SignRequest buildWithdraw3SignRequest(String destination, String amount) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "withdraw3");
        action.put("destination", destination);
        action.put("amount", amount);
        action.put("time", Signing.getTimestampMs());
        return Signing.buildUserSignedSignRequest(action, isMainnet());
    }

    /**
     * Submit an externally signed action to {@code POST /exchange} (two-step
     * flow, step 2). No wallet configuration is required.
     * <p>
     * Submit the exact {@link SignRequest#getAction()} together with
     * {@link SignRequest#getNonce()} and the signature produced from
     * {@link SignRequest#getTypedDataJson()}. Vault address and expiry default
     * to null, matching the user-signed action semantics.
     * </p>
     *
     * @param action    Action map in its final submit shape (as returned by the sign-request builder)
     * @param nonce     The nonce used for signing (as returned by the sign-request builder)
     * @param signature Map containing the r, s, v components of the signature
     * @return Default exchange response
     * @throws HypeError If the request fails
     */
    public JsonNode postSignedAction(Map<String, Object> action, long nonce, Map<String, Object> signature) {
        return postSignedAction(action, nonce, signature, null, null);
    }

    /**
     * Submit an externally signed action with explicit vault address and expiry
     * (L1 actions where the vault participates in the action hash).
     *
     * @param action       Action map in its final submit shape
     * @param nonce        The nonce used for signing
     * @param signature    Map containing the r, s, v components of the signature
     * @param vaultAddress Vault address used when building the sign request (may be null)
     * @param expiresAfter Expiry timestamp used when building the sign request (may be null)
     * @return Default exchange response
     * @throws HypeError If the request fails
     */
    public JsonNode postSignedAction(Map<String, Object> action, long nonce, Map<String, Object> signature,
                                     String vaultAddress, Long expiresAfter) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", action);
        payload.put("nonce", nonce);
        payload.put("signature", signature);
        payload.put("vaultAddress", vaultAddress);
        payload.put("expiresAfter", expiresAfter);
        return hypeHttpClient.post("/exchange", payload);
    }

    /**
     * Determine if the current network is mainnet.
     *
     * @return true if mainnet, false otherwise
     */
    private boolean isMainnet() {
        return Constants.MAINNET_API_URL.equals(hypeHttpClient.getBaseUrl());
    }

    /**
     * Adds an API wallet after client construction.
     * <p>
     * Duplicate wallets are ignored to keep registration idempotent.
     * </p>
     *
     * @param apiWallet API wallet
     * @return Current client instance for fluent chaining
     * @throws HypeError If wallet data is invalid
     */
    public synchronized HyperliquidClient addApiWallet(ApiWallet apiWallet) {
        addApiWalletInternal(apiWallet);
        return this;
    }

    /**
     * Adds an API wallet after client construction.
     * <p>
     * Duplicate wallets are ignored to keep registration idempotent.
     * </p>
     *
     * @param primaryWalletAddress Primary wallet address
     * @param apiWalletPrivateKey  API wallet private key
     * @return Current client instance for fluent chaining
     * @throws HypeError If wallet data is invalid
     */
    public synchronized HyperliquidClient addApiWallet(String primaryWalletAddress, String apiWalletPrivateKey) {
        addApiWalletInternal(new ApiWallet(primaryWalletAddress, apiWalletPrivateKey));
        return this;
    }

    /**
     * Adds an API wallet with an explicit alias after client construction.
     * <p>
     * Duplicate wallets are ignored to keep registration idempotent.
     * </p>
     *
     * @param alias                Wallet alias
     * @param primaryWalletAddress Primary wallet address
     * @param apiWalletPrivateKey  API wallet private key
     * @return Current client instance for fluent chaining
     * @throws HypeError If wallet data is invalid
     */
    public synchronized HyperliquidClient addApiWallet(String alias, String primaryWalletAddress,
            String apiWalletPrivateKey) {
        addApiWalletInternal(new ApiWallet(alias, primaryWalletAddress, apiWalletPrivateKey));
        return this;
    }

    /**
     * Adds a private key after client construction.
     * <p>
     * Duplicate wallets are ignored to keep registration idempotent.
     * </p>
     *
     * @param privateKey Private key
     * @return Current client instance for fluent chaining
     * @throws HypeError If private key is invalid
     */
    public synchronized HyperliquidClient addPrivateKey(String privateKey) {
        addApiWalletInternal(new ApiWallet(null, privateKey));
        return this;
    }

    /**
     * Adds a private key with an explicit alias after client construction.
     * <p>
     * Duplicate wallets are ignored to keep registration idempotent.
     * </p>
     *
     * @param alias      Wallet alias
     * @param privateKey Private key
     * @return Current client instance for fluent chaining
     * @throws HypeError If private key is invalid
     */
    public synchronized HyperliquidClient addPrivateKey(String alias, String privateKey) {
        addApiWalletInternal(new ApiWallet(alias, null, privateKey));
        return this;
    }

    /**
     * Removes a wallet by alias after client construction.
     *
     * @param alias Wallet alias
     * @return Current client instance for fluent chaining
     * @throws HypeError If alias is blank or does not exist
     */
    public synchronized HyperliquidClient removeWallet(String alias) {
        String normalizedAlias = requireCanonicalAlias(alias);
        Exchange removedExchange = exchangesByAlias.remove(normalizedAlias);
        if (removedExchange == null) {
            String availableAliases = buildAvailableAliases(exchangesByAlias.keySet());
            throw new HypeError(String.format("Wallet alias '%s' not found. Available aliases: [%s]", alias, availableAliases));
        }
        apiWallets.removeIf(wallet -> normalizedAlias.equals(wallet.getAlias()));
        return this;
    }

    /**
     * Removes a wallet by alias after client construction if it exists.
     *
     * @param alias Wallet alias
     * @return true if one wallet is removed; false if no matching alias exists
     * @throws HypeError If alias is blank
     */
    public synchronized boolean removeWalletIfExists(String alias) {
        String normalizedAlias = requireCanonicalAlias(alias);
        Exchange removedExchange = exchangesByAlias.remove(normalizedAlias);
        if (removedExchange == null) {
            return false;
        }
        apiWallets.removeIf(wallet -> normalizedAlias.equals(wallet.getAlias()));
        return true;
    }

    private void addApiWalletInternal(ApiWallet apiWallet) {
        ApiWallet normalizedWallet = normalizeApiWallet(apiWallet);
        if (hasDuplicateWallet(apiWallets, normalizedWallet)) {
            return;
        }
        exchangesByAlias.put(normalizedWallet.getAlias(), new Exchange(hypeHttpClient, normalizedWallet, info));
        apiWallets.add(normalizedWallet);
    }

    private static boolean hasDuplicateWallet(List<ApiWallet> existingWallets, ApiWallet walletToAdd) {
        for (ApiWallet existingWallet : existingWallets) {
            if (isSameWalletIdentity(existingWallet, walletToAdd)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSameWalletIdentity(ApiWallet left, ApiWallet right) {
        return Objects.equals(left.getAlias(), right.getAlias())
                || Objects.equals(left.getPrimaryWalletAddress(), right.getPrimaryWalletAddress())
                || normalizePrivateKey(left.getApiWalletPrivateKey()).equals(normalizePrivateKey(right.getApiWalletPrivateKey()));
    }

    private static String normalizePrivateKey(String privateKey) {
        if (privateKey == null) {
            return "";
        }
        String trimmed = privateKey.trim();
        if (trimmed.regionMatches(true, 0, "0x", 0, 2)) {
            trimmed = trimmed.substring(2);
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private static String canonicalizeAlias(String alias) {
        return alias.trim().toLowerCase(Locale.ROOT);
    }

    private static String requireCanonicalAlias(String alias) {
        if (alias == null || alias.trim().isEmpty()) {
            throw new HypeError("Wallet alias cannot be null or empty.");
        }
        return canonicalizeAlias(alias);
    }

    private static String canonicalizeAddress(String address) {
        if (address == null) {
            return null;
        }
        String trimmedAddress = address.trim();
        if (trimmedAddress.isEmpty()) {
            return null;
        }
        return trimmedAddress.toLowerCase(Locale.ROOT);
    }

    private static String buildAvailableAliases(Set<String> aliases) {
        return aliases.stream().sorted().collect(Collectors.joining(", "));
    }

    private static ApiWallet normalizeApiWallet(ApiWallet apiWallet) {
        if (apiWallet == null) {
            throw new HypeError("ApiWallet cannot be null.");
        }
        validatePrivateKey(apiWallet.getApiWalletPrivateKey());
        String normalizedKey = normalizePrivateKey(apiWallet.getApiWalletPrivateKey());
        Credentials credentials = Credentials.create(normalizedKey);
        apiWallet.setCredentials(credentials);
        String normalizedPrimaryAddress = canonicalizeAddress(apiWallet.getPrimaryWalletAddress());
        if (normalizedPrimaryAddress == null) {
            normalizedPrimaryAddress = canonicalizeAddress(credentials.getAddress());
        }
        apiWallet.setPrimaryWalletAddress(normalizedPrimaryAddress);
        if (apiWallet.getAlias() == null || apiWallet.getAlias().trim().isEmpty()) {
            apiWallet.setAlias(canonicalizeAlias(normalizedPrimaryAddress));
        } else {
            apiWallet.setAlias(canonicalizeAlias(apiWallet.getAlias()));
        }
        return apiWallet;
    }

    private static void validatePrivateKey(String privateKey) {
        if (privateKey == null || privateKey.trim().isEmpty()) {
            throw new HypeError("Private key cannot be null or empty.");
        }

        String trimmedKey = privateKey.trim();
        String normalizedKey = trimmedKey.regionMatches(true, 0, "0x", 0, 2)
                ? trimmedKey.substring(2)
                : trimmedKey;

        if (!normalizedKey.matches("^[0-9a-fA-F]+$")) {
            throw new HypeError("Private key contains invalid characters. Must be hex.");
        }

        if (normalizedKey.length() != 64) {
            throw new HypeError("Private key must be 64 hexadecimal characters long.");
        }

        try {
            BigInteger keyInt = Numeric.toBigInt(normalizedKey);
            ECKeyPair.create(keyInt);
        } catch (Exception e) {
            throw new HypeError("Invalid private key: cryptographic validation failed.", e);
        }
    }

    /**
     * Create a new builder for constructing {@link HyperliquidClient}.
     *
     * @return Builder instance
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for {@link HyperliquidClient}.
     * <p>
     * Provides fluent configuration for network endpoint, timeout, wallet list,
     * WebSocket usage, and cache warm-up behavior.
     * </p>
     */
    public static class Builder {
        /**
         * API base URL.
         */
        private String baseUrl = Constants.MAINNET_API_URL;

        /**
         * Connect/read/write timeout in seconds. Default is 10.
         */
        private int timeout = 10;

        /**
         * Whether to skip WebSocket initialization. Default is false.
         */
        private boolean skipWs = false;

        /**
         * API wallets collected for client construction.
         */
        private final List<ApiWallet> apiWallets = new ArrayList<>();

        /**
         * Optional preconfigured OkHttpClient.
         */
        private OkHttpClient okHttpClient = null;

        /**
         * Whether to automatically warm up caches. Default is true.
         * <p>
         * When enabled, build() preloads commonly used metadata caches to reduce
         * latency on first API calls.
         * </p>
         */
        private boolean autoWarmUpCache = true;

        /**
         * HTTP logging verbosity. Default is BASIC: endpoint, status and duration
         * without request/response bodies. Use {@link HttpLogMode#FULL} to opt in
         * to full-body logging.
         */
        private HttpLogMode httpLogMode = HttpLogMode.BASIC;

        /**
         * List of perp DEX names to preload during initialization.
         * <p>
         * When specified, meta for each DEX is loaded at startup, enabling
         * WebSocket subscriptions for builder-deployed perp DEX symbols (e.g., "test:ABC").
         * </p>
         */
        private List<String> perpDexs = null;

        /**
         * Set custom API base URL.
         *
         * @param baseUrl API base URL
         * @return Builder instance
         */
        public Builder baseUrl(String baseUrl) {
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new HypeError("Base URL cannot be null or empty.");
            }
            this.baseUrl = baseUrl;
            return this;
        }

        /**
         * Explicitly select the Hyperliquid mainnet endpoint.
         *
         * @return Builder instance
         */
        public Builder mainNetUrl() {
            this.baseUrl = Constants.MAINNET_API_URL;
            return this;
        }

        /**
         * Switch base URL to Hyperliquid testnet endpoint.
         *
         * @return Builder instance
         */
        public Builder testNetUrl() {
            this.baseUrl = Constants.TESTNET_API_URL;
            return this;
        }

        /**
         * Add one API wallet private key.
         * <p>
         * Alias is auto-filled with primary address when not provided.
         * </p>
         *
         * @param privateKey API wallet private key
         * @return Builder instance
         */
        public Builder addPrivateKey(String privateKey) {
            addApiWallet(null, null, privateKey);
            return this;
        }

        /**
         * Add one API wallet private key with explicit alias.
         *
         * @param alias      Wallet alias
         * @param privateKey API wallet private key
         * @return Builder instance
         */
        public Builder addPrivateKey(String alias, String privateKey) {
            addApiWallet(alias, null, privateKey);
            return this;
        }

        /**
         * Batch add private keys.
         *
         * @param pks Private key list
         * @return Builder instance
         */
        public Builder addPrivateKeys(List<String> pks) {
            if (pks == null) {
                throw new HypeError("Private key list cannot be null.");
            }
            for (String pk : pks) {
                addPrivateKey(pk);
            }
            return this;
        }

        /**
         * Configure whether to skip WebSocket initialization.
         *
         * @param skipWs true to disable WebSocket features
         * @return Builder instance
         */
        public Builder skipWs(boolean skipWs) {
            this.skipWs = skipWs;
            return this;
        }

        /**
         * Set connect/read/write timeout in seconds.
         *
         * @param timeout Timeout in seconds
         * @return Builder instance
         */
        public Builder timeout(int timeout) {
            if (timeout <= 0) {
                throw new HypeError("Timeout must be greater than zero seconds.");
            }
            this.timeout = timeout;
            return this;
        }

        /**
         * Add one API wallet object.
         *
         * @param apiWallet API wallet (cannot be null)
         * @return Builder instance
         */
        public Builder addApiWallet(ApiWallet apiWallet) {
            if (apiWallet == null) {
                throw new HypeError("API wallet cannot be null.");
            }
            apiWallets.add(apiWallet);
            return this;
        }

        /**
         * Add one API wallet by primary wallet address and API wallet private key.
         *
         * @param primaryWalletAddress Primary wallet address
         * @param apiWalletPrivateKey  API wallet private key
         * @return Builder instance
         */
        public Builder addApiWallet(String primaryWalletAddress, String apiWalletPrivateKey) {
            apiWallets.add(new ApiWallet(primaryWalletAddress, apiWalletPrivateKey));
            return this;
        }

        /**
         * Add one API wallet by alias, primary wallet address, and private key.
         *
         * @param alias                Wallet alias
         * @param primaryWalletAddress Primary wallet address
         * @param apiWalletPrivateKey  API wallet private key
         * @return Builder instance
         */
        public Builder addApiWallet(String alias, String primaryWalletAddress, String apiWalletPrivateKey) {
            apiWallets.add(new ApiWallet(alias, primaryWalletAddress, apiWalletPrivateKey));
            return this;
        }

        /**
         * Batch add API wallets.
         *
         * @param apiWallets API wallet list
         * @return Builder instance
         */
        public Builder addApiWallets(List<ApiWallet> apiWallets) {
            this.apiWallets.addAll(apiWallets);
            return this;
        }

        /**
         * Set a preconfigured OkHttpClient instance.
         *
         * @param client OkHttpClient instance
         * @return Builder instance
         */
        public Builder okHttpClient(OkHttpClient client) {
            if (client == null) {
                throw new HypeError("OkHttpClient cannot be null; omit this setting to use the SDK default.");
            }
            this.okHttpClient = client;
            return this;
        }

        /**
         * Disable automatic cache warm-up (advanced option).
         * <p>
         * By default, build() warms up cache to improve first-call performance.
         * Disable only in scenarios such as:
         * 1. Application startup time requirements are extremely strict (millisecond
         * level)
         * 2. Network instability where build() must not block
         * 3. Test scenarios that require precise cache behavior control
         * </p>
         *
         * @return Builder instance
         */
        public Builder disableAutoWarmUpCache() {
            this.autoWarmUpCache = false;
            return this;
        }

        /**
         * Explicitly enable or disable cache warm-up.
         * <p>
         * Prefer this configuration-style method in new code; the existing
         * {@link #disableAutoWarmUpCache()} remains supported.
         * </p>
         *
         * @param enabled true to warm metadata caches during build
         * @return Builder instance
         */
        public Builder autoWarmUpCache(boolean enabled) {
            this.autoWarmUpCache = enabled;
            return this;
        }

        /**
         * Configure HTTP request/response logging verbosity.
         * <p>
         * All modes still use the SLF4J DEBUG level. For production systems,
         * {@link HttpLogMode#BASIC} or {@link HttpLogMode#SUMMARY} is recommended.
         * </p>
         *
         * @param mode HTTP logging mode (cannot be null)
         * @return Builder instance
         */
        public Builder httpLogMode(HttpLogMode mode) {
            if (mode == null) {
                throw new HypeError("HTTP log mode cannot be null.");
            }
            this.httpLogMode = mode;
            return this;
        }

        /**
         * Set the list of perp DEX names to preload during initialization.
         * <p>
         * When specified, meta for each DEX is loaded at startup, enabling
         * WebSocket subscriptions for builder-deployed perp DEX symbols (e.g., "test:ABC").
         * </p>
         *
         * <pre>{@code
         * // Example: Preload a builder-deployed perp DEX
         * HyperliquidClient client = HyperliquidClient.builder()
         *     .queryPerpDexs(List.of("test"))
         *     .build();
         * // Now can subscribe to "test:ABC" via WebSocket
         * }</pre>
         *
         * @param perpDexs List of perp DEX names (null or empty means only default DEX)
         * @return Builder instance
         */
        public Builder queryPerpDexs(List<String> perpDexs) {
            this.perpDexs = perpDexs;
            return this;
        }

        /**
         * Add a single perp DEX name to the preload list.
         *
         * @param dex Perp DEX name
         * @return Builder instance
         */
        public Builder addPerpDex(String dex) {
            if (dex == null || dex.isBlank()) {
                throw new HypeError("Perp DEX name cannot be null or empty.");
            }
            if (this.perpDexs == null) {
                this.perpDexs = new ArrayList<>();
            }
            this.perpDexs.add(dex);
            return this;
        }

        private void validateBuildState() {
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new HypeError("Base URL cannot be null or empty.");
            }
            if (timeout <= 0) {
                throw new HypeError("Timeout must be greater than zero seconds.");
            }
        }

        private OkHttpClient getOkHttpClient() {
            return okHttpClient != null ? okHttpClient
                    : new OkHttpClient.Builder()
                    .connectTimeout(Duration.ofSeconds(timeout))
                    .readTimeout(Duration.ofSeconds(timeout))
                    .writeTimeout(Duration.ofSeconds(timeout))
                    .build();
        }

        /**
         * Build a {@link HyperliquidClient} instance.
         * <p>
         * During build, wallets are normalized and bound to Exchange instances.
         * When auto warm-up is enabled, commonly used metadata caches are loaded.
         * When perpDexs is specified, meta for each DEX is preloaded.
         * </p>
         *
         * @return Initialized HyperliquidClient
         * @throws HypeError If wallet private key format is invalid
         */
        public HyperliquidClient build() {
            validateBuildState();
            boolean ownsHttpClient = okHttpClient == null;
            OkHttpClient httpClient = getOkHttpClient();
            HypeHttpClient hypeHttpClient = new HypeHttpClient(baseUrl, httpClient, httpLogMode);
            // Create Info with perpDexs support for builder-deployed DEX preloading
            Info info = new Info(baseUrl, hypeHttpClient, skipWs, CacheConfig.defaultConfig(), perpDexs);
            Map<String, Exchange> exchangesByAlias = new LinkedHashMap<>();
            List<ApiWallet> builtApiWallets = new ArrayList<>();
            for (ApiWallet apiWallet : apiWallets) {
                ApiWallet normalizedWallet = normalizeApiWallet(apiWallet);
                if (hasDuplicateWallet(builtApiWallets, normalizedWallet)) {
                    continue;
                }
                exchangesByAlias.put(normalizedWallet.getAlias(), new Exchange(hypeHttpClient, normalizedWallet, info));
                builtApiWallets.add(normalizedWallet);
            }

            // Automatic cache warming (improves first-call performance)
            // Note: If perpDexs was specified, warmUpCache was already called in Info constructor
            if (autoWarmUpCache && (perpDexs == null || perpDexs.isEmpty())) {
                try {
                    info.warmUpCache();
                } catch (Exception e) {
                    log.warn(
                            "[HyperliquidClient] Warning: Cache warm-up failed, but client is still usable. First API calls may be slower. Error: {}",
                            e.getMessage());
                }
            }

            return new HyperliquidClient(
                    info,
                    hypeHttpClient,
                    exchangesByAlias,
                    builtApiWallets,
                    ownsHttpClient);
        }

    }
}
