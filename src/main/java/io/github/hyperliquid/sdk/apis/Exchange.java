package io.github.hyperliquid.sdk.apis;

import io.github.hyperliquid.sdk.model.approve.ApproveAgentResponse;
import io.github.hyperliquid.sdk.model.approve.ApproveBuilderFeeResponse;
import io.github.hyperliquid.sdk.model.info.ClearinghouseStateResponse;
import io.github.hyperliquid.sdk.model.info.OrderStatusResponse;
import io.github.hyperliquid.sdk.model.info.SpotMetaResponse;
import io.github.hyperliquid.sdk.model.info.UpdateLeverageResponse;
import io.github.hyperliquid.sdk.model.order.*;
import io.github.hyperliquid.sdk.model.userabstraction.AgentSetAbstractionResponse;
import io.github.hyperliquid.sdk.model.userabstraction.UserAbstractionMode;
import io.github.hyperliquid.sdk.model.userabstraction.UserSetAbstractionResponse;
import io.github.hyperliquid.sdk.model.wallet.ApiWallet;
import io.github.hyperliquid.sdk.utils.*;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static io.github.hyperliquid.sdk.utils.Signing.MAINNET_MULTISIG_CHAIN_ID;


/**
 * Exchange client for Hyperliquid SDK, responsible for order placement,
 * cancellation,
 * transfers, and other L1/L2 operations.
 *
 * <p>
 * This class provides comprehensive functionality for interacting with the
 * Hyperliquid exchange,
 * including:
 * </p>
 * <ul>
 * <li>PlaceOrderResponse management (placement, cancellation, modification)</li>
 * <li>Batch order operations with grouping support</li>
 * <li>Position management (opening, closing, TP/SL)</li>
 * <li>Asset transfers (USD, spot tokens, vault operations)</li>
 * <li>Leverage and margin adjustments</li>
 * <li>Advanced features (builders, agents, multi-signature)</li>
 * <li>Validator operations and protocol-level interactions</li>
 * </ul>
 */
public class Exchange {

    /**
     * User API wallet
     */
    private final ApiWallet apiWallet;

    /**
     * HTTP client
     */
    private final HypeHttpClient hypeHttpClient;

    /**
     * Info client instance
     */
    private final Info info;

    /**
     * Ethereum address (0x prefix)
     */
    private volatile String vaultAddress;

    /**
     * Action expiration timestamp in milliseconds.
     */
    private volatile Long expiresAfter;

    /**
     * Get vault address
     *
     * @return vault address
     */
    public String getVaultAddress() {
        return vaultAddress;
    }

    /**
     * Set vault address
     *
     * @param vaultAddress vault address
     */
    public void setVaultAddress(String vaultAddress) {
        this.vaultAddress = vaultAddress;
    }

    /**
     * Set action expiration timestamp (milliseconds).
     *
     * @param expiresAfter Expiration timestamp; null means no expiration
     */
    public void setExpiresAfter(Long expiresAfter) {
        this.expiresAfter = expiresAfter;
    }

    /**
     * Default slippage, used to calculate slippage price (string)
     */
    private final Map<String, String> defaultSlippageByCoin = new ConcurrentHashMap<>();

    /**
     * Default slippage, used to calculate slippage price (string, e.g., "0.05" for
     * 5%)
     */
    private volatile String defaultSlippage = "0.05";

    /**
     * Construct Exchange client.
     *
     * @param hypeHttpClient HTTP client instance
     * @param wallet         User wallet credentials
     * @param info           Info client instance
     */
    public Exchange(HypeHttpClient hypeHttpClient, ApiWallet wallet, Info info) {
        this.hypeHttpClient = hypeHttpClient;
        this.apiWallet = wallet;
        this.info = info;

    }

    /**
     * Schedule cancellation (scheduleCancel).
     *
     * @param timeMs Millisecond timestamp for cancellation execution; null means
     *               immediate execution
     * @return Default exchange response
     */
    public ExchangeActionResponse scheduleCancel(Long timeMs) {
        return postDefaultAction(action("scheduleCancel", "time", timeMs));
    }

    /**
     * Change leverage
     *
     * @param coinName Coin name
     * @param crossed  Whether cross margin
     * @param leverage Leverage multiple
     * @return UpdateLeverageResponse
     *
     */
    public UpdateLeverageResponse updateLeverage(String coinName, boolean crossed, int leverage) {
        int assetId = ensureAssetId(coinName);
        Map<String, Object> actions = new LinkedHashMap<>() {
            {
                this.put("type", "updateLeverage");
                this.put("asset", assetId);
                this.put("isCross", crossed);
                this.put("leverage", leverage);
            }
        };
        return JSONUtil.convertValue(postAction(actions), UpdateLeverageResponse.class);
    }

    /**
     * Place one protocol-level order.
     *
     * @param request fully specified order request
     * @return typed order response
     */
    public PlaceOrderResponse placeOrder(PlaceOrderRequest request) {
        return placeOrder(request, null);
    }

    /**
     * Place one protocol-level order with optional builder fee and expiration.
     *
     * @param request fully specified order request
     * @param options optional action options
     * @return typed order response
     */
    public PlaceOrderResponse placeOrder(PlaceOrderRequest request, PlaceOrderOptions options) {
        Map<String, Object> action;
        Long expiresAfter;
        try {
            OrderContext ctx = resolveOrderContext(request);
            Map<String, Object> wire = Signing.orderRequestToOrderActionWire(ctx.assetId(), ctx.request());
            action = buildOrderAction(List.of(wire), options == null ? null : options.builderFee());
            expiresAfter = resolveEffectiveExpiresAfter(options == null ? null : options.expiresAfter());
        } catch (RuntimeException e) {
            throw new HypeError.NotSentHypeError(
                    "Place order not sent, preparation failed: " + e.getMessage(), e);
        }
        JsonNode node = postAction(action, expiresAfter);
        rejectIfActionFailed(node);
        return JSONUtil.convertValue(node, PlaceOrderResponse.class);
    }

    /**
     * Place a fully specified bulk-order action.
     *
     * @param request bulk order request
     * @return typed bulk order response
     */
    public BulkPlaceOrderResponse placeOrders(BulkPlaceOrderRequest request) {
        Map<String, Object> action;
        try {
            if (request == null) {
                throw new HypeError("BulkPlaceOrderRequest cannot be null.");
            }
            List<Map<String, Object>> wires = new ArrayList<>(request.orders().size());
            for (PlaceOrderRequest order : request.orders()) {
                PlaceOrderRequest processed = preprocessOrder(order);
                wires.add(Signing.orderRequestToOrderActionWire(resolveOrderAssetId(processed), processed));
            }
            action = buildOrderAction(wires, request.builderFee());
            if (request.priorityGrouping() != null) {
                action.put("grouping", request.priorityGrouping().toWireMap());
            } else if (request.grouping() != null) {
                action.put("grouping", request.grouping().getValue());
            }
        } catch (RuntimeException e) {
            throw new HypeError.NotSentHypeError(
                    "Bulk order not sent, preparation failed: " + e.getMessage(), e);
        }
        JsonNode node = postAction(action);
        rejectIfActionFailed(node);
        return JSONUtil.convertValue(node, BulkPlaceOrderResponse.class);
    }

    /**
     * Resolve a request into an asset id plus normalized protocol request.
     */
    private OrderContext resolveOrderContext(PlaceOrderRequest req) {
        if (req == null) {
            throw new HypeError("PlaceOrderRequest cannot be null.");
        }
        int assetId = switch (req.instrumentType()) {
            case PERP -> ensureAssetId(req.coin());
            case SPOT -> resolveSpotAssetId(req.coin());
        };
        return new OrderContext(assetId, preprocessOrder(req));
    }

    /**
     * Resolve an order request to its Hyperliquid global asset id.
     */
    private int resolveOrderAssetId(PlaceOrderRequest req) {
        if (req == null) {
            throw new HypeError("PlaceOrderRequest cannot be null.");
        }
        return switch (req.instrumentType()) {
            case PERP -> ensureAssetId(req.coin());
            case SPOT -> resolveSpotAssetId(req.coin());
        };
    }

    /**
     * Format order quantity based on asset precision.
     */
    private PlaceOrderRequest formatOrderSize(PlaceOrderRequest req) {
        Integer szDecimals = info.getSzDecimals(req.coin());
        if (szDecimals == null) {
            return req;
        }
        try {
            BigDecimal formatted = new BigDecimal(req.size())
                    .setScale(szDecimals, RoundingMode.DOWN);
            return req.withSize(formatted.toPlainString());
        } catch (NumberFormatException e) {
            throw new HypeError("Invalid order size format: " + req.size()
                    + ". Must be a valid number.", e);
        }
    }

    /**
     * Format limit and trigger prices based on asset precision.
     */
    private PlaceOrderRequest formatOrderPrice(PlaceOrderRequest req) {
        Integer szDecimals = info.getSzDecimals(req.coin());
        if (szDecimals == null) {
            return req;
        }
        boolean isSpot = req.instrumentType() == InstrumentType.SPOT;
        int decimals = Math.max(0, (isSpot ? 8 : 6) - szDecimals);
        PlaceOrderRequest normalized = req;

        if (normalized.limitPx() != null && !normalized.limitPx().isEmpty()) {
            try {
                BigDecimal formatted = new BigDecimal(normalized.limitPx())
                        .round(new MathContext(5, RoundingMode.HALF_UP))
                        .setScale(decimals, RoundingMode.HALF_UP);
                normalized = normalized.withLimitPx(formatted.stripTrailingZeros().toPlainString());
            } catch (NumberFormatException e) {
                throw new HypeError("Invalid limit price format: " + normalized.limitPx()
                        + ". Must be a valid number.", e);
            }
        }

        OrderType type = normalized.orderType();
        if (type != null && type.getTrigger() != null) {
            String triggerPx = type.getTrigger().getTriggerPx();
            if (triggerPx != null && !triggerPx.isEmpty()) {
                try {
                    BigDecimal formatted = new BigDecimal(triggerPx)
                            .round(new MathContext(5, RoundingMode.HALF_UP))
                            .setScale(decimals, RoundingMode.HALF_UP);
                    TriggerOrderType oldTrigger = type.getTrigger();
                    TriggerOrderType newTrigger = new TriggerOrderType(
                            formatted.stripTrailingZeros().toPlainString(),
                            oldTrigger.isMarket(),
                            oldTrigger.getTpslEnum());
                    normalized = normalized.withOrderType(new OrderType(type.getLimit(), newTrigger));
                } catch (NumberFormatException e) {
                    throw new HypeError("Invalid trigger price format: " + triggerPx
                            + ". Must be a valid number.", e);
                }
            }
        }
        return normalized;
    }

    /**
     * Normalize a protocol-level order before signing.
     */
    private PlaceOrderRequest preprocessOrder(PlaceOrderRequest req) {
        if (req == null) {
            throw new HypeError("PlaceOrderRequest cannot be null.");
        }
        PlaceOrderRequest normalized = formatOrderSize(req);
        return formatOrderPrice(normalized);
    }

    /**
     * Build the official order action.
     */
    private Map<String, Object> buildOrderAction(
            List<Map<String, Object>> wires,
            BuilderFee builderFee
    ) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "order");
        action.put("orders", wires);
        action.put("grouping", "na");
        if (builderFee != null) {
            action.put("builder", builderFee.toWireMap());
        }
        return action;
    }

    /**
     * Throw a typed rejection when the exchange returns a request-level error.
     */
    private void rejectIfActionFailed(JsonNode node) {
        if (node != null && "err".equalsIgnoreCase(node.path("status").asString())) {
            JsonNode response = node.get("response");
            throw new HypeError.ActionRejectedHypeError(response == null || response.isNull()
                    ? ""
                    : (response.isTextual() ? response.asString() : response.toString()));
        }
    }

    /**
     * Adjust isolated margin for a coin.
     */
    public ExchangeActionResponse updateIsolatedMargin(String coinName, java.math.BigDecimal amount) {
        if (coinName == null || coinName.isBlank()) {
            throw new HypeError("Isolated margin coin cannot be null or empty.");
        }
        if (amount == null) {
            throw new HypeError("Isolated margin amount cannot be null.");
        }
        long ntli = usdAmountToWireInt(amount);
        int assetId = ensureAssetId(coinName);
        return postDefaultAction(action("updateIsolatedMargin",
                "asset", assetId,
                "isBuy", true,
                "ntli", ntli));
    }

    private long usdAmountToWireInt(java.math.BigDecimal amount) {
        try {
            java.math.BigDecimal wire = amount.movePointRight(6);
            if (wire.stripTrailingZeros().scale() > 0) {
                throw new HypeError("Isolated margin amount has too much precision: " + amount.toPlainString()
                        + ". At most 6 decimals are supported.");
            }
            return wire.longValueExact();
        } catch (ArithmeticException e) {
            throw new HypeError("Isolated margin amount is outside the supported range: " + amount.toPlainString(), e);
        }
    }

    /**
     * Target a specific isolated margin leverage.
     */
    public ExchangeActionResponse topUpIsolatedOnlyMargin(String coin, String leverage) {
        return postDefaultAction(action("topUpIsolatedOnlyMargin",
                "asset", ensureAssetId(coin),
                "leverage", leverage));
    }


    /**
     * CancelOrdersResponse an open order by its order ID (OID).
     *
     * @param coinName Name of the coin/asset (e.g., "ETH")
     * @param oid      The order ID (OID) of the order to cancel
     * @return CancelOrdersResponse response object
     * @throws HypeError If the request fails
     */
    public CancelOrdersResponse cancel(String coinName, long oid) {
        return cancelOrders(List.of(new CancelOrderRequest(coinName, oid)));
    }

    /**
     * CancelOrdersResponse multiple open orders.
     */
    public CancelOrdersResponse cancelOrders(List<CancelOrderRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new HypeError("CancelOrdersResponse request list cannot be null or empty.");
        }
        List<Map<String, Object>> cancelOrders = new ArrayList<>();
        for (CancelOrderRequest request : requests) {
            if (request == null || request.getCoin() == null || request.getCoin().isBlank()
                    || request.getOid() == null || request.getOid() <= 0) {
                throw new HypeError("Each cancel request must contain a coin and positive order id.");
            }
            int assetId = ensureAssetId(request.getCoin());
            Map<String, Object> cancel = new LinkedHashMap<>();
            cancel.put("a", assetId);
            cancel.put("o", request.getOid());
            cancelOrders.add(cancel);
        }
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "cancel");
        action.put("cancels", cancelOrders);
        return JSONUtil.convertValue(postAction(action), CancelOrdersResponse.class);
    }


    /**
     * CancelOrdersResponse an open order by its client order ID (Cloid).
     *
     * @param coinName Name of the coin/asset (e.g., "ETH")
     * @param cloid    The client order ID (Cloid) of the order to cancel
     * @return CancelOrdersResponse response object
     * @throws HypeError If the request fails
     */
    public CancelOrdersResponse cancelByCloid(String coinName, Cloid cloid) {
        return cancelByCloids(List.of(new CancelOrderByCloidRequest(coinName, cloid)));
    }

    /**
     * CancelOrdersResponse multiple open orders by their client order IDs (Cloids).
     */
    public CancelOrdersResponse cancelByCloids(List<CancelOrderByCloidRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new HypeError("CancelOrdersResponse-by-cloid request list cannot be null or empty.");
        }
        List<Map<String, Object>> cancelOrders = new ArrayList<>();
        for (CancelOrderByCloidRequest request : requests) {
            if (request == null || request.getCoin() == null || request.getCoin().isBlank() || request.getCloid() == null) {
                throw new HypeError("Each cancel-by-cloid request must contain a coin and cloid.");
            }
            int assetId = ensureAssetId(request.getCoin());
            Map<String, Object> cancel = new LinkedHashMap<>();
            cancel.put("asset", assetId);
            cancel.put("cloid", request.getCloid().getRaw());
            cancelOrders.add(cancel);
        }
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "cancelByCloid");
        action.put("cancels", cancelOrders);
        return JSONUtil.convertValue(postAction(action), CancelOrdersResponse.class);
    }

    /**
     * Place a TWAP order.
     * <p>
     * When either trigger or stop price is present, {@code details} must be a
     * complete 2-key structure ({@code t} and {@code s} both written, the missing
     * one as explicit {@code null}): the backend's Rust struct ({@code t: Option,
     * s: Option}) serializes every field when re-hashing (None → msgpack nil), so
     * omitting a key makes the client hash diverge and the signature recover to a
     * nonsense address, surfacing as a confusing "User or API Wallet ... does not
     * exist" error. A missing {@code details} entirely (plain market TWAP) is
     * fine — the outer Option is omitted on both sides.
     * </p>
     *
     * @param req TWAP order parameters
     * @return TWAP order response (holds the assigned {@code twapId} on success)
     */
    public TwapOrderResponse twapOrder(TwapOrderRequest req) {
        int assetId = switch (req.getInstrumentType()) {
            case PERP -> ensureAssetId(req.getCoin());
            case SPOT -> resolveSpotAssetId(req.getCoin());
        };
        String sz = formatTwapSize(req.getCoin(), req.getSz());

        Map<String, Object> twap = new LinkedHashMap<>();
        twap.put("a", assetId);
        twap.put("b", req.getIsBuy());
        twap.put("s", sz);
        twap.put("r", req.getReduceOnly() != null ? req.getReduceOnly() : Boolean.FALSE);
        twap.put("m", req.getMinutes());
        twap.put("t", req.getRandomize() != null ? req.getRandomize() : Boolean.FALSE);

        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "twapOrder");
        action.put("twap", twap);

        boolean hasTriggerPx = req.getTriggerPx() != null && !req.getTriggerPx().isEmpty();
        boolean hasStopPx = req.getStopPx() != null && !req.getStopPx().isEmpty();
        if (hasTriggerPx || hasStopPx) {
            Map<String, Object> details = new LinkedHashMap<>();
            if (hasTriggerPx) {
                Map<String, Object> trigger = new LinkedHashMap<>();
                trigger.put("p", Signing.removeTrailingZeros(req.getTriggerPx()));
                trigger.put("a", req.getTriggerAbove() != null ? req.getTriggerAbove() : Boolean.TRUE);
                details.put("t", trigger);
            } else {
                details.put("t", null);
            }
            details.put("s", hasStopPx ? Signing.removeTrailingZeros(req.getStopPx()) : null);
            action.put("details", details);
        }

        return JSONUtil.convertValue(postAction(action), TwapOrderResponse.class);
    }

    /**
     * CancelOrdersResponse a running TWAP order.
     *
     * @param coinName Name of the coin/asset (e.g., "ETH")
     * @param twapId   The TWAP id returned by {@link #twapOrder(TwapOrderRequest)}
     * @return TWAP cancel response
     */
    public TwapCancelResponse twapCancel(String coinName, long twapId) {
        int assetId = ensureAssetId(coinName);
        return JSONUtil.convertValue(postAction(action("twapCancel", "a", assetId, "t", twapId)), TwapCancelResponse.class);
    }

    /**
     * Place a trailing stop order (trailingStop action).
     * <p>
     * The retracement is either a percentage (e.g. {@code "1.234%"}) or an
     * absolute price — exactly one of {@code retracementPct} /
     * {@code retracementPx} must be non-null.
     * </p>
     *
     * @param coin           Name of the coin/asset (e.g., "ETH")
     * @param isBuy          Whether it's a buy order
     * @param sz             Quantity (string)
     * @param reduceOnly     Whether the order is reduce-only
     * @param retracementPct Retracement as a percent string (can be null)
     * @param retracementPx  Retracement as an absolute price string (can be null)
     * @param activationPx   Activation price (can be null, immediate activation)
     * @return Trailing stop order response
     * @throws HypeError If the retracement arguments are not exactly one of pct/px
     */
    public TrailingStopResponse trailingStop(String coin, boolean isBuy, String sz, boolean reduceOnly,
                                           String retracementPct, String retracementPx, String activationPx) {
        if ((retracementPct == null) == (retracementPx == null)) {
            throw new HypeError("Exactly one of retracementPct / retracementPx must be provided");
        }
        Map<String, Object> retracement = new LinkedHashMap<>();
        if (retracementPct != null) {
            retracement.put("pct", retracementPct);
        } else {
            retracement.put("px", retracementPx);
        }
        // activationPx is an explicit nullable field of the action, unlike the
        // key-skipping convention of the action() helper
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "trailingStop");
        action.put("asset", ensureAssetId(coin));
        action.put("isBuy", isBuy);
        action.put("sz", sz);
        action.put("reduceOnly", reduceOnly);
        action.put("retracement", retracement);
        action.put("activationPx", activationPx);
        JsonNode node = postAction(action);
        return convertDefaultOrReject(node, TrailingStopResponse.class);
    }

    /**
     * Rounds a TWAP order's size to the asset's size precision, using the same
     * rule {@link #formatOrderSize(PlaceOrderRequest)} applies to regular orders
     * (flooring, since flooring never risks exceeding the requested notional),
     * then strips trailing zeros so the signed hash matches the backend's
     * canonical form.
     *
     * @param coin Coin name
     * @param sz   Raw size string
     * @return Canonical size string
     */
    private String formatTwapSize(String coin, String sz) {
        if (sz == null || sz.isEmpty()) return sz;
        Integer szDecimals = info.getSzDecimals(coin);
        if (szDecimals == null) return sz;
        try {
            String rounded = new BigDecimal(sz).setScale(szDecimals, RoundingMode.DOWN).toPlainString();
            // Canonical form (no trailing zeros): the backend re-hashes the "s" field
            // with trailing zeros stripped, so "2.0000" would be signed against "2"
            // and rejected as an unknown signer wallet.
            return Signing.removeTrailingZeros(rounded);
        } catch (NumberFormatException e) {
            throw new HypeError("Invalid TWAP order size format: " + sz + ". Must be a valid number.");
        }
    }

    /**
     * Modify an existing order.
     *
     * @param request      The modification request containing new order parameters
     * @param expiresAfter Optional expiration time in milliseconds
     * @return ModifyOrderResponse response object
     * @throws HypeError If the modification fails
     */
    public ModifyOrderResponse modifyOrder(ModifyOrderRequest request, Long expiresAfter) {
        requireModifyRequest(request);
        // Preserve the caller's request object: normalization is local to what is signed.
        ModifyOrderRequest wireRequest = copyModifyRequest(request);
        int assetId = ensureAssetId(wireRequest.getCoin());
        formatModifyOrderSize(wireRequest, info.getSzDecimals(wireRequest.getCoin()));
        formatModifyOrderPrice(wireRequest, info.getSzDecimals(wireRequest.getCoin()), assetId, isSpotAssetId(assetId));
        Map<String, Object> wireAction = Signing.orderRequestToOrderActionWire(assetId, wireRequest);
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "modify");
        action.put("oid", wireRequest.getOid());
        action.put("order", wireAction);
        JsonNode jsonNode = postAction(action, expiresAfter);
        return convertDefaultOrReject(jsonNode, ModifyOrderResponse.class);
    }

    /**
     * Modify an existing order with default expiration.
     *
     * @param request The modification request
     * @return ModifyOrderResponse response object
     * @throws HypeError If the modification fails
     */
    public ModifyOrderResponse modifyOrder(ModifyOrderRequest request) {
        return modifyOrder(request, null);
    }

    /**
     * Modify an order and attach a fresh Cloid to the replacement order.
     * <p>
     * Hyperliquid returns only a default response for a successful modify. This
     * method polls {@code orderStatusByCloid} so callers receive the replacement
     * order's lifecycle instead of having to query open orders manually.
     * </p>
     *
     * @param request modification request; its Cloid is used as the replacement Cloid
     * @return tracked receipt
     */
    public ModifyOrderReceipt modifyOrderTracked(ModifyOrderRequest request) {
        return modifyOrderTracked(request, null, ModifyOrderTrackingOptions.defaults());
    }

    /**
     * Modify an order with a custom expiration and track the replacement order.
     *
     * @param request      modification request
     * @param expiresAfter optional expiration time
     * @return tracked receipt
     */
    public ModifyOrderReceipt modifyOrderTracked(ModifyOrderRequest request, Long expiresAfter) {
        return modifyOrderTracked(request, expiresAfter, ModifyOrderTrackingOptions.defaults());
    }

    /**
     * Modify an order with custom tracking options.
     *
     * @param request modification request
     * @param expiresAfter optional expiration time
     * @param options polling interval and timeout
     * @return tracked receipt; a successful action can still return
     *         {@link ModifyOrderTrackingStatus#TIMEOUT} if polling times out
     */
    public ModifyOrderReceipt modifyOrderTracked(ModifyOrderRequest request, Long expiresAfter,
                                                ModifyOrderTrackingOptions options) {
        requireModifyRequest(request);
        if (options == null) {
            options = ModifyOrderTrackingOptions.defaults();
        }
        ModifyOrderRequest trackedRequest = copyModifyRequest(request);
        Cloid replacementCloid = trackedRequest.getCloid() != null
                ? trackedRequest.getCloid()
                : Cloid.auto();
        trackedRequest.setCloid(replacementCloid);

        ModifyOrderResponse exchangeResponse = modifyOrder(trackedRequest, expiresAfter);
        return pollModifyByCloid(request.getOid(), replacementCloid, exchangeResponse, options);
    }

    private ModifyOrderReceipt pollModifyByCloid(Long oldOid, Cloid cloid, ModifyOrderResponse exchangeResponse,
                                                 ModifyOrderTrackingOptions options) {
        long deadline = System.nanoTime() + options.timeout().toNanos();
        int attempts = 0;
        String lastError = null;

        while (true) {
            attempts++;
            OrderStatusResponse orderStatus = null;
            try {
                orderStatus = info.queryOrderStatusByCloid(apiWallet.getPrimaryWalletAddress(), cloid);
                lastError = null;
                ModifyOrderTrackingStatus status = ModifyOrderReceipt.fromOrderStatus(orderStatus);
                if (status != ModifyOrderTrackingStatus.PENDING) {
                    return new ModifyOrderReceipt(oldOid, cloid, exchangeResponse, status,
                            orderStatus, false, attempts, null);
                }
            } catch (RuntimeException e) {
                lastError = e.getMessage();
            }

            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                return new ModifyOrderReceipt(oldOid, cloid, exchangeResponse,
                        ModifyOrderTrackingStatus.TIMEOUT, orderStatus, true, attempts, lastError);
            }
            sleepInterruptibly(Math.min(options.pollInterval().toMillis(), remaining / 1_000_000L));
        }
    }

    private ModifyOrderRequest copyModifyRequest(ModifyOrderRequest source) {
        ModifyOrderRequest copy = new ModifyOrderRequest();
        copy.setOid(source.getOid());
        copy.setCoin(source.getCoin());
        copy.setBuy(source.getIsBuy());
        copy.setSz(source.getSz());
        copy.setLimitPx(source.getLimitPx());
        copy.setReduceOnly(source.getReduceOnly());
        copy.setCloid(source.getCloid());
        OrderType orderType = source.getOrderType();
        if (orderType != null) {
            if (orderType.getLimit() != null) {
                copy.setOrderType(new LimitOrderType(orderType.getLimit().getTif()));
            } else if (orderType.getTrigger() != null) {
                TriggerOrderType sourceTrigger = orderType.getTrigger();
                copy.setOrderType(new TriggerOrderType(
                        sourceTrigger.getTriggerPx(), sourceTrigger.isMarket(), sourceTrigger.getTpslEnum()));
            }
        }
        return copy;
    }

    private void sleepInterruptibly(long millis) {
        try {
            Thread.sleep(Math.max(0L, millis));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new HypeError("Interrupted while tracking modified order.", e);
        }
    }

    /**
     * Batch modify existing orders.
     *
     * @param requests     List of modification requests
     * @param expiresAfter Optional expiration time in milliseconds
     * @return ModifyOrderResponse response object (status of the batch operation)
     * @throws HypeError If any modification fails
     */
    public ModifyOrderResponse modifyOrders(List<ModifyOrderRequest> requests, Long expiresAfter) {
        if (requests == null || requests.isEmpty()) {
            throw new HypeError("Modification request list cannot be null or empty.");
        }
        List<Map<String, Object>> actions = new ArrayList<>();
        for (ModifyOrderRequest request : requests) {
            requireModifyRequest(request);
            ModifyOrderRequest wireRequest = copyModifyRequest(request);
            int assetId = ensureAssetId(wireRequest.getCoin());
            Integer szDecimals = info.getSzDecimals(wireRequest.getCoin());
            formatModifyOrderSize(wireRequest, szDecimals);
            formatModifyOrderPrice(wireRequest, szDecimals, assetId, isSpotAssetId(assetId));
            actions.add(new LinkedHashMap<>() {
                {
                    put("oid", wireRequest.getOid());
                    put("order", Signing.orderRequestToOrderActionWire(assetId, wireRequest));
                }
            });
        }
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "batchModify");
        action.put("modifies", actions);
        JsonNode jsonNode = postAction(action, expiresAfter);
        return JSONUtil.convertValue(jsonNode, ModifyOrderResponse.class);
    }

    /**
     * Normalize a modification size using the asset's lot size.
     */
    private void formatModifyOrderSize(ModifyOrderRequest request, Integer szDecimals) {
        if (request == null || request.getSz() == null || request.getSz().isEmpty() || szDecimals == null) {
            return;
        }
        try {
            BigDecimal size = new BigDecimal(request.getSz()).setScale(szDecimals, RoundingMode.DOWN);
            request.setSz(Signing.removeTrailingZeros(size.toPlainString()));
        } catch (NumberFormatException e) {
            throw new HypeError("Invalid modify order size format: " + request.getSz()
                    + ". Must be a valid number.");
        }
    }

    /**
     * Normalize a modification price using Hyperliquid tick rules.
     * <p>
     * Perpetual prices use at most 5 significant figures and
     * {@code 6 - szDecimals} decimals; spot uses {@code 8 - szDecimals}.
     * </p>
     */
    private void formatModifyOrderPrice(ModifyOrderRequest request, Integer szDecimals, int assetId, boolean spot) {
        if (request == null || szDecimals == null) {
            return;
        }
        int decimals = Math.max(0, (spot ? 8 : 6) - szDecimals);

        if (request.getLimitPx() != null && !request.getLimitPx().isEmpty()) {
            try {
                BigDecimal price = new BigDecimal(request.getLimitPx())
                        .round(new MathContext(5, RoundingMode.HALF_UP))
                        .setScale(decimals, RoundingMode.HALF_UP);
                request.setLimitPx(Signing.removeTrailingZeros(price.toPlainString()));
            } catch (NumberFormatException e) {
                throw new HypeError("Invalid modify limit price format: " + request.getLimitPx()
                        + ". Must be a valid number.");
            }
        }

        OrderType orderType = request.getOrderType();
        if (orderType != null && orderType.getTrigger() != null) {
            String triggerPx = orderType.getTrigger().getTriggerPx();
            if (triggerPx != null && !triggerPx.isEmpty()) {
                try {
                    BigDecimal normalized = new BigDecimal(triggerPx)
                            .round(new MathContext(5, RoundingMode.HALF_UP))
                            .setScale(decimals, RoundingMode.HALF_UP);
                    TriggerOrderType oldTrigger = orderType.getTrigger();
                    TriggerOrderType newTrigger = new TriggerOrderType(
                            Signing.removeTrailingZeros(normalized.toPlainString()),
                            oldTrigger.isMarket(),
                            oldTrigger.getTpslEnum());
                    request.setOrderType(new OrderType(orderType.getLimit(), newTrigger));
                } catch (NumberFormatException e) {
                    throw new HypeError("Invalid modify trigger price format: " + triggerPx
                            + ". Must be a valid number.");
                }
            }
        }
    }

    private boolean isSpotAssetId(int assetId) {
        return assetId >= 10_000 && assetId < 110_000;
    }

    /**
     * Validate fields required by Hyperliquid's modify action.
     *
     * @param request Modification request
     * @throws HypeError If a required field is missing
     */
    private void requireModifyRequest(ModifyOrderRequest request) {
        if (request == null) {
            throw new HypeError("ModifyOrderRequest cannot be null.");
        }
        if (request.getOid() == null || request.getOid() <= 0) {
            throw new HypeError("ModifyOrderRequest.oid must be a positive number.");
        }
        if (request.getCoin() == null || request.getCoin().isBlank()) {
            throw new HypeError("ModifyOrderRequest.coin cannot be null or empty.");
        }
        if (request.isBuy() == null) {
            throw new HypeError("ModifyOrderRequest.isBuy cannot be null.");
        }
        if (request.getSz() == null || request.getSz().isBlank()) {
            throw new HypeError("ModifyOrderRequest.sz cannot be null or empty.");
        }
        if (request.getLimitPx() == null || request.getLimitPx().isBlank()) {
            throw new HypeError("ModifyOrderRequest.limitPx cannot be null or empty.");
        }
        if (request.getOrderType() == null
                || (request.getOrderType().getLimit() == null && request.getOrderType().getTrigger() == null)) {
            throw new HypeError("ModifyOrderRequest.orderType must contain a limit or trigger order type.");
        }
    }

    /**
     * Batch modify existing orders with default expiration.
     *
     * @param requests List of modification requests
     * @return ModifyOrderResponse response object
     * @throws HypeError If any modification fails
     */
    public ModifyOrderResponse modifyOrders(List<ModifyOrderRequest> requests) {
        return modifyOrders(requests, null);
    }

    /**
     * Build order action (includes grouping:"na" and optional builder).
     *
     * @param wires   PlaceOrderResponse wire list
     * @param builder Optional builder parameters (can be null)
     * @return L1 action Map containing order information and builder data
     */
    private Map<String, Object> buildOrderAction(List<Map<String, Object>> wires, Map<String, Object> builder) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "order");
        action.put("orders", wires);
        action.put("grouping", "na");
        if (builder != null && !builder.isEmpty()) {
            Map<String, Object> filtered = validateAndFilterBuilder(builder);
            if (!filtered.isEmpty()) {
                action.put("builder", filtered);
            }
        }
        return action;
    }

    /**
     * Validate and filter builder parameters.
     * <p>
     * Only retain fields allowed by official documentation:
     * - b (address): Builder address
     * - f (fee): Builder fee (non-negative integer)
     * Other keys will be ignored to avoid 422 deserialization failure.
     * </p>
     *
     * @param builder Original builder parameters
     * @return Filtered builder parameters
     * @throws HypeError Thrown when parameter validation fails
     */
    private Map<String, Object> validateAndFilterBuilder(Map<String, Object> builder) {
        Map<String, Object> filtered = new LinkedHashMap<>();

        // Validate and filter address field b
        if (builder.containsKey("b")) {
            Object bVal = builder.get("b");
            if (bVal instanceof String s) {
                filtered.put("b", s.toLowerCase());
            }
        }

        // Validate and filter fee field f
        if (builder.containsKey("f")) {
            Object fVal = builder.get("f");
            if (!(fVal instanceof Number)) {
                throw new HypeError("builder.f must be a non-negative integer (numeric type)");
            }
            long f = ((Number) fVal).longValue();
            if (f < 0) {
                throw new HypeError("builder.f cannot be negative");
            }
            // Limit a reasonable upper bound to avoid mistakenly passing oversized numbers
            // that cause backend rejection (can be adjusted according to business)
            if (f > 1_000_000L) {
                throw new HypeError("builder.f is too large, please verify the unit and value range");
            }
            filtered.put("f", f);
        }

        return filtered;
    }

    /**
     * Enable Agent-side Dex Abstraction.
     * <p>
     * The server will create or enable an API Wallet (Agent) based on this
     * action for L1 order placement and other operations.
     * </p>
     *
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse agentEnableDexAbstraction() {
        return postDefaultAction(action("agentEnableDexAbstraction"));
    }

    /**
     * Set Agent abstraction mode.
     *
     * @param abstraction Agent abstraction value (valid values: "u", "p", "i")
     *                    one of the strings ["i", "u", "p"] where "i" is "disabled", "u" is "unifiedAccount", and "p" is "portfolioMargin
     * @return AgentSetAbstractionResponse
     * @throws HypeError If the request fails
     */
    public AgentSetAbstractionResponse agentSetAbstraction(String abstraction) {
        JsonNode jsonNode = postAction(action("agentSetAbstraction", "abstraction", abstraction));
        return JSONUtil.convertValue(jsonNode, AgentSetAbstractionResponse.class);
    }

    /**
     * Enable or disable User-side Dex Abstraction.
     *
     * @param user    The user address (0x prefix)
     * @param enabled true to enable, false to disable
     * @return Default exchange response from the exchange
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse userDexAbstraction(String user, boolean enabled) {
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "userDexAbstraction");
        action.put("user", safeLower(user));
        action.put("enabled", enabled);
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());
        // Send in line with _post_action (without redoing L1 signing)
        return postDefaultActionWithSignature(action, signature, nonce);
    }

    /**
     * Create a new sub-account.
     *
     * @param name The name for the new sub-account
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse createSubAccount(String name) {
        return postDefaultActionWithNullVault(action("createSubAccount", "name", name));
    }

    /**
     * Transfer funds between a main account and a sub-account.
     *
     * @param subAccountUser The address of the sub-account (0x prefix)
     * @param isDeposit      true to deposit to sub-account, false to withdraw
     * @param usd            Amount in micro USDC units (e.g., 1,000,000 = 1 USDC)
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse subAccountTransfer(String subAccountUser, boolean isDeposit, long usd) {
        return postDefaultActionWithNullVault(action("subAccountTransfer",
                "subAccountUser", safeLower(subAccountUser),
                "isDeposit", isDeposit,
                "usd", usd));
    }

    /**
     * Transfer USDC to another address (requires user signature).
     *
     * @param amount      Amount to transfer as a string (e.g., "100.0")
     * @param destination Destination wallet address (0x prefix)
     * @return Default exchange response from the exchange
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse usdSend(String amount, String destination) {
        long time = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "usdSend");
        action.put("destination", destination);
        action.put("amount", amount);
        // Use the string directly
        action.put("time", time);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());
        return postDefaultActionWithSignature(action, signature, time);
    }

    /**
     * Transfer spot tokens to another address (spotSend, user signed).
     *
     * @param amount      Amount to transfer (string)
     * @param destination Destination address (0x prefix)
     * @param token       Token name (e.g., "PURR", "USDC")
     * @return Default exchange response from the exchange
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse spotSend(String amount, String destination, String token) {
        long time = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "spotSend");
        action.put("destination", destination);
        action.put("token", token);
        action.put("amount", amount);
        // Use the string directly
        action.put("time", time);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());
        return postDefaultActionWithSignature(action, signature, time);
    }

    /**
     * Withdraw funds from the bridge contract (requires user signature).
     *
     * @param amount      Amount to withdraw as a string (e.g., "50.0")
     * @param destination Destination wallet address (0x prefix)
     * @return Default exchange response from the exchange
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse withdraw3(String amount, String destination) {
        long time = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "withdraw3");
        action.put("destination", destination);
        action.put("amount", amount);
        // Use the string directly
        action.put("time", time);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());
        return postDefaultActionWithSignature(action, signature, time);
    }

    /**
     * Transfer USDC between Spot and Perpetual accounts.
     *
     * @param toPerp true to transfer from Spot to Perp; false to transfer from
     *               Perp to Spot
     * @param amount Amount to transfer as a string (e.g., "100.0")
     * @return Default exchange response from the exchange
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse usdClassTransfer(boolean toPerp, String amount) {
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "usdClassTransfer");
        String strAmount = amount;
        // Already a string
        if (this.vaultAddress != null && !this.vaultAddress.isEmpty()) {
            strAmount = strAmount + " subaccount:" + this.vaultAddress;
        }
        action.put("amount", strAmount);
        action.put("toPerp", toPerp);
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());
        return postDefaultActionWithSignature(action, signature, nonce);
    }

    /**
     * Transfer assets across different DEXs (requires user signature).
     *
     * @param destination    Destination wallet address (0x prefix)
     * @param sourceDex      Source DEX name (e.g., "Hyperliquid")
     * @param destinationDex Destination DEX name
     * @param token          Token name (e.g., "PURR")
     * @param amount         Quantity to transfer as a string (e.g., "1.5")
     * @param fromSubAccount Optional source sub-account address (0x prefix)
     * @return Default exchange response from the exchange
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse sendAsset(String destination, String sourceDex, String destinationDex, String token, String amount,
                                     String fromSubAccount) {
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "sendAsset");
        action.put("destination", destination);
        action.put("sourceDex", sourceDex);
        action.put("destinationDex", destinationDex);
        action.put("token", token);
        action.put("amount", amount);
        String from = fromSubAccount != null ? fromSubAccount : (this.vaultAddress != null ? this.vaultAddress : "");
        action.put("fromSubAccount", from);
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());
        return postDefaultActionWithSignature(action, signature, nonce);
    }

    /**
     * Transfer tokens on behalf of the principal via an agent wallet
     * ({@code agentSendAsset}, L1 action).
     * <p>
     * The destination must match the source address. Use an empty string for
     * {@code sourceDex}/{@code destinationDex} to select the default USDC perp
     * DEX, or {@code "spot"} for the spot account.
     * </p>
     *
     * @param destination     Destination address (0x prefix)
     * @param sourceDex       Source DEX ("" = default perp DEX, "spot" = spot)
     * @param destinationDex  Destination DEX ("" = default perp DEX, "spot" = spot)
     * @param token           Token identifier (e.g. "PURR:0x...")
     * @param amount          Amount to send (not in wei)
     * @param fromSubAccount  Source sub-account address ("" for main account)
     * @return Default exchange response
     * @throws HypeError If validation, signing or the request fails
     */
    public ExchangeActionResponse agentSendAsset(String destination, String sourceDex, String destinationDex,
                                          String token, String amount, String fromSubAccount) {
        if (destination == null || destination.isBlank()) {
            throw new HypeError("Destination cannot be null or empty.");
        }
        if (sourceDex == null || destinationDex == null) {
            throw new HypeError("sourceDex and destinationDex cannot be null (use an empty string for the default DEX).");
        }
        if (token == null || token.isBlank()) {
            throw new HypeError("Token cannot be null or empty.");
        }
        if (amount == null || amount.isBlank()) {
            throw new HypeError("Amount cannot be null or empty.");
        }
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "agentSendAsset");
        action.put("destination", destination);
        action.put("sourceDex", sourceDex);
        action.put("destinationDex", destinationDex);
        action.put("token", token);
        action.put("amount", amount);
        action.put("fromSubAccount", fromSubAccount == null ? "" : fromSubAccount);
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signL1Action(
                apiWallet.getCredentials(), action, null, nonce,
                resolveEffectiveExpiresAfter(null), isMainnet());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", action);
        payload.put("nonce", nonce);
        payload.put("signature", signature);
        payload.put("vaultAddress", null);
        payload.put("expiresAfter", resolveEffectiveExpiresAfter(null));
        return convertDefaultOrReject(hypeHttpClient.post("/exchange", payload), ExchangeActionResponse.class);
    }

    /**
     * Transfer tokens from Core to EVM with an extra data payload
     * ({@code sendToEvmWithData}, user-signed EIP-712).
     * <p>
     * The linked contract must implement {@code ICoreReceiveWithData}. It is the
     * caller's responsibility to ensure the token is properly linked.
     * </p>
     *
     * @param token                 Token identifier (e.g. "PURR:0x...")
     * @param amount                Amount to send as a string
     * @param sourceDex             Source DEX ("" = default perp DEX, "spot" = spot)
     * @param destinationRecipient  Destination recipient in the configured address encoding
     * @param addressEncoding       "hex" or "base58"
     * @param destinationChainId    Destination EVM chain ID
     * @param gasLimit              Gas limit for the linked contract call
     * @param data                  Calldata as a 0x-prefixed hex string
     * @return Default exchange response
     * @throws HypeError If validation, signing or the request fails
     */
    public ExchangeActionResponse sendToEvmWithData(String token, String amount, String sourceDex,
                                             String destinationRecipient, String addressEncoding,
                                             int destinationChainId, long gasLimit, String data) {
        if (token == null || token.isBlank()) {
            throw new HypeError("Token cannot be null or empty.");
        }
        if (amount == null || amount.isBlank()) {
            throw new HypeError("Amount cannot be null or empty.");
        }
        if (sourceDex == null) {
            throw new HypeError("sourceDex cannot be null (use an empty string for the default DEX).");
        }
        if (destinationRecipient == null || destinationRecipient.isBlank()) {
            throw new HypeError("Destination recipient cannot be null or empty.");
        }
        if (!"hex".equals(addressEncoding) && !"base58".equals(addressEncoding)) {
            throw new HypeError("Address encoding must be 'hex' or 'base58'.");
        }
        if (data == null || !data.startsWith("0x")) {
            throw new HypeError("Data must be a 0x-prefixed hex string.");
        }
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "sendToEvmWithData");
        action.put("token", token);
        action.put("amount", amount);
        action.put("sourceDex", sourceDex);
        action.put("destinationRecipient", destinationRecipient);
        action.put("addressEncoding", addressEncoding);
        action.put("destinationChainId", destinationChainId);
        action.put("gasLimit", gasLimit);
        action.put("data", data);
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(), action, isMainnet());
        return postDefaultActionWithSignature(action, signature, nonce);
    }

    /**
     * Approve a maximum fee rate for a builder (requires user signature).
     *
     * @param builder    Builder wallet address (0x prefix)
     * @param maxFeeRate Allowed maximum fee rate as a decimal string
     * @return Default exchange response from the exchange
     * @throws HypeError If signing or the request fails
     */
    public ApproveBuilderFeeResponse approveBuilderFee(String builder, String maxFeeRate) {
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "approveBuilderFee");
        action.put("builder", safeLower(builder));
        action.put("maxFeeRate", maxFeeRate);
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());
        JsonNode jsonNode = postActionWithSignature(action, signature, nonce);
        return JSONUtil.convertValue(jsonNode, ApproveBuilderFeeResponse.class);
    }

    /**
     * Bind a referral code to the account.
     *
     * @param code The referral code to set
     * @return Default exchange response from the exchange
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse setReferrer(String code) {
        return postDefaultActionWithNullVault(action("setReferrer", "code", code));
    }

    /**
     * Delegate or undelegate HYPE tokens to a validator (requires user signature).
     *
     * @param validator    The address of the validator (0x prefix)
     * @param wei          The amount in Wei units to delegate/undelegate
     * @param isUndelegate true to undelegate, false to delegate
     * @return Default exchange response from the exchange
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse tokenDelegate(String validator, long wei, boolean isUndelegate) {
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "tokenDelegate");
        action.put("validator", safeLower(validator));
        action.put("wei", wei);
        action.put("isUndelegate", isUndelegate);
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());
        return postDefaultActionWithSignature(action, signature, nonce);
    }

    /**
     * Convert the current user account to a multi-signature account.
     *
     * @param signersJson A JSON string defining the multi-sig configuration
     * @return Default exchange response from the exchange
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse convertToMultiSigUser(String signersJson) {
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "convertToMultiSigUser");
        action.put("signers", signersJson);
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());
        return postDefaultActionWithSignature(action, signature, nonce);
    }

    /**
     * Convert this wallet to a multi-sig user with a list of authorized signers.
     * <p>
     * Authorized users are sorted internally before the signers JSON is built,
     * matching the Python SDK's {@code convert_to_multi_sig_user}.
     * </p>
     *
     * @param authorizedUsers Authorized signer addresses (42-character hexadecimal format)
     * @param threshold       Required number of signer approvals
     * @return Default exchange response
     */
    public ExchangeActionResponse convertToMultiSigUser(List<String> authorizedUsers, int threshold) {
        List<String> sortedUsers = new ArrayList<>(authorizedUsers);
        Collections.sort(sortedUsers);
        Map<String, Object> signers = new LinkedHashMap<>();
        signers.put("authorizedUsers", sortedUsers);
        signers.put("threshold", threshold);
        String signersJson;
        try {
            signersJson = JSONUtil.writeValueAsString(signers);
        } catch (tools.jackson.core.JacksonException e) {
            throw new HypeError("Failed to serialize multi-sig signers", e);
        }
        return convertToMultiSigUser(signersJson);
    }

    /**
     * Transfer funds to or from a vault.
     *
     * @param vaultAddress The address of the vault (0x prefix)
     * @param isDeposit    true to deposit to the vault, false to withdraw
     * @param usd          Amount in micro USDC units (e.g., 1,000,000 = 1 USDC)
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse vaultTransfer(String vaultAddress, boolean isDeposit, long usd) {
        return postDefaultActionWithNullVault(action("vaultTransfer",
                "vaultAddress", safeLower(vaultAddress),
                "isDeposit", isDeposit,
                "usd", usd));
    }

    /**
     * Deposit native tokens from the user's spot account into staking
     * ({@code cDeposit}, user-signed EIP-712).
     *
     * @param wei Amount of wei to deposit
     * @return Default exchange response
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse cDeposit(long wei) {
        if (wei <= 0) {
            throw new HypeError("cDeposit wei must be positive.");
        }
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "cDeposit");
        action.put("wei", wei);
        action.put("nonce", nonce);
        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(), action, isMainnet());
        return postDefaultActionWithSignature(action, signature, nonce);
    }

    /**
     * Withdraw native tokens from staking into the user's spot account
     * ({@code cWithdraw}, user-signed EIP-712). Withdrawals enter a 7-day
     * unstaking queue.
     *
     * @param wei Amount of wei to withdraw
     * @return Default exchange response
     * @throws HypeError If signing or the request fails
     */
    public ExchangeActionResponse cWithdraw(long wei) {
        if (wei <= 0) {
            throw new HypeError("cWithdraw wei must be positive.");
        }
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "cWithdraw");
        action.put("wei", wei);
        action.put("nonce", nonce);
        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(), action, isMainnet());
        return postDefaultActionWithSignature(action, signature, nonce);
    }

    /**
     * Deposit native tokens into staking with an agent wallet (cDeposit2 action,
     * agent-signed L1).
     *
     * @param wei Amount of wei to deposit
     * @return Default exchange response
     */
    public ExchangeActionResponse cDeposit2(long wei) {
        return postDefaultAction(action("cDeposit2", "wei", wei));
    }

    /**
     * Deposit or withdraw from an HIP-3 DEX's backstop liquidator address
     * (hip3LiquidatorTransfer action).
     *
     * @param dex       HIP-3 DEX name
     * @param ntl       Amount in units of 1e-6 quote tokens
     * @param isDeposit true to deposit, false to withdraw
     * @return Default exchange response
     */
    public ExchangeActionResponse hip3LiquidatorTransfer(String dex, long ntl, boolean isDeposit) {
        return postDefaultAction(action("hip3LiquidatorTransfer",
                "dex", dex,
                "ntl", ntl,
                "isDeposit", isDeposit));
    }

    /**
     * SpotDeploy: Register a new token on the exchange.
     *
     * @param tokenName   Short name of the token (e.g., "PURR")
     * @param szDecimals  Decimals for size/quantity
     * @param weiDecimals Decimals for wei/on-chain amount
     * @param maxGas      Maximum gas allowed for registration
     * @param fullName    Full name of the token (e.g., "Purr")
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse spotDeployRegisterToken(String tokenName, int szDecimals, int weiDecimals, int maxGas, String fullName) {
        Map<String, Object> action = new LinkedHashMap<>();
        Map<String, Object> spec = new LinkedHashMap<>();
        spec.put("name", tokenName);
        spec.put("szDecimals", szDecimals);
        spec.put("weiDecimals", weiDecimals);
        Map<String, Object> registerToken2 = new LinkedHashMap<>();
        registerToken2.put("spec", spec);
        registerToken2.put("maxGas", maxGas);
        registerToken2.put("fullName", fullName);
        action.put("type", "spotDeploy");
        action.put("registerToken2", registerToken2);
        return postDefaultActionWithNullVault(action);
    }

    /**
     * Set the genesis allocation for a newly deployed spot token.
     *
     * @param token               The internal ID of the deployed token
     * @param userAndWei          List of [userAddress, weiAmount] pairs for new
     *                            allocation
     * @param existingTokenAndWei List of [tokenId, weiAmount] pairs for existing
     *                            tokens
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse spotDeployUserGenesis(int token, List<String[]> userAndWei, List<Object[]> existingTokenAndWei) {
        List<List<Object>> userAndWeiWire = new ArrayList<>();
        if (userAndWei != null) {
            for (String[] pair : userAndWei) {
                String user = safeLower(pair[0]);
                String wei = pair[1];
                List<Object> entry = new ArrayList<>();
                entry.add(user);
                entry.add(wei);
                userAndWeiWire.add(entry);
            }
        }
        List<List<Object>> existingWire = new ArrayList<>();
        if (existingTokenAndWei != null) {
            for (Object[] pair : existingTokenAndWei) {
                Integer t = (Integer) pair[0];
                String wei = (String) pair[1];
                List<Object> entry = new ArrayList<>();
                entry.add(t);
                entry.add(wei);
                existingWire.add(entry);
            }
        }

        Map<String, Object> userGenesis = new LinkedHashMap<>();
        userGenesis.put("token", token);
        userGenesis.put("userAndWei", userAndWeiWire);
        userGenesis.put("existingTokenAndWei", existingWire);
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "spotDeploy");
        action.put("userGenesis", userGenesis);
        return postDefaultActionWithNullVault(action);
    }

    /**
     * Enable the freeze privilege for a deployed spot token.
     *
     * @param token The internal ID of the token
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse spotDeployEnableFreezePrivilege(int token) {
        return spotDeployTokenActionInner("enableFreezePrivilege", token);
    }

    /**
     * Revoke the freeze privilege for a deployed spot token.
     *
     * @param token The internal ID of the token
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse spotDeployRevokeFreezePrivilege(int token) {
        return spotDeployTokenActionInner("revokeFreezePrivilege", token);
    }

    /**
     * Freeze or unfreeze a specific user for a deployed spot token.
     *
     * @param token  The internal ID of the token
     * @param user   The address of the user to freeze/unfreeze (0x prefix)
     * @param freeze true to freeze, false to unfreeze
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse spotDeployFreezeUser(int token, String user, boolean freeze) {
        Map<String, Object> freezeUser = new LinkedHashMap<>();
        freezeUser.put("token", token);
        freezeUser.put("user", safeLower(user));
        freezeUser.put("freeze", freeze);
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "spotDeploy");
        action.put("freezeUser", freezeUser);
        return postDefaultActionWithNullVault(action);
    }

    /**
     * Enable a token to be used as a quote token in spot pairs.
     *
     * @param token The internal ID of the token
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse spotDeployEnableQuoteToken(int token) {
        return spotDeployTokenActionInner("enableQuoteToken", token);
    }

    /**
     * SpotDeploy: Generic token operation internal wrapper
     */
    private ExchangeActionResponse spotDeployTokenActionInner(String variant, int token) {
        Map<String, Object> action = new LinkedHashMap<>();
        Map<String, Object> variantObj = new LinkedHashMap<>();
        variantObj.put("token", token);
        action.put("type", "spotDeploy");
        action.put(variant, variantObj);
        return postDefaultActionWithNullVault(action);
    }

    /**
     * Finalize the genesis of a spot token with supply constraints.
     *
     * @param token            The internal ID of the token
     * @param maxSupply        The maximum total supply as a string
     * @param noHyperliquidity true to disable automatic market making
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse spotDeployGenesis(int token, String maxSupply, boolean noHyperliquidity) {
        Map<String, Object> genesis = new LinkedHashMap<>();
        genesis.put("token", token);
        genesis.put("maxSupply", maxSupply);
        if (noHyperliquidity) {
            genesis.put("noHyperliquidity", true);
        }
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "spotDeploy");
        action.put("genesis", genesis);
        return postDefaultActionWithNullVault(action);
    }

    /**
     * Register a new spot trading pair.
     *
     * @param baseToken  The internal ID of the base token
     * @param quoteToken The internal ID of the quote token
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse spotDeployRegisterSpot(int baseToken, int quoteToken) {
        Map<String, Object> register = new LinkedHashMap<>();
        List<Integer> tokens = new ArrayList<>();
        tokens.add(baseToken);
        tokens.add(quoteToken);
        register.put("tokens", tokens);
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "spotDeploy");
        action.put("registerSpot", register);
        return postDefaultActionWithNullVault(action);
    }

    /**
     * Register Hyperliquidity market making for a spot pair.
     *
     * @param spot          The ID of the spot trading pair
     * @param startPx       The starting price for market making
     * @param orderSz       The size of each order level
     * @param nOrders       The number of order levels to create
     * @param nSeededLevels Optional number of levels to seed initially
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    public ExchangeActionResponse spotDeployRegisterHyperliquidity(int spot, double startPx, double orderSz, int nOrders,
                                                            Integer nSeededLevels) {
        Map<String, Object> register = new LinkedHashMap<>();
        register.put("spot", spot);
        register.put("startPx", String.valueOf(startPx));
        register.put("orderSz", String.valueOf(orderSz));
        register.put("nOrders", nOrders);
        if (nSeededLevels != null) {
            register.put("nSeededLevels", nSeededLevels);
        }
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "spotDeploy");
        action.put("registerHyperliquidity", register);
        return postDefaultActionWithNullVault(action);
    }

    /**
     * SpotDeploy: Set deployer trading fee share.
     *
     * @param token Token ID
     * @param share Share ratio (string decimal)
     * @return Default exchange response
     */
    public ExchangeActionResponse spotDeploySetDeployerTradingFeeShare(int token, String share) {
        Map<String, Object> setShare = new LinkedHashMap<>();
        setShare.put("token", token);
        setShare.put("share", share);
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "spotDeploy");
        action.put("setDeployerTradingFeeShare", setShare);
        return postDefaultActionWithNullVault(action);
    }

    /**
     * User authorization and creation of new Agent (API Wallet).
     * <p>
     * Implementation:
     * - Randomly generate 32-byte private key to get agentAddress;
     * - Construct {type:"approveAgent", agentAddress, agentName?, nonce} user
     * signed action;
     * - Sign using
     * signUserSignedAction(primaryType="HyperliquidTransaction:ApproveAgent");
     * - Send to /exchange and return server response with new private key.
     * </p>
     * <p>
     * Note: When name is null, the agentName field is not included in the action.
     *
     * @param name Optional Agent name (for display purposes), can be null
     * @return Server response and generated Agent private key/address
     */
    public ApproveAgentResponse approveAgent(String name) {
        // Generate a fresh random agent wallet (0x-prefixed private key + address)
        Signing.GeneratedWallet agent = Signing.generateWallet();
        String agentPrivateKey = agent.privateKey();
        String agentAddress = agent.address();

        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "approveAgent");
        action.put("agentAddress", agentAddress);
        // Python SDK parity: the agentName field participates in the signature as an
        // empty string when no name is given, and is only stripped from the posted
        // action afterwards — omitting the key while signing breaks the hash.
        action.put("agentName", name != null ? name : "");
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());

        if (name == null) {
            action.remove("agentName");
        }

        JsonNode resp = postActionWithSignature(action, signature, nonce);
        return new ApproveAgentResponse(resp, agentPrivateKey, agentAddress);
    }

    public JsonNode approveAgent(String name, String agentAddress) {
        long nonce = Signing.getTimestampMs();
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "approveAgent");
        action.put("agentAddress", agentAddress);
        action.put("agentName", name != null ? name : "");
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signKnownUserSignedAction(
                apiWallet.getCredentials(),
                action,
                isMainnet());

        if (name == null) {
            action.remove("agentName");
        }
        JsonNode resp = postActionWithSignature(action, signature, nonce);
        return resp;
    }

    /**
     * Unified L1 action sending wrapper (sign and POST to /exchange).
     *
     * <p>
     * Rules:
     * - nonce uses millisecond timestamp;
     * - usdClassTransfer/sendAsset type actions do not include vaultAddress;
     * - Other actions use the set vaultAddress and expiresAfter;
     * - Use Signing.signL1Action to complete TypedData construction and signing.
     *
     * @param action L1 action (Map)
     * @return Default exchange response
     */
    public JsonNode postAction(Map<String, Object> action) {
        return postAction(action, null);
    }

    /**
     * Send L1 action and sign (support custom expiration time).
     * <p>
     * Rules:
     * - nonce uses millisecond timestamp;
     * - usdClassTransfer/sendAsset type actions do not include vaultAddress;
     * - Other actions use the set vaultAddress;
     * - Use Signing.signL1Action to complete TypedData construction and signing.
     *
     * @param action       L1 action (Map)
     * @param expiresAfter PlaceOrderResponse expiration time (milliseconds), null means no expiration
     * @return Default exchange response
     */
    public JsonNode postAction(Map<String, Object> action, Long expiresAfter) {
        long nonce = Signing.getTimestampMs();
        Long effectiveExpiresAfter = resolveEffectiveExpiresAfter(expiresAfter);
        String type = String.valueOf(action.getOrDefault("type", ""));
        String effectiveVault = calculateEffectiveVaultAddress(type);

        Map<String, Object> signature = Signing.signL1Action(
                apiWallet.getCredentials(),
                action,
                effectiveVault,
                nonce,
                effectiveExpiresAfter,
                isMainnet());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", action);
        payload.put("nonce", nonce);
        payload.put("signature", signature);
        if (effectiveVault != null) {
            payload.put("vaultAddress", effectiveVault);
        }
        payload.put("expiresAfter", effectiveExpiresAfter);
        return hypeHttpClient.post("/exchange", payload);
    }

    /**
     * Submit an action with a pre-computed signature to the exchange.
     * <p>
     * This is used by methods that handle user-signed actions (EIP-712) or
     * other specialized signing requirements.
     * </p>
     *
     * @param action    Action Map containing the request data
     * @param signature Map containing the r, s, v components of the signature
     * @param nonce     The nonce used for signing (usually a timestamp)
     * @return Default exchange response from the exchange
     * @throws HypeError If the request fails
     */
    private JsonNode postActionWithSignature(Map<String, Object> action, Map<String, Object> signature, long nonce) {
        String type = String.valueOf(action.getOrDefault("type", ""));
        String effectiveVault = calculateEffectiveVaultAddress(type);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", action);
        payload.put("nonce", nonce);
        payload.put("signature", signature);
        payload.put("vaultAddress", effectiveVault);
        payload.put("expiresAfter", resolveEffectiveExpiresAfter(null));
        return hypeHttpClient.post("/exchange", payload);
    }

    /**
     * Send an L1 action that must be signed with a null vault, mirroring the
     * official Python SDK, which signs these action families with
     * {@code sign_l1_action(..., None, ...)} because the backend ignores the
     * vault for them — signing with a configured vault would be rejected:
     * <ul>
     *   <li>account-level: createSubAccount, subAccountTransfer,
     *       subAccountSpotTransfer, vaultTransfer, setReferrer</li>
     *   <li>deploys &amp; validator ops: spotDeploy*, perpDeploy*,
     *       CValidatorAction, CSignerAction, evmUserModify</li>
     * </ul>
     * <p>
     * The payload still carries the configured vaultAddress field, matching the
     * Python SDK's {@code _post_action} wire format.
     * </p>
     *
     * @param action L1 action map
     * @return Default exchange response
     */
    private JsonNode postActionWithNullVault(Map<String, Object> action) {
        long nonce = Signing.getTimestampMs();
        Long effectiveExpiresAfter = resolveEffectiveExpiresAfter(null);
        Map<String, Object> signature = Signing.signL1Action(
                apiWallet.getCredentials(),
                action,
                null,
                nonce,
                effectiveExpiresAfter,
                isMainnet());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", action);
        payload.put("nonce", nonce);
        payload.put("signature", signature);
        payload.put("vaultAddress", calculateEffectiveVaultAddress(String.valueOf(action.getOrDefault("type", ""))));
        payload.put("expiresAfter", effectiveExpiresAfter);
        return hypeHttpClient.post("/exchange", payload);
    }

    private Long resolveEffectiveExpiresAfter(Long requestExpiresAfter) {
        return requestExpiresAfter != null ? requestExpiresAfter : expiresAfter;
    }

    /**
     * Validate the coin name and return its asset ID.
     *
     * @param coinName Coin name (e.g., "ETH")
     * @return Internal asset ID for the coin
     * @throws HypeError If the coin name is unknown or mapping fails
     */
    private int ensureAssetId(String coinName) {
        if (NumberUtils.isPositiveInt(coinName)) {
            return Integer.parseInt(coinName);
        }
        Integer assetId = info.nameToAsset(coinName);
        if (assetId == null) {
            throw new HypeError("Unknown coin name: " + coinName);
        }
        return assetId;
    }

    /**
     * Resolve spot coin input to canonical spot asset ID.
     */
    private int resolveSpotAssetId(String coin) {
        if (NumberUtils.isPositiveInt(coin)) {
            return Integer.parseInt(coin);
        }
        Integer assetId = info.nameToAsset(coin);
        if (assetId == null || assetId < 10000) {
            throw new HypeError("Invalid spot coin: " + coin);
        }
        return assetId;
    }

    /**

    /**
     * Resolve mid price for a coin key with spot fallback aliases.
     * <p>
     * Lookup order:
     * </p>
     * <ol>
     * <li>Direct key lookup in allMids map.</li>
     * <li>For spot assets, fallback to spot universe symbol key.</li>
     * <li>For spot pairs, fallback to base/quote alias key.</li>
     * </ol>
     *
     * @param coin Coin input
     * @param mids allMids map response
     * @return Mid price string if found; otherwise null
     */
    private String resolveMidPrice(String coin, Map<String, String> mids) {
        // 1. Direct key lookup
        String mid = mids.get(coin);
        if (mid != null) {
            return mid;
        }

        // 2. Uppercase lookup (for non-dex-qualified symbols)
        if (coin != null && coin.indexOf(':') < 0) {
            mid = mids.get(coin.toUpperCase());
            if (mid != null) {
                return mid;
            }
        }

        // 3. Strip dex prefix and lookup (for dex-qualified symbols like "xyz:BTC")
        int colonIdx = coin.indexOf(':');
        if (colonIdx > 0 && colonIdx < coin.length() - 1) {
            String unqualified = coin.substring(colonIdx + 1);
            mid = mids.get(unqualified);
            if (mid != null) {
                return mid;
            }
            mid = mids.get(unqualified.toUpperCase());
            if (mid != null) {
                return mid;
            }
        }

        // 4. Spot asset fallback (assetId >= 10000)
        int assetId = ensureAssetId(coin);
        if (assetId < 10000) {
            return null;
        }

        // Single loadSpotMetaCache call, reused for both universe and tokens lookup
        SpotMetaResponse spotMeta = info.loadSpotMetaCache();
        List<SpotMetaResponse.Universe> universe = spotMeta.getUniverse();
        int spotIndex = assetId - 10000;
        if (universe == null || spotIndex < 0 || spotIndex >= universe.size()) {
            return null;
        }

        SpotMetaResponse.Universe spot = universe.get(spotIndex);
        // Try spot universe name
        if (spot.getName() != null) {
            mid = mids.get(spot.getName());
            if (mid != null) {
                return mid;
            }
        }

        // Try base/quote pair alias (e.g., "BTC/USDC")
        List<SpotMetaResponse.Token> tokens = spotMeta.getTokens();
        if (tokens != null && spot.getTokens() != null && spot.getTokens().size() >= 2) {
            Integer baseTokenIndex = spot.getTokens().get(0);
            Integer quoteTokenIndex = spot.getTokens().get(1);
            if (baseTokenIndex != null && quoteTokenIndex != null
                    && baseTokenIndex >= 0 && baseTokenIndex < tokens.size()
                    && quoteTokenIndex >= 0 && quoteTokenIndex < tokens.size()) {
                String baseName = tokens.get(baseTokenIndex).getName();
                String quoteName = tokens.get(quoteTokenIndex).getName();
                if (baseName != null && quoteName != null) {
                    return mids.get(baseName + "/" + quoteName);
                }
            }
        }
        return null;
    }

    /**
     * Calculate the effective vault address based on the action type.
     * <p>
     * Rules:
     * 1. usdClassTransfer and sendAsset types do not use vaultAddress
     * 2. If vaultAddress is not set, returns null
     * 3. If vaultAddress is the same as the signer address, returns null
     * 4. Otherwise returns the lowercase vaultAddress
     * </p>
     *
     * @param actionType The type of action being performed
     * @return The effective vault address to be used in the request, or null
     */
    private String calculateEffectiveVaultAddress(String actionType) {
        // usdClassTransfer and sendAsset do not use vaultAddress
        if ("usdClassTransfer".equals(actionType) || "sendAsset".equals(actionType)) {
            return null;
        }
        if (vaultAddress == null) {
            return null;
        }
        String effectiveVault = vaultAddress.toLowerCase();
        String signerAddr = apiWallet.getPrimaryWalletAddress().toLowerCase();

        // If vault address is the same as signer address, return null
        if (effectiveVault.equals(signerAddr)) {
            return null;
        }
        return effectiveVault;
    }

    /**
     * Parse Dex Abstraction enabled status from response.
     *
     * @param node Status Default exchange response from the exchange
     * @return true if Dex Abstraction is enabled, false otherwise
     */
    private boolean isDexEnabled(JsonNode node) {
        if (node == null)
            return false;
        if (node.has("enabled"))
            return node.get("enabled").asBoolean(false);
        if (node.has("data") && node.get("data").has("enabled"))
            return node.get("data").get("enabled").asBoolean(false);
        String s = node.toString().toLowerCase();
        return s.contains("\"enabled\":true");
    }

    /**
     * Determine if response status is "ok".
     *
     * @param node Response JSON from the exchange
     * @return true if status is "ok", false otherwise
     */
    private boolean isOk(JsonNode node) {
        return node != null && node.has("status") && "ok".equalsIgnoreCase(node.get("status").asString());
    }

    /**
     * Determine if response indicates an "already set" type error.
     *
     * @param node Response JSON from the exchange
     * @return true if response contains "already set" error, false otherwise
     */
    private boolean isAlreadySet(JsonNode node) {
        return node != null && node.has("status") && "err".equalsIgnoreCase(node.get("status").asString())
                && node.has("response") && node.get("response").isTextual()
                && node.get("response").asString().toLowerCase().contains("already set");
    }

    /**
     * Calculate price with slippage (string version).
     * <p>
     * The slippage-adjusted price is rounded to 5 significant figures and then
     * clamped to the asset's maximum price decimals — 6 for perps (including
     * HIP-3 builder-deployed perps) and 8 for spot, minus the asset's szDecimals —
     * mirroring the official Python SDK's {@code _slippage_price} (see fix #350).
     * </p>
     *
     * @param coin     Coin name (e.g., "ETH", "xyz:SP500")
     * @param isBuy    Whether it's a buy order
     * @param slippage Slippage ratio (e.g., "0.01" for 1%)
     * @return Calculated price as string
     * @throws HypeError If mid price is missing or number format is invalid
     */
    public String computeSlippagePrice(String coin, boolean isBuy, String slippage) {
        return computeSlippagePrice(coin, isBuy, slippage, null);
    }

    /**
     * Calculate price with slippage based on an optional reference price.
     * <p>
     * When {@code referencePx} is null or empty, the cached mid price is used as
     * the reference. Rounding rules are identical to
     * {@link #computeSlippagePrice(String, boolean, String)}.
     * </p>
     *
     * @param coin        Coin name (e.g., "ETH", "xyz:SP500")
     * @param isBuy       Whether it's a buy order
     * @param slippage    Slippage ratio (e.g., "0.01" for 1%)
     * @param referencePx Optional reference price; null or empty uses the cached mid price
     * @return Calculated price as string
     * @throws HypeError If the reference/mid price is missing or number format is invalid
     */
    public String computeSlippagePrice(String coin, boolean isBuy, String slippage, String referencePx) {
        String basePxStr;
        if (referencePx != null && !referencePx.isEmpty()) {
            basePxStr = referencePx;
        } else {
            basePxStr = resolveMidPrice(coin, info.getCachedAllMids(extractDex(coin)));
        }
        if (basePxStr == null) {
            throw new HypeError("Failed to get mid price for coin " + coin
                    + " (allMids returned empty or does not contain the coin)");
        }
        try {
            double basePx = Double.parseDouble(basePxStr);
            double slippageVal = Double.parseDouble(slippage);
            double resultPx = basePx * (isBuy ? (1.0 + slippageVal) : (1.0 - slippageVal));
            return roundSlippagePrice(resultPx, info.nameToAsset(coin), info.getSzDecimals(coin));
        } catch (NumberFormatException e) {
            throw new HypeError("Invalid number format. midPrice: " + basePxStr + ", slippage: " + slippage);
        }
    }

    /**
     * Round a slippage-adjusted price following the official Python SDK's
     * {@code _slippage_price}: 5 significant figures, then clamp the decimal places
     * to 6 (perps, including HIP-3 assets with ID &gt;= 110000) or 8 (spot) minus
     * the asset's szDecimals.
     * <p>
     * Package-private so the rounding rules can be unit tested without network access.
     * </p>
     *
     * @param px         Slippage-adjusted price
     * @param assetId    Global asset ID of the coin
     * @param szDecimals szDecimals of the asset
     * @return Rounded price as plain decimal string
     */
    static String roundSlippagePrice(double px, int assetId, int szDecimals) {
        // Spot assets occupy 10000..110000; HIP-3 builder-deployed perps start at
        // 110000 and must be treated as perps (Python SDK fix #350)
        boolean isSpot = assetId >= 10000 && assetId < 110000;
        int decimals = (isSpot ? 8 : 6) - szDecimals;
        return BigDecimal.valueOf(px)
                .round(new MathContext(5, RoundingMode.HALF_EVEN))
                .setScale(decimals, RoundingMode.HALF_EVEN)
                .toPlainString();
    }

    private String extractDex(String coin) {
        if (coin == null) return null;
        int idx = coin.indexOf(':');
        if (idx > 0 && idx < coin.length() - 1) {
            return coin.substring(0, idx);
        }
        return null;
    }

    /**
     * Set global default slippage ratio.
     *
     * @param slippage Slippage ratio (string, e.g., "0.05" for 5%)
     */
    public void setDefaultSlippage(String slippage) {
        this.defaultSlippage = slippage;
    }

    /**
     * Set default slippage ratio for specified coin (overrides global).
     *
     * @param coin     Coin name
     * @param slippage Slippage ratio (string)
     */
    public void setDefaultSlippage(String coin, String slippage) {
        if (coin != null)
            this.defaultSlippageByCoin.put(coin, slippage);
    }
    /**
     * Close every non-zero perp position with one bulk IOC action.
     *
     * <p>This is the only position-management convenience retained by the SDK.</p>
     *
     * @return bulk order response
     * @throws HypeError when there are no non-zero positions to close
     */
    public BulkPlaceOrderResponse closeAllPositions() {
        ClearinghouseStateResponse state = info.queryClearinghouseState(resolvePositionAccountAddress());
        if (state == null || state.getAssetPositions() == null || state.getAssetPositions().isEmpty()) {
            throw new HypeError("No positions to close.");
        }

        List<PlaceOrderRequest> closeOrders = new ArrayList<>();
        for (ClearinghouseStateResponse.AssetPositions assetPosition : state.getAssetPositions()) {
            ClearinghouseStateResponse.Position position = assetPosition.getPosition();
            if (position == null || position.getCoin() == null || position.getSzi() == null) {
                continue;
            }
            BigDecimal signedSize;
            try {
                signedSize = new BigDecimal(position.getSzi()).stripTrailingZeros();
            } catch (NumberFormatException e) {
                throw new HypeError("Failed to parse position size for "
                        + position.getCoin() + ": " + position.getSzi(), e);
            }
            if (signedSize.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }

            Side closeSide = signedSize.signum() > 0 ? Side.SELL : Side.BUY;
            String slippagePrice = computeSlippagePrice(
                    position.getCoin(),
                    closeSide.isBuy(),
                    resolveSlippage(position.getCoin())
            );
            closeOrders.add(PlaceOrderRequest.reduceOnlyLimit(
                    InstrumentType.PERP,
                    position.getCoin(),
                    closeSide,
                    signedSize.abs().toPlainString(),
                    slippagePrice,
                    Tif.IOC
            ));
        }

        if (closeOrders.isEmpty()) {
            throw new HypeError("No positions to close (all positions are zero).");
        }
        return placeOrders(BulkPlaceOrderRequest.of(closeOrders));
    }

    /**
     * Resolve the account address used for position helpers.
     */
    private String resolvePositionAccountAddress() {
        if (vaultAddress != null && !vaultAddress.isEmpty()) {
            return vaultAddress.toLowerCase();
        }
        return apiWallet.getPrimaryWalletAddress().toLowerCase();
    }

    /**
     * Resolve configured slippage for a coin.
     */
    private String resolveSlippage(String coin) {
        return defaultSlippageByCoin.getOrDefault(coin, defaultSlippage);
    }


    /**
     * Determine if current network is mainnet.
     *
     * @return Returns true if mainnet, false otherwise
     */
    private boolean isMainnet() {
        return Constants.MAINNET_API_URL.equals(hypeHttpClient.getBaseUrl());
    }

    /**
     * Safely convert address to lowercase, handling null values.
     *
     * @param address Address string (can be null)
     * @return Lowercase address or null if input is null
     */
    private String safeLower(String address) {
        return address == null ? null : address.toLowerCase();
    }

    /**
     * Build an action map with type and optional key-value pairs.
     * <p>
     * Null values are automatically skipped, simplifying optional parameter handling.
     * </p>
     *
     * @param type      Action type (e.g., "scheduleCancel", "updateLeverage")
     * @param keyValues Alternating key-value pairs (e.g., "asset", assetId, "isCross", crossed)
     * @return LinkedHashMap containing the action
     */
    private Map<String, Object> action(String type, Object... keyValues) {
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

    // ==================== Spot Sub Account Transfer ====================

    /**
     * Spot sub account transfer.
     * <p>
     * Used to transfer spot tokens between main account and Spot sub account.
     * </p>
     *
     * @param subAccountUser Sub account user address (42-character hexadecimal
     *                       format)
     * @param isDeposit      true means transfer from main account to sub account,
     *                       false means transfer from sub account to main account
     * @param token          Token name (e.g., "USDC", "ETH", etc.)
     * @param amount         Transfer quantity (string format)
     * @return Default exchange response
     */

    public ExchangeActionResponse subAccountSpotTransfer(String subAccountUser, boolean isDeposit, String token, String amount) {
        return postDefaultActionWithNullVault(action("subAccountSpotTransfer",
                "subAccountUser", safeLower(subAccountUser),
                "isDeposit", isDeposit,
                "token", token,
                "amount", amount));
    }

    // ==================== Multi-Signature Operations ====================

    /**
     * Multi-signature operation.
     * <p>
     * Used for multi-signature accounts to execute operations, requiring signatures
     * from multiple signers.
     * </p>
     *
     * @param multiSigUser Multi-signature account address (42-character hexadecimal
     *                     format)
     * @param innerAction  Inner action (actual operation to be executed)
     * @param signatures   List of all signers' signatures (sorted by address)
     * @param nonce        Random number/timestamp
     * @param vaultAddress Vault address (can be null)
     * @return Default exchange response
     */
    public ExchangeActionResponse multiSig(
            String multiSigUser,
            Map<String, Object> innerAction,
            List<Map<String, Object>> signatures,
            long nonce,
            String vaultAddress) {
        // Build multiSig action
        Map<String, Object> multiSigAction = new LinkedHashMap<>();
        multiSigAction.put("type", "multiSig");
        multiSigAction.put("signatureChainId", MAINNET_MULTISIG_CHAIN_ID);
        multiSigAction.put("signatures", signatures);

        // Build payload
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("multiSigUser", multiSigUser.toLowerCase());
        payload.put("outerSigner", apiWallet.getPrimaryWalletAddress().toLowerCase());
        payload.put("action", toMultiSigPayloadAction(innerAction));
        multiSigAction.put("payload", payload);

        // Sign
        Map<String, Object> signature = Signing.signMultiSigAction(
                apiWallet.getCredentials(),
                multiSigAction,
                isMainnet(),
                vaultAddress,
                nonce,
                expiresAfter
        );

        // Send request
        return postDefaultActionWithSignature(multiSigAction, signature, nonce);
    }

    /**
     * Multi-signature operation (simplified version, using current vaultAddress).
     *
     * @param multiSigUser Multi-signature account address
     * @param innerAction  Inner action
     * @param signatures   Signature list
     * @param nonce        Random number/timestamp
     * @return Default exchange response
     */
    public ExchangeActionResponse multiSig(
            String multiSigUser,
            Map<String, Object> innerAction,
            List<Map<String, Object>> signatures,
            long nonce) {
        return multiSig(multiSigUser, innerAction, signatures, nonce, this.vaultAddress);
    }

    /**
     * Rewrite a {@code userSetAbstraction} action nested inside a multiSig payload.
     * <p>
     * The chain requires the short wire values ({@code "i"}/{@code "u"}/{@code "p"})
     * instead of the full action values ({@code "disabled"}/{@code "unifiedAccount"}/
     * {@code "portfolioMargin"}) when the action is embedded in a multiSig payload.
     * This mirrors the official Python SDK's {@code _multi_sig_payload_action}; all
     * other actions pass through unchanged.
     * </p>
     *
     * @param innerAction Inner action map
     * @return Payload action map (the same map instance when no rewrite is needed)
     */
    private static Map<String, Object> toMultiSigPayloadAction(Map<String, Object> innerAction) {
        if (!"userSetAbstraction".equals(innerAction.get("type"))) {
            return innerAction;
        }
        if (!(innerAction.get("abstraction") instanceof String abstraction)) {
            return innerAction;
        }
        UserAbstractionMode mode = UserAbstractionMode.fromValue(abstraction);
        if (mode == null) {
            return innerAction;
        }
        Map<String, Object> payloadAction = new LinkedHashMap<>(innerAction);
        payloadAction.put("abstraction", mode.getWireValue());
        return payloadAction;
    }

    /**
     * PerpDeploy register asset.
     *
     * @param dex           Perp dex name
     * @param maxGas        Maximum gas
     * @param coin          Asset symbol
     * @param szDecimals    Size decimals
     * @param oraclePx      Oracle price
     * @param marginTableId Margin table ID
     * @param onlyIsolated  Whether only isolated margin is allowed
     * @param schema        Optional schema map with keys: fullName, collateralToken, oracleUpdater
     * @return Default exchange response
     */
    public ExchangeActionResponse perpDeployRegisterAsset(
            String dex,
            Integer maxGas,
            String coin,
            int szDecimals,
            String oraclePx,
            int marginTableId,
            boolean onlyIsolated,
            Map<String, Object> schema) {
        Map<String, Object> schemaWire = null;
        if (schema != null) {
            schemaWire = new LinkedHashMap<>();
            schemaWire.put("fullName", schema.get("fullName"));
            schemaWire.put("collateralToken", schema.get("collateralToken"));
            Object oracleUpdater = schema.get("oracleUpdater");
            schemaWire.put("oracleUpdater", oracleUpdater == null ? null : String.valueOf(oracleUpdater).toLowerCase());
        }

        Map<String, Object> assetRequest = new LinkedHashMap<>();
        assetRequest.put("coin", coin);
        assetRequest.put("szDecimals", szDecimals);
        assetRequest.put("oraclePx", oraclePx);
        assetRequest.put("marginTableId", marginTableId);
        assetRequest.put("onlyIsolated", onlyIsolated);

        Map<String, Object> registerAsset = new LinkedHashMap<>();
        registerAsset.put("maxGas", maxGas);
        registerAsset.put("assetRequest", assetRequest);
        registerAsset.put("dex", dex);
        registerAsset.put("schema", schemaWire);

        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "perpDeploy");
        action.put("registerAsset", registerAsset);
        return postDefaultActionWithNullVault(action);
    }

    /**
     * PerpDeploy Oracle settings.
     * <p>
     * Used for Oracle price updates in Builder-deployed perp dex.
     * </p>
     *
     * @param dex             Perp dex name
     * @param oraclePxs       Oracle price Map (coin name -> price string)
     * @param allMarkPxs      Mark price list (each element is a map of coin to price)
     * @param externalPerpPxs External perpetual price Map (coin name -> price
     *                        string)
     * @return Default exchange response
     */

    public ExchangeActionResponse perpDeploySetOracle(
            String dex,
            Map<String, String> oraclePxs,
            List<Map<String, String>> allMarkPxs,
            Map<String, String> externalPerpPxs) {
        // 1. Sort oraclePxs
        List<List<String>> oraclePxsWire = new ArrayList<>();
        if (oraclePxs != null) {
            List<Map.Entry<String, String>> sorted = new ArrayList<>(oraclePxs.entrySet());
            sorted.sort(Map.Entry.comparingByKey());
            for (Map.Entry<String, String> entry : sorted) {
                oraclePxsWire.add(Arrays.asList(entry.getKey(), entry.getValue()));
            }
        }

        // 2. Sort markPxs
        List<List<List<String>>> markPxsWire = new ArrayList<>();
        if (allMarkPxs != null) {
            for (Map<String, String> markPxs : allMarkPxs) {
                List<List<String>> markWire = new ArrayList<>();
                List<Map.Entry<String, String>> sorted = new ArrayList<>(markPxs.entrySet());
                sorted.sort(Map.Entry.comparingByKey());
                for (Map.Entry<String, String> entry : sorted) {
                    markWire.add(Arrays.asList(entry.getKey(), entry.getValue()));
                }
                markPxsWire.add(markWire);
            }
        }

        // 3. Sort externalPerpPxs
        List<List<String>> externalPerpPxsWire = new ArrayList<>();
        if (externalPerpPxs != null) {
            List<Map.Entry<String, String>> sorted = new ArrayList<>(externalPerpPxs.entrySet());
            sorted.sort(Map.Entry.comparingByKey());
            for (Map.Entry<String, String> entry : sorted) {
                externalPerpPxsWire.add(Arrays.asList(entry.getKey(), entry.getValue()));
            }
        }

        // 4. Construct action
        Map<String, Object> setOracle = new LinkedHashMap<>();
        setOracle.put("dex", dex);
        setOracle.put("oraclePxs", oraclePxsWire);
        setOracle.put("markPxs", markPxsWire);
        setOracle.put("externalPerpPxs", externalPerpPxsWire);

        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "perpDeploy");
        action.put("setOracle", setOracle);

        return postDefaultActionWithNullVault(action);
    }

    /**
     * EVM BigBlocks switch.
     * <p>
     * Used to enable/disable EVM Big Blocks functionality.
     * </p>
     *
     * @param enable true means enable, false means disable
     * @return Default exchange response
     */
    public ExchangeActionResponse useBigBlocks(boolean enable) {
        return postDefaultActionWithNullVault(action("evmUserModify", "usingBigBlocks", enable));
    }

    // ==================== C Validator Operations (Professional Features)
    // ====================

    /**
     * C Validator registration.
     * <p>
     * Used to register new validator nodes in the Hyperliquid consensus protocol.
     * This is a professional feature for advanced users who want to participate
     * in network validation and earn rewards.
     * </p>
     *
     * <p>
     * <strong>Important considerations:</strong>
     * </p>
     * <ul>
     * <li>Requires significant technical expertise to operate a validator node</li>
     * <li>Validators must maintain high uptime and network connectivity</li>
     * <li>Risks include slashing penalties for malicious or negligent behavior</li>
     * <li>Initial staking amount should be carefully considered</li>
     * <li>Commission rates affect validator competitiveness and earnings</li>
     * </ul>
     *
     * @param nodeIp              Node IP address (publicly accessible endpoint)
     * @param name                Validator name (public identifier)
     * @param description         Validator description (public information)
     * @param delegationsDisabled Whether to disable delegations from other users
     * @param commissionBps       Commission ratio in basis points (1 bps = 0.01%)
     * @param signer              Signer address (responsible for signing blocks)
     * @param unjailed            Whether to unjail (set to false for new
     *                            validators)
     * @param initialWei          Initial staking amount in wei (minimum required
     *                            stake)
     * @return Default exchange response containing transaction details and validator status
     * @see #cValidatorChangeProfile(String, String, String, boolean, Boolean,
     * Integer, String)
     * @see #cValidatorUnregister()
     */
    public ExchangeActionResponse cValidatorRegister(
            String nodeIp,
            String name,
            String description,
            boolean delegationsDisabled,
            int commissionBps,
            String signer,
            boolean unjailed,
            long initialWei) {
        // Construct profile
        Map<String, Object> nodeIpMap = new LinkedHashMap<>();
        nodeIpMap.put("Ip", nodeIp);

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("node_ip", nodeIpMap);
        profile.put("name", name);
        profile.put("description", description);
        profile.put("delegations_disabled", delegationsDisabled);
        profile.put("commission_bps", commissionBps);
        profile.put("signer", signer);

        // Build register
        Map<String, Object> register = new LinkedHashMap<>();
        register.put("profile", profile);
        register.put("unjailed", unjailed);
        register.put("initial_wei", initialWei);

        // Build action
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "CValidatorAction");
        action.put("register", register);

        return postDefaultActionWithNullVault(action);
    }

    /**
     * C Validator change configuration.
     * <p>
     * Used to modify validator node configuration information. All parameters can
     * be null, only non-null parameters are updated.
     * </p>
     *
     * @param nodeIp             Node IP address (can be null)
     * @param name               Validator name (can be null)
     * @param description        Validator description (can be null)
     * @param unjailed           Whether to unjail
     * @param disableDelegations Whether to disable queryDelegations(can be null)
     * @param commissionBps      Commission ratio (can be null)
     * @param signer             Signer address (can be null)
     * @return Default exchange response
     */
    public ExchangeActionResponse cValidatorChangeProfile(
            String nodeIp,
            String name,
            String description,
            boolean unjailed,
            Boolean disableDelegations,
            Integer commissionBps,
            String signer) {
        // Construct changeProfile
        Map<String, Object> changeProfile = new LinkedHashMap<>();

        if (nodeIp != null) {
            Map<String, Object> nodeIpMap = new LinkedHashMap<>();
            nodeIpMap.put("Ip", nodeIp);
            changeProfile.put("node_ip", nodeIpMap);
        } else {
            changeProfile.put("node_ip", null);
        }

        changeProfile.put("name", name);
        changeProfile.put("description", description);
        changeProfile.put("unjailed", unjailed);
        changeProfile.put("disable_delegations", disableDelegations);
        changeProfile.put("commission_bps", commissionBps);
        changeProfile.put("signer", signer);

        // Build action
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "CValidatorAction");
        action.put("changeProfile", changeProfile);

        return postDefaultActionWithNullVault(action);
    }

    /**
     * C Validator unregistration.
     * <p>
     * Used to unregister validator nodes.
     * </p>
     *
     * @return Default exchange response
     */
    public ExchangeActionResponse cValidatorUnregister() {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "CValidatorAction");
        action.put("unregister", null);

        return postDefaultActionWithNullVault(action);
    }

    /**
     * C Signer jail self.
     * <p>
     * Used for validators to actively jail their own signers.
     * </p>
     *
     * @return Default exchange response
     */
    public ExchangeActionResponse cSignerJailSelf() {
        return cSignerInner("jailSelf");
    }

    /**
     * C Signer unjail self.
     * <p>
     * Used for validators to remove the jailed status of their signers.
     * </p>
     *
     * @return Default exchange response
     */
    public ExchangeActionResponse cSignerUnjailSelf() {
        return cSignerInner("unjailSelf");
    }

    /**
     * Internal implementation of C Signer operations.
     *
     * @param variant Operation type (jailSelf or unjailSelf)
     * @return Default exchange response
     */
    private ExchangeActionResponse cSignerInner(String variant) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "CSignerAction");
        action.put(variant, null);

        return postDefaultActionWithNullVault(action);
    }

    /**
     * Noop test operation.
     * <p>
     * Used to test signatures and network connectivity, without executing any
     * actual operations.
     * </p>
     *
     * @param nonce Random number/timestamp
     * @return Default exchange response
     */
    public ExchangeActionResponse noop(long nonce) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "noop");

        // Sign with a custom nonce
        String effectiveVault = vaultAddress;
        if (effectiveVault != null) {
            effectiveVault = effectiveVault.toLowerCase();
            String signerAddr = apiWallet.getPrimaryWalletAddress().toLowerCase();
            if (effectiveVault.equals(signerAddr)) {
                effectiveVault = null;
            }
        }

        Map<String, Object> signature = Signing.signL1Action(
                apiWallet.getCredentials(),
                action,
                effectiveVault,
                nonce,
                // Python SDK parity: noop signs with self.expires_after, not null
                resolveEffectiveExpiresAfter(null),
                isMainnet());

        return postDefaultActionWithSignature(action, signature, nonce);
    }

    /**
     * Split quote tokens into Yes and No outcome shares (userOutcome
     * splitOutcome).
     *
     * @param outcome Outcome index
     * @param amount  Amount of quote tokens to split (string)
     * @return Default exchange response
     */
    public ExchangeActionResponse splitOutcome(int outcome, String amount) {
        Map<String, Object> split = new LinkedHashMap<>();
        split.put("outcome", outcome);
        split.put("amount", amount);
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "userOutcome");
        action.put("splitOutcome", split);
        return postDefaultAction(action);
    }

    /**
     * Merge Yes and No outcome shares back into quote tokens (userOutcome
     * mergeOutcome).
     *
     * @param outcome Outcome index
     * @param amount  Amount to merge (string); null means the maximum possible
     * @return Default exchange response
     */
    public ExchangeActionResponse mergeOutcome(int outcome, String amount) {
        Map<String, Object> merge = new LinkedHashMap<>();
        merge.put("outcome", outcome);
        merge.put("amount", amount);
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "userOutcome");
        action.put("mergeOutcome", merge);
        return postDefaultAction(action);
    }

    /**
     * Merge Yes shares of every outcome of a question into quote tokens
     * (userOutcome mergeQuestion).
     *
     * @param question Question index
     * @param amount   Amount to merge (string); null means the maximum possible
     * @return Default exchange response
     */
    public ExchangeActionResponse mergeQuestion(int question, String amount) {
        Map<String, Object> merge = new LinkedHashMap<>();
        merge.put("question", question);
        merge.put("amount", amount);
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "userOutcome");
        action.put("mergeQuestion", merge);
        return postDefaultAction(action);
    }

    /**
     * Convert No shares of one outcome into Yes shares of every other outcome
     * of the same question (userOutcome negateOutcome).
     *
     * @param question Question index
     * @param outcome  Outcome index to negate
     * @param amount   Amount to convert (string)
     * @return Default exchange response
     */
    public ExchangeActionResponse negateOutcome(int question, int outcome, String amount) {
        Map<String, Object> negate = new LinkedHashMap<>();
        negate.put("question", question);
        negate.put("outcome", outcome);
        negate.put("amount", amount);
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "userOutcome");
        action.put("negateOutcome", negate);
        return postDefaultAction(action);
    }

    /**
     * Reserve additional actions to increase the address-based rate limit
     * (reserveRequestWeight action).
     * <p>
     * The destination field is skipped in hashing when unset (it is only
     * included to pay for another L1 user).
     * </p>
     *
     * @param weight      Amount of rate limit weight to reserve
     * @param destination Optional L1 user to pay for (can be null)
     * @return Default exchange response
     */
    public ExchangeActionResponse reserveRequestWeight(long weight, String destination) {
        return postDefaultAction(action("reserveRequestWeight",
                "weight", weight,
                "destination", destination));
    }

    /**
     * Vote on the risk-free rate for the aligned quote asset
     * (validatorL1Stream action, validators only).
     *
     * @param riskFreeRate Risk-free rate as a string (e.g. "0.04" for 4%)
     * @return Default exchange response
     */
    public ExchangeActionResponse validatorL1Stream(String riskFreeRate) {
        return postDefaultAction(action("validatorL1Stream", "riskFreeRate", riskFreeRate));
    }

    /**
     * Authorize an AQAv2 role for a token (authorizeAqav2Role action).
     *
     * @param token Token index (e.g. 0 for USDC)
     * @param role  Role to authorize ("technical" or "treasury")
     * @return Default exchange response
     */
    public ExchangeActionResponse authorizeAqav2Role(int token, String role) {
        return postDefaultAction(action("authorizeAqav2Role", "token", token, "role", role));
    }

    /**
     * Claim referral/staking rewards (claimRewards action).
     *
     * @return Default exchange response
     */
    public ExchangeActionResponse claimRewards() {
        return postDefaultAction(action("claimRewards"));
    }

    /**
     * Post an L1 action expecting a default response, mapping the
     * {@code {"status":"err","response":"<message>"}} failure shape (a bare
     * string, incompatible with the success shape) to an
     * {@link HypeError.ActionRejectedHypeError}.
     */
    private ExchangeActionResponse postDefaultAction(Map<String, Object> action) {
        return convertDefaultOrReject(postAction(action), ExchangeActionResponse.class);
    }

    /**
     * Post an L1 action that must be signed with a null vault, expecting a
     * default response.
     */
    private ExchangeActionResponse postDefaultActionWithNullVault(Map<String, Object> action) {
        return convertDefaultOrReject(postActionWithNullVault(action), ExchangeActionResponse.class);
    }

    /**
     * Post an action with a pre-computed signature, expecting a default
     * response.
     */
    private ExchangeActionResponse postDefaultActionWithSignature(Map<String, Object> action, Map<String, Object> signature,
                                                           long nonce) {
        return convertDefaultOrReject(postActionWithSignature(action, signature, nonce), ExchangeActionResponse.class);
    }

    /**
     * Convert a /exchange response of the default family (or reject its error
     * shape).
     */
    private <T> T convertDefaultOrReject(JsonNode node, Class<T> type) {
        if (node != null && "err".equalsIgnoreCase(node.path("status").asString())) {
            JsonNode resp = node.get("response");
            throw new HypeError.ActionRejectedHypeError(
                    resp == null || resp.isNull() ? "" : (resp.isTextual() ? resp.asString() : resp.toString()));
        }
        return JSONUtil.convertValue(node, type);
    }

    /**
     * Submit a gossip priority bid for a validator gossip slot.
     * <p>
     * The bid is signed as a regular L1 action and submitted to the exchange,
     * mirroring the official Python SDK's {@code gossip_priority_bid}.
     * </p>
     *
     * @param slotId Gossip slot ID to bid on
     * @param ip     IP address associated with the bid
     * @param maxGas Maximum gas offered for the bid
     * @return Default exchange response
     */
    public ExchangeActionResponse gossipPriorityBid(int slotId, String ip, int maxGas) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "gossipPriorityBid");
        action.put("slotId", slotId);
        action.put("ip", ip);
        action.put("maxGas", maxGas);
        return postDefaultAction(action);
    }

    /**
     * Set User Abstraction
     *
     * @param user                User address
     * @param userAbstractionMode Abstraction level
     * @param signatureChainId    Optional EIP-712 chain ID in hexadecimal format for wallet signing context
     * @return Default exchange response
     */
    public UserSetAbstractionResponse userSetAbstraction(String user, UserAbstractionMode userAbstractionMode, String signatureChainId) {
        Map<String, Object> action = new LinkedHashMap<>();
        long nonce = Signing.getTimestampMs();
        action.put("type", "userSetAbstraction");
        action.put("user", safeLower(user));
        action.put("abstraction", userAbstractionMode.getValue());
        action.put("nonce", nonce);

        Map<String, Object> signature = Signing.signUserSetAbstractionAction(
                apiWallet.getCredentials(),
                action,
                signatureChainId,
                isMainnet());
        JsonNode jsonNode = postActionWithSignature(action, signature, nonce);
        return JSONUtil.convertValue(jsonNode, UserSetAbstractionResponse.class);
    }

    /**
     * Set User Abstraction
     *
     * @param user                User address
     * @param userAbstractionMode Abstraction level
     * @return Default exchange response
     */
    public UserSetAbstractionResponse userSetAbstraction(String user, UserAbstractionMode userAbstractionMode) {
        return userSetAbstraction(user, userAbstractionMode, null);
    }
}
