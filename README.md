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

- **🚀 High Performance:** Optimized for low-latency trading with efficient data handling.
- **🛡️ Type-Safe:** Fluent builders and strongly-typed models prevent common errors and enhance code clarity.
- **🔐 Secure by Design:** Robust EIP-712 signing and clear wallet management patterns.
- **💼 Multi-Wallet Management:** Seamlessly manage and switch between multiple trading accounts (Main & API Wallets).
- **🌐 Powerful WebSocket:** Auto-reconnect, exponential backoff, and type-safe real-time data subscriptions.
- **🧩 Fluent & Intuitive API:** A clean, modern API designed for an excellent developer experience.

## 🆕 What's New in 0.3.0

- **Clean break from 0.2.x:** deprecated/compatibility APIs removed; Info method names now match the official `/info` types (`referral`, `subAccounts`, `userToMultiSigSigners`, `perpDeployAuctionStatus`, `delegatorSummary`, ...).
- **15 new Info endpoints:** `userAuthState`, `activeAssetData`, `allPerpMetas`, `perpAnnotation`, `perpCategories`, `perpConciseAnnotations`, `perpDexLimits`, `perpsAtOpenInterestCap`, `predictedFundings`, `tokenDetails`, `spotPairDeployAuctionStatus`, `outcomeMeta`, `outcomeTemplates`, `settledOutcome`, `outcomeDeployerLimits`.
- **4 new Exchange actions:** `cDeposit`, `cWithdraw`, `agentSendAsset`, `sendToEvmWithData`.
- **10 new WebSocket subscriptions:** `notification`, `webData3`, `userTwapSliceFills`, `userTwapHistory`, `allDexsClearinghouseState`, `outcomeMetaUpdates`, `fastAssetCtxs`, `l2`, `pac`, `sac`, plus `WsCompression` for base64 raw-DEFLATE payloads and `Info.subscribeTyped(...)`.
- **Safer defaults:** HTTP logging defaults to `BASIC`; `close()` releases SDK-owned OkHttp resources; every request carries `User-Agent: hyperliquid-java-sdk/0.3.0`.
- **Dependency refresh:** Jackson 3.3.1, Web3j 6.2.0, MessagePack 0.9.15, JUnit 5.14.5; added a `security` profile with OWASP dependency-check.


### Migration highlights

- Removed deprecated and compatibility methods. The public surface now follows the
  official Hyperliquid action and endpoint names.
- Info: use `clearinghouseState` instead of `userState`, `userAuthState` instead
  of `extraAgents`, `delegatorSummary`/`delegations`/`delegatorRewards` for
  staking data, and the direct endpoint names for former `queryXxx` methods.
- Exchange: use `usdSend`, `spotSend`, `withdraw3`, `cancelOrders`, and
  `bulkOrders`.
- WebSocket JSON-subscribe overloads were removed. Build a typed `Subscription`
  and call `subscribeWithHandle(...)`; use `FastAssetCtxsSubscription` for the
  former all-mids stream. REST `Info.allMids()` remains unchanged.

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
public class QuickStartReadOnly {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuickStartReadOnly.class);

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder().build()) { // Defaults to mainnet
            Info info = client.getInfo();
            L2Book l2Book = info.l2Book("ETH");
            LOGGER.info("Top ask: {}", l2Book.getLevels().get(0).get(0));
            LOGGER.info("Top bid: {}", l2Book.getLevels().get(1).get(0));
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
public class QuickStartTrade {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuickStartTrade.class);

    public static void main(String[] args) {
        String privateKey = System.getenv("HYPERLIQUID_PRIVATE_KEY");
        try (HyperliquidClient client = HyperliquidClient.builder()
                .addPrivateKey(privateKey)
                .build()) {
            Exchange exchange = client.getExchange();
            OrderRequest request = OrderRequest.builder()
                    .perp("ETH")
                    .buy("0.01")
                    .limitPrice("1500")
                    .gtc()
                    .build();

            Order order = exchange.order(request);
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
        // .perpDexs(List.of("xyz"))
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
ClearinghouseState state = info.clearinghouseState("0xYourAddress");
LOGGER.info("Withdrawable: {}", state.getWithdrawable());
```

**Get Open Orders:**

```java
List<OpenOrder> openOrders = info.openOrders("0xYourAddress");
LOGGER.info("User has {} open orders.", openOrders.size());
```

**Get Market Metadata:**

```java
Meta meta = info.meta();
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
BorrowLendUserState borrowState = info.borrowLendUserState("0xYourAddress");
LOGGER.info("Health factor: {}", borrowState.getHealthFactor());

// Reserve state for a single token (e.g. 0 = USDC)
BorrowLendReserveState reserve = info.borrowLendReserveState(0);
LOGGER.info("USDC borrow rate: {}", reserve.getBorrowYearlyRate());

// Reserve states for all tokens
List<BorrowLendReserveStateEntry> allReserves = info.allBorrowLendReserveStates();
```

### Trading (`Exchange` API)

The `Exchange` API handles all state-changing actions, which require signing.

**Building Orders with `OrderRequest.Builder`:**
The builder provides a type-safe way to construct complex orders.

```java
// Stop-Loss Market Order
OrderRequest slOrder = OrderRequest.builder()
        .perp("ETH")
        .sell("0.01") // Direction to close a long position
        .stopBelow("2900") // Trigger when price drops below 2900
        .marketTrigger() // Execute as a market order when triggered
        .reduceOnly() // Ensures it only reduces a position
        .build();

// Take-Profit Limit Order
OrderRequest tpOrder = OrderRequest.builder()
        .perp("ETH")
        .sell("0.01")
        .stopAbove("3100") // Trigger when price rises above 3100
        .limitPrice("3100") // Execute as a limit order
        .reduceOnly()
        .build();
```

**Bulk Orders:**
Place multiple orders in a single atomic request.

```java
List<OrderRequest> orders = List.of(slOrder, tpOrder);
BulkOrderResponse bulkResponse = exchange.bulkOrders(orders);
```

**Modify an Order:**

```java
ModifyOrderRequest req = ModifyOrderRequest.byOid("BTC", oid);
req.setBuy(false);
req.setLimitPx("86200.0");
req.setSz("0.001");
ModifyOrderResponse result = exchange.modifyOrder(req);
```

**Modify and track the replacement order:**

```java
ModifyOrderRequest req = ModifyOrderRequest.byOid("BTC", oid);
req.setBuy(false);
req.setLimitPx("86200.0");
req.setSz("0.001");
req.setOrderType(LimitOrderType.gtc());

// Hyperliquid's modify response does not contain the replacement oid.
// The SDK attaches a Cloid and polls orderStatusByCloid for you.
ModifyOrderReceipt receipt = exchange.modifyOrderTracked(req);
if (receipt.status() == ModifyOrderTrackingStatus.OPEN) {
    long replacementOid = receipt.replacementOid();
}
```

The original `req` is not mutated; generated tracking Cloids are exposed on
`receipt.cloid()`. `TIMEOUT` means the exchange accepted the modify, but the
SDK could not observe the replacement within the configured window. Modify
size and price are normalized with the same tick/lot rules as order placement.

**CancelResponse an Order:**

```java
// Assumes 'oid' is the ID of an open order
CancelResponse cancelResponse = exchange.cancel("ETH", oid);
```

**Update Leverage:**

```java
UpdateLeverageResponse leverageResponse = exchange.updateLeverage("ETH", false, 20); // 20x leverage, isolated margin
```

For isolated margin, prefer the coin-first API:

```java
exchange.updateIsolatedMargin("ETH", new BigDecimal("10.5"));
```

The amount-first `updateIsolatedMargin(String amount, String coinName)` overload was
removed in 0.3.0; the coin-first overload above is the only API.

**Check an order explicitly:**

Hyperliquid can return HTTP 200 with an order-level error. The typed response
provides helpers so callers do not have to inspect nested JSON manually:

```java
Order order = exchange.order(request);
if (!order.isSuccess()) {
    throw new IllegalStateException(order.getFirstError());
}
// Or use:
order.requireSuccess();
```

The same helpers are available on `BulkOrderResponse`. For a batch, `requireSuccess()`
fails if any child order failed.

**Spot market orders can partially fill:**

Spot market orders are submitted as IOC limit orders. Use the result helper to
compare requested and executed size:

```java
MarketOrderResult result = exchange.spotMarketBuyWithResult("PURR/USDC", "100");
if (!result.fullyFilled()) {
    LOGGER.warn("Partial fill: requested={}, filled={}", result.requestedSz(), result.filledSz());
}
```

**Explicit batch methods:**

```java
BulkOrderResponse response = exchange.bulkOrders(List.of(order1, order2));
BulkOrderResponse groupedResponse = exchange.bulkOrders(orderGroup);
```

**Configure HTTP logging:**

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

`HyperliquidClientTest`, `TestnetInfoIntegrationTest`,
`TestnetWebSocketIntegrationTest`, and `TestnetExchangeIntegrationTest` run live
testnet checks when this variable is set and are skipped otherwise. `OrderTest` and
`WebsocketTest` are manual suites; they are disabled by default because they create
long-running subscriptions or submit orders.

### Security scanning

```bash
# Requires an NVD API key for reliable downloads (or export NVD_API_KEY):
mvn -P security verify -DnvdApiKey=YOUR_NVD_KEY
```

The `security` profile runs OWASP dependency-check and fails on CVSS >= 7. The
normal build has no vulnerability-scanning side effects. Every normal build also
fails if the resolved graph ever contains `io.vertx:*`, Jackson 2.x parser jars
(`com.fasterxml.jackson.core:jackson-core`/`jackson-databind`), or `org.connid:*`
(enforcer `bannedDependencies` guard)..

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
