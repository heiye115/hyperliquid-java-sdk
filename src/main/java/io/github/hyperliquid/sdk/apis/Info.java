package io.github.hyperliquid.sdk.apis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.type.TypeFactory;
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

/**
 * Info client for the Hyperliquid SDK, providing access to market data, order
 * books, user status, and other queries.
 * <p>
 * This class offers comprehensive functionality for retrieving data from the
 * Hyperliquid exchange, including:
 * </p>
 * <ul>
 * <li>Market data (allMids, meta, spotMeta)</li>
 * <li>Order book snapshots (L2 order book)</li>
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
     * Meta cache (supports multiple DEX)
     * Key format: "meta:default" or "meta:dexName"
     */
    private final Cache<String, Meta> metaCache;

    /**
     * SpotMeta cache for storing spot market metadata.
     */
    private final Cache<String, SpotMeta> spotMetaCache;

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

        Meta meta = loadMetaCache();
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
        Meta meta = loadMetaCache(dex);
        if (meta == null || meta.getUniverse() == null) {
            throw new HypeError("Strict symbol match failed for '" + dex + ":" + coin
                    + "'. Dex '" + dex + "' has no available meta/universe.");
        }
        String qualifiedCoin = dex + ":" + coin;
        List<Meta.Universe> universe = meta.getUniverse();
        for (int localAssetId = 0; localAssetId < universe.size(); localAssetId++) {
            Meta.Universe u = universe.get(localAssetId);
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
    private void buildSpotCoinMappingCache(SpotMeta spotMeta) {
        if (spotMeta == null || spotMeta.getUniverse() == null) {
            return;
        }
        List<SpotMeta.Token> tokens = spotMeta.getTokens();
        for (SpotMeta.Universe u : spotMeta.getUniverse()) {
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
        List<Map<String, Object>> perpDexs = perpDexsTyped();
        for (int i = 1; i < perpDexs.size(); i++) {
            Map<String, Object> perpDex = perpDexs.get(i);
            if (perpDex == null) {
                continue;
            }
            Object name = perpDex.get("name");
            if (name != null && dex.equalsIgnoreCase(String.valueOf(name))) {
                int offset = 110000 + (i - 1) * 10000;
                perpDexOffsetCache.put(String.valueOf(name), offset);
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
    public Map<String, String> allMids(String dex) {
        JsonNode node = postInfo(payload("allMids", "dex", dex));
        return JSONUtil.convertValue(node,
                TypeFactory.defaultInstance().constructMapType(Map.class, String.class, String.class));
    }

    /**
     * Query all mid prices (allMids).
     *
     * @return Coin to mid price mapping
     */
    public Map<String, String> allMids() {
        return allMids(null);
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
        return allMidsCache.get(cacheKey, key -> allMids(dex));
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
     * @return Typed metadata object Meta
     */
    public Meta meta() {
        return meta(null);
    }

    /**
     * Get/refresh locally cached meta (default dex).
     *
     * @return Cached Meta
     */
    public Meta loadMetaCache() {
        return loadMetaCache(null);
    }

    /**
     * Get/refresh locally cached meta (support specifying dex).
     * <p>
     * This method retrieves metadata from the cache, loading it from the API if not
     * present.
     * It supports multiple DEX caches using keys in the format "meta:default" or
     * "meta:dexName".
     * After loading the meta data, it automatically builds the coin mapping cache.
     * </p>
     *
     * @param dex Perp dex name (null or empty string means default dex)
     * @return Cached Meta
     */
    public Meta loadMetaCache(String dex) {
        String cacheKey = buildMetaCacheKey(dex);
        return metaCache.get(cacheKey, key -> {
            Meta meta = meta(dex);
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
     * @return Latest Meta
     */
    public Meta refreshMetaCache(String dex) {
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
     * @return Latest Meta
     */
    public Meta refreshMetaCache() {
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
     * Build coin mapping cache from Meta (internal method).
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
     * The mappings are built by iterating through the universe list in the Meta
     * object.
     * For each universe element with a valid name, it creates entries in both
     * caches.
     * </p>
     * <p>
     * <strong>Important:</strong> The offset parameter must be provided to ensure
     * correct global asset IDs for builder-deployed DEX perp contracts.
     * </p>
     *
     * @param meta   Meta object containing universe data
     * @param offset Asset ID offset (0 for default DEX, 110000+ for builder-deployed DEX)
     */
    private void buildCoinMappingCache(Meta meta, int offset) {
        if (meta == null || meta.getUniverse() == null) {
            return;
        }
        List<Meta.Universe> universe = meta.getUniverse();
        for (int localAssetId = 0; localAssetId < universe.size(); localAssetId++) {
            Meta.Universe u = universe.get(localAssetId);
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
    public Meta.Universe getMetaUniverse(String coinName) {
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

        List<Meta.Universe> universe = loadMetaCache(dex).getUniverse();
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
            Meta meta = loadMetaCache(dex);
            if (meta != null && meta.getUniverse() != null && localAssetId >= 0 && localAssetId < meta.getUniverse().size()) {
                Meta.Universe u = meta.getUniverse().get(localAssetId);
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
        // Cache miss; load from meta (default DEX perp contracts, assetId < 10000)
        Meta.Universe universe = getMetaUniverse(coinName);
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
     * @return Typed metadata object Meta
     */
    public Meta meta(String dex) {
        return JSONUtil.convertValue(postInfo(payload("meta", "dex", dex)), Meta.class);
    }

    /**
     * Retrieves perpetual asset-related information from the Hyperliquid API.
     * <p>
     * This includes details such as pricing, current funding rates, open contracts,
     * and other contextual data for perpetual markets. The raw JSON response is returned.
     * </p>
     *
     * @return A {@link JsonNode} containing the raw JSON response with perpetual asset information.
     */
    public JsonNode metaAndAssetCtxs() {
        return postInfo(payload("metaAndAssetCtxs"));
    }

    /**
     * Get perp metadata and asset context (typed return).
     *
     * @return Typed model MetaAndAssetCtxs
     */
    public MetaAndAssetCtxs metaAndAssetCtxsTyped() {
        JsonNode node = metaAndAssetCtxs();
        return JSONUtil.convertValue(node, MetaAndAssetCtxs.class);
    }

    /**
     * Query spot metadata (spotMeta).
     *
     * @return Typed model SpotMeta
     */
    public SpotMeta spotMeta() {
        return JSONUtil.convertValue(postInfo(payload("spotMeta")), SpotMeta.class);
    }

    /**
     * Get/refresh locally cached spotMeta.
     *
     * @return Cached SpotMeta
     */
    public SpotMeta loadSpotMetaCache() {
        return spotMetaCache.get("spotMeta", key -> spotMeta());
    }

    /**
     * Manually refresh spotMeta cache (force reload).
     *
     * @return Latest SpotMeta
     */
    public SpotMeta refreshSpotMetaCache() {
        clearSpotMappingCache();
        spotMetaCache.invalidate("spotMeta");
        SpotMeta spotMeta = loadSpotMetaCache();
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
     * @return JSON response
     */
    public JsonNode spotMetaAndAssetCtxs() {
        return postInfo(payload("spotMetaAndAssetCtxs"));
    }

    /**
     * Query spot metadata and asset context (typed return).
     *
     * @return Typed model SpotMetaAndAssetCtxs
     */
    public SpotMetaAndAssetCtxs spotMetaAndAssetCtxsTyped() {
        JsonNode node = spotMetaAndAssetCtxs();
        return JSONUtil.convertValue(node, SpotMetaAndAssetCtxs.class);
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
     * @return Typed model L2Book
     */
    public L2Book l2Book(String coin, Integer nSigFigs, Integer mantissa) {
        return JSONUtil.convertValue(postInfo(payload("l2Book", "coin", coin, "nSigFigs", nSigFigs, "mantissa", mantissa)), L2Book.class);
    }

    /**
     * Retrieves an L2 order book snapshot for a specified coin with default full precision.
     * <p>
     * This is a convenience method that calls {@link #l2Book(String, Integer, Integer)}
     * without any aggregation parameters, effectively requesting the full precision Level 2 order book.
     * </p>
     *
     * @param coin The name of the cryptocurrency for which to retrieve the order book (e.g., "BTC").
     * @return An {@link L2Book} object representing the Level 2 order book snapshot with full precision.
     */
    public L2Book l2Book(String coin) {
        return l2Book(coin, null, null);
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
    public List<Candle> candleSnapshot(String coin, CandleInterval interval, Long startTime, Long endTime) {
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
    public Candle candleSnapshotLatest(String coin, CandleInterval interval) {
        long endTime = System.currentTimeMillis();
        long startTime = endTime - (interval.toMillis() * 2);
        List<Candle> candles = candleSnapshot(coin, interval, startTime, endTime);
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
    public List<Candle> candleSnapshotByCount(String coin, CandleInterval interval, int count) {
        if (count <= 0) {
            throw new HypeError("count must be greater than 0");
        }
        if (count > 5000) {
            throw new HypeError("count cannot exceed 5000 (API limit)");
        }
        long endTime = System.currentTimeMillis();
        long startTime = endTime - (interval.toMillis() * (count + 2));
        List<Candle> candles = candleSnapshot(coin, interval, startTime, endTime);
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
    public List<Candle> candleSnapshotByDays(String coin, CandleInterval interval, int days) {
        if (days <= 0) {
            throw new HypeError("days must be greater than 0");
        }
        long endTime = System.currentTimeMillis();
        long startTime = endTime - (days * 24L * 60 * 60 * 1000);
        return candleSnapshot(coin, interval, startTime, endTime);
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
    public List<Candle> candleSnapshotByDate(String coin, CandleInterval interval, int year, int month, int day) {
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

        return candleSnapshot(coin, interval, startTime, endTime);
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
    public Candle candleSnapshotCurrent(String coin, CandleInterval interval) {
        long endTime = System.currentTimeMillis();
        long startTime = endTime - (interval.toMillis() * 2);
        List<Candle> candles = candleSnapshot(coin, interval, startTime, endTime);
        return !candles.isEmpty() ? candles.getLast() : null;
    }

    /**
     * Query user's unfilled orders (default perp dex).
     *
     * @param address User address
     * @return Unfilled order list
     */
    public List<OpenOrder> openOrders(String address) {
        return openOrders(address, null);
    }

    /**
     * Query user's unfilled orders (can specify perp dex).
     *
     * @param address User address
     * @param dex     Perp dex name (can be empty)
     * @return Unfilled order list
     */
    public List<OpenOrder> openOrders(String address, String dex) {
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
    public List<UserFill> userFillsByTime(String address, Long startTime, Long endTime, Boolean aggregateByTime) {
        return JSONUtil.toList(postInfo(payload("userFillsByTime", "user", address, "startTime", startTime, "endTime", endTime, "aggregateByTime", aggregateByTime)), UserFill.class);
    }

    /**
     * Query user fills by time range (convenience overload without endTime and aggregateByTime).
     */
    public List<UserFill> userFillsByTime(String address, Long startTime) {
        return userFillsByTime(address, startTime, null, null);
    }

    /**
     * Query user fills by time range (convenience overload without aggregateByTime).
     */
    public List<UserFill> userFillsByTime(String address, Long startTime, Long endTime) {
        return userFillsByTime(address, startTime, endTime, null);
    }

    /**
     * Query user fills by time range (convenience overload without endTime).
     */
    public List<UserFill> userFillsByTime(String address, Long startTime, Boolean aggregateByTime) {
        return userFillsByTime(address, startTime, null, aggregateByTime);
    }

    /**
     * Query user fees (rebates/commissions).
     *
     * @param address User address
     * @return JSON response
     */
    public UserFees userFees(String address) {
        return JSONUtil.convertValue(postInfo(payload("userFees", "user", address)), UserFees.class);
    }

    /**
     * Query funding rate history (by coin name).
     *
     * @param coin    Coin name (e.g., "BTC")
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return {@code List<FundingHistory>} response
     */
    public List<FundingHistory> fundingHistory(String coin, long startMs, long endMs) {
        return fundingHistory(coin, startMs, Long.valueOf(endMs));
    }

    /**
     * Query funding rate history (by coin name) with optional end time.
     *
     * @param coin    Coin name (e.g., "BTC")
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds (optional, can be null)
     * @return {@code List<FundingHistory>} response
     */
    public List<FundingHistory> fundingHistory(String coin, long startMs, Long endMs) {
        return JSONUtil.toList(postInfo(payload("fundingHistory", "coin", coin, "startTime", startMs, "endTime", endMs)), FundingHistory.class);
    }

    /**
     * Query user funding rate history with optional end time.
     * <p>
     * This is a convenience method that calls
     * {@link #userFundingHistory(String, long, Long)} with a null value
     * for endMs, allowing the API to use its default end time.
     * </p>
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds (optional, can be null)
     * @return JSON response
     */
    public JsonNode userFundingHistory(String address, long startMs, Long endMs) {
        return postInfo(payload("userFunding", "user", address, "startTime", startMs, "endTime", endMs));
    }

    /**
     * Query user funding rate history by asset ID.
     * <p>
     * This method converts the asset ID to the required coin string format
     * and delegates to {@link #userFundingHistory(String, String, long, long)}.
     * </p>
     *
     * @param address User address
     * @param coin    Asset ID
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return JSON response
     */
    public JsonNode userFundingHistory(String address, int coin, long startMs, long endMs) {
        return this.userFundingHistory(address, this.coinIdToInfoCoinString(coin), startMs, endMs);
    }

    /**
     * Convert asset ID to /info API coin field format (e.g., "@107").
     * <p>
     * This helper method converts an internal asset ID to the string format
     * required by the /info API endpoints.
     * </p>
     *
     * @param coinId Asset ID
     * @return String in the format "@<id>"
     * @throws HypeError Thrown when ID is invalid (negative or out of range)
     */
    private String coinIdToInfoCoinString(int coinId) {
        Meta meta = loadMetaCache();
        List<Meta.Universe> universe = meta.getUniverse();
        if (coinId < 0 || coinId >= universe.size()) {
            throw new HypeError("Unknown asset id:" + coinId);
        }
        return "@" + coinId;
    }

    /**
     * Query user funding rate history (by coin name).
     *
     * @param address User address
     * @param coin    Coin name or internal identifier (e.g., "BTC" or "@107")
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return JSON response
     */
    public JsonNode userFundingHistory(String address, String coin, long startMs, long endMs) {
        return postInfo(payload("userFunding", "user", address, "startTime", startMs, "endTime", endMs));
    }

    /**
     * Query user funding rate history (typed).
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds (optional, can be null)
     * @return List of funding history entries
     */
    public List<UserFundingEntry> userFundingHistoryTyped(String address, long startMs, Long endMs) {
        return JSONUtil.toList(userFundingHistory(address, startMs, endMs), UserFundingEntry.class);
    }

    /**
     * Query user funding rate history by asset ID (typed).
     *
     * @param address User address
     * @param coin    Asset ID
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return List of funding history entries
     */
    public List<UserFundingEntry> userFundingHistoryTyped(String address, int coin, long startMs, long endMs) {
        return JSONUtil.toList(userFundingHistory(address, coin, startMs, endMs), UserFundingEntry.class);
    }

    /**
     * Query user funding rate history by coin name (typed).
     *
     * @param address User address
     * @param coin    Coin name or internal identifier (e.g., "BTC" or "@107")
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return List of funding history entries
     */
    public List<UserFundingEntry> userFundingHistoryTyped(String address, String coin, long startMs, long endMs) {
        return JSONUtil.toList(userFundingHistory(address, coin, startMs, endMs), UserFundingEntry.class);
    }

    /**
     * User non-funding ledger updates (excluding funding).
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return JSON response
     */
    public JsonNode userNonFundingLedgerUpdates(String address, long startMs, long endMs) {
        return userNonFundingLedgerUpdates(address, startMs, Long.valueOf(endMs));
    }

    /**
     * User non-funding ledger updates (excluding funding) with optional end time.
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds (optional, can be null)
     * @return JSON response
     */
    public JsonNode userNonFundingLedgerUpdates(String address, long startMs, Long endMs) {
        return postInfo(payload("userNonFundingLedgerUpdates", "user", address, "startTime", startMs, "endTime", endMs));
    }

    /**
     * User non-funding ledger updates (typed).
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return List of ledger update entries
     */
    public List<LedgerUpdate> userNonFundingLedgerUpdatesTyped(String address, long startMs, long endMs) {
        return JSONUtil.toList(userNonFundingLedgerUpdates(address, startMs, endMs), LedgerUpdate.class);
    }

    /**
     * User non-funding ledger updates with optional end time (typed).
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds (optional, can be null)
     * @return List of ledger update entries
     */
    public List<LedgerUpdate> userNonFundingLedgerUpdatesTyped(String address, long startMs, Long endMs) {
        return JSONUtil.toList(userNonFundingLedgerUpdates(address, startMs, endMs), LedgerUpdate.class);
    }


    /**
     * Retrieve a user's historical orders
     * Returns at most 2000 most recent historical orders
     *
     * @param address User address
     * @return List of HistoricalOrders
     */
    public List<HistoricalOrders> historicalOrders(String address) {
        return JSONUtil.toList(postInfo(payload("historicalOrders", "user", address)), HistoricalOrders.class);
    }

    /**
     * User TWAP slice fill query.
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return JSON response
     */
    public JsonNode userTwapSliceFills(String address, long startMs, long endMs) {
        return postInfo(payload("userTwapSliceFills", "user", address, "startTime", startMs, "endTime", endMs));
    }

    /**
     * User TWAP slice fill query (latest records, server default window).
     *
     * @param address User address
     * @return JSON response
     */
    public JsonNode userTwapSliceFills(String address) {
        return postInfo(payload("userTwapSliceFills", "user", address));
    }

    /**
     * User TWAP slice fill query (typed).
     *
     * @param address User address
     * @param startMs Start milliseconds
     * @param endMs   End milliseconds
     * @return List of TWAP slice fills
     */
    public List<TwapSliceFill> userTwapSliceFillsTyped(String address, long startMs, long endMs) {
        return JSONUtil.toList(userTwapSliceFills(address, startMs, endMs), TwapSliceFill.class);
    }

    /**
     * User TWAP slice fill query, latest records (typed).
     *
     * @param address User address
     * @return List of TWAP slice fills
     */
    public List<TwapSliceFill> userTwapSliceFillsTyped(String address) {
        return JSONUtil.toList(userTwapSliceFills(address), TwapSliceFill.class);
    }

    /**
     * User TWAP history: every TWAP order the user has ever placed, each with
     * its current status (finished/activated/terminated/waitingForTrigger/
     * stopped/error) and cumulative execution (executedSz/executedNtl). Unlike
     * {@link #userTwapSliceFills}, this is keyed by {@code twapId} directly
     * rather than a fill time window — the entry point for both live status
     * checks and crash-recovery reconciliation of a TWAP order.
     *
     * @param address User address
     * @return List of TWAP history entries (filter by twapId yourself)
     */
    public List<TwapHistoryEntry> twapHistory(String address) {
        return JSONUtil.toList(postInfo(payload("twapHistory", "user", address)), TwapHistoryEntry.class);
    }

    /**
     * Frontend additional information unfilled orders (frontendOpenOrders).
     *
     * @param address User address
     * @param dex     Perp dex name (can be empty)
     * @return Frontend unfilled order list
     */
    public List<FrontendOpenOrder> frontendOpenOrders(String address, String dex) {
        return JSONUtil.toList(postInfo(payload("frontendOpenOrders", "user", address, "dex", dex)), FrontendOpenOrder.class);
    }

    /**
     * Frontend additional information unfilled orders (default perp dex).
     *
     * @param address User address
     * @return Frontend unfilled order list
     */
    public List<FrontendOpenOrder> frontendOpenOrders(String address) {
        return frontendOpenOrders(address, null);
    }

    /**
     * User recent fills (up to 2000 entries).
     *
     * @param address         User address
     * @param aggregateByTime Whether to aggregate by time (optional, pass null to omit)
     * @return Fill list
     */
    public List<UserFill> userFills(String address, Boolean aggregateByTime) {
        return JSONUtil.toList(postInfo(payload("userFills", "user", address, "aggregateByTime", aggregateByTime)), UserFill.class);
    }

    /**
     * User recent fills without time aggregation (convenience overload).
     */
    public List<UserFill> userFills(String address) {
        return userFills(address, null);
    }

    /**
     * Query all perpetual dexs (perpDexs).
     *
     * @return JSON array
     */
    public JsonNode perpDexs() {
        return postInfo(payload("perpDexs"));
    }

    /**
     * Query all perpetual dexs (typed return).
     * Elements may be null or objects, use Map to receive to adapt to field
     * changes.
     *
     * @return Perp dex list (elements are Map or null)
     */
    public List<Map<String, Object>> perpDexsTyped() {
        JsonNode node = perpDexs();
        return JSONUtil.convertValue(node,
                TypeFactory.defaultInstance().constructCollectionType(List.class,
                        TypeFactory.defaultInstance().constructMapType(Map.class, String.class, Object.class)));
    }

    /**
     * Perp DEX list (typed model, extension fields preserved).
     *
     * @return List of PerpDex descriptors
     */
    public List<PerpDex> perpDexes() {
        return JSONUtil.toList(perpDexs(), PerpDex.class);
    }

    /**
     * Perpetual clearinghouse state (user account summary).
     *
     * @param address User address
     * @param dex     Optional perp dex name
     * @return Typed model ClearinghouseState
     */
    public ClearinghouseState clearinghouseState(String address, String dex) {
        // Note: Only include dex when it's non-empty (API behavior)
        return JSONUtil.convertValue(postInfo(payload("clearinghouseState", "user", address, "dex", dex != null && !dex.isEmpty() ? dex : null)), ClearinghouseState.class);
    }

    /**
     * Perpetual clearinghouse state (default perp dex).
     *
     * @param address User address
     * @return Typed model ClearinghouseState
     */
    public ClearinghouseState clearinghouseState(String address) {
        return clearinghouseState(address, null);
    }

    /**
     * User state (same as clearinghouseState).
     *
     * @param address User address
     * @return Typed model ClearinghouseState
     */
    public ClearinghouseState userState(String address) {
        return clearinghouseState(address, null);
    }

    /**
     * Get user's token balances (spot clearinghouse state).
     *
     * @param user User address
     * @return Typed model SpotClearinghouseState
     */
    public SpotClearinghouseState spotClearinghouseState(String user) {
        return JSONUtil.convertValue(postInfo(payload("spotClearinghouseState", "user", user)), SpotClearinghouseState.class);
    }

    /**
     * Query Vault details.
     *
     * @param vaultAddress Vault address
     * @param user         User address (optional)
     * @return JSON response
     */
    public JsonNode vaultDetails(String vaultAddress, String user) {
        return postInfo(payload("vaultDetails", "vaultAddress", vaultAddress, "user", user));
    }

    /**
     * Query Vault details (typed).
     *
     * @param vaultAddress Vault address
     * @param user         User address (optional)
     * @return Typed model VaultDetails
     */
    public VaultDetails vaultDetailsTyped(String vaultAddress, String user) {
        return JSONUtil.convertValue(vaultDetails(vaultAddress, user), VaultDetails.class);
    }

    /**
     * Spot Deploy Auction status.
     *
     * @param address User address
     * @return JSON response
     */
    public JsonNode spotDeployState(String address) {
        return postInfo(payload("spotDeployState", "user", address));
    }

    /**
     * Spot Deploy Auction status (typed).
     *
     * @param address User address
     * @return Typed model SpotDeployState
     */
    public SpotDeployState spotDeployStateTyped(String address) {
        return JSONUtil.convertValue(spotDeployState(address), SpotDeployState.class);
    }

    /**
     * User portfolio.
     *
     * @param address User address
     * @return JSON response
     */
    public JsonNode portfolio(String address) {
        return postInfo(payload("portfolio", "user", address));
    }

    /**
     * User portfolio (typed).
     *
     * @param address User address
     * @return List of portfolio entries
     */
    public List<PortfolioEntry> portfolioTyped(String address) {
        return JSONUtil.toList(portfolio(address), PortfolioEntry.class);
    }

    /**
     * User position fee rate and level (userRole).
     *
     * @param address User address
     * @return JSON response
     */
    public JsonNode userRole(String address) {
        return postInfo(payload("userRole", "user", address));
    }

    /**
     * User position fee rate and level (typed).
     *
     * @param address User address
     * @return Typed model UserRole
     */
    public UserRole userRoleTyped(String address) {
        return JSONUtil.convertValue(userRole(address), UserRole.class);
    }

    /**
     * User rate limit (userRateLimit).
     *
     * @param address User address
     * @return Typed model UserRateLimit
     */
    public UserRateLimit userRateLimit(String address) {
        return JSONUtil.convertValue(postInfo(payload("userRateLimit", "user", address)), UserRateLimit.class);
    }

    /**
     * Order status query (by OID).
     *
     * @param address User address
     * @param oid     Order OID
     * @return Typed model OrderStatus
     */
    public OrderStatus orderStatus(String address, Long oid) {
        return JSONUtil.convertValue(postInfo(payload("orderStatus", "user", address, "oid", oid)), OrderStatus.class);
    }

    /**
     * Order status query by client order ID (Cloid).
     *
     * @param address User address
     * @param cloid   Client order ID
     * @return Typed model OrderStatus
     */
    public OrderStatus orderStatusByCloid(String address, Cloid cloid) {
        if (cloid == null) {
            throw new HypeError("cloid cannot be null");
        }
        return JSONUtil.convertValue(postInfo(payload("orderStatus", "user", address, "oid", cloid.getRaw())), OrderStatus.class);
    }

    /**
     * Order status query by client order ID string.
     *
     * @param address User address
     * @param cloid   Client order ID string
     * @return Typed model OrderStatus
     * @throws HypeError If cloid format is invalid
     */
    public OrderStatus orderStatusByCloid(String address, String cloid) {
        return orderStatusByCloid(address, Cloid.fromStr(cloid));
    }

    /**
     * Query referrer status (queryReferralState).
     *
     * @param address User address
     * @return JSON response
     */
    public JsonNode queryReferralState(String address) {
        return postInfo(payload("referral", "user", address));
    }

    /**
     * Query referral state (typed).
     *
     * @param address User address
     * @return Typed model ReferralState
     */
    public ReferralState queryReferralStateTyped(String address) {
        return JSONUtil.convertValue(queryReferralState(address), ReferralState.class);
    }

    /**
     * Query sub-account list.
     *
     * @param address User address
     * @return JSON response
     */
    public JsonNode querySubAccounts(String address) {
        return postInfo(payload("subAccounts", "user", address));
    }

    /**
     * Query sub-account list.
     *
     * @param address User address
     * @return JSON response
     */
    public List<SubAccount> querySubAccountsTyped(String address) {
        Map<String, Object> payload = Map.of("type", "subAccounts", "user", address);
        return JSONUtil.toList(postInfo(payload), SubAccount.class);
    }

    /**
     * Query user to multi-signature signer mapping.
     *
     * @param address User address
     * @return JSON response
     */
    public JsonNode queryUserToMultiSigSigners(String address) {
        return postInfo(payload("userToMultiSigSigners", "user", address));
    }

    /**
     * Query user to multi-signature signer mapping (typed).
     *
     * @param address User address
     * @return List of signer addresses
     */
    public List<String> queryUserToMultiSigSignersTyped(String address) {
        return JSONUtil.toList(queryUserToMultiSigSigners(address), String.class);
    }

    /**
     * Perpetual deploy auction status.
     *
     * @return JSON response
     */
    public JsonNode queryPerpDeployAuctionStatus() {
        return postInfo(payload("perpDeployAuctionStatus"));
    }

    /**
     * Perpetual deploy auction status (typed).
     *
     * @return Typed model DeployAuctionStatus
     */
    public DeployAuctionStatus queryPerpDeployAuctionStatusTyped() {
        return JSONUtil.convertValue(queryPerpDeployAuctionStatus(), DeployAuctionStatus.class);
    }

    /**
     * Spot deploy auction status.
     *
     * @return JSON response
     */
    public JsonNode querySpotDeployAuctionStatus(String address) {
        return spotDeployState(address);
    }

    /**
     * Spot deploy auction status (typed).
     *
     * @param address User address
     * @return Typed model SpotDeployState
     */
    public SpotDeployState querySpotDeployAuctionStatusTyped(String address) {
        return JSONUtil.convertValue(querySpotDeployAuctionStatus(address), SpotDeployState.class);
    }

    /**
     * Get Perp market status (perpDexStatus).
     *
     * @param dex Perp dex name; empty string represents the first perp dex
     * @return JSON object
     */
    public JsonNode perpDexStatus(String dex) {
        return postInfo(payload("perpDexStatus", "dex", dex == null ? "" : dex));
    }

    /**
     * Get Perp market status (typed return).
     *
     * @param dex Perp dex name; empty string represents the first perp dex
     * @return Typed model PerpDexStatus
     */
    public PerpDexStatus perpDexStatusTyped(String dex) {
        JsonNode node = perpDexStatus(dex);
        return JSONUtil.convertValue(node, PerpDexStatus.class);
    }

    /**
     * Query user DEX abstraction state.
     *
     * @param address User address
     * @return JSON response
     * @deprecated Prefer @link #userSetAbstraction.
     */
    @Deprecated
    public JsonNode queryUserDexAbstractionState(String address) {
        return postInfo(payload("userDexAbstraction", "user", address));
    }

    /**
     * Query user DEX abstraction state (typed).
     *
     * @param address User address
     * @return Whether DEX abstraction is enabled
     */
    public boolean queryUserDexAbstractionStateTyped(String address) {
        return postInfo(payload("userDexAbstraction", "user", address)).asBoolean();
    }

    /**
     * Query a user's abstraction state
     *
     * @param user User address
     * @return User abstraction state ("unifiedAccount" | "portfolioMargin" | "disabled" | "default" | "dexAbstraction")
     **/
    public String userAbstraction(String user) {
        return postInfo(payload("userAbstraction", "user", user)).asText();
    }

    /**
     * User vault equities.
     *
     * @param address User address
     * @return JSON response
     */
    public JsonNode userVaultEquities(String address) {
        return postInfo(payload("userVaultEquities", "user", address));
    }

    /**
     * User vault equities (typed).
     *
     * @param address User address
     * @return List of vault equity entries
     */
    public List<VaultEquity> userVaultEquitiesTyped(String address) {
        return JSONUtil.toList(userVaultEquities(address), VaultEquity.class);
    }

    /**
     * User's extra agents.
     *
     * @param address User address
     * @return JSON response
     */
    public JsonNode extraAgents(String address) {
        return postInfo(payload("extraAgents", "user", address));
    }

    /**
     * User's extra agents (typed).
     *
     * @param address User address
     * @return List of extra agents
     */
    public List<ExtraAgent> extraAgentsTyped(String address) {
        return JSONUtil.toList(extraAgents(address), ExtraAgent.class);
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
     * Subscribe to WebSocket (compatible version, using JsonNode).
     * <p>
     * For better type safety, it is recommended to use the
     * {@link #subscribe(Subscription, WebsocketManager.MessageCallback)} method.
     * </p>
     *
     * @param subscription Subscription object
     * @param callback     Message callback
     */
    public void subscribe(JsonNode subscription, WebsocketManager.MessageCallback callback) {
        requireWs();
        remapCoinInSubscription(subscription);
        wsManager.subscribe(subscription, callback);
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
     * Unsubscribe (compatible version, using JsonNode).
     *
     * @param subscription Subscription object
     */
    public void unsubscribe(JsonNode subscription) {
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
        if (coin == null) return;

        String resolved = resolveSubscriptionCoin(coin);
        if (!resolved.equals(coin)) {
            if (subscription instanceof TradesSubscription) ((TradesSubscription) subscription).setCoin(resolved);
            else if (subscription instanceof L2BookSubscription) ((L2BookSubscription) subscription).setCoin(resolved);
            else if (subscription instanceof BboSubscription) ((BboSubscription) subscription).setCoin(resolved);
            else if (subscription instanceof CandleSubscription) ((CandleSubscription) subscription).setCoin(resolved);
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
        String type = subscription.get("type").asText();
        boolean requiresCoin = "l2Book".equals(type) || "trades".equals(type) || "candle".equals(type)
                || "bbo".equals(type) || "activeAssetCtx".equals(type);
        if (!requiresCoin) return;
        JsonNode coinNode = subscription.get("coin");
        if (coinNode == null || !coinNode.isTextual()) return;
        String coin = coinNode.asText();
        String resolved = resolveSubscriptionCoin(coin);
        if (!resolved.equals(coin)) {
            ((com.fasterxml.jackson.databind.node.ObjectNode) subscription).put("coin", resolved);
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
                SpotMeta spotMeta = loadSpotMetaCache();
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
    public JsonNode userStakingSummary(String address) {
        return postInfo(payload("delegatorSummary", "user", address));
    }

    /**
     * Query user staking summary (typed).
     *
     * @param address User address
     * @return Typed model DelegatorSummary
     */
    public DelegatorSummary userStakingSummaryTyped(String address) {
        return JSONUtil.convertValue(userStakingSummary(address), DelegatorSummary.class);
    }

    /**
     * Query user staking delegation details (delegations).
     * <p>
     * POST /info
     * </p>
     *
     * @param address User address (42-character hexadecimal format)
     * @return JSON response array, each element contains:
     * <ul>
     * <li>validator - Validator address (string)</li>
     * <li>amount - Delegated amount (float string)</li>
     * <li>lockedUntilTimestamp - Locked until timestamp (int)</li>
     * </ul>
     */
    public JsonNode userStakingDelegations(String address) {
        return postInfo(payload("delegations", "user", address));
    }

    /**
     * Query user staking delegation details (typed).
     *
     * @param address User address
     * @return List of delegations
     */
    public List<Delegation> userStakingDelegationsTyped(String address) {
        return JSONUtil.toList(userStakingDelegations(address), Delegation.class);
    }

    /**
     * Query user historical staking rewards (delegatorRewards).
     * <p>
     * POST /info
     * </p>
     *
     * @param address User address (42-character hexadecimal format)
     * @return JSON response array, each element contains:
     * <ul>
     * <li>time - Timestamp (int)</li>
     * <li>source - Reward source (string)</li>
     * <li>totalAmount - Total reward amount (float string)</li>
     * </ul>
     * @throws HypeError Thrown when the address is not a valid 42-character
     *                   hexadecimal format
     */
    public JsonNode userStakingRewards(String address) {
        return postInfo(payload("delegatorRewards", "user", address));
    }

    /**
     * Query user historical staking rewards (typed).
     *
     * @param address User address
     * @return List of delegator rewards
     */
    public List<DelegatorReward> userStakingRewardsTyped(String address) {
        return JSONUtil.toList(userStakingRewards(address), DelegatorReward.class);
    }

    /**
     * Query delegation history (delegatorHistory).
     * <p>
     * POST /info
     * </p>
     *
     * @param user User address (42-character hexadecimal format)
     * @return JSON response containing detailed history of delegation and
     * undelegation events, including timestamps, transaction hashes, and
     * detailed delta information
     */
    public JsonNode delegatorHistory(String user) {
        return postInfo(payload("delegatorHistory", "user", user));
    }

    /**
     * Query delegation history (typed).
     *
     * @param user User address
     * @return List of delegator history entries
     */
    public List<DelegatorHistoryEntry> delegatorHistoryTyped(String user) {
        return JSONUtil.toList(delegatorHistory(user), DelegatorHistoryEntry.class);
    }

    /**
     * Query approved builders for user
     *
     * @param user User address (42-character hexadecimal format)
     * @return List of approved builders (strings)
     */
    public List<String> approvedBuilders(String user) {
        return JSONUtil.convertValue(postInfo(payload("approvedBuilders", "user", user)),
                TypeFactory.defaultInstance().constructCollectionType(List.class, String.class));
    }

    /**
     * Check builder fee approval
     */
    public Long maxBuilderFee(String user, String builder) {
        return Long.parseLong(postInfo(payload("maxBuilderFee", "user", user, "builder", builder)).asText());
    }
}
