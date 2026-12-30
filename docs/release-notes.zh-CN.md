# 发布说明（中文）

**其他语言**：[English](./release-notes-en.md)

## 0.3.0

### 重点变更

- **无兼容层**：删除 deprecated alias、策略 Builder 和旧方法名。
- **协议订单 API**：`placeOrder`、`placeOrders`、`PlaceOrderRequest`、
  `BulkPlaceOrderRequest`；仅保留 `closeAllPositions()` 高层便捷方法。
- **统一查询 API**：`Info` 读方法统一为 `queryXxx`，核心查询响应为
  `XxxResponse`。
- **统一 Action 命名**：`ExchangeActionResponse`、`CancelOrdersResponse`、
  `BulkPlaceOrderResponse`、`TrailingStopResponse`。
- **并发安全 nonce**：内部 Exchange action 在 JVM 内按签名地址分配单调
  递增 nonce；跨进程仍建议使用独立 API wallet。
- **官方覆盖**：覆盖 Hyperliquid 新增 Info 端点、Exchange action 和 WS 订阅。

### 升级要点

- 用 `placeOrder(PlaceOrderRequest)` 替代 `order(OrderRequest)`。
- 用 `placeOrders(BulkPlaceOrderRequest)` 替代 `bulkOrders(...)`。
- 用不可变协议请求替代 `OrderRequest.Open/Close`、`OrderBuilder` 和
  `OrderWithTpSlBuilder`。
- 市价执行是显式的：IOC limit + 调用方选择滑点价格
  （`computeSlippagePrice`）。
- `closeAllPositions()` 使用与官方一致的 5% 默认滑点；需要覆盖时调用
  `closeAllPositions(String slippage)`。全局和币种级滑点 setter 已删除。
- Info：用 `queryClearinghouseState` 替代 `userState`；公开读方法统一
  `queryXxx`。
- typed API 未覆盖时才使用 `postInfo` / `postAction`。
