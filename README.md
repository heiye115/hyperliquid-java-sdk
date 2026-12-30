**Languages:** [中文](README.zh-CN.md)

# Hyperliquid Java SDK

[![Maven Central](https://img.shields.io/maven-central/v/io.github.heiye115/hyperliquid-java-sdk.svg)](https://central.sonatype.com/artifact/io.github.heiye115/hyperliquid-java-sdk)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](LICENSE)
[![JDK](https://img.shields.io/badge/JDK-21%2B-orange)](pom.xml)
[![Stars](https://img.shields.io/github/stars/heiye115/hyperliquid-java-sdk?style=social)](https://github.com/heiye115/hyperliquid-java-sdk)
[![Issues](https://img.shields.io/github/issues/heiye115/hyperliquid-java-sdk)](https://github.com/heiye115/hyperliquid-java-sdk/issues)

Type-safe, feature-rich Java SDK for Hyperliquid trading and real-time market data.

## 🎯 Overview

This SDK is a pure Java client for the Hyperliquid decentralized exchange, making it easy to build trading bots, analytics pipelines, and platform integrations.

### ✨ Feature Highlights

- **🧑‍💻 Java-native developer experience:** a pure-Java client with a fluent
  `HyperliquidClient.builder()`, explicit mainnet/testnet selection, runnable
  examples, and read-only market queries that require no private key.
- **🛡️ Type-safe protocol APIs:** strongly typed requests and responses, stable
  `queryXxx` reads, and one raw escape hatch for official actions not yet modeled.
- **⚙️ Explicit trading primitives:** limit, IOC, trigger, TP/SL, batch, TWAP,
  trailing stop, and modify actions without hidden strategy logic; the only
  retained position shortcut is `closeAllPositions()`.
- **🔐 Secure multi-account signing:** EIP-712 signing, main wallet/API wallet
  flows, external-signing support, alias-based account switching, and no
  private-key logging.
- **🌐 Production-ready WebSocket:** automatic reconnect, exponential backoff,
  dedicated user connections, compression support, and typed subscriptions.
- **⚡ Low-latency market access:** cacheable metadata and mids, optional cache
  warm-up, customizable OkHttp settings, and typed real-time subscriptions.
- **📦 Supply-chain-friendly dependency graph:** curated runtime dependencies,
  dependency bans, and runtime exclusions to keep consumer classpaths clean.

## 🆕 What's New in 0.3.0

- **No compatibility layer:** deprecated aliases, strategy builders, and legacy
  method names are removed.
- **Protocol order API:** `placeOrder`, `placeOrders`, `PlaceOrderRequest`, and
  `BulkPlaceOrderRequest`; the only retained position convenience is
  `closeAllPositions()`.
- **Uniform query API:** `Info` read methods use `queryXxx`; core query
  responses use `XxxResponse`.
- **Typed action names:** `ExchangeActionResponse`, `CancelOrdersResponse`,
  `BulkPlaceOrderResponse`, and `TrailingStopResponse`.
- **Official coverage:** new Info endpoints, Exchange actions, and WebSocket
  subscriptions from Hyperliquid 0.3.0.

### Migration highlights

- Replace `order(OrderRequest)` with `placeOrder(PlaceOrderRequest)`.
- Replace `bulkOrders(...)` with `placeOrders(BulkPlaceOrderRequest)`.
- Replace `OrderRequest.Open/Close`, `OrderBuilder`, and
  `OrderWithTpSlBuilder` with immutable protocol requests.
- Market-like execution is explicit: IOC limit + caller-selected slippage
  price (`computeSlippagePrice`).
- Info: use `queryClearinghouseState` instead of `userState`; all public
  Info reads now follow `queryXxx`.
- Use `postInfo` and `postAction` only when the typed API has not exposed an
  endpoint yet.

## 🛠️ Installation

- **Requirements**: JDK `21+`, Maven or Gradle.
- **Maven**:

```xml
<dependency>
    <groupId>io.github.heiye115</groupId>
    <artifactId>hyperliquid-java-sdk</artifactId>
    <version>0.3.0</version> <!-- Replace with the latest version -->
</dependency>
```

- **Gradle (Groovy)**:

```gradle
implementation 'io.github.heiye115:hyperliquid-java-sdk:0.3.0' // Replace with the latest version
```

## ⚡ 5-Minute Quick Start

Use this section as two progressive steps: start with read-only market queries, then add a wallet when you need trading.

### Step 1: Minimal Read-Only Example (No Private Key Required)

```java
import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.info.L2BookResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class QuickStartReadOnly {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuickStartReadOnly.class);

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder().build()) { // Defaults to mainnet
            Info info = client.getInfo();
            L2BookResponse l2Book = info.queryL2Book("ETH");
            LOGGER.info("Top bid: {}", l2Book.getLevels().get(0).get(0));
            LOGGER.info("Top ask: {}", l2Book.getLevels().get(1).get(0));
        }
    }
}
```

### Step 2: Minimal Trading Example

**Prerequisites:**

1. By default, the client connects to mainnet.
2. If you want testnet, call `.testNetUrl()` in the builder.
3. Prepare your private key (main wallet or API wallet key).
4. Store the key in an environment variable.

```bash
export HYPERLIQUID_PRIVATE_KEY="0xYourPrivateKey"
```

```java
import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Exchange;
import io.github.hyperliquid.sdk.model.order.*;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class QuickStartTrade {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuickStartTrade.class);

    public static void main(String[] args) {
        String privateKey = System.getenv("HYPERLIQUID_PRIVATE_KEY");
        try (HyperliquidClient client = HyperliquidClient.builder()
                .addPrivateKey(privateKey)
                .build()) {
            Exchange exchange = client.getExchange();
            PlaceOrderRequest request = PlaceOrderRequest.limit(
                    InstrumentType.PERP, "ETH", Side.BUY, "0.01", "1500.0", Tif.GTC
            );

            PlaceOrderResponse order = exchange.placeOrder(request);
            LOGGER.info("Order response: {}", JSONUtil.writeValueAsString(order));
        }
    }
}
```

## 📚 Documentation & Examples

- **API reference:** [English](docs/api-reference-en/README.md) · [中文](docs/api-reference-zh/README.md)
- **Runnable scenarios:** [`examples/`](examples/)

## 📚 Core Features Guide

### Client Configuration

The `HyperliquidClient.builder()` provides a fluent API for configuration.

```java
// Full configuration example
HyperliquidClient client = HyperliquidClient.builder()
        // Network selection
        // Default is mainnet for compatibility; call mainNetUrl()/testNetUrl()
        // explicitly whenever possible
        .mainNetUrl()

        // --- Wallet Management ---
        // Option 1: Add a single main private key
        .addPrivateKey("0xYourMainPrivateKey")

        // Option 2: Add multiple API Wallets (recommended for security)
        // An API wallet is a sub-wallet authorized by your main wallet.
        .addApiWallet("0xYourMainAddress1", "0xYourApiPrivateKey1")
        .addApiWallet("bot-2", "0xYourMainAddress2", "0xYourApiPrivateKey2")

        // --- Performance ---
        // Cache warm-up is enabled by default; disable only when startup latency is critical
        .autoWarmUpCache(true)

        // --- Builder-deployed DEX (for WebSocket subscriptions to symbols like "xyz:SP500") ---
        // .queryPerpDexs(List.of("xyz"))
        // .addPerpDex("anotherDex")

        // --- (optional)Network ---
        // Set custom HTTP client
        .okHttpClient(customClient)
        // Set timeout (seconds) for the underlying OkHttpClient (applies to connect/read/write)
        .timeout(15)

        // Build the client instance
        .build();

// Accessing exchange instances for different wallets
Exchange exchange1 = client.getExchange("0xYourMainAddress1");
Exchange exchange2 = client.getExchange("bot-2");
```

### Querying Data (`Info` API)

The `Info` API provides access to all public market data and private user data.

**Get User State:**

```java
ClearinghouseStateResponse state = info.queryClearinghouseState("0xYourAddress");
LOGGER.info("Withdrawable: {}", state.getWithdrawable());
```

**Get Open Orders:**

```java
List<OpenOrder> openOrders = info.queryOpenOrders("0xYourAddress");
LOGGER.info("User has {} open orders.", openOrders.size());
```

**Get Market Metadata:**

```java
MetaResponse meta = info.queryMeta();
// Find details for a specific asset
meta.getUniverse().stream()
    .filter(asset -> "ETH".equals(asset.getName()))
    .findFirst()
    .ifPresent(ethAsset -> LOGGER.info("Max leverage for ETH: {}", ethAsset.getMaxLeverage()));
```

**Optional queries:**

For endpoints that return an empty/null body when data is absent, prefer the
explicit `findXxx` methods:

```java
info.findVaultDetails(vaultAddress, userAddress)
    .ifPresent(details -> LOGGER.info("Vault name: {}", details.getName()));
info.findLatestCandle("ETH", CandleInterval.MINUTE_1)
    .ifPresent(candle -> LOGGER.info("Close: {}", candle.getClosePrice()));
```

**Get Borrow/Lend State:**

```java
// User borrow/lend positions
BorrowLendUserStateResponse borrowState = info.queryBorrowLendUserState("0xYourAddress");
LOGGER.info("Health factor: {}", borrowState.getHealthFactor());

// Reserve state for a single token (e.g. 0 = USDC)
BorrowLendReserveStateResponse reserve = info.queryBorrowLendReserveState(0);
LOGGER.info("USDC borrow rate: {}", reserve.getBorrowYearlyRate());

// Reserve states for all tokens
List<BorrowLendReserveStateEntry> allReserves = info.queryAllBorrowLendReserveStates();
```

### Trading (`Exchange` API)

Orders are immutable and protocol-level. There is no builder and no implicit
position inference in normal order creation.

```java
Exchange exchange = client.getExchange();

// GTC limit order
PlaceOrderRequest limit = PlaceOrderRequest.limit(
        InstrumentType.PERP, "ETH", Side.BUY, "0.01", "1800.0", Tif.GTC
).withCloid(Cloid.auto());
PlaceOrderResponse response = exchange.placeOrder(limit);
response.requireSuccess();

// Explicit market-like IOC order
String slippagePrice = exchange.computeSlippagePrice("ETH", true, "0.05");
PlaceOrderRequest ioc = PlaceOrderRequest.limit(
        InstrumentType.PERP, "ETH", Side.BUY, "0.01", slippagePrice, Tif.IOC
);

// Reduce-only TP trigger
PlaceOrderRequest takeProfit = PlaceOrderRequest.trigger(
        InstrumentType.PERP, "ETH", Side.SELL, "0.01", "3100.0", true,
        TriggerOrderType.TpslType.TP, true
);

// Bulk action with official grouping
BulkPlaceOrderRequest bulk = BulkPlaceOrderRequest.of(
        List.of(limit, takeProfit),
        GroupingType.NA
);
BulkPlaceOrderResponse bulkResponse = exchange.placeOrders(bulk);
bulkResponse.requireSuccess();
```

**Modify an order:**

```java
ModifyOrderRequest request = ModifyOrderRequest.byOid("BTC", oid);
request.setBuy(false);
request.setLimitPx("86200.0");
request.setSz("0.001");
request.setOrderType(LimitOrderType.gtc());
ModifyOrderResponse result = exchange.modifyOrder(request);
```

**Cancel orders:**

```java
CancelOrdersResponse cancelled = exchange.cancel("ETH", oid);
```

**Retained convenience:**

```java
BulkPlaceOrderResponse closed = exchange.closeAllPositions();
```

This is the only position helper retained in the SDK core. It reads positions
and submits one reduce-only IOC bulk action. Partial close, limit close, and
trailing-stop strategy templates belong in application code or examples.

**Action responses:**

Order methods return `PlaceOrderResponse` / `BulkPlaceOrderResponse`; other
actions return `ExchangeActionResponse`. The raw escape hatch is
`postInfo` on `Info` and `postAction` on `Exchange`.

**Builder Codes:**

```java
exchange.approveBuilderFee(builderAddress, "0.001%");
PlaceOrderResponse response = exchange.placeOrder(
        request,
        PlaceOrderOptions.of(new BuilderFee(builderAddress, 1))
);
```

`BuilderFee.fee` is in tenths of basis points (`1` is `0.001%`; `10` is
`1 bp`). See
`BuilderFeeOrderExample` for the complete flow.

### HTTP Logging

```java
HyperliquidClient client = HyperliquidClient.builder()
    .httpLogMode(HttpLogMode.BASIC) // OFF, BASIC, SUMMARY, or FULL
    .build();
```


`BASIC` is the default and logs endpoint/status/duration only. `FULL` is opt-in
and logs complete bodies at DEBUG level. Private keys are never logged in any mode.

### Real-time Data (WebSocket)

Subscribe to real-time data streams. The `WebsocketManager` handles connection stability automatically.

```java
// Define a subscription for order updates events
OrderUpdatesSubscription orderUpdatesSubscription = OrderUpdatesSubscription.of("0x....");
// Subscribe with a message callback
info.subscribe(orderUpdatesSubscription,
    // OnMessage callback
    (message) -> {
        LOGGER.info("Received WebSocket message: {}", message);
        // Add your logic to process the message
    }
);

// To unsubscribe
// info.unsubscribe(orderUpdatesSubscription);
```

### Error Handling (`HypeError`)

All SDK-specific errors are thrown as `HypeError`. This includes API errors from the server and client-side validation errors.

```java
try {
    // Some exchange operation
} catch (HypeError e) {
    if (e instanceof HypeError.ClientHypeError ce) {
        LOGGER.error("Client error (status={}): {}", ce.getStatusCode(), ce.getMessage());
    } else if (e instanceof HypeError.ServerHypeError se) {
        LOGGER.error("Server error (status={}): {}", se.getStatusCode(), se.getMessage());
    } else if (e instanceof HypeError.ActionRejectedHypeError are) {
        // Action rejected by the exchange: {"status":"err","response":"..."}
        // getErrorText() carries the server's raw error text
        LOGGER.error("Action rejected: {}", are.getErrorText());
    } else {
        LOGGER.error("SDK error: {}", e.getMessage());
    }
}
```


### Testing

```bash
export HYPERLIQUID_TEST_PRIVATE_KEY="0xYourTestnetPrivateKey"
mvn test
```

### Security scanning

```bash
# Requires an NVD API key for reliable downloads (or export NVD_API_KEY):
mvn -P security verify -DnvdApiKey=YOUR_NVD_KEY
```

The `security` profile runs OWASP dependency-check and fails on CVSS >= 7. The
normal build has no vulnerability-scanning side effects. Every normal build also
fails if the resolved graph ever contains `io.vertx:*`, Jackson 2.x parser jars
(`com.fasterxml.jackson.core:jackson-core`/`com.fasterxml.jackson.core:jackson-databind`),
or `org.connid:*` (enforcer `bannedDependencies` guard).

### Release artifacts

```bash
mvn -P central package
```

This produces the binary, sources, and javadoc jars in `target/`.


## 📄 License

This project is licensed under the **Apache 2.0 License**. See the [LICENSE](LICENSE) file for details.

## 📞 Contact

Contact the author via:

- WeChat: heiye5050
- Email: heiye115@gmail.com
- Telegram: @heiye5050
