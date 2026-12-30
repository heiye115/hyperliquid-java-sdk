# Release Notes (English)

**Other languages:** [中文](./release-notes.zh-CN.md)

## 0.3.0

### Highlights

- **No compatibility layer:** deprecated aliases, strategy builders, and legacy
  method names are removed.
- **Protocol order API:** `placeOrder`, `placeOrders`, `PlaceOrderRequest`, and
  `BulkPlaceOrderRequest`; the only retained position convenience is
  `closeAllPositions()`.
- **Uniform query API:** `Info` read methods use `queryXxx`; core query
  responses use `XxxResponse`.
- **Typed action names:** `ExchangeActionResponse`, `CancelOrdersResponse`,
  `BulkPlaceOrderResponse`, and `TrailingStopResponse`.
- **Concurrency-safe nonces:** internal Exchange actions use signer-scoped
  monotonic nonces within the JVM; use separate API wallets across processes.
- **Official coverage:** new Info endpoints, Exchange actions, and WebSocket
  subscriptions from Hyperliquid 0.3.0.

### Migration notes

- Replace `order(OrderRequest)` with `placeOrder(PlaceOrderRequest)`.
- Replace `bulkOrders(...)` with `placeOrders(BulkPlaceOrderRequest)`.
- Replace `OrderRequest.Open/Close`, `OrderBuilder`, and
  `OrderWithTpSlBuilder` with immutable protocol requests.
- Market-like execution is explicit: IOC limit + caller-selected slippage
  price (`computeSlippagePrice`).
- `closeAllPositions()` uses the official-style 5% default; use
  `closeAllPositions(String slippage)` to override it. Global and per-coin
  slippage setters are removed.
- Info: use `queryClearinghouseState` instead of `userState`; all public
  Info reads now follow `queryXxx`.
- Use `postInfo` and `postAction` only when the typed API has not exposed an
  endpoint yet.
