package io.github.hyperliquid.sdk.utils;

import io.github.hyperliquid.sdk.error.HypeError;
import io.github.hyperliquid.sdk.model.wallet.GeneratedWallet;
import io.github.hyperliquid.sdk.model.wallet.ApiWallet;

import io.github.hyperliquid.sdk.model.order.*;
import io.github.hyperliquid.sdk.model.sign.SignRequest;
import org.msgpack.core.MessageBufferPacker;
import org.msgpack.core.MessagePack;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.Hash;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Signature and conversion utilities (covering core functions: floating-point conversion, order wire conversion, action hashing, EIP-712 signing).
 * <p>
 * Design objectives:
 * - Enforce strict 20-byte address validation in addressToBytes; no truncation or padding fallback;
 * - Supplement key methods with detailed documentation, including @return and @throws annotations for IDE-friendly hints and secondary development.
 * <p>
 * PlaceOrderResponse placement / cancellation / all Exchange trading behaviors: must use sign_l1_action (i.e., L1 action signing process — msgpack(action) → actionHash → construct phantom agent → sign phantom agent with EIP-712).
 * <p>
 * Fund/management operations (USD/USDT transfers, approve agent, withdraw/deposit, etc., requiring explicit user asset authorization): must use sign_user_signed_action (i.e., directly sign action with EIP-712, chainId = 0x66eee, no phantom agent).
 */
public final class Signing {

    /**
     * Process-local last nonce by signer address. Hyperliquid tracks nonces per
     * signer (the private key address, not the primary/vault/subaccount address),
     * so the allocator is intentionally keyed by signer rather than wallet object.
     */
    private static final ConcurrentHashMap<String, AtomicLong> LAST_NONCE_BY_SIGNER =
            new ConcurrentHashMap<>();

    /**
     * Default signature chain ID for user-signed actions.
     * <p>
     * The Python SDK hardcodes {@code 0x66eee} for every user-signed action
     * regardless of network ("signatureChainId is the chain used by the wallet
     * to sign and can be any chain"; {@code hyperliquidChain} is what pins the
     * environment to Mainnet/Testnet). Mainnet and testnet therefore share this
     * default. Explicit caller-provided values (e.g. via
     * {@code userSetAbstraction(..., signatureChainId)}) still take precedence.
     * </p>
     */
    private static final String DEFAULT_USER_SIGNATURE_CHAIN_ID = "0x66eee";

    /**
     * Multi-signature chain IDs (different from user signature chain IDs).
     * <p>
     * The Python SDK hardcodes the signature chain ID of the multiSig envelope to
     * {@code 0x66eee} regardless of the network, so a testnet variant is not needed.
     * </p>
     */
    public static final String MAINNET_MULTISIG_CHAIN_ID = "0x66eee";

    private static final String TYPE_USER_DEX_ABSTRACTION = "userDexAbstraction";
    private static final String TYPE_USD_SEND = "usdSend";
    private static final String TYPE_SPOT_SEND = "spotSend";
    private static final String TYPE_WITHDRAW = "withdraw3";
    private static final String TYPE_USD_CLASS_TRANSFER = "usdClassTransfer";
    private static final String TYPE_SEND_ASSET = "sendAsset";
    private static final String TYPE_APPROVE_BUILDER_FEE = "approveBuilderFee";
    private static final String TYPE_SET_REFERRER = "setReferrer";
    private static final String TYPE_TOKEN_DELEGATE = "tokenDelegate";
    private static final String TYPE_CONVERT_TO_MULTI_SIG_USER = "convertToMultiSigUser";
    private static final String TYPE_APPROVE_AGENT = "approveAgent";
    private static final String TYPE_USER_SET_ABSTRACTION = "userSetAbstraction";
    private static final String TYPE_C_DEPOSIT = "cDeposit";
    private static final String TYPE_C_WITHDRAW = "cWithdraw";
    private static final String TYPE_SEND_TO_EVM_WITH_DATA = "sendToEvmWithData";

    private static final String USER_DEX_ABSTRACTION_PRIMARY_TYPE = "HyperliquidTransaction:UserDexAbstraction";
    private static final String USD_SEND_PRIMARY_TYPE = "HyperliquidTransaction:UsdSend";
    private static final String SPOT_SEND_PRIMARY_TYPE = "HyperliquidTransaction:SpotSend";
    private static final String WITHDRAW_PRIMARY_TYPE = "HyperliquidTransaction:Withdraw";
    private static final String USD_CLASS_TRANSFER_PRIMARY_TYPE = "HyperliquidTransaction:UsdClassTransfer";
    private static final String SEND_ASSET_PRIMARY_TYPE = "HyperliquidTransaction:SendAsset";
    private static final String APPROVE_BUILDER_FEE_PRIMARY_TYPE = "HyperliquidTransaction:ApproveBuilderFee";
    private static final String SET_REFERRER_PRIMARY_TYPE = "HyperliquidTransaction:SetReferrer";
    private static final String TOKEN_DELEGATE_PRIMARY_TYPE = "HyperliquidTransaction:TokenDelegate";
    private static final String CONVERT_TO_MULTI_SIG_USER_PRIMARY_TYPE = "HyperliquidTransaction:ConvertToMultiSigUser";
    private static final String APPROVE_AGENT_PRIMARY_TYPE = "HyperliquidTransaction:ApproveAgent";
    private static final String USER_SET_ABSTRACTION_PRIMARY_TYPE = "HyperliquidTransaction:UserSetAbstraction";
    private static final String C_DEPOSIT_PRIMARY_TYPE = "HyperliquidTransaction:CDeposit";
    private static final String C_WITHDRAW_PRIMARY_TYPE = "HyperliquidTransaction:CWithdraw";
    private static final String SEND_TO_EVM_WITH_DATA_PRIMARY_TYPE = "HyperliquidTransaction:SendToEvmWithData";

    /**
     * Create a field definition for EIP-712 typed data.
     *
     * @param name Field name
     * @param type Field type (e.g., "string", "address", "bool", "uint64")
     * @return Field definition map
     */
    private static Map<String, Object> field(String name, String type) {
        return Map.of("name", name, "type", type);
    }

    private static final List<Map<String, Object>> USER_DEX_ABSTRACTION_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("user", "address"),
            field("enabled", "bool"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> USD_SEND_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("destination", "string"),
            field("amount", "string"),
            field("time", "uint64"));
    private static final List<Map<String, Object>> SPOT_SEND_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("destination", "string"),
            field("token", "string"),
            field("amount", "string"),
            field("time", "uint64"));
    private static final List<Map<String, Object>> WITHDRAW_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("destination", "string"),
            field("amount", "string"),
            field("time", "uint64"));
    private static final List<Map<String, Object>> USD_CLASS_TRANSFER_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("amount", "string"),
            field("toPerp", "bool"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> SEND_ASSET_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("destination", "string"),
            field("sourceDex", "string"),
            field("destinationDex", "string"),
            field("token", "string"),
            field("amount", "string"),
            field("fromSubAccount", "string"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> APPROVE_BUILDER_FEE_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("maxFeeRate", "string"),
            field("builder", "address"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> SET_REFERRER_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("code", "string"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> TOKEN_DELEGATE_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("validator", "address"),
            field("wei", "uint64"),
            field("isUndelegate", "bool"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> CONVERT_TO_MULTI_SIG_USER_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("signers", "string"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> APPROVE_AGENT_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("agentAddress", "address"),
            field("agentName", "string"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> USER_SET_ABSTRACTION_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("user", "address"),
            field("abstraction", "string"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> C_DEPOSIT_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("wei", "uint64"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> C_WITHDRAW_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("wei", "uint64"),
            field("nonce", "uint64"));
    private static final List<Map<String, Object>> SEND_TO_EVM_WITH_DATA_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("token", "string"),
            field("amount", "string"),
            field("sourceDex", "string"),
            field("destinationRecipient", "string"),
            field("addressEncoding", "string"),
            field("destinationChainId", "uint32"),
            field("gasLimit", "uint64"),
            field("data", "bytes"),
            field("nonce", "uint64"));
    /**
     * Sign types for the multiSig envelope, mirroring the Python SDK's
     * {@code MULTI_SIG_ENVELOPE_SIGN_TYPES}.
     */
    private static final List<Map<String, Object>> MULTI_SIG_ENVELOPE_SIGN_TYPES = List.of(
            field("hyperliquidChain", "string"),
            field("multiSigActionHash", "bytes32"),
            field("nonce", "uint64"));

    private static final Map<String, UserSignedActionSpec> USER_SIGNED_ACTION_SPECS = Map.ofEntries(
            Map.entry(TYPE_USER_DEX_ABSTRACTION, new UserSignedActionSpec(USER_DEX_ABSTRACTION_PRIMARY_TYPE, USER_DEX_ABSTRACTION_SIGN_TYPES)),
            Map.entry(TYPE_USD_SEND, new UserSignedActionSpec(USD_SEND_PRIMARY_TYPE, USD_SEND_SIGN_TYPES)),
            Map.entry(TYPE_SPOT_SEND, new UserSignedActionSpec(SPOT_SEND_PRIMARY_TYPE, SPOT_SEND_SIGN_TYPES)),
            Map.entry(TYPE_WITHDRAW, new UserSignedActionSpec(WITHDRAW_PRIMARY_TYPE, WITHDRAW_SIGN_TYPES)),
            Map.entry(TYPE_USD_CLASS_TRANSFER, new UserSignedActionSpec(USD_CLASS_TRANSFER_PRIMARY_TYPE, USD_CLASS_TRANSFER_SIGN_TYPES)),
            Map.entry(TYPE_SEND_ASSET, new UserSignedActionSpec(SEND_ASSET_PRIMARY_TYPE, SEND_ASSET_SIGN_TYPES)),
            Map.entry(TYPE_APPROVE_BUILDER_FEE, new UserSignedActionSpec(APPROVE_BUILDER_FEE_PRIMARY_TYPE, APPROVE_BUILDER_FEE_SIGN_TYPES)),
            Map.entry(TYPE_SET_REFERRER, new UserSignedActionSpec(SET_REFERRER_PRIMARY_TYPE, SET_REFERRER_SIGN_TYPES)),
            Map.entry(TYPE_TOKEN_DELEGATE, new UserSignedActionSpec(TOKEN_DELEGATE_PRIMARY_TYPE, TOKEN_DELEGATE_SIGN_TYPES)),
            Map.entry(TYPE_CONVERT_TO_MULTI_SIG_USER, new UserSignedActionSpec(CONVERT_TO_MULTI_SIG_USER_PRIMARY_TYPE, CONVERT_TO_MULTI_SIG_USER_SIGN_TYPES)),
            Map.entry(TYPE_APPROVE_AGENT, new UserSignedActionSpec(APPROVE_AGENT_PRIMARY_TYPE, APPROVE_AGENT_SIGN_TYPES)),
            Map.entry(TYPE_USER_SET_ABSTRACTION, new UserSignedActionSpec(USER_SET_ABSTRACTION_PRIMARY_TYPE, USER_SET_ABSTRACTION_SIGN_TYPES)),
            Map.entry(TYPE_C_DEPOSIT, new UserSignedActionSpec(C_DEPOSIT_PRIMARY_TYPE, C_DEPOSIT_SIGN_TYPES)),
            Map.entry(TYPE_C_WITHDRAW, new UserSignedActionSpec(C_WITHDRAW_PRIMARY_TYPE, C_WITHDRAW_SIGN_TYPES)),
            Map.entry(TYPE_SEND_TO_EVM_WITH_DATA, new UserSignedActionSpec(SEND_TO_EVM_WITH_DATA_PRIMARY_TYPE, SEND_TO_EVM_WITH_DATA_SIGN_TYPES)));


    private Signing() {
    }

    /**
     * Convert floating-point number to string representation.
     * Rules:
     * - First format the value to 8 decimal places;
     * - If the difference between formatted and original value >= 1e-12, throw an exception (avoid unacceptable rounding);
     * - Normalize by removing trailing zeros and scientific notation;
     * - Normalize "-0" to "0".
     *
     * @param value Floating-point value
     * @return String representation
     * @throws IllegalArgumentException Thrown when rounding error exceeds threshold
     */
    public static String floatToWire(double value) {
        // Format string to 8 decimal places
        String rounded = String.format(java.util.Locale.US, "%.8f", value);
        double roundedDouble = Double.parseDouble(rounded);
        if (Math.abs(roundedDouble - value) >= 1e-12) {
            throw new IllegalArgumentException("floatToWire causes rounding: " + value);
        }
        // Normalize using BigDecimal, removing trailing zeros and scientific notation
        BigDecimal normalized = new BigDecimal(rounded).stripTrailingZeros();
        String s = normalized.toPlainString();
        if ("-0".equals(s)) {
            s = "0";
        }
        return s;
    }

    /**
     * Strip trailing zeros from a decimal string ("2.0000" -> "2", "0.500" -> "0.5"),
     * matching the canonical form Hyperliquid's backend hashes "p"/"s" fields in.
     * Strings without a fractional part are returned unchanged.
     *
     * @param value Decimal string
     * @return Canonical decimal string
     */
    public static String removeTrailingZeros(String value) {
        if (value == null || value.indexOf('.') < 0) {
            return value;
        }
        String stripped = value.replaceFirst("\\.?0+$", "");
        return "-0".equals(stripped) ? "0" : stripped;
    }

    /**
     * Convert floating-point number to integer for hashing (magnified by 1e8).
     * <p>
     * Rules:
     * - with_decimals = x * 10^8;
     * - If |round(with_decimals) - with_decimals| >= 1e-3, throw an exception (avoid unacceptable rounding);
     * - Return the rounded integer value.
     *
     * @param value Floating-point
     * @return Magnified integer (long)
     * @throws IllegalArgumentException Thrown when rounding error exceeds threshold
     */
    public static long floatToIntForHashing(double value) {
        return floatToInt(value, 8);
    }

    /**
     * USD precision conversion: Magnify by 1e6 and round, used for USD-type transfer signing.
     *
     * @param value Amount
     * @return Magnified integer
     */
    public static long floatToUsdInt(double value) {
        return floatToInt(value, 6);
    }

    /**
     * Generic integer conversion: Magnify by 10^power and round.
     * <p>
     * Rules:
     * - with_decimals = x * 10^power;
     * - If |round(with_decimals) - with_decimals| >= 1e-3, throw an exception;
     * - Return the rounded integer value.
     *
     * @param value Floating-point
     * @param power Exponent of magnification factor (e.g., 8 means 1e8)
     * @return Magnified integer
     * @throws IllegalArgumentException Thrown when rounding error exceeds threshold
     */
    public static long floatToInt(double value, int power) {
        double withDecimals = value * Math.pow(10, power);
        double rounded = Math.rint(withDecimals); // Rounding to nearest even
        if (Math.abs(rounded - withDecimals) >= 1e-3) {
            throw new IllegalArgumentException("floatToInt causes rounding: " + value);
        }
        return (long) Math.round(withDecimals);
    }

    /**
     * Get current millisecond timestamp.
     *
     * @return Millisecond timestamp
     */
    public static long getTimestampMs() {
        return System.currentTimeMillis();
    }

    /**
     * Allocate the next exchange nonce for the supplied API wallet's signer.
     * <p>
     * The returned value is monotonic within this JVM and unique for the signer,
     * even when multiple threads submit actions concurrently. It fast-forwards to
     * the current timestamp when the system clock moves forward and increments
     * from the last allocated nonce otherwise.
     * </p>
     * <p>
     * This allocator does not coordinate across processes. Follow Hyperliquid's
     * guidance and use a separate API wallet for each trading process.
     * </p>
     *
     * @param wallet wallet whose signing credentials allocate the nonce
     * @return signer-scoped monotonic nonce in milliseconds
     * @throws HypeError if wallet credentials or signer address are missing
     */
    public static long nextNonce(ApiWallet wallet) {
        if (wallet == null || wallet.getCredentials() == null) {
            throw new HypeError("Wallet credentials are required to allocate a nonce.");
        }
        return nextNonce(wallet.getCredentials().getAddress());
    }

    /**
     * Allocate the next exchange nonce for a signer address.
     *
     * @param signerAddress address of the private key that will sign the action
     * @return signer-scoped monotonic nonce in milliseconds
     * @throws HypeError if signer address is null or blank
     */
    public static long nextNonce(String signerAddress) {
        if (signerAddress == null || signerAddress.trim().isEmpty()) {
            throw new HypeError("Signer address cannot be null or empty.");
        }
        String signer = signerAddress.trim().toLowerCase(Locale.ROOT);
        long now = getTimestampMs();
        return LAST_NONCE_BY_SIGNER
                .computeIfAbsent(signer, key -> new AtomicLong(now - 1))
                .updateAndGet(last -> Math.max(last + 1, now));
    }


    /**
     * Generate a fresh random wallet (32-byte private key + derived address).
     *
     * @return Generated wallet with 0x-prefixed private key and address
     */
    public static GeneratedWallet generateWallet() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String privateKey = "0x" + Numeric.toHexStringNoPrefix(bytes);
        String address = Credentials.create(privateKey).getAddress();
        return new GeneratedWallet(privateKey, address);
    }

    /**
     * Convert order type to wire structure (Map).
     *
     * @param orderType PlaceOrderResponse type
     * @return Map structure for serialization
     */
    public static Object orderTypeToWire(OrderType orderType) {
        if (orderType == null) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        if (orderType.getLimit() != null) {
            Map<String, Object> limitObj = new LinkedHashMap<>();
            limitObj.put("tif", orderType.getLimit().getTif().getValue());
            out.put("limit", limitObj);
        }
        if (orderType.getTrigger() != null) {
            Map<String, Object> trigObj = new LinkedHashMap<>();
            trigObj.put("isMarket", orderType.getTrigger().isMarket());
            // Important: triggerPx must also be converted via floatToWire
            String triggerPx = orderType.getTrigger().getTriggerPx();
            if (triggerPx != null && !triggerPx.isEmpty()) {
                trigObj.put("triggerPx", floatToWire(Double.parseDouble(triggerPx)));
            }
            trigObj.put("tpsl", orderType.getTrigger().getTpsl());
            out.put("trigger", trigObj);
        }
        return out.isEmpty() ? null : out;
    }

    /**
     * Convert order request to wire structure (OrderWire).
     * <p>
     * Note: sz and limitPx are string types, but must be converted to floatToWire standard format when signing.
     *
     * @param coinId Integer asset ID
     * @param req    PlaceOrderResponse request
     * @return OrderWire
     */
    public static OrderWire orderRequestToOrderWire(int coinId, PlaceOrderRequest req) {
        return orderRequestToOrderWire(coinId, req.isBuy(), req.size(), req.limitPx(), req.orderType(), req.reduceOnly(), req.cloid());
    }

    public static OrderWire orderRequestToOrderWire(int coinId, ModifyOrderRequest req) {
        return orderRequestToOrderWire(coinId, req.isBuy(), req.getSz(), req.getLimitPx(), req.getOrderType(), req.getReduceOnly(), req.getCloid());
    }

    public static Map<String, Object> orderRequestToOrderActionWire(int coinId, PlaceOrderRequest req) {
        return orderRequestToOrderActionWire(coinId, req.isBuy(), req.size(), req.limitPx(), req.orderType(), req.reduceOnly(), req.cloid());
    }

    public static Map<String, Object> orderRequestToOrderActionWire(int coinId, ModifyOrderRequest req) {
        return orderRequestToOrderActionWire(coinId, req.isBuy(), req.getSz(), req.getLimitPx(), req.getOrderType(), req.getReduceOnly(), req.getCloid());
    }

    public static OrderWire orderRequestToOrderWire(Integer coin,
                                                    Boolean isBuy,
                                                    String sz,
                                                    String limitPx,
                                                    OrderType orderType,
                                                    Boolean reduceOnly,
                                                    Cloid cloid) {
        String szStr = toWireFloat(sz);
        String pxStr = toWireFloat(limitPx);
        Object orderTypeWire = orderTypeToWire(orderType);
        return new OrderWire(coin, isBuy, szStr, pxStr, orderTypeWire, reduceOnly, cloid);
    }

    public static Map<String, Object> orderRequestToOrderActionWire(Integer coin,
                                                                    Boolean isBuy,
                                                                    String sz,
                                                                    String limitPx,
                                                                    OrderType orderType,
                                                                    Boolean reduceOnly,
                                                                    Cloid cloid) {
        String szStr = toWireFloat(sz);
        String pxStr = toWireFloat(limitPx);
        Object orderTypeWire = orderTypeToWire(orderType);
        return buildOrderActionWire(coin, isBuy, szStr, pxStr, orderTypeWire, reduceOnly, cloid);
    }

    private static String toWireFloat(String val) {
        if (val == null || val.isEmpty()) {
            return null;
        }
        return floatToWire(Double.parseDouble(val));
    }

    /**
     * Calculate L1 action hash.
     * Structure: msgpack(action) + 8-byte nonce + vaultAddress flag and address + expiresAfter flag and value ->
     * keccak256.
     *
     * @param action       Action object (Map/POJO)
     * @param nonce        Random number/timestamp
     * @param vaultAddress Optional vault address (0x prefixed address or null)
     * @param expiresAfter Optional expiration time (milliseconds)
     * @return 32-byte hash
     */
    public static byte[] actionHash(Object action, long nonce, String vaultAddress, Long expiresAfter) {
        // Action hash serialization and concatenation rules:
        // 1) MessagePack Map encoding of action (preserving insertion order);
        // 2) Directly append 8-byte big-endian raw bytes of nonce;
        // 3) vaultAddress: null -> append single byte 0x00; non-null -> append 0x01 followed by 20-byte address;
        // 4) expiresAfter: only when non-null, append single byte 0x00 + 8-byte big-endian raw bytes;
        try {
            byte[] actionMsgpack = packAsMsgpack(action);

            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream(actionMsgpack.length + 64);
            // Write msgpack-encoded action
            baos.write(actionMsgpack);

            // Append nonce 8 bytes (big-endian)
            byte[] nonceBytes = java.nio.ByteBuffer.allocate(8).putLong(nonce).array();
            baos.write(nonceBytes);

            // Append vaultAddress flag and address
            if (vaultAddress == null) {
                baos.write(new byte[]{0x00});
            } else {
                baos.write(new byte[]{0x01});
                byte[] addrBytes = addressToBytes(vaultAddress);
                if (addrBytes.length != 20) {
                    throw new IllegalArgumentException("vaultAddress must be 20 bytes");
                }
                baos.write(addrBytes);
            }

            if (expiresAfter != null) {
                baos.write(new byte[]{0x00});
                byte[] expBytes = java.nio.ByteBuffer.allocate(8).putLong(expiresAfter).array();
                baos.write(expBytes);
            }

            byte[] preimage = baos.toByteArray();
            return Hash.sha3(preimage);
        } catch (Exception e) {
            throw new HypeError("Failed to compute action hash: " + e.getMessage());
        }
    }

    /**
     * Encode any Java object using MessagePack serialization.
     * Supports Map (recommended to use LinkedHashMap to maintain insertion order), List, String, numbers, boolean, and null.
     */
    private static byte[] packAsMsgpack(Object obj) throws java.io.IOException {
        MessageBufferPacker packer = MessagePack.newDefaultBufferPacker();
        writeMsgpack(packer, obj);
        packer.close();
        return packer.toByteArray();
    }

    @SuppressWarnings("unchecked")
    private static void writeMsgpack(MessageBufferPacker packer, Object obj) throws java.io.IOException {
        switch (obj) {
            case null -> {
                packer.packNil();
                return;
            }
            case Map<?, ?> ignored -> {
                Map<Object, Object> map = (Map<Object, Object>) obj;
                packer.packMapHeader(map.size());
                for (Map.Entry<Object, Object> e : map.entrySet()) {
                    String key = String.valueOf(e.getKey());
                    Object val = e.getValue();
                    // Hyperliquid's backend re-hashes "p"/"s" string fields in canonical
                    // form (trailing zeros stripped, e.g. "2.0000" -> "2"); every
                    // reference SDK normalizes them before hashing. Skipping this
                    // produced signatures that recovered to a random address
                    // ("User or API Wallet 0x... does not exist") for actions whose
                    // p/s strings carried trailing zeros.
                    if (("p".equals(key) || "s".equals(key)) && val instanceof String str) {
                        val = removeTrailingZeros(str);
                    }
                    // Key encoded as string
                    packer.packString(key);
                    writeMsgpack(packer, val);
                }
                return;
            }
            case List<?> ignored -> {
                List<Object> list = (List<Object>) obj;
                packer.packArrayHeader(list.size());
                for (Object o : list) {
                    writeMsgpack(packer, o);
                }
                return;
            }
            case String s -> {
                packer.packString(s);
                return;
            }
            case Integer i -> {
                packer.packInt(i);
                return;
            }
            case Long l -> {
                packer.packLong(l);
                return;
            }
            case Double v -> {
                packer.packDouble(v);
                return;
            }
            case Float v -> {
                packer.packDouble(v.doubleValue());
                return;
            }
            case Boolean b -> {
                packer.packBoolean(b);
                return;
            }

            // Other types (e.g., custom POJOs) uniformly converted to Map or String
            case OrderWire ow -> {
                Map<String, Object> m = new LinkedHashMap<>();
                // Key order: a, b, p, s, r, t, (c last)
                m.put("a", ow.coin);
                m.put("b", ow.isBuy);
                if (ow.limitPx != null)
                    m.put("p", ow.limitPx);
                m.put("s", ow.sz);
                m.put("r", ow.reduceOnly);
                if (ow.orderType != null)
                    m.put("t", ow.orderType);
                if (ow.cloid != null)
                    m.put("c", ow.cloid.getRaw());
                writeMsgpack(packer, m);
                return;
            }
            default -> {
            }
        }
        // Fallback to string representation
        packer.packString(String.valueOf(obj));
    }


    /**
     * Convert an Ethereum address string to its 20-byte representation.
     * <p>
     * The address must be exactly 20 bytes (40 hexadecimal characters), with or
     * without the {@code 0x} prefix. This strict check is intentional: accepting
     * truncated or left-padded addresses would silently sign a different owner.
     * </p>
     *
     * @param address Ethereum address
     * @return 20-byte representation of the address
     * @throws IllegalArgumentException Thrown when address is null, non-hexadecimal, or not 20 bytes
     */
    public static byte[] addressToBytes(String address) {
        if (address == null) {
            throw new IllegalArgumentException("address must not be null");
        }
        String clean = Numeric.cleanHexPrefix(address);
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("address must not be empty");
        }
        final byte[] full;
        try {
            full = Numeric.hexStringToByteArray(clean);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("address contains non-hex characters: " + address, e);
        }
        if (full.length != 20) {
            throw new IllegalArgumentException(
                    "address must be exactly 20 bytes (40 hex chars), got " + full.length + " bytes");
        }
        return full;
    }

    /**
     * Sign L1 action for user (EIP-712 Typed Data).
     *
     * @param credentials User credentials (private key)
     * @return r/s/v hexadecimal signature
     * @throws HypeError Thrown when serialization or signing process encounters exceptions (wraps underlying exception information)
     */
    public static Map<String, Object> signTypedData(Credentials credentials, String typedDataJson) {
        // Use standard EIP-712 structured data encoding and signing.
        try {
            org.web3j.crypto.StructuredDataEncoder encoder = new org.web3j.crypto.StructuredDataEncoder(typedDataJson);
            byte[] digest = encoder.hashStructuredData();
            // Pure EIP-712 non-prefixed implementation: sign the EIP-712 structured-data digest directly, without any additional hash or prefix.
            // Sign.signMessage(byte[], ECKeyPair, false) skips the built-in hashing step and performs ECDSA signing directly on the input bytes.
            Sign.SignatureData sig = Sign.signMessage(digest, credentials.getEcKeyPair(), false);
            String r = Numeric.toHexString(sig.getR());
            String s = Numeric.toHexString(sig.getS());
            int vInt = new java.math.BigInteger(1, sig.getV()).intValue();
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("r", r);
            out.put("s", s);
            out.put("v", vInt);
            return out;
        } catch (Exception e) {
            throw new HypeError("Failed to sign typed data: " + e.getMessage());
        }
    }

    /**
     * Construct Phantom Agent for L1 action signing.
     */
    public static Map<String, Object> constructPhantomAgent(byte[] hash, boolean isMainnet) {
        Map<String, Object> agent = new LinkedHashMap<>();
        agent.put("source", isMainnet ? "a" : "b");
        // bytes32 expressed as 0x-prefixed hexadecimal string, compatible with web3j StructuredDataEncoder
        agent.put("connectionId", Numeric.toHexString(hash));
        return agent;
    }

    /**
     * Generate EIP-712 TypedData JSON for L1 action.
     */
    public static String l1PayloadJson(Map<String, Object> phantomAgent) {
        Map<String, Object> domain = new LinkedHashMap<>();
        domain.put("chainId", 1337);
        domain.put("name", "Exchange");
        domain.put("verifyingContract", "0x0000000000000000000000000000000000000000");
        domain.put("version", "1");

        List<Map<String, Object>> agentTypes = new ArrayList<>();
        agentTypes.add(Map.of("name", "source", "type", "string"));
        agentTypes.add(Map.of("name", "connectionId", "type", "bytes32"));

        List<Map<String, Object>> eipTypes = new ArrayList<>();
        eipTypes.add(Map.of("name", "name", "type", "string"));
        eipTypes.add(Map.of("name", "version", "type", "string"));
        eipTypes.add(Map.of("name", "chainId", "type", "uint256"));
        eipTypes.add(Map.of("name", "verifyingContract", "type", "address"));

        Map<String, Object> types = new LinkedHashMap<>();
        types.put("Agent", agentTypes);
        types.put("EIP712Domain", eipTypes);

        Map<String, Object> full = new LinkedHashMap<>();
        full.put("domain", domain);
        full.put("types", types);
        full.put("primaryType", "Agent");
        full.put("message", phantomAgent);
        try {
            return JSONUtil.writeValueAsString(full);
        } catch (tools.jackson.core.JacksonException e) {
            throw new HypeError("Failed to build typed data json: " + e.getMessage());
        }
    }

    /**
     * Sign L1 action (complete process): calculate actionHash -> construct phantom agent -> generate EIP-712 typed data
     * -> sign.
     */
    public static Map<String, Object> signL1Action(Credentials credentials, Object action, String vaultAddress,
                                                   long nonce, Long expiresAfter, boolean isMainnet) {
        byte[] hash = actionHash(action, nonce, vaultAddress, expiresAfter);
        Map<String, Object> agent = constructPhantomAgent(hash, isMainnet);
        String typedJson = l1PayloadJson(agent);
        return signTypedData(credentials, typedJson);
    }

    /**
     * Construct EIP-712 TypedData JSON for user-signed action.
     * Description:
     * - primaryType is the specific transaction type, e.g., "HyperliquidTransaction:UsdSend".
     * - payloadTypes is the list of field type definitions for that transaction type, e.g., USD_SEND_SIGN_TYPES.
     * - action is the message body, which must contain "signatureChainId" (hexadecimal string, e.g., 0x66eee) and
     * "hyperliquidChain" ("Mainnet" or "Testnet").
     *
     * @param primaryType  Primary type name
     * @param payloadTypes Field type definition list
     * @param action       Action message (must contain signatureChainId and hyperliquidChain)
     * @return EIP-712 TypedData JSON string
     */
    public static String userSignedPayloadJson(String primaryType, List<Map<String, Object>> payloadTypes,
                                               Map<String, Object> action) {
        // Parse the hexadecimal string of signatureChainId to integer chain ID
        Object sigChainIdObj = action.get("signatureChainId");
        if (sigChainIdObj == null) {
            throw new HypeError("signatureChainId missing in user-signed action");
        }
        String sigChainIdHex = String.valueOf(sigChainIdObj);
        int chainId;
        try {
            chainId = new java.math.BigInteger(sigChainIdHex.replace("0x", ""), 16).intValue();
        } catch (Exception e) {
            throw new HypeError("Invalid signatureChainId: " + sigChainIdHex);
        }

        Map<String, Object> domain = new LinkedHashMap<>();
        domain.put("name", "HyperliquidSignTransaction");
        domain.put("version", "1");
        domain.put("chainId", chainId);
        domain.put("verifyingContract", "0x0000000000000000000000000000000000000000");

        List<Map<String, Object>> eipTypes = new ArrayList<>();
        eipTypes.add(Map.of("name", "name", "type", "string"));
        eipTypes.add(Map.of("name", "version", "type", "string"));
        eipTypes.add(Map.of("name", "chainId", "type", "uint256"));
        eipTypes.add(Map.of("name", "verifyingContract", "type", "address"));

        Map<String, Object> types = new LinkedHashMap<>();
        types.put(primaryType, payloadTypes);
        types.put("EIP712Domain", eipTypes);

        Map<String, Object> full = new LinkedHashMap<>();
        full.put("domain", domain);
        full.put("types", types);
        full.put("primaryType", primaryType);
        full.put("message", action);
        try {
            return JSONUtil.writeValueAsString(full);
        } catch (tools.jackson.core.JacksonException e) {
            throw new HypeError("Failed to build user-signed typed data json: " + e.getMessage());
        }
    }

    /**
     * Sign user-signed action.
     * Rules:
     * - Prefer action.signatureChainId when provided by caller.
     * - If missing/blank, set signatureChainId to 0x66eee on both networks
     * (mirrors the Python SDK's unconditional hardcode).
     * - Automatically set hyperliquidChain based on isMainnet.
     * - Use userSignedPayloadJson to construct EIP-712 TypedData and sign it.
     *
     * @param credentials  User credentials
     * @param action       Action message (will be supplemented with signature-related fields)
     * @param payloadTypes Field type definition list
     * @param primaryType  Primary type name
     * @param isMainnet    Whether it's mainnet
     * @return r/s/v signature
     */
    public static Map<String, Object> signUserSignedAction(Credentials credentials,
                                                           Map<String, Object> action,
                                                           List<Map<String, Object>> payloadTypes,
                                                           String primaryType,
                                                           boolean isMainnet) {
        enrichUserSignedActionMetadata(action, isMainnet);
        String typedJson = userSignedPayloadJson(primaryType, payloadTypes, action);
        return signTypedData(credentials, typedJson);
    }

    public static Map<String, Object> signKnownUserSignedAction(Credentials credentials,
                                                                Map<String, Object> action,
                                                                boolean isMainnet) {
        if (action == null) {
            throw new HypeError("Action cannot be null.");
        }
        String actionType = String.valueOf(action.getOrDefault("type", ""));
        UserSignedActionSpec spec = USER_SIGNED_ACTION_SPECS.get(actionType);
        if (spec == null) {
            throw new HypeError("Unsupported user-signed action type: " + actionType);
        }
        return signUserSignedAction(
                credentials,
                action,
                spec.payloadTypes(),
                spec.primaryType(),
                isMainnet);
    }

    public static boolean supportsUserSignedActionType(String actionType) {
        return USER_SIGNED_ACTION_SPECS.containsKey(actionType);
    }

    /**
     * Build a ready-to-sign request for a known user-signed action without
     * performing the signature — the returned EIP-712 TypedData JSON can be
     * handed to any external signer (hardware wallet, KMS, browser wallet).
     * <p>
     * Mirrors {@link #signKnownUserSignedAction} up to the signing step:
     * enriches the action with {@code signatureChainId}/{@code hyperliquidChain}
     * (in place, same side effect as signing) and builds the identical typed
     * data JSON that the in-process signer would hash.
     * </p>
     *
     * @param action    Action map (must contain {@code type} and a timestamp
     *                  field — {@code nonce}, or {@code time} for the usdSend /
     *                  spotSend / withdraw3 family; mutated in place with the
     *                  enrichment fields)
     * @param isMainnet Whether the client targets mainnet
     * @return Sign request carrying the submit-shape action, nonce and typed data JSON
     * @throws HypeError If the action type is not a known user-signed action or the timestamp field is missing
     */
    public static SignRequest buildUserSignedSignRequest(Map<String, Object> action, boolean isMainnet) {
        if (action == null) {
            throw new HypeError("Action cannot be null.");
        }
        String actionType = String.valueOf(action.getOrDefault("type", ""));
        UserSignedActionSpec spec = USER_SIGNED_ACTION_SPECS.get(actionType);
        if (spec == null) {
            throw new HypeError("Unsupported user-signed action type: " + actionType);
        }
        enrichUserSignedActionMetadata(action, isMainnet);
        // Most user-signed actions carry "nonce"; the usdSend/spotSend/withdraw3
        // family uses "time" (mirrors the Exchange methods and Python SDK).
        Object nonceObj = action.get("nonce");
        if (nonceObj == null) {
            nonceObj = action.get("time");
        }
        if (nonceObj == null) {
            throw new HypeError("nonce/time missing in user-signed action: " + actionType);
        }
        long nonce = Long.parseLong(String.valueOf(nonceObj));
        String typedJson = userSignedPayloadJson(spec.primaryType(), spec.payloadTypes(), action);
        return new SignRequest(action, nonce, typedJson, spec.primaryType());
    }

    /**
     * Build a ready-to-sign request for an L1 action (order, cancel, leverage,
     * transfer, ...) without performing the signature.
     * <p>
     * The typed data signs the phantom Agent envelope ({@code source} +
     * {@code connectionId = actionHash}) — identical to what
     * {@link #signL1Action} produces, minus the signature itself. The vault
     * address and expiry participate in the action hash, so the submit step
     * must reuse the same values (the SDK keeps them on the
     * {@link io.github.hyperliquid.sdk.apis.Exchange} instance).
     * </p>
     *
     * @param action       L1 action map
     * @param vaultAddress Vault address used for hashing (may be null)
     * @param nonce        Nonce bound to the request
     * @param expiresAfter Expiry timestamp in milliseconds (may be null)
     * @param isMainnet    Whether the client targets mainnet
     * @return Sign request carrying the action, nonce and typed data JSON
     */
    @SuppressWarnings("unchecked")
    public static SignRequest buildL1SignRequest(Object action, String vaultAddress, long nonce,
                                                 Long expiresAfter, boolean isMainnet) {
        byte[] hash = actionHash(action, nonce, vaultAddress, expiresAfter);
        Map<String, Object> agent = constructPhantomAgent(hash, isMainnet);
        String typedJson = l1PayloadJson(agent);
        return new SignRequest((Map<String, Object>) action, nonce, typedJson, "Agent");
    }

    public static Map<String, Object> signUserSetAbstractionAction(Credentials credentials,
                                                                   Map<String, Object> action,
                                                                   String signatureChainId,
                                                                   boolean isMainnet) {
        if (signatureChainId != null && !signatureChainId.trim().isEmpty()) {
            action.put("signatureChainId", signatureChainId);
        }
        return signUserSignedAction(
                credentials,
                action,
                USER_SET_ABSTRACTION_SIGN_TYPES,
                USER_SET_ABSTRACTION_PRIMARY_TYPE,
                isMainnet);
    }

    private static void enrichUserSignedActionMetadata(Map<String, Object> action,
                                                       boolean isMainnet) {
        Object signatureChainId = action.get("signatureChainId");
        if (signatureChainId == null || String.valueOf(signatureChainId).trim().isEmpty()) {
            // Python SDK parity: sign_user_signed_action always sets "0x66eee",
            // independent of mainnet/testnet.
            action.put("signatureChainId", DEFAULT_USER_SIGNATURE_CHAIN_ID);
        }
        action.put("hyperliquidChain", isMainnet ? "Mainnet" : "Testnet");
    }

    private static final class UserSignedActionSpec {
        private final String primaryType;
        private final List<Map<String, Object>> payloadTypes;

        private UserSignedActionSpec(String primaryType, List<Map<String, Object>> payloadTypes) {
            this.primaryType = primaryType;
            this.payloadTypes = payloadTypes;
        }

        private String primaryType() {
            return primaryType;
        }

        private List<Map<String, Object>> payloadTypes() {
            return payloadTypes;
        }
    }

    /**
     * Normalize v value to recovery ID (0 or 1).
     * <p>
     * Supports multiple v formats:
     * - Standard EIP-712: v=27 or 28 -> recId = 0 or 1
     * - Raw recId: v=0 or 1 -> recId = v
     * - EIP-155 style: v >= 35 -> recId = (v - 35) % 2
     *
     * @param v The v value from signature
     * @return Normalized recovery ID (0 or 1)
     * @throws HypeError If v value is unsupported
     */
    private static int normalizeRecId(int v) {
        if (v == 27 || v == 28) {
            return v - 27;
        } else if (v == 0 || v == 1) {
            return v;
        } else if (v >= 35) {
            // EIP-155-style v values
            return (v - 35) % 2;
        } else {
            throw new HypeError("Unsupported v value for recovery: " + v);
        }
    }

    /**
     * Generic: Recover address from EIP-712 TypedData JSON and r/s/v signature.
     *
     * @param typedDataJson EIP-712 TypedData JSON string
     * @param signature     r/s/v signature
     * @return 0x address (lowercase)
     */
    public static String recoverFromTypedData(String typedDataJson, Map<String, Object> signature) {
        try {
            org.web3j.crypto.StructuredDataEncoder encoder = new org.web3j.crypto.StructuredDataEncoder(typedDataJson);
            byte[] digest = encoder.hashStructuredData();
            String rHex = String.valueOf(signature.get("r"));
            String sHex = String.valueOf(signature.get("s"));
            int vInt = Integer.parseInt(String.valueOf(signature.get("v")));
            byte[] r = Numeric.hexStringToByteArray(rHex);
            byte[] s = Numeric.hexStringToByteArray(sHex);
            byte vByte = (byte) vInt;
            // Pure EIP-712 non-prefixed recovery: directly perform ecrecover based on digest and r/s/v, avoiding any additional hashing or prefixes.
            // Note: web3j's signedMessageToKey may hash the input or couple with prefix conventions, here we use a lower-level
            // recoverFromSignature.
            int recId = normalizeRecId(vInt);
            java.math.BigInteger rBI = new java.math.BigInteger(1, r);
            java.math.BigInteger sBI = new java.math.BigInteger(1, s);
            java.math.BigInteger pubKey = recoverPublicKeyFromSignature(recId, rBI, sBI, digest);
            String addr = org.web3j.crypto.Keys.getAddress(pubKey);
            return "0x" + addr.toLowerCase();
        } catch (Exception e) {
            throw new HypeError("Failed to recover address: " + e.getMessage());
        }
    }

    /**
     * Public helper method: Recover address from digest and r/s/v (pure EIP-712 without prefix).
     * Can be used for testing and diagnostics, without needing to construct complete typedData JSON.
     *
     * @param digest    32-byte EIP-712 hash
     * @param signature r/s/v signature
     * @return Recovered address (0x lowercase)
     */
    public static String recoverAddressFromDigest(byte[] digest, Map<String, Object> signature) {
        String rHex = String.valueOf(signature.get("r"));
        String sHex = String.valueOf(signature.get("s"));
        int vInt = Integer.parseInt(String.valueOf(signature.get("v")));
        byte[] r = Numeric.hexStringToByteArray(rHex);
        byte[] s = Numeric.hexStringToByteArray(sHex);
        int recId = normalizeRecId(vInt);
        java.math.BigInteger rBI = new java.math.BigInteger(1, r);
        java.math.BigInteger sBI = new java.math.BigInteger(1, s);
        java.math.BigInteger pubKey = recoverPublicKeyFromSignature(recId, rBI, sBI, digest);
        String addr = org.web3j.crypto.Keys.getAddress(pubKey);
        return "0x" + addr.toLowerCase();
    }

    /**
     * ecrecover implemented using BouncyCastle: Recover uncompressed public key (64 bytes) from r/s/v and message digest.
     * This implementation follows secp256k1 curve parameters, avoiding constraints of web3j high-level API on message hashing or prefixes.
     *
     * @param recId  0 or 1 (obtained by normalizing v)
     * @param r      ECDSA r value
     * @param s      ECDSA s value
     * @param digest 32-byte message digest (EIP-712 hash)
     * @return BigInteger representation of uncompressed public key (64 bytes x||y)
     */
    private static java.math.BigInteger recoverPublicKeyFromSignature(int recId, java.math.BigInteger r,
                                                                      java.math.BigInteger s, byte[] digest) {
        // Using BouncyCastle curve parameters
        org.bouncycastle.asn1.x9.X9ECParameters x9 = org.bouncycastle.crypto.ec.CustomNamedCurves
                .getByName("secp256k1");
        org.bouncycastle.crypto.params.ECDomainParameters curve = new org.bouncycastle.crypto.params.ECDomainParameters(
                x9.getCurve(), x9.getG(), x9.getN(), x9.getH());

        java.math.BigInteger n = curve.getN();
        java.math.BigInteger i = java.math.BigInteger.valueOf(recId / 2);
        java.math.BigInteger x = r.add(i.multiply(n));

        // Determine the parity of compressed point based on recId parity
        boolean yBit = (recId % 2) == 1;
        org.bouncycastle.math.ec.ECPoint R = decompressKey(x, yBit, curve.getCurve());
        if (R == null || !R.multiply(n).isInfinity()) {
            throw new HypeError("Invalid R point during public key recovery");
        }

        java.math.BigInteger e = new java.math.BigInteger(1, digest);
        java.math.BigInteger rInv = r.modInverse(n);
        java.math.BigInteger srInv = s.multiply(rInv).mod(n);
        java.math.BigInteger eInv = e.negate().mod(n);
        java.math.BigInteger eInvRInv = eInv.multiply(rInv).mod(n);

        org.bouncycastle.math.ec.ECPoint q = org.bouncycastle.math.ec.ECAlgorithms.sumOfTwoMultiplies(
                curve.getG(), eInvRInv, R, srInv);
        byte[] pubKeyEncoded = q.getEncoded(false); // 65 bytes, first byte is 0x04
        byte[] pubKeyNoPrefix = java.util.Arrays.copyOfRange(pubKeyEncoded, 1, pubKeyEncoded.length);
        return new java.math.BigInteger(1, pubKeyNoPrefix);
    }

    /**
     * Decompress the given x coordinate and y parity flag into a point on the curve (uncompressed).
     */
    private static org.bouncycastle.math.ec.ECPoint decompressKey(java.math.BigInteger xBN, boolean yBit,
                                                                  org.bouncycastle.math.ec.ECCurve curve) {
        byte[] compEnc = new byte[33];
        compEnc[0] = (byte) (yBit ? 0x03 : 0x02);
        byte[] xBytes = xBN.toByteArray();
        int start = Math.max(0, xBytes.length - 32);
        int length = Math.min(32, xBytes.length);
        System.arraycopy(xBytes, start, compEnc, 33 - length, length);
        return curve.decodePoint(compEnc);
    }

    /**
     * Recover signer address from L1 action signature.
     *
     * @param action       L1 action (Map or List)
     * @param vaultAddress Valid vault address (can be null)
     * @param nonce        Millisecond timestamp
     * @param expiresAfter Expiration millisecond offset (can be null)
     * @param isMainnet    Whether it's mainnet
     * @param signature    r/s/v signature
     * @return Recovered 0x address (lowercase)
     */
    public static String recoverAgentOrUserFromL1Action(Object action, String vaultAddress,
                                                        long nonce, Long expiresAfter,
                                                        boolean isMainnet,
                                                        Map<String, Object> signature) {
        byte[] hash = actionHash(action, nonce, vaultAddress, expiresAfter);
        Map<String, Object> agent = constructPhantomAgent(hash, isMainnet);
        String typedJson = l1PayloadJson(agent);
        return recoverFromTypedData(typedJson, signature);
    }

    /**
     * Recover user address from user-signed action.
     * Note: Will not modify action's signatureChainId, only set hyperliquidChain based on isMainnet.
     *
     * @param action       Action message (must contain signatureChainId)
     * @param signature    r/s/v signature
     * @param payloadTypes Field type definition list
     * @param primaryType  Primary type name
     * @param isMainnet    Whether it's mainnet
     * @return Recovered 0x address (lowercase)
     */
    public static String recoverUserFromUserSignedAction(Map<String, Object> action,
                                                         Map<String, Object> signature,
                                                         List<Map<String, Object>> payloadTypes,
                                                         String primaryType,
                                                         boolean isMainnet) {
        action.put("hyperliquidChain", isMainnet ? "Mainnet" : "Testnet");
        String typedJson = userSignedPayloadJson(primaryType, payloadTypes, action);
        return recoverFromTypedData(typedJson, signature);
    }

    /**
     * Convert multiple OrderWires to L1 action object for signing and sending.
     * <p>
     * The generated structure looks like:
     * {
     * "type": "order",
     * "orders": [
     * {"coin": 1, "isBuy": true, "sz": "0.1", "limitPx": "60000", "orderType":
     * {...}, "reduceOnly": false, "cloid": "..."},
     * ...
     * ]
     * }
     *
     * @param orders PlaceOrderResponse wire list
     * @return Map action object {"type": "order", "orders": [...]}
     */
    public static Map<String, Object> orderWiresToOrderAction(List<OrderWire> orders) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("type", "order");
        List<Map<String, Object>> wires = orders.stream().map(Signing::orderWiresToOrderAction).toList();
        action.put("orders", wires);
        action.put("grouping", "na");
        return action;
    }

    /**
     * Convert a single OrderWire to a map for L1 action.
     * <p>
     * The generated structure looks like:
     * {"a": "BTC", "b": true, "p": "60000", "s": "0.1", "r": false, "t": "limit", "c": "..." }
     *
     * @param orderWire PlaceOrderResponse wire object
     * @return Map action object {"a": "BTC", "b": true, ...}
     */
    public static Map<String, Object> orderWiresToOrderAction(OrderWire orderWire) {
        return buildOrderActionWire(
                orderWire.coin,
                orderWire.isBuy,
                orderWire.sz,
                orderWire.limitPx,
                orderWire.orderType,
                orderWire.reduceOnly,
                orderWire.cloid
        );
    }

    private static Map<String, Object> buildOrderActionWire(Integer coin,
                                                            Boolean isBuy,
                                                            String sz,
                                                            String limitPx,
                                                            Object orderTypeWire,
                                                            Boolean reduceOnly,
                                                            Cloid cloid) {
        Map<String, Object> wire = new LinkedHashMap<>();
        wire.put("a", coin);
        wire.put("b", isBuy);
        if (limitPx != null) {
            wire.put("p", limitPx);
        }
        wire.put("s", sz);
        wire.put("r", Boolean.TRUE.equals(reduceOnly));
        if (orderTypeWire != null) {
            wire.put("t", orderTypeWire);
        }
        if (cloid != null) {
            wire.put("c", cloid.getRaw());
        }
        return wire;
    }


    /**
     * Multi-signature action signing.
     * <p>
     * Used for multi-signature accounts to execute operations, requires constructing special multiSigActionHash and signing.
     * </p>
     *
     * @param wallet         Signer wallet
     * @param multiSigAction Multi-signature action object (contains payload and other fields)
     * @param isMainnet      Whether it's mainnet
     * @param vaultAddress   Vault address (can be null)
     * @param nonce          Random number/timestamp
     * @param expiresAfter   Expiration time (milliseconds, can be null)
     * @return EIP-712 signature result (Map containing r, s, v)
     */
    public static Map<String, Object> signMultiSigAction(
            Credentials wallet,
            Map<String, Object> multiSigAction,
            boolean isMainnet,
            String vaultAddress,
            long nonce,
            Long expiresAfter
    ) {
        // Mirror the official Python SDK's sign_multi_sig_action:
        // 1. Hash the envelope (the multiSig action without its "type" tag) with the
        //    same actionHash rules used for L1 actions
        Map<String, Object> actionWithoutType = new LinkedHashMap<>(multiSigAction);
        actionWithoutType.remove("type");
        byte[] hash = actionHash(actionWithoutType, nonce, vaultAddress, expiresAfter);

        // 2. Sign the envelope {multiSigActionHash, nonce} as a user-signed action
        //    with primary type "HyperliquidTransaction:SendMultiSig"
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("signatureChainId", MAINNET_MULTISIG_CHAIN_ID);
        envelope.put("multiSigActionHash", Numeric.toHexString(hash));
        envelope.put("nonce", nonce);
        return signUserSignedAction(
                wallet,
                envelope,
                MULTI_SIG_ENVELOPE_SIGN_TYPES,
                "HyperliquidTransaction:SendMultiSig",
                isMainnet);
    }
}
