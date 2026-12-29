**语言切换：** [English](README.md)

# Hyperliquid Java SDK

[![Maven Central](https://img.shields.io/maven-central/v/io.github.heiye115/hyperliquid-java-sdk.svg)](https://central.sonatype.com/artifact/io.github.heiye115/hyperliquid-java-sdk)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](LICENSE)
[![JDK](https://img.shields.io/badge/JDK-21%2B-orange)](pom.xml)
[![Stars](https://img.shields.io/github/stars/heiye115/hyperliquid-java-sdk?style=social)](https://github.com/heiye115/hyperliquid-java-sdk)
[![Issues](https://img.shields.io/github/issues/heiye115/hyperliquid-java-sdk)](https://github.com/heiye115/hyperliquid-java-sdk/issues)

一个类型安全、功能完善的 Java SDK，用于 Hyperliquid 交易与实时行情数据。

## 🎯 项目概述

本 SDK 提供了一个与 Hyperliquid 去中心化交易所交互的纯 Java 客户端，帮助你轻松构建交易机器人、数据分析流水线和平台集成应用。

### ✨ 功能亮点

- **🚀 高性能:** 针对低延迟交易进行优化，具备高效的数据处理能力。
- **🛡️ 类型安全:** 流式构建器和强类型模型可防止常见错误，并增强代码的清晰度。
- **🔐 安全设计:** 稳健的 EIP-712 签名和清晰的钱包管理模式。
- **💼 多钱包管理:** 无缝管理和切换多个交易账户（主钱包和 API 钱包）。
- **🌐 强大的 WebSocket:** 支持自动重连、指数退避和类型安全的实时数据订阅。
- **🧩 流畅直观的 API:** 简洁、现代的 API 设计，旨在提供卓越的开发者体验。

## 🆕 0.3.0 更新内容

- **与 0.2.x 彻底切割：** 删除 deprecated/兼容 API；Info 方法名与官方 `/info` 类型对齐（`referral`、`subAccounts`、`userToMultiSigSigners`、`perpDeployAuctionStatus`、`delegatorSummary` 等）。
- **15 个新 Info 接口：** `userAuthState`、`activeAssetData`、`allPerpMetas`、`perpAnnotation`、`perpCategories`、`perpConciseAnnotations`、`perpDexLimits`、`perpsAtOpenInterestCap`、`predictedFundings`、`tokenDetails`、`spotPairDeployAuctionStatus`、`outcomeMeta`、`outcomeTemplates`、`settledOutcome`、`outcomeDeployerLimits`。
- **4 个新 Exchange 动作：** `cDeposit`、`cWithdraw`、`agentSendAsset`、`sendToEvmWithData`。
- **10 个新 WebSocket 订阅：** `notification`、`webData3`、`userTwapSliceFills`、`userTwapHistory`、`allDexsClearinghouseState`、`outcomeMetaUpdates`、`fastAssetCtxs`、`l2`、`pac`、`sac`；新增 `WsCompression`（base64 raw-DEFLATE 解码）和 `Info.subscribeTyped(...)`。
- **更安全的默认值：** HTTP 日志默认 `BASIC`；`close()` 释放 SDK 自建的 OkHttp 资源；每个请求携带 `User-Agent: hyperliquid-java-sdk/0.3.0`。
- **依赖升级：** Jackson 3.3.1、Web3j 6.2.0、MessagePack 0.9.15、JUnit 5.14.5；新增 `security` profile（OWASP dependency-check）。


### 升级要点

- 删除 deprecated 与兼容方法，公开 API 统一对齐官方 Hyperliquid action/endpoint 名称。
- Info：用 `clearinghouseState` 替代 `userState`，用 `userAuthState` 替代 `extraAgents`；质押查询改用 `delegatorSummary`/`delegations`/`delegatorRewards`；原 `queryXxx` 方法改为直接 endpoint 名称。
- Exchange：使用 `usdSend`、`spotSend`、`withdraw3`、`cancelOrders`、`bulkOrders`。
- WebSocket 移除 JSON 订阅重载：请构建类型化 `Subscription` 后调用 `subscribeWithHandle(...)`；原 all-mids 流使用 `FastAssetCtxsSubscription`。REST `Info.allMids()` 保持不变。

## 🛠️ 安装部署

- **环境要求**: JDK `21+`，Maven 或 Gradle。
- **Maven**:

```xml
<dependency>
    <groupId>io.github.heiye115</groupId>
    <artifactId>hyperliquid-java-sdk</artifactId>
    <version>0.3.0</version> <!-- 建议替换为最新版本 -->
</dependency>
```

- **Gradle (Groovy)**:

```gradle
implementation 'io.github.heiye115:hyperliquid-java-sdk:0.3.0' // 建议替换为最新版本
```

## ⚡ 5分钟快速体验

这一节分为两个渐进步骤：先只读查询，再在需要交易时添加钱包配置。

### 第一步：最小只读示例（不需要私钥）

```java
public class QuickStartReadOnly {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuickStartReadOnly.class);

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder().build()) { // 默认主网
            Info info = client.getInfo();
            L2Book l2Book = info.l2Book("ETH");
            LOGGER.info("最优卖价: {}", l2Book.getLevels().get(0).get(0));
            LOGGER.info("最优买价: {}", l2Book.getLevels().get(1).get(0));
        }
    }
}
```

### 第二步：最小交易示例

**前置条件:**

1. 客户端默认连接主网。
2. 如果需要测试网，请在 Builder 中调用 `.testNetUrl()`。
3. 准备私钥（主钱包私钥或 API 钱包私钥）。
4. 通过环境变量管理私钥。

```bash
export HYPERLIQUID_PRIVATE_KEY="0x您的私钥"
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
            LOGGER.info("下单响应: {}", JSONUtil.writeValueAsString(order));
        }
    }
}
```

## 📚 文档与示例

- **API 文档：** [English](docs/api-reference-en/README.md) · [中文](docs/api-reference-zh/README.md)
- **可运行示例：** [`examples/`](examples/)

## 📚 核心功能指南

### 客户端配置

`HyperliquidClient.builder()` 提供了流式 API 用于配置。

```java
// 完整配置示例
HyperliquidClient client = HyperliquidClient.builder()
        // 网络选择
        // 为兼容旧代码默认仍连接主网；新代码建议显式调用 mainNetUrl()/testNetUrl()
        .mainNetUrl()
        
        // --- 钱包管理 ---
        // 方案一: 添加单个主私钥
        .addPrivateKey("0x您的主私钥")
        
        // 方案二: 添加多个 API 钱包 (为安全起见，推荐此方式)
        // API 钱包是您主钱包授权的子钱包
        .addApiWallet("0x您的主钱包地址1", "0x您的API私钥1")
        .addApiWallet("bot-2", "0x您的主钱包地址2", "0x您的API私钥2")
        
        // --- 性能优化 ---
        // 启动时会自动预热缓存，仅在对启动耗时极其敏感时才建议关闭
        .autoWarmUpCache(true)

        // --- Builder-deployed DEX (用于订阅 "xyz:SP500" 等符号的 WebSocket 数据) ---
        // .perpDexs(List.of("xyz"))
        // .addPerpDex("anotherDex")

        // --- (可选)网络设置 ---
        // 设置自定义HTTP客户端
        .okHttpClient(customClient)
        // 为底层 OkHttpClient 设置统一超时（单位：秒，作用于连接/读/写）
        .timeout(15)
        
        // 构建客户端实例
        .build();

// 为不同钱包获取交易实例
Exchange exchange1 = client.getExchange("0x您的主钱包地址1");
Exchange exchange2 = client.getExchange("bot-2");
```

### 查询数据 (`Info` API)

`Info` API 提供对所有公开市场数据和私有用户数据的访问。

**获取用户状态:**

```java
ClearinghouseState state = info.clearinghouseState("0x您的地址");
LOGGER.info("可提现金额: {}", state.getWithdrawable());
```

**获取未结订单:**

```java
List<OpenOrder> openOrders = info.openOrders("0x您的地址");
LOGGER.info("用户有 {} 个未结订单。", openOrders.size());
```

**获取市场元数据:**

```java
Meta meta = info.meta();
// 查找特定资产的详细信息
meta.getUniverse().stream()
    .filter(asset -> "ETH".equals(asset.getName()))
    .findFirst()
    .ifPresent(ethAsset -> LOGGER.info("ETH 的最大杠杆: {}", ethAsset.getMaxLeverage()));
```

**Optional 查询:**

对于数据不存在时返回空/`null` 的接口，优先使用显式的 `findXxx` 方法：

```java
info.findVaultDetails(vaultAddress, userAddress)
    .ifPresent(details -> LOGGER.info("Vault 名称: {}", details.getName()));
info.findLatestCandle("ETH", CandleInterval.MINUTE_1)
    .ifPresent(candle -> LOGGER.info("收盘价: {}", candle.getClosePrice()));
```

**获取借贷状态:**

```java
// 用户借贷持仓
BorrowLendUserState borrowState = info.borrowLendUserState("0x您的地址");
LOGGER.info("健康因子: {}", borrowState.getHealthFactor());

// 单个代币的资金池状态（如 0 = USDC）
BorrowLendReserveState reserve = info.borrowLendReserveState(0);
LOGGER.info("USDC 借贷利率: {}", reserve.getBorrowYearlyRate());

// 所有代币的资金池状态
List<BorrowLendReserveStateEntry> allReserves = info.allBorrowLendReserveStates();
```

### 交易 (`Exchange` API)

`Exchange` API 处理所有需要签名的状态变更操作。

**使用 `OrderRequest.Builder` 构建订单:**
构建器提供了一种类型安全的方式来构造复杂订单。

```java
// 止损市价单
OrderRequest slOrder = OrderRequest.builder()
        .perp("ETH")
        .sell("0.01") // 平多仓的方向
        .stopBelow("2900") // 当价格跌破 2900 时触发
        .marketTrigger() // 触发后作为市价单执行
        .reduceOnly() // 确保它只减少仓位
        .build();

// 止盈限价单
OrderRequest tpOrder = OrderRequest.builder()
        .perp("ETH")
        .sell("0.01")
        .stopAbove("3100") // 当价格上涨超过 3100 时触发
        .limitPrice("3100") // 作为限价单执行
        .reduceOnly()
        .build();
```

**批量下单:**
在单个原子请求中下多个订单。

```java
List<OrderRequest> orders = List.of(slOrder, tpOrder);
BulkOrderResponse bulkResponse = exchange.bulkOrders(orders);
```

**修改订单:**

```java
ModifyOrderRequest req = ModifyOrderRequest.byOid("BTC", oid);
req.setBuy(false);
req.setLimitPx("86200.0");
req.setSz("0.001");
ModifyOrderResponse result = exchange.modifyOrder(req);
```

**修改订单并跟踪替换单:**

```java
ModifyOrderRequest req = ModifyOrderRequest.byOid("BTC", oid);
req.setBuy(false);
req.setLimitPx("86200.0");
req.setSz("0.001");
req.setOrderType(LimitOrderType.gtc());

// Hyperliquid 的 modify 成功响应不包含替换单 oid。
// SDK 会附加 Cloid 并轮询 orderStatusByCloid。
ModifyOrderReceipt receipt = exchange.modifyOrderTracked(req);
if (receipt.status() == ModifyOrderTrackingStatus.OPEN) {
    long replacementOid = receipt.replacementOid();
}
```

原始 `req` 不会被修改；自动生成的跟踪 Cloid 可通过 `receipt.cloid()` 获取。
`TIMEOUT` 表示交易所已接受 modify，但 SDK 未在配置时间内观察到替换单。
修改订单的数量和价格会按下单接口相同的 tick/lot 规则规范化。

**取消订单:**

```java
// 假设 'oid' 是一个未结订单的 ID
CancelResponse cancelResponse = exchange.cancel("ETH", oid);
```

**更新杠杆:**

```java
UpdateLeverageResponse leverageResponse = exchange.updateLeverage("ETH", false, 20); // 20倍杠杆，逐仓模式
```

调整逐仓保证金时，推荐使用 coin 在前的新 API：

```java
exchange.updateIsolatedMargin("ETH", new BigDecimal("10.5"));
```

0.3.0 已删除 amount 在前的 `updateIsolatedMargin(String amount, String coinName)` 重载，请使用上面的 coin-first API。

**显式检查订单结果：**

Hyperliquid 可能返回 HTTP 200，但订单内部状态是失败。typed response 提供了辅助方法：

```java
Order order = exchange.order(request);
if (!order.isSuccess()) {
    throw new IllegalStateException(order.getFirstError());
}
// 或者：
order.requireSuccess();
```

`BulkOrderResponse` 也有相同方法；批量订单中任意子订单失败时，`requireSuccess()` 会抛异常。

**Spot 市价单可能部分成交：**

Spot market 实际提交为 IOC limit order。请使用结果对象核对请求量和成交量：

```java
MarketOrderResult result = exchange.spotMarketBuyWithResult("PURR/USDC", "100");
if (!result.fullyFilled()) {
    LOGGER.warn("部分成交: requested={}, filled={}", result.requestedSz(), result.filledSz());
}
```

**显式批量下单方法：**

```java
BulkOrderResponse response = exchange.bulkOrders(List.of(order1, order2));
BulkOrderResponse groupedResponse = exchange.bulkOrders(orderGroup);
```

**配置 HTTP 日志：**

```java
HyperliquidClient client = HyperliquidClient.builder()
    .httpLogMode(HttpLogMode.BASIC) // OFF、BASIC、SUMMARY、FULL
    .build();
```

`BASIC` 是默认模式，只输出 endpoint、状态和耗时；`FULL` 需要显式开启，DEBUG 级别输出完整请求/响应。任何模式都不会输出私钥。

### 实时数据 (WebSocket)

订阅实时数据流。`WebsocketManager` 会自动处理连接稳定性。

```java
// 定义一个OrderUpdatesSubscription 订阅
OrderUpdatesSubscription orderUpdatesSubscription = OrderUpdatesSubscription.of("0x....");

// 使用消息回调进行订阅
info.subscribe(orderUpdatesSubscription,
    // OnMessage 回调
    (message) -> {
        LOGGER.info("收到 WebSocket 消息: {}", message);
        // 在此添加您处理消息的逻辑
    }
);

// 取消订阅
// info.unsubscribe(orderUpdatesSubscription);
```

### 错误处理 (`HypeError`)

所有 SDK 特定的错误都作为 `HypeError` 抛出。这包括来自服务器的 API 错误和客户端的验证错误。

```java
try {
    // 执行某些交易操作
} catch (HypeError e) {
    if (e instanceof HypeError.ClientHypeError ce) {
        LOGGER.error("客户端错误 (status={}): {}", ce.getStatusCode(), ce.getMessage());
    } else if (e instanceof HypeError.ServerHypeError se) {
        LOGGER.error("服务端错误 (status={}): {}", se.getStatusCode(), se.getMessage());
    } else if (e instanceof HypeError.ActionRejectedHypeError are) {
        // 交易被交易所拒绝: {"status":"err","response":"..."}
        // getErrorText() 携带服务端原始错误文本
        LOGGER.error("交易被拒绝: {}", are.getErrorText());
    } else {
        LOGGER.error("SDK 错误: {}", e.getMessage());
    }
}
```


### 测试

```bash
export HYPERLIQUID_TEST_PRIVATE_KEY="0x您的测试网私钥"
mvn test
```

`HyperliquidClientTest`、`TestnetInfoIntegrationTest`、`TestnetWebSocketIntegrationTest`、
`TestnetExchangeIntegrationTest` 在设置了该环境变量时运行 testnet 实测，否则跳过。
`OrderTest` 和 `WebsocketTest` 是手动套件，默认禁用（会创建长连接或提交订单）。

### 安全扫描

```bash
# 需要 NVD API key 才能稳定下载漏洞库（或 export NVD_API_KEY）：
mvn -P security verify -DnvdApiKey=YOUR_NVD_KEY
```

`security` profile 运行 OWASP dependency-check，CVSS >= 7 时失败。普通构建不会触发漏洞扫描，
但若依赖图中出现 `io.vertx:*`、Jackson 2.x 解析器 jar（`jackson-core`/`jackson-databind`）
或 `org.connid:*` 会直接构建失败（enforcer `bannedDependencies` 守卫）。

### 发布产物

```bash
mvn -P central package
```

会在 `target/` 生成二进制、sources 和 javadoc jar。


## 📄 许可协议

本项目采用 **Apache 2.0 许可证**。详情请参阅 [LICENSE](LICENSE) 文件。

## 📞 作者联系方式：

- 微信：heiye5050
- 邮箱：heiye115@gmail.com
- Telegram：@heiye5050
