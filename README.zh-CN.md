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

- **🧑‍💻 原生 Java 开发体验**：纯 Java 客户端，提供流式
  `HyperliquidClient.builder()`、显式主网/测试网切换、可运行示例；只读行情
  无需配置私钥。
- **🛡️ 强类型协议 API**：typed request/response，统一 `queryXxx` 查询风格；
  未建模的官方能力只保留一个 raw escape hatch。
- **⚙️ 显式交易原语**：覆盖 limit、IOC、trigger、TP/SL、批量、TWAP、trailing
  stop 和 modify，不隐藏策略逻辑；仅保留 `closeAllPositions()` 仓位快捷方法。
- **🔐 安全的多账户签名**：支持 EIP-712、主钱包/API Wallet、外部签名、基于
  alias 的多账户切换，不打印私钥。
- **🌐 生产级 WebSocket**：自动重连、指数退避、用户专用连接、压缩数据处理和
  typed subscription。
- **⚡ 低延迟行情访问**：元数据与 mids 可缓存，支持启动预热，OkHttp 可定制，
  实时数据使用 typed subscription。
- **📦 对供应链友好的依赖图**：精选运行时依赖，启用依赖封禁和 runtime
  exclusion，减少调用方的传递依赖风险。

## 🆕 0.3.0 新特性

- **无兼容层**：删除 deprecated alias、策略 Builder 和旧方法名。
- **协议订单 API**：`placeOrder`、`placeOrders`、`PlaceOrderRequest`、
  `BulkPlaceOrderRequest`；仅保留 `closeAllPositions()` 高层便捷方法。
- **统一查询 API**：`Info` 读方法统一为 `queryXxx`，核心查询响应为
  `XxxResponse`。
- **统一 Action 命名**：`ExchangeActionResponse`、`CancelOrdersResponse`、
  `BulkPlaceOrderResponse`、`TrailingStopResponse`。
- **官方覆盖**：覆盖 Hyperliquid 新增 Info 端点、Exchange action 和 WS 订阅。

### 升级要点

- 用 `placeOrder(PlaceOrderRequest)` 替代 `order(OrderRequest)`。
- 用 `placeOrders(BulkPlaceOrderRequest)` 替代 `bulkOrders(...)`。
- 用不可变协议请求替代 `OrderRequest.Open/Close`、`OrderBuilder` 和
  `OrderWithTpSlBuilder`。
- 市价执行是显式的：IOC limit + 调用方选择滑点价格
  （`computeSlippagePrice`）。
- Info：用 `queryClearinghouseState` 替代 `userState`；公开读方法统一
  `queryXxx`。
- typed API 未覆盖时才使用 `postInfo` / `postAction`。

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
import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.info.L2BookResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class QuickStartReadOnly {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuickStartReadOnly.class);

    public static void main(String[] args) {
        try (HyperliquidClient client = HyperliquidClient.builder().build()) { // 默认主网
            Info info = client.getInfo();
            L2BookResponse l2Book = info.queryL2Book("ETH");
            LOGGER.info("最优买价: {}", l2Book.getLevels().get(0).get(0));
            LOGGER.info("最优卖价: {}", l2Book.getLevels().get(1).get(0));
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
        // .queryPerpDexs(List.of("xyz"))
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
ClearinghouseStateResponse state = info.queryClearinghouseState("0x您的地址");
LOGGER.info("可提现金额: {}", state.getWithdrawable());
```

**获取未结订单:**

```java
List<OpenOrder> openOrders = info.queryOpenOrders("0x您的地址");
LOGGER.info("用户有 {} 个未结订单。", openOrders.size());
```

**获取市场元数据:**

```java
MetaResponse meta = info.queryMeta();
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
BorrowLendUserStateResponse borrowState = info.queryBorrowLendUserState("0x您的地址");
LOGGER.info("健康因子: {}", borrowState.getHealthFactor());

// 单个代币的资金池状态（如 0 = USDC）
BorrowLendReserveStateResponse reserve = info.queryBorrowLendReserveState(0);
LOGGER.info("USDC 借贷利率: {}", reserve.getBorrowYearlyRate());

// 所有代币的资金池状态
List<BorrowLendReserveStateEntry> allReserves = info.queryAllBorrowLendReserveStates();
```

### 交易 (`Exchange` API)

订单是不可变的协议请求；没有 Builder，也没有普通下单时的隐式仓位推断。

```java
Exchange exchange = client.getExchange();

// GTC 限价单
PlaceOrderRequest limit = PlaceOrderRequest.limit(
        InstrumentType.PERP, "ETH", Side.BUY, "0.01", "1800.0", Tif.GTC
).withCloid(Cloid.auto());
PlaceOrderResponse response = exchange.placeOrder(limit);
response.requireSuccess();

// 显式 IOC 市价类订单
String slippagePrice = exchange.computeSlippagePrice("ETH", true, "0.05");
PlaceOrderRequest ioc = PlaceOrderRequest.limit(
        InstrumentType.PERP, "ETH", Side.BUY, "0.01", slippagePrice, Tif.IOC
);

// reduce-only TP trigger
PlaceOrderRequest takeProfit = PlaceOrderRequest.trigger(
        InstrumentType.PERP, "ETH", Side.SELL, "0.01", "3100.0", true,
        TriggerOrderType.TpslType.TP, true
);

// 官方 grouping 批量动作
BulkPlaceOrderRequest bulk = BulkPlaceOrderRequest.of(
        List.of(limit, takeProfit),
        GroupingType.NA
);
BulkPlaceOrderResponse bulkResponse = exchange.placeOrders(bulk);
bulkResponse.requireSuccess();
```

**改单：**

```java
ModifyOrderRequest request = ModifyOrderRequest.byOid("BTC", oid);
request.setBuy(false);
request.setLimitPx("86200.0");
request.setSz("0.001");
request.setOrderType(LimitOrderType.gtc());
ModifyOrderResponse result = exchange.modifyOrder(request);
```

**撤单：**

```java
CancelOrdersResponse cancelled = exchange.cancel("ETH", oid);
```

**保留的便捷方法：**

```java
BulkPlaceOrderResponse closed = exchange.closeAllPositions();
```

这是 SDK 核心保留的唯一仓位便捷方法。它会读取持仓并提交一个 reduce-only
IOC 批量动作。部分平仓、限价平仓和追踪止损属于业务层或示例模板。

**Action 响应：**

订单方法返回 `PlaceOrderResponse` / `BulkPlaceOrderResponse`；其他 action
返回 `ExchangeActionResponse`。raw escape hatch 是 `Info.postInfo` 和
`Exchange.postAction`。

**Builder Codes：**

```java
exchange.approveBuilderFee(builderAddress, "0.001%");
PlaceOrderResponse response = exchange.placeOrder(
        request,
        PlaceOrderOptions.of(new BuilderFee(builderAddress, 1))
);
```

`BuilderFee.fee` 的单位是 tenths of basis points（`1` 表示 `0.001%`，
`10` 表示 `1 bp`）。
完整流程见 `BuilderFeeOrderExample`。

### HTTP 日志

```java
HyperliquidClient client = HyperliquidClient.builder()
    .httpLogMode(HttpLogMode.BASIC) // OFF、BASIC、SUMMARY、FULL
    .build();
```

`BASIC` 是默认模式，只输出 endpoint、状态和耗时；`FULL` 可选启用，DEBUG
级别输出完整请求/响应。任何模式都不会输出私钥。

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

### 安全扫描

```bash
# 需要 NVD API key 才能稳定下载漏洞库（或 export NVD_API_KEY）：
mvn -P security verify -DnvdApiKey=YOUR_NVD_KEY
```

`security` profile 运行 OWASP dependency-check，CVSS >= 7 时失败。普通构建不会触发漏洞扫描，
但若依赖图中出现 `io.vertx:*`、Jackson 2.x 解析器 jar
（`com.fasterxml.jackson.core:jackson-core`/`com.fasterxml.jackson.core:jackson-databind`）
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
