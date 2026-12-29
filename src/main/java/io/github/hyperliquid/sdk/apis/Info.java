package io.github.hyperliquid.sdk.apis;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import io.github.hyperliquid.sdk.config.CacheConfig;
import io.github.hyperliquid.sdk.model.info.*;
import io.github.hyperliquid.sdk.model.order.Cloid;
import io.github.hyperliquid.sdk.model.subscription.*;
import io.github.hyperliquid.sdk.utils.HypeError;
import io.github.hyperliquid.sdk.utils.HypeHttpClient;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import io.github.hyperliquid.sdk.websocket.WebsocketManager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Info client for the Hyperliquid SDK, providing access to market data, order
 * books, user status, and other queries.
 * <p>
 * This class offers comprehensive functionality for retrieving data from the
 * Hyperliquid exchange, including:
 * </p>
 * <ul>
 * <li>Market data (allMids, meta, spotMeta)</li>
 * <li>PlaceOrderResponse book snapshots (L2 order book)</li>
 * <li>Candlestick data with various intervals</li>
 * <li>User-specific information (open orders, fills, account state)</li>
 * <li>Staking and delegation details</li>
 * <li>WebSocket subscription management</li>
 * </ul>
 */
public class Info {

    /**
     * Flag to indicate whether WebSocket connection should be skipped.
     * When set to true, WebSocket-related functionalities will be disabled.
     */
    private final boolean skipWs;

    /**
     * WebSocket manager for handling real-time data subscriptions.
     * This is null if skipWs is true.
     */
    private WebsocketManager wsManager;

    /**
     * HTTP client used for making REST API requests.
     */
    private final HypeHttpClient hypeHttpClient;

    /**
     * MetaResponse cache (supports multiple DEX)
     * Key format: "meta:default" or "meta:dexName"
     */
    private final Cache<String, MetaResponse> metaCache;

    /**
     * SpotMetaResponse cache for storing spot market metadata.
     */
    private final Cache<String, SpotMetaResponse> spotMetaCache;

    /**
     * AllMids cache for storing all market IDs.
     */
    private final Cache<String, Map<String, String>> allMidsCache;

    /**
     * Coin-to-asset-id mapping cache.
     * Key: coin name (uppercase), value: asset id.
     */
    private final Map<String, Integer> coinToAssetCache = new ConcurrentHashMap<>();

    /**
     * Asset-id-to-size-precision mapping cache.
     * Key: asset id, value: szDecimals.
     */
    private final Map<Integer, Integer> assetToSzDecimalsCache = new ConcurrentHashMap<>();

    /**
     * Perp dex to asset-id offset mapping cache.
     * Key: dex name, value: offset (default dex offset is 0).
     */
    private final Map<String, Integer> perpDexOffsetCache = new ConcurrentHashMap<>();

    /**
     * Spot-specific coin keys written into coinToAssetCache.
     */
    private final Set<String> spotMappedCoinKeys = ConcurrentHashMap.newKeySet();

    /**
     * Spot-specific asset IDs written into assetToSzDecimalsCache.
     */
    private final Set<Integer> spotMappedAssetIds = ConcurrentHashMap.newKeySet();

    /**
     * Name-to-coin mapping cache.
     * Maps user-facing names (uppercase) to canonical coin names used by the WebSocket server.
     * Identity for most coins (e.g. "BTC" -> "BTC"), pair aliases for spots (e.g. "BTC/USDC" -> spot coin name).
     */
    private final Map<String, String> nameToCoinCache = new ConcurrentHashMap<>();

    /**
     * Spot-specific keys written into nameToCoinCache (for selective cleanup).
     */
    private final Set<String> spotMappedNameToCoinKeys = ConcurrentHashMap.newKeySet();

    /**
     * Constructs an Info client using the default cache configuration.
     *
     * @param baseUrl        API base URL
     * @param hypeHttpClient HTTP client wrapper
     * @param skipWs         Whether to skip WebSocket initialization
     */
    public Info(String baseUrl, HypeHttpClient hypeHttpClient, boolean skipWs) {
        this(baseUrl, hypeHttpClient, skipWs, CacheConfig.defaultConfig());
    }

    /**
     * Constructs an Info client with a custom cache configuration.
     *
     * @param baseUrl        API base URL
     * @param hypeHttpClient HTTP client wrapper
     * @param skipWs         Whether to skip WebSocket initialization
     * @param cacheConfig    Cache configuration
     */
    public Info(String baseUrl, HypeHttpClient hypeHttpClient, boolean skipWs, CacheConfig cacheConfig) {
        this(baseUrl, hypeHttpClient, skipWs, cacheConfig, null);
    }

    /**
     * Constructs an Info client with perp DEX preloading support.
     * <p>
     * When perpDexs is specified, meta for each DEX is loaded during initialization,
     * enabling WebSocket subscriptions for builder-deployed perp DEX symbols.
     * </p>
     *
     * @param baseUrl        API base URL
     * @param hypeHttpClient HTTP client wrapper
     * @param skipWs         Whether to skip WebSocket initialization
     * @param cacheConfig    Cache configuration
     * @param perpDexs       List of perp DEX names to preload (null means only default DEX)
     */
    public Info(String baseUrl, HypeHttpClient hypeHttpClient, boolean skipWs, CacheConfig cacheConfig, List<String> perpDexs) {
        this.hypeHttpClient = hypeHttpClient;
        this.skipWs = skipWs;
        if (!skipWs) {
            this.wsManager = new WebsocketManager(baseUrl);
        }
        // Initialize caches according to the configuration
        this.metaCache = buildCache(cacheConfig.getMetaCacheMaxSize(), cacheConfig.getExpireAfterWriteMinutes(), cacheConfig.isRecordStats());
        this.spotMetaCache = buildCache(cacheConfig.getSpotMetaCacheMaxSize(), cacheConfig.getExpireAfterWriteMinutes(), cacheConfig.isRecordStats());
        this.allMidsCache = buildCache(cacheConfig.getAllMidsCacheMaxSize(), 0, cacheConfig.isRecordStats()); // 0 means 1 second

        // Preload perp DEX meta if specified
        if (perpDexs != null && !perpDexs.isEmpty()) {
            warmUpCache(perpDexs);
        }
    }

    /**
     * Build a Caffeine cache with common configuration.
     *
     * @param maxSize       Maximum cache size
     * @param expireMinutes Expiration time in minutes (0 means 1 second)
     * @param recordStats   Whether to record statistics
     * @param <K>           Key type
     * @param <V>           Value type
     * @return Configured cache
     */
    private <K, V> Cache<K, V> buildCache(int maxSize, long expireMinutes, boolean recordStats) {
        Caffeine<Object, Object> builder = Caffeine.newBuilder()
                .maximumSize(maxSize)
                .expireAfterWrite(expireMinutes == 0 ? 1 : expireMinutes, expireMinutes == 0 ? TimeUnit.SECONDS : TimeUnit.MINUTES);
        if (recordStats) {
            builder.recordStats();
        }
        return builder.build();
    }

    /**
     * Map coin name to asset ID (based on meta.universe).
     * <p>
     * Optimization: Query memory mapping cache first, load from meta cache and
     * build mapping if not hit.
     * </p>
     *
     * @param coinName Coin name (case insensitive)
     * @return Asset ID (starting from 0)
     * @throws HypeError Thrown when name cannot be mapped
     */
    public Integer nameToAsset(String coinName) {
        if (coinName == null || coinName.isBlank()) {
            throw new HypeError("Coin name cannot be null or empty.");
        }
        String normalizedInput = coinName.trim();
        DexQualifiedSymbol dexQualifiedSymbol = parseDexQualifiedSymbol(normalizedInput);
        if (dexQualifiedSymbol != null) {
            return resolveAssetIdFromDexMeta(dexQualifiedSymbol.dex(), dexQualifiedSymbol.coin());
        }
        String normalizedName = normalizedInput.toUpperCase();

        Integer assetId = coinToAssetCache.get(normalizedName);
        if (assetId != null) {
            return assetId;
        }

        MetaResponse meta = loadMetaCache();
        // buildCoinMappingCache is already called inside loadMetaCache()
        // with offset=0 for default DEX

        assetId = coinToAssetCache.get(normalizedName);
        if (assetId == null) {
            // Only build spot mapping cache if not already built
            if (spotMappedCoinKeys.isEmpty()) {
                buildSpotCoinMappingCache(loadSpotMetaCache());
            }
            assetId = coinToAssetCache.get(normalizedName);
            if (assetId == null) {
                throw new HypeError("Strict symbol match failed for '" + coinName
                        + "'. Expected format: 'COIN' (default dex) or 'dex:COIN' (specific dex).");
            }
        }
        return assetId;
    }

    /**
     * Resolve a dex-qualified symbol to the global asset ID.
     * <p>
     * The method loads meta for the given perp dex, finds the symbol index inside
     * that dex universe, and then applies the dex offset rule to produce the
     * global asset ID used by exchange actions.
     * </p>
     *
     * @param dex  Perp dex name
     * @param coin Symbol name inside the dex
     * @return Global asset ID for signing and exchange payloads
     * @throws HypeError If the dex or symbol cannot be found
     */
    private int resolveAssetIdFromDexMeta(String dex, String coin) {
        MetaResponse meta = loadMetaCache(dex);
        if (meta == null || meta.getUniverse() == null) {
            throw new HypeError("Strict symbol match failed for '" + dex + ":" + coin
                    + "'. Dex '" + dex + "' has no available meta/universe.");
        }
        String qualifiedCoin = dex + ":" + coin;
        List<MetaResponse.Universe> universe = meta.getUniverse();
        for (int localAssetId = 0; localAssetId < universe.size(); localAssetId++) {
            MetaResponse.Universe u = universe.get(localAssetId);
            if (u.getName() != null && matchesDexSymbol(u.getName(), qualifiedCoin, coin)) {
                int globalAssetId = resolvePerpDexOffset(dex) + localAssetId;
                // Cache szDecimals for builder-deployed DEX symbols
                if (u.getSzDecimals() != null) {
                    assetToSzDecimalsCache.put(globalAssetId, u.getSzDecimals());
                }
                return globalAssetId;
            }
        }
        throw new HypeError("Strict symbol match failed for '" + dex + ":" + coin
                + "'. Expected an exact match in dex '" + dex + "' universe: either '" + coin + "' or '" + dex
                + ":" + coin + "'.");
    }

    /**
     * Perform strict symbol matching for dex-qualified resolution.
     * <p>
     * Matching rules:
     * </p>
     * <ul>
     * <li>If universe symbol contains a dex prefix, it must exactly match
     * {@code dex:coin}.</li>
     * <li>If universe symbol has no prefix, it must exactly match {@code coin}.</li>
     * </ul>
     *
     * @param universeName  Symbol value from the dex universe entry
     * @param qualifiedCoin Input in {@code dex:coin} format
     * @param coin          Input coin part without dex prefix
     * @return true if strict matching succeeds; otherwise false
     */
    private boolean matchesDexSymbol(String universeName, String qualifiedCoin, String coin) {
        int idx = universeName.indexOf(':');
        if (idx > 0 && idx < universeName.length() - 1) {
            return universeName.equalsIgnoreCase(qualifiedCoin);
        }
        return universeName.equalsIgnoreCase(coin);
    }

    /**
     * Build spot-derived asset mappings from spot meta.
     * <p>
     * This method populates:
     * </p>
     * <ul>
     * <li>{@code coinToAssetCache} with spot names and base/quote aliases.</li>
     * <li>{@code assetToSzDecimalsCache} with spot size precision from base token.</li>
     * </ul>
     * <p>
     * It also records inserted keys/asset IDs to support safe cleanup during
     * spot cache refresh.
     * </p>
     *
     * @param spotMeta Spot metadata source
     */
    private void buildSpotCoinMappingCache(SpotMetaResponse spotMeta) {
        if (spotMeta == null || spotMeta.getUniverse() == null) {
            return;
        }
        List<SpotMetaResponse.Token> tokens = spotMeta.getTokens();
        for (SpotMetaResponse.Universe u : spotMeta.getUniverse()) {
            String coinName = u.getName();
            int assetId = 10000 + u.getIndex();
            if (coinName != null && !coinName.isBlank()) {
                String key = coinName.toUpperCase();
                Integer existing = coinToAssetCache.putIfAbsent(key, assetId);
                if (existing == null) {
                    spotMappedCoinKeys.add(key);
                }
                if (nameToCoinCache.putIfAbsent(key, coinName) == null) {
                    spotMappedNameToCoinKeys.add(key);
                }
            }
            if (tokens != null && u.getTokens() != null && !u.getTokens().isEmpty()) {
                Integer baseTokenIndex = u.getTokens().getFirst();
                if (baseTokenIndex != null && baseTokenIndex >= 0 && baseTokenIndex < tokens.size()) {
                    Integer szDecimals = tokens.get(baseTokenIndex).getSzDecimals();
                    if (szDecimals != null) {
                        Integer existing = assetToSzDecimalsCache.putIfAbsent(assetId, szDecimals);
                        if (existing == null) {
                            spotMappedAssetIds.add(assetId);
                        }
                    }
                }
                if (u.getTokens().size() >= 2) {
                    Integer quoteTokenIndex = u.getTokens().get(1);
                    if (coinName != null && !coinName.isBlank()
                            && baseTokenIndex != null && quoteTokenIndex != null
                            && baseTokenIndex >= 0 && baseTokenIndex < tokens.size()
                            && quoteTokenIndex >= 0 && quoteTokenIndex < tokens.size()) {
                        String baseName = tokens.get(baseTokenIndex).getName();
                        String quoteName = tokens.get(quoteTokenIndex).getName();
                        if (baseName != null && quoteName != null) {
                            String pairKey = (baseName + "/" + quoteName).toUpperCase();
                            Integer existing = coinToAssetCache.putIfAbsent(pairKey, assetId);
                            if (existing == null) {
                                spotMappedCoinKeys.add(pairKey);
                            }
                            if (nameToCoinCache.putIfAbsent(pairKey, coinName) == null) {
                                spotMappedNameToCoinKeys.add(pairKey);
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Clear only spot-derived mappings from shared in-memory caches.
     * <p>
     * This method removes previously tracked spot keys and spot asset precision
     * entries while preserving non-spot mappings.
     * </p>
     */
    private void clearSpotMappingCache() {
        for (String key : spotMappedCoinKeys) {
            coinToAssetCache.remove(key);
        }
        for (Integer assetId : spotMappedAssetIds) {
            assetToSzDecimalsCache.remove(assetId);
        }
        for (String key : spotMappedNameToCoinKeys) {
            nameToCoinCache.remove(key);
        }
        spotMappedCoinKeys.clear();
        spotMappedAssetIds.clear();
        spotMappedNameToCoinKeys.clear();
    }

    /**
     * Resolve the numeric asset ID offset for a perp dex.
     * <p>
     * Default dex uses offset 0. Builder-deployed perp dexes use offset:
     * 110000 + (index - 1) * 10000, where index is the position in the
     * {@code perpDexs} response after the default dex.
     * </p>
     *
     * @param dex Perp dex name
     * @return Asset ID offset for the specified dex
     * @throws HypeError If the dex name is unknown
     */
    private int resolvePerpDexOffset(String dex) {
        if (dex == null || dex.isBlank()) {
            return 0;
        }
        Integer cachedOffset = perpDexOffsetCache.get(dex);
        if (cachedOffset != null) {
            return cachedOffset;
        }
        List<PerpDex> perpDexs = queryPerpDexs();
        for (int i = 1; i < perpDexs.size(); i++) {
            PerpDex perpDex = perpDexs.get(i);
            if (perpDex == null) {
                continue;
            }
            String name = perpDex.getName();
            if (name != null && dex.equalsIgnoreCase(name)) {
                int offset = 110000 + (i - 1) * 10000;
                perpDexOffsetCache.put(name, offset);
                return offset;
            }
        }
        throw new HypeError("Strict symbol match failed because perp dex '" + dex
                + "' is unknown. Ensure the dex exists in /info perpDexs.");
    }

    /**
     * Parse an input symbol in {@code dex:symbol} format.
     *
     * @param inputName Raw symbol input provided by caller
     * @return Parsed result when input is dex-qualified; otherwise {@code null}
     */
    private DexQualifiedSymbol parseDexQualifiedSymbol(String inputName) {
        int idx = inputName.indexOf(':');
        if (idx <= 0 || idx == inputName.length() - 1) {
            return null;
        }
        String dex = inputName.substring(0, idx).trim();
        String coin = inputName.substring(idx + 1).trim();
        if (dex.isEmpty() || coin.isEmpty()) {
            return null;
        }
        return new DexQualifiedSymbol(dex, coin);
    }


    /**
     * Internal wrapper for sending /info requests.
     * <p>
     * This method is used internally by other methods in this class to send
     * requests
     * to the /info endpoint of the Hyperliquid API.
     * </p>
     *
     * @param payload Request body object (Map or POJO)
     * @return JSON response from the API
     */
    public JsonNode postInfo(Object payload) {
        return hypeHttpClient.post("/info", payload);
    }

    /**
     * Build a request payload map with type and optional key-value pairs.
     * <p>
     * Null values are automatically skipped, simplifying optional parameter handling.
     * </p>
     *
     * @param type      Request type (e.g., "meta", "allMids")
     * @param keyValues Alternating key-value pairs (e.g., "user", address, "dex", dex)
     * @return LinkedHashMap containing the payload
     */
    private Map<String, Object> payload(String type, Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", type);
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            Object key = keyValues[i];
            Object value = keyValues[i + 1];
            if (key != null && value != null) {
                map.put(String.valueOf(key), value);
            }
        }
        return map;
    }

    /**
     * Query all mid prices (allMids), typed return, can specify perp dex name.
     *
     * @param dex Perp dex name (can be empty or null)
     * @return Coin to mid price mapping
     */
    public Map<String, String> queryAllMids(String dex) {
        JsonNode node = postInfo(payload("allMids", "dex", dex));
        return JSONUtil.convertValue(node,
                JSONUtil.typeFactory().constructMapType(Map.class, String.class, String.class));
    }

    /**
     * Query all mid prices (allMids).
     *
     * @return Coin to mid price mapping
     */
    public Map<String, String> queryAllMids() {
        return queryAllMids(null);
    }

    /**
     * Get cached allMids data with optional dex specification.
     * <p>
     * This method retrieves the allMids data from the cache, loading it from the API if not present.
     * The data is cached with a short expiration time (1 second) to ensure relatively fresh data
     * while reducing API load.
     * </p>
     *
     * @param dex Perp dex name (can be empty or null for default dex)
     * @return Coin to mid price mapping from cache
     */
    public Map<String, String> getCachedAllMids(String dex) {
        String cacheKey = buildAllMidsCacheKey(dex);
        return allMidsCache.get(cacheKey, key -> queryAllMids(dex));
    }

    /**
     * Get cached allMids data (default dex).
     * <p>
     * This method retrieves the allMids data from the cache for the default dex,
     * loading it from the API if not present. The data is cached with a short
     * expiration time (1 second) to ensure relatively fresh data while reducing API load.
     * </p>
     *
     * @return Coin to mid price mapping from cache for default dex
     */
    public Map<String, String> getCachedAllMids() {
        return getCachedAllMids(null);
    }

    /**
     * Query perp metadata (meta).
     *
     * @return Typed metadata object MetaResponse
     */
    public MetaResponse queryMeta() {
        return queryMeta(null);
    }

    /**
     * Get/refresh locally cached queryMeta(default dex).
     *
     * @return Cached MetaResponse
     */
    public MetaResponse loadMetaCache() {
        return loadMetaCache(null);
    }

    /**
     * Get/refresh locally cached queryMeta(support specifying dex).
     * <p>
     * This method retrieves metadata from the cache, loading it from the API if not
     * present.
     * It supports multiple DEX caches using keys in the format "meta:default" or
     * "meta:dexName".
     * After loading the meta data, it automatically builds the coin mapping cache.
     * </p>
     *
     * @param dex Perp dex name (null or empty string means default dex)
     * @return Cached MetaResponse
     */
    public MetaResponse loadMetaCache(String dex) {
        String cacheKey = buildMetaCacheKey(dex);
        return metaCache.get(cacheKey, key -> {
            MetaResponse meta = queryMeta(dex);
            // Calculate offset: default DEX uses 0, builder-deployed DEX uses 110000+
            int offset = (dex == null || dex.isEmpty()) ? 0 : resolvePerpDexOffset(dex);
            // Automatically build coin mapping cache after loading meta
            buildCoinMappingCache(meta, offset);
            return meta;
        });
    }

    /**
     * Manually refresh meta cache (force reload).
     *
     * @param dex Perp dex name (null or empty string means default dex)
     * @return Latest MetaResponse
     */
    public MetaResponse refreshMetaCache(String dex) {
        String cacheKey = buildMetaCacheKey(dex);
        metaCache.invalidate(cacheKey);
        // Clear coin mapping cache to force rebuild
        coinToAssetCache.clear();
        assetToSzDecimalsCache.clear();
        perpDexOffsetCache.clear();
        nameToCoinCache.clear();
        return loadMetaCache(dex);
    }

    /**
     * Manually refresh meta cache (default dex).
     *
     * @return Latest MetaResponse
     */
    public MetaResponse refreshMetaCache() {
        return refreshMetaCache(null);
    }

    /**
     * Clear all meta caches.
     */
    public void clearMetaCache() {
        metaCache.invalidateAll();
        coinToAssetCache.clear();
        assetToSzDecimalsCache.clear();
        perpDexOffsetCache.clear();
        nameToCoinCache.clear();
    }

    /**
     * Get meta cache statistics.
     *
     * @return Cache statistics object
     */
    public CacheStats getMetaCacheStats() {
        return metaCache.stats();
    }

    /**
     * Build meta cache key based on DEX name.
     * <p>
     * This helper method generates cache keys for meta data storage.
     * </p>
     *
     * @param dex Perp DEX name (can be null or empty for default DEX)
     * @return Cache key string ("meta:default" for default DEX, "meta:{dex}" for
     * named DEX)
     */
    private String buildMetaCacheKey(String dex) {
        return (dex == null || dex.isEmpty()) ? "meta:default" : "meta:" + dex;
    }

    /**
     * Build allMids cache key based on DEX name.
     * <p>
     * This helper method generates cache keys for allMids data storage.
     * </p>
     *
     * @param dex Perp DEX name (can be null or empty for default DEX)
     * @return Cache key string ("allMids:default" for default DEX, "allMids:{dex}" for
     * named DEX)
     */
    private String buildAllMidsCacheKey(String dex) {
        return (dex == null || dex.isEmpty()) ? "allMids:default" : "allMids:" + dex;
    }

    /**
     * Build coin mapping cache from MetaResponse (internal method).
     * <p>
     * This method constructs two mapping tables to optimize data retrieval:
     * </p>
     * <ul>
     * <li>coinToAssetCache: Maps coin names (uppercase) to their corresponding
     * asset IDs</li>
     * <li>assetToSzDecimalsCache: Maps asset IDs to their quantity precision
     * (szDecimals)</li>
     * </ul>
     * <p>
     * The mappings are built by iterating through the universe list in the MetaResponse
     * object.
     * For each universe element with a valid name, it creates entries in both
     * caches.
     * </p>
     * <p>
     * <strong>Important:</strong> The offset parameter must be provided to ensure
     * correct global asset IDs for builder-deployed DEX perp contracts.
     * </p>
     *
     * @param meta   MetaResponse object containing universe data
     * @param offset Asset ID offset (0 for default DEX, 110000+ for builder-deployed DEX)
     */
    private void buildCoinMappingCache(MetaResponse meta, int offset) {
        if (meta == null || meta.getUniverse() == null) {
            return;
        }
        List<MetaResponse.Universe> universe = meta.getUniverse();
        for (int localAssetId = 0; localAssetId < universe.size(); localAssetId++) {
            MetaResponse.Universe u = universe.get(localAssetId);
            if (u.getName() != null) {
                int globalAssetId = localAssetId + offset;
                String coinName = u.getName().toUpperCase();
                coinToAssetCache.put(coinName, globalAssetId);
                nameToCoinCache.put(coinName, u.getName());
                if (u.getSzDecimals() != null) {
                    assetToSzDecimalsCache.put(globalAssetId, u.getSzDecimals());
                }
            }
        }
    }

    /**
     * Get universe element from meta by coin name.
     * <p>
     * Supports both default DEX and builder-deployed DEX symbols.
     * For builder-deployed DEX symbols, use format "dex:coin" (e.g., "xyz:ABC").
     * </p>
     *
     * @param coinName Coin name (can be "COIN" for default dex or "dex:COIN" for specific dex)
     * @return Corresponding Universe element
     * @throws HypeError Thrown when name does not exist
     */
    public MetaResponse.Universe getMetaUniverse(String coinName) {
        // Get asset ID via nameToAsset (automatically handles dex prefix)
        Integer assetId = nameToAsset(coinName);

        // Determine which DEX to load based on assetId range
        String dex = null;
        int localAssetId = assetId;

        // Builder-deployed DEX (assetId >= 110000)
        if (assetId >= 110000) {
            DexQualifiedSymbol dexQualifiedSymbol = parseDexQualifiedSymbol(coinName.trim());
            if (dexQualifiedSymbol != null) {
                dex = dexQualifiedSymbol.dex();
                localAssetId = assetId - resolvePerpDexOffset(dex);
            }
        }

        List<MetaResponse.Universe> universe = loadMetaCache(dex).getUniverse();
        if (localAssetId >= 0 && localAssetId < universe.size()) {
            return universe.get(localAssetId);
        }
        throw new HypeError("Unknown currency name:" + coinName);
    }

    /**
     * Quickly get szDecimals (quantity precision) by coin name.
     * <p>
     * Optimization: Query from assetToSzDecimalsCache cache first to avoid getting
     * complete Universe object every time.
     * This method is mainly used for order formatting scenarios
     * (formatOrderSize/formatOrderPrice).
     * </p>
     *
     * @param coinName Coin name
     * @return szDecimals quantity precision
     * @throws HypeError Thrown when name does not exist or precision is not defined
     *                   for the coin
     */
    public Integer getSzDecimals(String coinName) {
        // Get asset ID via nameToAsset (automatically uses cache)
        Integer assetId = nameToAsset(coinName);
        // Prefer querying from the precision cache first
        Integer szDecimals = assetToSzDecimalsCache.get(assetId);
        if (szDecimals != null) {
            return szDecimals;
        }

        // Builder-deployed DEX perp contracts (assetId >= 110000)
        if (assetId >= 110000) {
            DexQualifiedSymbol dexQualifiedSymbol = parseDexQualifiedSymbol(coinName.trim());
            if (dexQualifiedSymbol == null) {
                throw new HypeError("Builder-deployed DEX symbol must be in 'dex:coin' format, got: " + coinName);
            }
            String dex = dexQualifiedSymbol.dex();
            int offset = resolvePerpDexOffset(dex);
            int localAssetId = assetId - offset;
            MetaResponse meta = loadMetaCache(dex);
            if (meta != null && meta.getUniverse() != null && localAssetId >= 0 && localAssetId < meta.getUniverse().size()) {
                MetaResponse.Universe u = meta.getUniverse().get(localAssetId);
                szDecimals = u.getSzDecimals();
                if (szDecimals != null) {
                    assetToSzDecimalsCache.put(assetId, szDecimals);
                    return szDecimals;
                }
            }
            throw new HypeError("szDecimals not defined for builder-deployed DEX coin: " + coinName);
        }

        // Spot assets (10000 <= assetId < 110000)
        if (assetId >= 10000) {
            // Only build spot mapping cache if not already built
            if (spotMappedCoinKeys.isEmpty()) {
                buildSpotCoinMappingCache(loadSpotMetaCache());
            }
            szDecimals = assetToSzDecimalsCache.get(assetId);
            if (szDecimals != null) {
                return szDecimals;
            }
            throw new HypeError("szDecimals not defined for spot coin: " + coinName);
        }
        // Cache miss; load from queryMeta(default DEX perp contracts, assetId < 10000)
        MetaResponse.Universe universe = getMetaUniverse(coinName);
        szDecimals = universe.getSzDecimals();

        if (szDecimals == null) {
            throw new HypeError("szDecimals not defined for coin: " + coinName);
        }
        // Update cache
        assetToSzDecimalsCache.put(assetId, szDecimals);
        return szDecimals;
    }

    /**
     * Query perp metadata (can specify dex).
     *
     * @param dex Perp dex name (can be empty)
     * @return Typed metadata object MetaResponse
     */
    public MetaResponse queryMeta(String dex) {
        return JSONUtil.convertValue(postInfo(payload("meta", "dex", dex)), MetaResponse.class);
    }

    /**
     * Retrieves perpetual asset-related information from the Hyperliquid API
     * (metaAndAssetCtxs), including pricing, current funding rates and open
     * contracts context for perpetual markets.
     *
     * @return Typed model MetaAndAssetCtxsResponse
     */
    public MetaAndAssetCtxsResponse queryMetaAndAssetCtxs() {
        return JSONUtil.convertValue(postInfo(payload("metaAndAssetCtxs")), MetaAndAssetCtxsResponse.class);
    }

    /**
     * Query spot metadata (spotMeta).
     *
     * @return Typed model SpotMetaResponse
     */
    public SpotMetaResponse querySpotMeta() {
        return JSONUtil.convertValue(postInfo(payload("spotMeta")), SpotMetaResponse.class);
    }

    /**
     * Get/refresh locally cached spotMeta.
     *
     * @return Cached SpotMetaResponse
     */
    public SpotMetaResponse loadSpotMetaCache() {
        return spotMetaCache.get("spotMeta", key -> querySpotMeta());
    }

    /**
     * Manually refresh spotMeta cache (force reload).
     *
     * @return Latest SpotMetaResponse
     */
    public SpotMetaResponse refreshSpotMetaCache() {
        clearSpotMappingCache();
        spotMetaCache.invalidate("spotMeta");
        SpotMetaResponse spotMeta = loadSpotMetaCache();
        buildSpotCoinMappingCache(spotMeta);
        return spotMeta;
    }

    /**
     * Clear all spotMeta caches.
     */
    public void clearSpotMetaCache() {
        clearSpotMappingCache();
        spotMetaCache.invalidateAll();
    }

    /**
     * Get spotMeta cache statistics.
     *
     * @return Cache statistics object
     */
    public CacheStats getSpotMetaCacheStats() {
        return spotMetaCache.stats();
    }

    /**
     * Warm up cache (call at application startup to preload commonly used data).
     * <p>
     * Preload:
     * 1. Default dex meta
     * 2. spotMeta
     * 3. Coin mapping table
     * </p>
     */
    public void warmUpCache() {
        loadMetaCache();
        // Preload default meta
        buildSpotCoinMappingCache(loadSpotMetaCache());
        // Preload spotMeta
    }

    /**
     * Warm up cache (support specifying dex list).
     * <p>
     * Always loads default DEX meta first (contains BTC, ETH, etc.),
     * then loads any additional builder-deployed DEX meta.
     * </p>
     *
     * @param dexList List of dex names to preload (null or empty list means only
     *                load default dex)
     */
    public void warmUpCache(List<String> dexList) {
        // 1. Always load default DEX first (contains BTC, ETH, etc.)
        loadMetaCache();

        // 2. Load additional builder-deployed DEX if specified
        if (dexList != null && !dexList.isEmpty()) {
            for (String dex : dexList) {
                loadMetaCache(dex);
            }
        }

        // 3. Preload spotMeta and coin mapping
        buildSpotCoinMappingCache(loadSpotMetaCache());
    }

    /**
     * Query spot metadata and asset context (spotMetaAndAssetCtxs).
     *
     * @return Typed model SpotMetaAndAssetCtxsResponse
     */
    public SpotMetaAndAssetCtxsResponse querySpotMetaAndAssetCtxs() {
        return JSONUtil.convertValue(postInfo(payload("spotMetaAndAssetCtxs")), SpotMetaAndAssetCtxsResponse.class);
    }

    /**
     * L2 order book snapshot.
     * Optional aggregation parameters for controlling significant digits and
     * mantissa (mantissa can only be set to 1/2/5 when nSigFigs is 5).
     *
     * @param coin     Coin name
     * @param nSigFigs Aggregate to specified significant digits (optional: 2, 3, 4,
     *                 5 or null)
     * @param mantissa Mantissa aggregation (only allowed when nSigFigs=5, values
     *                 1/2/5)
     * @return Typed model L2BookResponse
     */
    public L2BookResponse queryL2Book(String coin, Integer nSigFigs, Integer mantissa) {
        return JSONUtil.convertValue(postInfo(payload("l2Book", "coin", coin, "nSigFigs", nSigFigs, "mantissa", mantissa)), L2BookResponse.class);
    }

    /**
     * Retrieves an L2 order book snapshot for a specified coin with default full precision.
     * <p>
     * This is a convenience method that calls {@link #queryL2Book(String, Integer, Integer)}
     * without any aggregation parameters, effectively requesting the full precision Level 2 order book.
     * </p>
     *
     * @param coin The name of the cryptocurrency for which to retrieve the order book (e.g., "BTC").
     * @return An {@link L2BookResponse} object representing the Level 2 order book snapshot with full precision.
     */
    public L2BookResponse queryL2Book(String coin) {
        return queryL2Book(coin, null, null);
    }

    /**
     * Retrieves a snapshot of candlestick data for a specified coin and time range.
     * <p>
     * This method fetches historical candlestick data, which is useful for technical analysis.
     * Only the most recent 5000 candles are available from the API.
     * Supported intervals include: "1m", "3m", "5m", "15m", "30m", "1h", "2h", "4h", "8h",
     * "12h", "1d", "3d", "1w", "1M".
     * </p>
     * <p>
     * The method performs parameter validation to ensure that the coin name, interval,
     * start time, and end time are valid. It then constructs a request payload and
     * sends it to the /info endpoint, returning a list of {@link Candle} objects.
     * </p>
     *
     * @param coin      The name of the cryptocurrency (e.g., "BTC") or an internal identifier (e.g., "@107").
     * @param interval  The desired candlestick interval (e.g., {@link CandleInterval#MINUTE_1}).
     * @param startTime The start time of the period in milliseconds (inclusive).
     * @param endTime   The end time of the period in milliseconds (inclusive).
     * @return A {@link List} of {@link Candle} objects representing the candlestick data.
     * @throws HypeError If any of the input parameters are invalid (e.g., null coin name, invalid time range).
     */
    public List<Candle> queryCandleSnapshot(String coin, CandleInterval interval, Long startTime, Long endTime) {
        // Parameter validation
        if (coin == null || coin.trim().isEmpty()) {
            throw new HypeError("Coin name cannot be null or empty");
        }
        if (interval == null) {
            throw new HypeError("Interval cannot be null");
        }
        if (startTime == null || startTime < 0) {
            throw new HypeError("Invalid start time: " + startTime);
        }
        if (endTime == null || endTime < 0) {
            throw new HypeError("Invalid end time: " + endTime);
        }
        if (endTime < startTime) {
            throw new HypeError("End time cannot be earlier than start time");
        }

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("coin", coin);
        req.put("interval", interval.getCode());
        req.put("startTime", startTime);
        req.put("endTime", endTime);
        return JSONUtil.toList(postInfo(payload("candleSnapshot", "req", req)), Candle.class);
    }

    /**
     * Get the most recent completed candlestick.
     * <p>
     * Query the time range of the last 2 periods to ensure at least the previous
     * completed candlestick is obtained.
     * If the current candlestick is not yet completed, return the previous one; if
     * the current candlestick is completed, return the current one.
     * </p>
     *
     * @param coin     Coin name
     * @param interval Interval enum
     * @return The most recent completed candlestick; returns null if no data
     */
    public Candle queryCandleSnapshotLatest(String coin, CandleInterval interval) {
        long endTime = System.currentTimeMillis();
        long startTime = endTime - (interval.toMillis() * 2);
        List<Candle> candles = queryCandleSnapshot(coin, interval, startTime, endTime);
        return !candles.isEmpty() ? candles.getLast() : null;
    }

    /**
     * Get recent candlestick list by quantity.
     * <p>
     * Additional buffer time (count + 2 periods) is added during query to ensure
     * sufficient data is obtained before truncation.
     * Note: Hyperliquid API only provides the latest 5000 candlesticks.
     * </p>
     *
     * @param coin     Coin name
     * @param interval Interval enum
     * @param count    Required quantity (>0, recommended ≤5000)
     * @return Recent candlestick list (in ascending time order, last one is the
     * newest)
     * @throws HypeError Thrown when count is less than or equal to 0, or greater
     *                   than 5000
     */
    public List<Candle> queryCandleSnapshotByCount(String coin, CandleInterval interval, int count) {
        if (count <= 0) {
            throw new HypeError("count must be greater than 0");
        }
        if (count > 5000) {
            throw new HypeError("count cannot exceed 5000 (API limit)");
        }
        long endTime = System.currentTimeMillis();
        long startTime = endTime - (interval.toMillis() * (count + 2));
        List<Candle> candles = queryCandleSnapshot(coin, interval, startTime, endTime);
        // Truncate to requested count if necessary
        if (candles.size() > count) {
            return candles.subList(candles.size() - count, candles.size());
        }
        return candles;
    }

    /**
     * Get candlestick data for the last N days.
     * <p>
     * Calculate the time range based on the specified period and number of days,
     * and query all candlesticks within that time period.
     * For example: Querying 1-hour candlesticks for the last 7 days will return
     * approximately 168 candlesticks.
     * </p>
     *
     * @param coin     Coin name
     * @param interval Interval enum
     * @param days     Number of days (>0, recommended ≤30)
     * @return Candlestick list (in ascending time order)
     * @throws HypeError Thrown when days {@code <= 0}
     */
    public List<Candle> queryCandleSnapshotByDays(String coin, CandleInterval interval, int days) {
        if (days <= 0) {
            throw new HypeError("days must be greater than 0");
        }
        long endTime = System.currentTimeMillis();
        long startTime = endTime - (days * 24L * 60 * 60 * 1000);
        return queryCandleSnapshot(coin, interval, startTime, endTime);
    }

    /**
     * Get all candlestick data for a specified date (UTC timezone).
     * <p>
     * Query all candlesticks between the specified date 00:00:00 and 23:59:59.
     * </p>
     * <p>
     * NOTE: Time is based on UTC timezone. If you need to use a different timezone,
     * you should convert the year/month/day parameters accordingly before calling
     * this method.
     * </p>
     *
     * @param coin     Coin name
     * @param interval Interval enum
     * @param year     Year (e.g., 2024)
     * @param month    Month (1-12)
     * @param day      Day (1-31)
     * @return Candlestick list (in ascending time order)
     * @throws HypeError Thrown when date parameters are invalid
     */
    public List<Candle> queryCandleSnapshotByDate(String coin, CandleInterval interval, int year, int month, int day) {
        if (year < 2000 || year > 2100) {
            throw new HypeError("Invalid year: " + year);
        }
        if (month < 1 || month > 12) {
            throw new HypeError("Invalid month: " + month);
        }
        if (day < 1 || day > 31) {
            throw new HypeError("Invalid day: " + day);
        }

        // Construct start and end times in the UTC timezone
        long startTime = java.time.LocalDate.of(year, month, day)
                .atStartOfDay(java.time.ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli();

        long endTime = java.time.LocalDate.of(year, month, day)
                .atTime(23, 59, 59, 999_999_999)
                .toInstant(java.time.ZoneOffset.UTC)
                .toEpochMilli();

        return queryCandleSnapshot(coin, interval, startTime, endTime);
    }

    /**
     * Get the current candlestick being generated (incomplete candlestick).
     * <p>
     * Query candlestick data for the current period, which may not yet be completed
     * (still being updated in real-time).
     * For example: If it's a 1-hour candlestick and the current time is 14:35, it
     * returns the 14:00-15:00 candlestick that is currently being generated.
     * </p>
     *
     * @param coin     Coin name
     * @param interval Interval enum
     * @return The current candlestick being generated; returns null if no data
     */
    public Candle queryCandleSnapshotCurrent(String coin, CandleInterval interval) {
        long endTime = System.currentTimeMillis();
        long startTime = endTime - (interval.toMillis() * 2);
        List<Candle> candles = queryCandleSnapshot(coin, interval, startTime, endTime);
        return !candles.isEmpty() ? candles.getLast() : null;
    }

    /**
     * Query user's unfilled orders (default perp dex).
     *
     * @param address User address
     * @return Unfilled order list
     */
    public List<OpenOrder> queryOpenOrders(String address) {
        return queryOpenOrders(address, null);
    }

    /**
     * Query user's unfilled orders (can specify perp dex).
     *
     * @param address User address
     * @param dex     Perp dex name (can be empty)
     * @return Unfilled order list
     */
    public List<OpenOrder> queryOpenOrders(String address, String dex) {
        return JSONUtil.toList(postInfo(payload("openOrders", "user", address, "dex", dex)), OpenOrder.class);
    }

    /**
     * Query user fills (by time range).
     * <p>
     * Returns up to 2000 entries; only the latest 10000 entries are available.
     * </p>
     *
     * @param address         User address
     * @param startTime       Start milliseconds
     * @param endTime         End milliseconds (optional, pass null to omit)
     * @param aggregateByTime Whether to aggregate by time (optional, pass null to omit)
     * @return Fill list
     */
    public List<UserFill> queryUserFillsByTime(String address, Long startTime, Long endTime, Boolean aggregateByTime) {
        return JSONUtil.toList(postInfo(payload("userFillsByTime", "user", address, "startTime", startTime, "endTime", endTime, "aggregateByTime", aggregateByTime)), UserFill.class);
    }

    /**
     * Query user fills by time range (convenience overload without endTime and aggregateByTime).
     */
    public List<UserFill> queryUserFillsByTime(String address, Long startTime) {
        return queryUserFillsByTime(address, startTime, null, null);
    }

    /**
     * Query user fills by time range (convenience overload without aggregateByTime).
     */
    public List<UserFill> queryUserFillsByTime(String address, Long startTime, Long endTime) {
        return queryUserFillsByTime(address, startTime, endTime, null);
    }

    /**
     * Query user fills by time range (convenience overload without endTime).
     */
    public List<UserFill> queryUserFillsByTime(String address, Long startTime, Boolean aggregateByTime) {
        return queryUserFillsByTime(address, startTime, null, aggregateByTime);
    }

    /**
     * Query user fees (rebates/commissions).
     *
     * @param address User address
     * @return JSON response
     */
    public UserFeesResponse queryUserFees(String address) {
        return JSONUtil.convertValue(postInfo(payload("userFees", "user", address)), UserFeesResponse.class);
    }

    /**
     * Query funding rate history (by coin name).
     *
     * @param coin    Coin name (e.g., "BTC")
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return {@code List<FundingHistory>} response
     */
    public List<FundingHistory> queryFundingHistory(String coin, long startMs, long endMs) {
        return queryFundingHistory(coin, startMs, Long.valueOf(endMs));
    }

    /**
     * Query funding rate history (by coin name) with optional end time.
     *
     * @param coin    Coin name (e.g., "BTC")
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds (optional, can be null)
     * @return {@code List<FundingHistory>} response
     */
    public List<FundingHistory> queryFundingHistory(String coin, long startMs, Long endMs) {
        return JSONUtil.toList(postInfo(payload("fundingHistory", "coin", coin, "startTime", startMs, "endTime", endMs)), FundingHistory.class);
    }

    /**
     * Query user funding rate history with optional end time.
     * <p>
     * This is a convenience method that calls
     * {@link #queryUserFundingHistory(String, long, Long)} with a null value
     * for endMs, allowing the API to use its default end time.
     * </p>
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds (optional, can be null)
     * @return JSON response
     */
    /**
     * Query user funding rate history.
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds (optional, can be null)
     * @return List of funding history entries
     */
    public List<UserFundingEntry> queryUserFundingHistory(String address, long startMs, Long endMs) {
        return JSONUtil.toList(postInfo(payload("userFunding", "user", address, "startTime", startMs, "endTime", endMs)),
                UserFundingEntry.class);
    }


    /**
     * User non-funding ledger updates (excluding funding).
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return List of ledger update entries
     */
    public List<LedgerUpdate> queryUserNonFundingLedgerUpdates(String address, long startMs, long endMs) {
        return queryUserNonFundingLedgerUpdates(address, startMs, Long.valueOf(endMs));
    }

    /**
     * User non-funding ledger updates (excluding funding) with optional end time.
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds (optional, can be null)
     * @return List of ledger update entries
     */
    public List<LedgerUpdate> queryUserNonFundingLedgerUpdates(String address, long startMs, Long endMs) {
        return JSONUtil.toList(postInfo(payload("userNonFundingLedgerUpdates", "user", address, "startTime", startMs, "endTime", endMs)),
                LedgerUpdate.class);
    }


    /**
     * Retrieve a user's historical orders
     * Returns at most 2000 most recent historical orders
     *
     * @param address User address
     * @return List of HistoricalOrder
     */
    public List<HistoricalOrder> queryHistoricalOrders(String address) {
        return JSONUtil.toList(postInfo(payload("historicalOrders", "user", address)), HistoricalOrder.class);
    }

    /**
     * User TWAP slice fill query.
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return List of TWAP slice fills
     */
    public List<TwapSliceFill> queryUserTwapSliceFills(String address, long startMs, long endMs) {
        return JSONUtil.toList(postInfo(payload("userTwapSliceFills", "user", address, "startTime", startMs, "endTime", endMs)),
                TwapSliceFill.class);
    }

    /**
     * User TWAP slice fill query (latest records, server default window).
     *
     * @param address User address
     * @return List of TWAP slice fills
     */
    public List<TwapSliceFill> queryUserTwapSliceFills(String address) {
        return JSONUtil.toList(postInfo(payload("userTwapSliceFills", "user", address)), TwapSliceFill.class);
    }

    /**
     * User TWAP history: every TWAP order the user has ever placed, each with
     * its current status (finished/activated/terminated/waitingForTrigger/
     * stopped/error) and cumulative execution (executedSz/executedNtl). Unlike
     * {@link #queryUserTwapSliceFills(String)}, this is keyed by {@code twapId} directly
     * rather than a fill time window — the entry point for both live status
     * checks and crash-recovery reconciliation of a TWAP order.
     *
     * @param address User address
     * @return List of TWAP history entries (filter by twapId yourself)
     */
    public List<TwapHistoryEntry> queryTwapHistory(String address) {
        return JSONUtil.toList(postInfo(payload("twapHistory", "user", address)), TwapHistoryEntry.class);
    }

    /**
     * Frontend additional information unfilled orders (frontendOpenOrders).
     *
     * @param address User address
     * @param dex     Perp dex name (can be empty)
     * @return Frontend unfilled order list
     */
    public List<FrontendOpenOrder> queryFrontendOpenOrders(String address, String dex) {
        return JSONUtil.toList(postInfo(payload("frontendOpenOrders", "user", address, "dex", dex)), FrontendOpenOrder.class);
    }

    /**
     * Frontend additional information unfilled orders (default perp dex).
     *
     * @param address User address
     * @return Frontend unfilled order list
     */
    public List<FrontendOpenOrder> queryFrontendOpenOrders(String address) {
        return queryFrontendOpenOrders(address, null);
    }

    /**
     * User recent fills (up to 2000 entries).
     *
     * @param address         User address
     * @param aggregateByTime Whether to aggregate by time (optional, pass null to omit)
     * @return Fill list
     */
    public List<UserFill> queryUserFills(String address, Boolean aggregateByTime) {
        return JSONUtil.toList(postInfo(payload("userFills", "user", address, "aggregateByTime", aggregateByTime)), UserFill.class);
    }

    /**
     * User recent fills without time aggregation (convenience overload).
     */
    public List<UserFill> queryUserFills(String address) {
        return queryUserFills(address, null);
    }

    /**
     * Query all perpetual dexs (perpDexs).
     *
     * @return List of PerpDex descriptors (extension fields preserved)
     */
    public List<PerpDex> queryPerpDexs() {
        return JSONUtil.toList(postInfo(payload("perpDexs")), PerpDex.class);
    }

    /**
     * Perpetual clearinghouse state (user account summary).
     *
     * @param address User address
     * @param dex     Optional perp dex name
     * @return Typed model ClearinghouseStateResponse
     */
    public ClearinghouseStateResponse queryClearinghouseState(String address, String dex) {
        // Note: Only include dex when it's non-empty (API behavior)
        return JSONUtil.convertValue(postInfo(payload("clearinghouseState", "user", address, "dex", dex != null && !dex.isEmpty() ? dex : null)), ClearinghouseStateResponse.class);
    }

    /**
     * Perpetual clearinghouse state (default perp dex).
     *
     * @param address User address
     * @return Typed model ClearinghouseStateResponse
     */
    public ClearinghouseStateResponse queryClearinghouseState(String address) {
        return queryClearinghouseState(address, null);
    }


    /**
     * Get user's token balances (spot clearinghouse state).
     *
     * @param user User address
     * @return Typed model SpotClearinghouseStateResponse
     */
    public SpotClearinghouseStateResponse querySpotClearinghouseState(String user) {
        return JSONUtil.convertValue(postInfo(payload("spotClearinghouseState", "user", user)), SpotClearinghouseStateResponse.class);
    }

    /**
     * Query Vault details.
     *
     * @param vaultAddress Vault address
     * @param user         User address (optional)
     * @return Typed model VaultDetailsResponse
     */
    public VaultDetailsResponse queryVaultDetails(String vaultAddress, String user) {
        return JSONUtil.convertValue(postInfo(payload("vaultDetails", "vaultAddress", vaultAddress, "user", user)),
                VaultDetailsResponse.class);
    }

    /**
     * Find vault details without forcing callers to handle a nullable result.
     * <p>
     * Hyperliquid answers absent vaults with an empty/null info body rather than an
     * HTTP error, so an explicit {@link java.util.Optional} query makes the contract clear.
     * </p>
     *
     * @param vaultAddress Vault address
     * @param user         User address (optional)
     * @return vault details when present
     * @throws HypeError if vaultAddress is null or empty
     */
    public java.util.Optional<VaultDetailsResponse> findVaultDetails(String vaultAddress, String user) {
        if (vaultAddress == null || vaultAddress.isBlank()) {
            throw new HypeError("Vault address cannot be null or empty.");
        }
        return java.util.Optional.ofNullable(queryVaultDetails(vaultAddress, user));
    }

    /**
     * Find the latest completed candle without returning null.
     *
     * @param coin     Coin name or internal identifier
     * @param interval Candle interval
     * @return latest candle when available
     */
    public java.util.Optional<Candle> findLatestCandle(String coin, CandleInterval interval) {
        return java.util.Optional.ofNullable(queryCandleSnapshotLatest(coin, interval));
    }

    /**
     * Spot Deploy Auction status.
     *
     * @param address User address
     * @return Typed model SpotDeployStateResponse
     */
    public SpotDeployStateResponse querySpotDeployState(String address) {
        return JSONUtil.convertValue(postInfo(payload("spotDeployState", "user", address)), SpotDeployStateResponse.class);
    }

    /**
     * User portfolio.
     *
     * @param address User address
     * @return List of portfolio entries
     */
    public List<PortfolioEntry> queryPortfolio(String address) {
        return JSONUtil.toList(postInfo(payload("portfolio", "user", address)), PortfolioEntry.class);
    }

    /**
     * User position fee rate and level (userRole).
     *
     * @param address User address
     * @return Typed model UserRoleResponse
     */
    public UserRoleResponse queryUserRole(String address) {
        return JSONUtil.convertValue(postInfo(payload("userRole", "user", address)), UserRoleResponse.class);
    }

    /**
     * User rate limit (userRateLimit).
     *
     * @param address User address
     * @return Typed model UserRateLimitResponse
     */
    public UserRateLimitResponse queryUserRateLimit(String address) {
        return JSONUtil.convertValue(postInfo(payload("userRateLimit", "user", address)), UserRateLimitResponse.class);
    }

    /**
     * PlaceOrderResponse status query (by OID).
     *
     * @param address User address
     * @param oid     PlaceOrderResponse OID
     * @return Typed model OrderStatusResponse
     */
    public OrderStatusResponse queryOrderStatus(String address, Long oid) {
        return JSONUtil.convertValue(postInfo(payload("orderStatus", "user", address, "oid", oid)), OrderStatusResponse.class);
    }

    /**
     * PlaceOrderResponse status query by client order ID (Cloid).
     *
     * @param address User address
     * @param cloid   Client order ID
     * @return Typed model OrderStatusResponse
     */
    public OrderStatusResponse queryOrderStatusByCloid(String address, Cloid cloid) {
        if (cloid == null) {
            throw new HypeError("cloid cannot be null");
        }
        return JSONUtil.convertValue(postInfo(payload("orderStatus", "user", address, "oid", cloid.getRaw())), OrderStatusResponse.class);
    }

    /**
     * PlaceOrderResponse status query by client order ID string.
     *
     * @param address User address
     * @param cloid   Client order ID string
     * @return Typed model OrderStatusResponse
     * @throws HypeError If cloid format is invalid
     */
    public OrderStatusResponse queryOrderStatusByCloid(String address, String cloid) {
        return queryOrderStatusByCloid(address, Cloid.fromStr(cloid));
    }

    /**
     * Query a user's referral state.
     *
     * @param address User address
     * @return Referral state
     */
    public ReferralStateResponse queryReferral(String address) {
        return JSONUtil.convertValue(postInfo(payload("referral", "user", address)), ReferralStateResponse.class);
    }

    /**
     * Query a user's sub-accounts.
     *
     * @param address User address
     * @return List of sub-accounts
     */
    public List<SubAccount> querySubAccounts(String address) {
        return JSONUtil.toList(postInfo(payload("subAccounts", "user", address)), SubAccount.class);
    }

    /**
     * Query the authorized signers of a multi-signature user.
     *
     * @param address Multi-signature user address
     * @return List of signer addresses
     */
    public List<String> queryUserToMultiSigSigners(String address) {
        return JSONUtil.toList(postInfo(payload("userToMultiSigSigners", "user", address)), String.class);
    }

    /**
     * Query the perpetual deploy auction status.
     *
     * @return Deploy auction status
     */
    public DeployAuctionStatusResponse queryPerpDeployAuctionStatus() {
        return JSONUtil.convertValue(postInfo(payload("perpDeployAuctionStatus")), DeployAuctionStatusResponse.class);
    }

    /**
     * Get Perp market status (perpDexStatus).
     *
     * @param dex Perp dex name; empty string represents the first perp dex
     * @return Typed model PerpDexStatusResponse
     */
    public PerpDexStatusResponse queryPerpDexStatus(String dex) {
        return JSONUtil.convertValue(postInfo(payload("perpDexStatus", "dex", dex == null ? "" : dex)),
                PerpDexStatusResponse.class);
    }


    /**
     * Query a user's abstraction state
     *
     * @param user User address
     * @return User abstraction state ("unifiedAccount" | "portfolioMargin" | "disabled" | "default" | "dexAbstraction")
     **/
    public String queryUserAbstraction(String user) {
        return postInfo(payload("userAbstraction", "user", user)).asString();
    }

    /**
     * Query a user's borrow/lend state (borrowLendUserState).
     *
     * @param user User address
     * @return Per-token borrow/supply state with account health
     */
    public BorrowLendUserStateResponse queryBorrowLendUserState(String user) {
        return JSONUtil.convertValue(postInfo(payload("borrowLendUserState", "user", user)),
                BorrowLendUserStateResponse.class);
    }

    /**
     * Query the borrow/lend reserve state of a single token (borrowLendReserveState).
     *
     * @param token Token index
     * @return Reserve state of the token
     */
    public BorrowLendReserveStateResponse queryBorrowLendReserveState(int token) {
        return JSONUtil.convertValue(postInfo(payload("borrowLendReserveState", "token", token)),
                BorrowLendReserveStateResponse.class);
    }

    /**
     * Query the borrow/lend reserve state of all tokens (allBorrowLendReserveStates).
     *
     * @return Per-token reserve states
     */
    public List<BorrowLendReserveStateEntry> queryAllBorrowLendReserveStates() {
        return JSONUtil.toList(postInfo(payload("allBorrowLendReserveStates")), BorrowLendReserveStateEntry.class);
    }

    /**
     * User vault equities.
     *
     * @param address User address
     * @return List of vault equity entries
     */
    public List<VaultEquity> queryUserVaultEquities(String address) {
        return JSONUtil.toList(postInfo(payload("userVaultEquities", "user", address)), VaultEquity.class);
    }


    /**
     * Subscribe to WebSocket (type-safe version, using Subscription entity class).
     * <p>
     * Recommended to use this method, provides compile-time type checking and
     * better code readability.
     * </p>
     * <p>
     * NOTE: This method will throw an exception if WebSocket functionality is
     * disabled
     * via the skipWs flag during initialization.
     * </p>
     *
     * @param subscription Subscription object (Subscription entity class)
     * @param callback     Message callback
     * @throws HypeError Thrown when WebSocket functionality is disabled
     *                   (skipWs=true)
     */
    public void subscribe(Subscription subscription, WebsocketManager.MessageCallback callback) {
        requireWs();
        remapCoinInSubscription(subscription);
        wsManager.subscribe(subscription, callback);
    }

    /**
     * Subscribe to WebSocket (type-safe) and return an ActiveSubscription for targeted unsubscribe.
     * <p>
     * Equivalent to {@link #subscribe(Subscription, WebsocketManager.MessageCallback)} but returns
     * an {@link ActiveSubscription} so you can cancel this subscription by id
     * without removing other callbacks for the same channel.
     * </p>
     *
     * @param subscription Subscription object (typed model)
     * @param callback     Message callback
     * @return ActiveSubscription carrying the server subscription payload and a unique local id
     * @throws HypeError When WebSocket is disabled ({@code skipWs=true})
     */
    public ActiveSubscription subscribeWithHandle(Subscription subscription, WebsocketManager.MessageCallback callback) {
        requireWs();
        remapCoinInSubscription(subscription);
        return wsManager.subscribeWithHandle(subscription, callback);
    }


    /**
     * Subscribe to WebSocket using a raw JSON subscription object and return an unsubscribe handle.
     *
     * @param subscription Subscription JSON (must include {@code type}, and {@code coin} or {@code user} as required)
     * @param callback     Message callback
     * @return ActiveSubscription for {@link WebsocketManager#unsubscribe(ActiveSubscription)} or {@link #unsubscribe(long)}
     * @throws HypeError When WebSocket is disabled ({@code skipWs=true})
     */
    public ActiveSubscription subscribeWithHandle(JsonNode subscription, WebsocketManager.MessageCallback callback) {
        requireWs();
        remapCoinInSubscription(subscription);
        return wsManager.subscribeWithHandle(subscription, callback);
    }

    /**
     * Subscribe with a typed callback for the {@code data} field of each message.
     * <p>
     * This is a convenience wrapper over {@link #subscribeWithHandle(Subscription, WebsocketManager.MessageCallback)}
     * that extracts {@code data} and converts it to the requested type. It is not
     * suitable for compressed payloads ({@code fastAssetCtxs}, {@code l2} diffs,
     * {@code pac}, {@code sac}); use {@link io.github.hyperliquid.sdk.websocket.WsCompression}
     * for those.
     * </p>
     *
     * @param subscription Subscription object
     * @param type         Target payload type
     * @param callback     Typed callback
     * @param <T>          Target payload type
     * @return ActiveSubscription for targeted unsubscribe
     * @throws HypeError When WebSocket is disabled ({@code skipWs=true})
     */
    public <T> ActiveSubscription subscribeTyped(Subscription subscription, Class<T> type, Consumer<T> callback) {
        if (type == null) {
            throw new HypeError("Payload type cannot be null.");
        }
        if (callback == null) {
            throw new HypeError("Callback cannot be null.");
        }
        return subscribeWithHandle(subscription, msg -> {
            JsonNode data = msg.get("data");
            if (data == null || data.isNull()) {
                return;
            }
            callback.accept(JSONUtil.convertValue(data, type));
        });
    }

    /**
     * Generic-type variant of {@link #subscribeTyped(Subscription, Class, Consumer)}.
     *
     * @param subscription Subscription object
     * @param type         Target payload type reference
     * @param callback     Typed callback
     * @param <T>          Target payload type
     * @return ActiveSubscription for targeted unsubscribe
     * @throws HypeError When WebSocket is disabled ({@code skipWs=true})
     */
    public <T> ActiveSubscription subscribeTyped(Subscription subscription, TypeReference<T> type, Consumer<T> callback) {
        if (type == null) {
            throw new HypeError("Payload type cannot be null.");
        }
        if (callback == null) {
            throw new HypeError("Callback cannot be null.");
        }
        return subscribeWithHandle(subscription, msg -> {
            JsonNode data = msg.get("data");
            if (data == null || data.isNull()) {
                return;
            }
            callback.accept(JSONUtil.convertValue(data, type));
        });
    }

    /**
     * Get WebSocket subscriptions.
     * <p>
     * NOTE: This method will throw an exception if WebSocket functionality is
     * disabled
     * via the skipWs flag during initialization.
     * </p>
     *
     * @throws HypeError Thrown when WebSocket functionality is disabled
     *                   (skipWs=true)
     */
    public Map<String, ActiveSubscription> getSubscriptions() {
        requireWs();
        return wsManager.getSubscriptions();
    }

    /**
     * Unsubscribe (type-safe version, using Subscription entity class).
     *
     * @param subscription Subscription object (Subscription entity class)
     */
    public void unsubscribe(Subscription subscription) {
        if (isWsDisabled()) return;
        remapCoinInSubscription(subscription);
        wsManager.unsubscribe(subscription);
    }


    /**
     * Unsubscribe a single callback registration using the ActiveSubscription returned from
     * {@link #subscribeWithHandle(Subscription, WebsocketManager.MessageCallback)}.
     *
     * @param activeSub Non-null ActiveSubscription from a prior {@code subscribeWithHandle} call
     * @return {@code true} if a subscription entry was removed; {@code false} if WebSocket is disabled or not found
     */
    public boolean unsubscribe(ActiveSubscription activeSub) {
        if (isWsDisabled()) return false;
        return wsManager.unsubscribe(activeSub);
    }

    /**
     * Unsubscribe by the numeric id from {@link ActiveSubscription#getSubscriptionId()}.
     *
     * @param subscriptionId Positive id assigned when the subscription was registered
     * @return {@code true} if an entry was removed; {@code false} if not found, id invalid, or WebSocket disabled
     */
    public boolean unsubscribe(long subscriptionId) {
        if (isWsDisabled()) return false;
        return wsManager.unsubscribe(subscriptionId);
    }

    /**
     * Remap coin in subscription to canonical form.
     * <p>
     * Looks up coin in nameToCoinCache and throws if not found.
     * Mutates the Subscription object directly via setCoin.
     * </p>
     *
     * @param subscription Subscription object
     * @throws HypeError If coin is not found in nameToCoinCache
     */
    private void remapCoinInSubscription(Subscription subscription) {
        String coin = null;
        if (subscription instanceof TradesSubscription) coin = ((TradesSubscription) subscription).getCoin();
        else if (subscription instanceof L2BookSubscription) coin = ((L2BookSubscription) subscription).getCoin();
        else if (subscription instanceof BboSubscription) coin = ((BboSubscription) subscription).getCoin();
        else if (subscription instanceof CandleSubscription) coin = ((CandleSubscription) subscription).getCoin();
        else if (subscription instanceof L2Subscription) coin = ((L2Subscription) subscription).getCoin();
        else if (subscription instanceof ActiveAssetCtxSub) coin = ((ActiveAssetCtxSub) subscription).getCoin();
        else if (subscription instanceof ActiveAssetDataSub) coin = ((ActiveAssetDataSub) subscription).getCoin();
        if (coin == null) return;

        String resolved = resolveSubscriptionCoin(coin);
        if (!resolved.equals(coin)) {
            if (subscription instanceof TradesSubscription) ((TradesSubscription) subscription).setCoin(resolved);
            else if (subscription instanceof L2BookSubscription) ((L2BookSubscription) subscription).setCoin(resolved);
            else if (subscription instanceof BboSubscription) ((BboSubscription) subscription).setCoin(resolved);
            else if (subscription instanceof CandleSubscription) ((CandleSubscription) subscription).setCoin(resolved);
            else if (subscription instanceof L2Subscription) ((L2Subscription) subscription).setCoin(resolved);
            else if (subscription instanceof ActiveAssetCtxSub) ((ActiveAssetCtxSub) subscription).setCoin(resolved);
            else if (subscription instanceof ActiveAssetDataSub) ((ActiveAssetDataSub) subscription).setCoin(resolved);
        }
    }

    /**
     * Remap coin in subscription (JsonNode version).
     * <p>
     * For subscriptions created via raw JsonNode (e.g. activeAssetCtx which has no dedicated class).
     * </p>
     *
     * @param subscription Subscription JSON object
     * @throws HypeError If coin is not found in nameToCoinCache
     */
    private void remapCoinInSubscription(JsonNode subscription) {
        if (subscription == null || !subscription.has("type")) return;
        String type = subscription.get("type").asString();
        boolean requiresCoin = "l2Book".equals(type) || "trades".equals(type) || "candle".equals(type)
                || "bbo".equals(type) || "activeAssetCtx".equals(type) || "l2".equals(type);
        if (!requiresCoin) return;
        String coinField = "l2".equals(type) ? "c" : "coin";
        JsonNode coinNode = subscription.get(coinField);
        if (coinNode == null || !coinNode.isTextual()) return;
        String coin = coinNode.asString();
        String resolved = resolveSubscriptionCoin(coin);
        if (!resolved.equals(coin)) {
            ((tools.jackson.databind.node.ObjectNode) subscription).put(coinField, resolved);
        }
    }

    /**
     * Resolve subscription coin name to canonical form.
     * <p>
     * Looks up coin in nameToCoinCache. Supports lazy loading for builder-deployed DEX symbols.
     * </p>
     *
     * @param coin Raw coin name from subscription
     * @return Canonical coin name for WebSocket server
     * @throws HypeError If coin is not found in nameToCoinCache
     */
    private String resolveSubscriptionCoin(String coin) {
        ensureNameToCoinLoaded();

        String upperCoin = coin.toUpperCase();
        String mapped = nameToCoinCache.get(upperCoin);
        if (mapped != null) {
            return mapped;
        }

        // Try lazy loading for builder-deployed DEX symbols (format: "dex:coin")
        DexQualifiedSymbol dexSymbol = parseDexQualifiedSymbol(coin.trim());
        if (dexSymbol != null) {
            try {
                // Load meta for the specified DEX (this populates nameToCoinCache)
                loadMetaCache(dexSymbol.dex());
                mapped = nameToCoinCache.get(upperCoin);
                if (mapped != null) {
                    return mapped;
                }
            } catch (Exception e) {
                throw new HypeError("Failed to load meta for DEX '" + dexSymbol.dex() +
                        "': " + e.getMessage() + ". Cannot resolve subscription coin '" + coin + "'.", e);
            }
        }

        throw new HypeError("Coin '" + coin + "' not found in name_to_coin mapping. " +
                "Please use a valid coin name (e.g., 'ETH', 'BTC') or ensure the DEX is loaded.");
    }

    /**
     * Throw if WebSocket is disabled.
     *
     * @throws HypeError if skipWs is true
     */
    private void requireWs() {
        if (skipWs) throw new HypeError("WebSocket disabled by skipWs");
    }

    /**
     * Check if WebSocket is disabled.
     *
     * @return true if skipWs is true
     */
    private boolean isWsDisabled() {
        return skipWs;
    }

    /**
     * Ensure nameToCoinCache is populated before subscription remap.
     * <p>
     * Uses eager initialization pattern. Throws if metadata cannot be loaded.
     * </p>
     *
     * @throws HypeError If metadata cannot be loaded
     */
    private void ensureNameToCoinLoaded() {
        if (nameToCoinCache.isEmpty()) {
            try {
                loadMetaCache();
                SpotMetaResponse spotMeta = loadSpotMetaCache();
                buildSpotCoinMappingCache(spotMeta);
            } catch (Exception e) {
                throw new HypeError("Failed to load name_to_coin mapping: " + e.getMessage() +
                        ". Cannot resolve subscription coin.", e);
            }
        }
    }

    /**
     * Close WebSocket connection.
     */
    public void closeWs() {
        if (wsManager != null)
            wsManager.stop();
    }

    /**
     * Add connection status listener (connect/disconnect/reconnect/network status
     * changes).
     *
     * @param listener Listener implementation
     */
    public void addConnectionListener(WebsocketManager.ConnectionListener listener) {
        if (isWsDisabled()) return;
        if (wsManager != null)
            wsManager.addConnectionListener(listener);
    }

    /**
     * Remove connection status listener.
     *
     * @param listener Listener implementation
     */
    public void removeConnectionListener(WebsocketManager.ConnectionListener listener) {
        if (isWsDisabled()) return;
        if (wsManager != null)
            wsManager.removeConnectionListener(listener);
    }

    /**
     * Set network monitoring check interval (seconds).
     *
     * @param seconds Interval seconds (default 5, recommended 3~10)
     */
    public void setNetworkCheckIntervalSeconds(int seconds) {
        if (isWsDisabled()) return;
        if (wsManager != null)
            wsManager.setNetworkCheckIntervalSeconds(seconds);
    }

    /**
     * Set reconnection exponential backoff parameters.
     *
     * @param initialMs Initial reconnection delay milliseconds (recommended
     *                  500~2000)
     * @param maxMs     Maximum reconnection delay milliseconds (recommended not to
     *                  exceed 5000~30000)
     */
    public void setReconnectBackoffMs(long initialMs, long maxMs) {
        if (isWsDisabled()) return;
        if (wsManager != null)
            wsManager.setReconnectBackoffMs(initialMs, maxMs);
    }

    /**
     * Set custom network probe URL.
     * <p>
     * By default, the WebSocket manager uses the API baseUrl for network
     * availability probing.
     * In some enterprise environments or special network configurations, a
     * dedicated probe address may be required.
     * </p>
     *
     * @param url Custom network probe URL (e.g., "https://www.google.com")
     */
    public void setNetworkProbeUrl(String url) {
        if (isWsDisabled()) return;
        if (wsManager != null)
            wsManager.setNetworkProbeUrl(url);
    }

    /**
     * Enable or disable network probing functionality.
     * <p>
     * Network probing is used to periodically check network availability when
     * WebSocket is disconnected, and automatically triggers reconnection when the
     * network is restored.
     * In some scenarios (such as always-available intranet environments), probing
     * can be disabled to reduce unnecessary HTTP requests.
     * </p>
     *
     * @param disabled true=disable network probing, false=enable network probing
     *                 (default enabled)
     */
    public void setNetworkProbeDisabled(boolean disabled) {
        if (isWsDisabled()) return;
        if (wsManager != null)
            wsManager.setNetworkProbeDisabled(disabled);
    }

    /**
     * Add callback exception listener.
     *
     * @param listener Listener implementation
     */
    public void addCallbackErrorListener(WebsocketManager.CallbackErrorListener listener) {
        if (isWsDisabled()) return;
        if (wsManager != null)
            wsManager.addCallbackErrorListener(listener);
    }

    /**
     * Remove callback exception listener.
     *
     * @param listener Listener implementation
     */
    public void removeCallbackErrorListener(WebsocketManager.CallbackErrorListener listener) {
        if (isWsDisabled()) return;
        if (wsManager != null)
            wsManager.removeCallbackErrorListener(listener);
    }

    /**
     * Get WebSocket manager instance.
     *
     * @return WebSocket manager instance
     */
    public WebsocketManager getWsManager() {
        return wsManager;
    }

    /**
     * Query user staking summary (delegatorSummary).
     * <p>
     * POST /info
     * </p>
     *
     * @param address User address (42-character hexadecimal format)
     * @return JSON response containing:
     * <ul>
     * <li>delegated - Delegated amount (float string)</li>
     * <li>undelegated - Undelegated amount (float string)</li>
     * <li>totalPendingWithdrawal - Total pending withdrawal amount (float
     * string)</li>
     * <li>nPendingWithdrawals - Number of pending withdrawals (int)</li>
     * </ul>
     */
    public DelegatorSummaryResponse queryDelegatorSummary(String address) {
        return JSONUtil.convertValue(postInfo(payload("delegatorSummary", "user", address)), DelegatorSummaryResponse.class);
    }

    /**
     * Query user staking delegation details (delegations).
     * <p>
     * POST /info
     * </p>
     *
     * @param address User address (42-character hexadecimal format)
     * @return List of delegations
     */
    public List<Delegation> queryDelegations(String address) {
        return JSONUtil.toList(postInfo(payload("delegations", "user", address)), Delegation.class);
    }

    /**
     * Query user historical staking rewards (delegatorRewards).
     * <p>
     * POST /info
     * </p>
     *
     * @param address User address (42-character hexadecimal format)
     * @return List of delegator rewards
     * @throws HypeError Thrown when the address is not a valid 42-character
     *                   hexadecimal format
     */
    public List<DelegatorReward> queryDelegatorRewards(String address) {
        return JSONUtil.toList(postInfo(payload("delegatorRewards", "user", address)), DelegatorReward.class);
    }

    /**
     * Query delegation history (delegatorHistory).
     * <p>
     * POST /info
     * </p>
     *
     * @param user User address (42-character hexadecimal format)
     * @return List of delegator history entries
     */
    public List<DelegatorHistoryEntry> queryDelegatorHistory(String user) {
        return JSONUtil.toList(postInfo(payload("delegatorHistory", "user", user)), DelegatorHistoryEntry.class);
    }

    /**
     * Query approved builders for user
     *
     * @param user User address (42-character hexadecimal format)
     * @return List of approved builders (strings)
     */
    public List<String> queryApprovedBuilders(String user) {
        return JSONUtil.toList(postInfo(payload("approvedBuilders", "user", user)), String.class);
    }

    /**
     * Check builder fee approval
     */
    public Long queryMaxBuilderFee(String user, String builder) {
        return Long.parseLong(postInfo(payload("maxBuilderFee", "user", user, "builder", builder)).asString());
    }

    // ==================== New official endpoints (0.3.0) ====================

    /**
     * Query a user's authentication state.
     *
     * @param user User address
     * @return Authentication state (including the optional SLH public key)
     */
    public UserAuthStateResponse queryUserAuthState(String user) {
        if (user == null || user.isBlank()) {
            throw new HypeError("User address cannot be null or empty.");
        }
        return JSONUtil.convertValue(postInfo(payload("userAuthState", "user", user)), UserAuthStateResponse.class);
    }

    /**
     * Query a user's active asset data.
     *
     * @param user User address
     * @param coin Coin name (e.g. "ETH")
     * @return Active asset data
     */
    public ActiveAssetDataResponse queryActiveAssetData(String user, String coin) {
        if (user == null || user.isBlank()) {
            throw new HypeError("User address cannot be null or empty.");
        }
        if (coin == null || coin.isBlank()) {
            throw new HypeError("Coin cannot be null or empty.");
        }
        return JSONUtil.convertValue(postInfo(payload("activeAssetData", "user", user, "coin", coin)),
                ActiveAssetDataResponse.class);
    }

    /**
     * Query metadata for every perpetual DEX.
     *
     * @return List of per-DEX metadata (one entry per DEX)
     */
    public List<MetaResponse> queryAllPerpMetas() {
        return JSONUtil.toList(postInfo(payload("allPerpMetas")), MetaResponse.class);
    }

    /**
     * Query a perp market annotation.
     *
     * @param coin Coin name (supports {@code dex:SYMBOL})
     * @return Annotation
     */
    public PerpAnnotationResponse queryPerpAnnotation(String coin) {
        if (coin == null || coin.isBlank()) {
            throw new HypeError("Coin cannot be null or empty.");
        }
        return JSONUtil.convertValue(postInfo(payload("perpAnnotation", "coin", coin)), PerpAnnotationResponse.class);
    }

    /**
     * Query perp market categories.
     *
     * @return List of {@code [coin, category]} entries
     */
    public List<PerpCategory> queryPerpCategories() {
        return JSONUtil.toList(postInfo(payload("perpCategories")), PerpCategory.class);
    }

    /**
     * Query concise perp market annotations.
     *
     * @return List of {@code [coin, annotation]} entries
     */
    public List<PerpConciseAnnotation> queryPerpConciseAnnotations() {
        return JSONUtil.toList(postInfo(payload("perpConciseAnnotations")), PerpConciseAnnotation.class);
    }

    /**
     * Query builder-deployed perp DEX limits.
     *
     * @param dex Perp DEX name (cannot be empty)
     * @return DEX limits
     */
    public PerpDexLimitsResponse queryPerpDexLimits(String dex) {
        if (dex == null || dex.isBlank()) {
            throw new HypeError("Perp DEX name cannot be null or empty.");
        }
        return JSONUtil.convertValue(postInfo(payload("perpDexLimits", "dex", dex)), PerpDexLimitsResponse.class);
    }

    /**
     * Query perps at their open-interest cap on the default perp DEX.
     *
     * @return List of coin names
     */
    public List<String> queryPerpsAtOpenInterestCap() {
        return queryPerpsAtOpenInterestCap("");
    }

    /**
     * Query perps at their open-interest cap.
     *
     * @param dex Perp DEX name (empty string means the default DEX)
     * @return List of coin names
     */
    public List<String> queryPerpsAtOpenInterestCap(String dex) {
        return JSONUtil.toList(postInfo(payload("perpsAtOpenInterestCap", "dex", dex == null ? "" : dex)),
                String.class);
    }

    /**
     * Query predicted funding rates across venues.
     *
     * @return List of {@code [coin, venueRates]} entries
     */
    public List<PredictedFunding> queryPredictedFundings() {
        return JSONUtil.toList(postInfo(payload("predictedFundings")), PredictedFunding.class);
    }

    /**
     * Query spot token details.
     *
     * @param tokenId On-chain token ID (32-byte hex)
     * @return Token details
     */
    public TokenDetailsResponse queryTokenDetails(String tokenId) {
        if (tokenId == null || tokenId.isBlank()) {
            throw new HypeError("Token ID cannot be null or empty.");
        }
        return JSONUtil.convertValue(postInfo(payload("tokenDetails", "tokenId", tokenId)), TokenDetailsResponse.class);
    }

    /**
     * Query the spot pair deploy auction status.
     *
     * @return Auction status
     */
    public SpotPairDeployAuctionStatusResponse querySpotPairDeployAuctionStatus() {
        return JSONUtil.convertValue(postInfo(payload("spotPairDeployAuctionStatus")),
                SpotPairDeployAuctionStatusResponse.class);
    }

    /**
     * Query outcome metadata (deployers, outcomes, questions).
     *
     * @return Outcome metadata
     */
    public OutcomeMetaResponse queryOutcomeMeta() {
        return JSONUtil.convertValue(postInfo(payload("outcomeMeta")), OutcomeMetaResponse.class);
    }

    /**
     * Query outcome templates.
     *
     * @return List of outcome templates
     */
    public List<OutcomeTemplate> queryOutcomeTemplates() {
        return JSONUtil.toList(postInfo(payload("outcomeTemplates")), OutcomeTemplate.class);
    }

    /**
     * Query a settled outcome.
     *
     * @param outcome Outcome ID
     * @return Settled outcome
     */
    public SettledOutcomeResponse querySettledOutcome(int outcome) {
        return JSONUtil.convertValue(postInfo(payload("settledOutcome", "outcome", outcome)), SettledOutcomeResponse.class);
    }

    /**
     * Query outcome deployer limits for a venue.
     *
     * @param venue Venue name
     * @return Deployer limits
     */
    public OutcomeDeployerLimitsResponse queryOutcomeDeployerLimits(String venue) {
        if (venue == null || venue.isBlank()) {
            throw new HypeError("Venue cannot be null or empty.");
        }
        return JSONUtil.convertValue(postInfo(payload("outcomeDeployerLimits", "venue", venue)),
                OutcomeDeployerLimitsResponse.class);
    }
}
