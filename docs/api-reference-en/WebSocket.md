# WebSocket (`WebsocketManager`)

**Class:** `io.github.hyperliquid.sdk.websocket.WebsocketManager`

Created inside `Info` when **`skipWs` is false**. URL rule: `http`→`ws`, `https`→`wss`, append **`/ws`** (e.g. `https://api.hyperliquid.xyz` → `wss://api.hyperliquid.xyz/ws`).

Prefer **`Info.subscribe(...)`** so **`coin` is remapped** consistently with `meta`/`spotMeta` (`remapCoinInSubscription`).

**Builder-deployed perp DEX symbols** (e.g., `xyz:SP500`) require preloading the DEX metadata via `HyperliquidClient.builder().queryPerpDexs(List.of("xyz"))` before subscribing.

## Architecture Overview

- **Scheduler (platform thread)** owns **time**: ping, reconnect, network monitor, dedicated-close delays. All scheduled tasks are non-blocking triggers.
- **Callback executor (JDK 21 virtual threads)** owns **execution**: user `MessageCallback.onMessage()` invocations are dispatched to virtual threads so that slow/blocking callbacks cannot stall the OkHttp WS reader thread.
- These two dimensions are **not interchangeable**: virtual threads do not support `scheduleAtFixedRate`; the scheduler is not designed for concurrent execution.

## Construction and lifecycle

| Method | Description |
|--------|-------------|
| `WebsocketManager(String baseUrl)` | Calls `connect()` immediately; starts ~**20s** `ping` timer |

| Method | Description |
|--------|-------------|
| `void stop()` | Stops reconnect, closes socket, shuts down callback executor and scheduler, releases OkHttp resources; further subscribe throws `IllegalStateException` |

## Subscribe and unsubscribe

| Method | Description |
|--------|-------------|
| `void subscribe(Subscription subscription, MessageCallback callback)` | Same as `subscribeWithHandle`, discards handle |
| `ActiveSubscription subscribeWithHandle(Subscription subscription, MessageCallback callback)` | Type-safe; converted to JSON internally |
| `ActiveSubscription subscribeWithHandle(JsonNode subscription, MessageCallback callback)` | Returns ActiveSubscription for targeted unsubscribe |
| `ActiveSubscription subscribeTyped(Subscription subscription, Class<T> type, Consumer<T> callback)` | Extracts `data` and converts it to `T` |
| `ActiveSubscription subscribeTyped(Subscription subscription, TypeReference<T> type, Consumer<T> callback)` | Generic-type variant |

Duplicate subscription + same callback returns the existing ActiveSubscription.

**Note:** `ActiveSubscription` is in package `io.github.hyperliquid.sdk.model.subscription`.

| Method | Description |
|--------|-------------|
| `void unsubscribe(Subscription subscription)` | Removes one matching subscription by equality; sends server `unsubscribe` if no identical body remains |
| `boolean unsubscribe(ActiveSubscription activeSub)` | Removes one entry by id |
| `boolean unsubscribe(long subscriptionId)` | Same |

| Method | Description |
|--------|-------------|
| `Map<String, ActiveSubscription> getSubscriptions()` | Copy of active subscriptions (includes dedicated connections) |
| `ActiveSubscription getSubscriptionsByIdentifier(String identifier)` | By routing id |
| `boolean hasSubscriptions()` | |
| `int getSubscriptionCount()` | Number of distinct identifiers |

## Callbacks and listeners

| Interface | Role |
|-----------|------|
| `MessageCallback` | `void onMessage(JsonNode msg)` — dispatched on a virtual thread |
| `ConnectionListener` | `onConnecting` / `onConnected` / `onDisconnected` / `onReconnecting` / `onReconnectFailed` / `onNetworkUnavailable` / `onNetworkAvailable` |
| `CallbackErrorListener` | Fired when user callback throws; other subscriptions continue |


### Listener methods

| Method | Description |
|---|---|
| `void addConnectionListener(ConnectionListener listener)` | Add a listener for the main connection |
| `void removeConnectionListener(ConnectionListener listener)` | Remove a main connection listener |
| `void addOwnConnectionListener(ConnectionListener listener)` | Add a listener only for the manager’s own connection |
| `void addDedicatedConnectionListener(ConnectionListener listener)` | Add a listener for dedicated user connections |
| `void addCallbackErrorListener(CallbackErrorListener listener)` | Add a callback exception listener |
| `void removeCallbackErrorListener(CallbackErrorListener listener)` | Remove a callback exception listener |
| `boolean isConnected()` | Whether the main socket is connected |
## Multi-user isolation (dedicated connections)

Subscriptions for `orderUpdates`, `userEvents` and `notification` receive server messages **without a `user` field**, making it impossible to route messages to the correct callback on a shared connection. The SDK solves this with **per-user dedicated WebSocket connections**:

- When an `orderUpdates`, `userEvents` or `notification` subscription includes a `user` field, the main manager routes it to a dedicated connection keyed by `"user:{address}"`.
- Both `orderUpdates` and `userEvents` for the **same wallet** share **one** dedicated connection (reducing connection count).
- Dedicated connections inherit backoff, probe, and listener configuration from the main manager.
- Reference-counted lifecycle: when all subscriptions for a user are removed, the dedicated connection is closed after a 30-second idle delay.

## Connection and network

- On disconnect: **exponential backoff** reconnect (~1s initial + jitter, capped by `setReconnectBackoffMs` and an internal cap), **retries until** `stop()`.
- While disconnected, optional **HEAD** probe to `baseUrl` or `setNetworkProbeUrl`; on success, reconnect ASAP.
- `onFailure` / `onClosed` are guarded by `disconnectClaimed` to prevent double-reconnect and handle first-connection failures.

| Method | Description |
|--------|-------------|
| `void setNetworkProbeUrl(String url)` | Custom probe URL |
| `void setNetworkProbeDisabled(boolean disabled)` | If true, network always considered up |
| `void setNetworkCheckIntervalSeconds(int seconds)` | Probe interval, min 1s |
| `void setReconnectBackoffMs(long initialMs, long maxMs)` | Backoff bounds (capped by internal ~30s ceiling) |

## Message routing identifiers (partial)

Matches `subscriptionToIdentifier` for routing pushes to callbacks:

- `l2Book:{coin}`, `trades:{coin}`, `bbo:{coin}`, `candle:{coin},{interval}`
- `fastAssetCtxs`, `pac`, `sac`, `userEvents`, `orderUpdates`
- `userFills:{user}`, `userFundings:{user}`, `userNonFundingLedgerUpdates:{user}`, `webData2`
- `activeAssetCtx:{coin}`, `activeAssetData:{coin},{user}`, `openOrders:{user}`, `clearinghouseState:{user}`, `spotState:{user}`

**Channel mapping note:** The server sends channel `"user"` for `userEvents` subscriptions. The SDK maps this automatically — no user action required.

`coin` in identifiers is usually lowercase; see source for details.

## Info layer

- `Info.closeWs()` → `wsManager.stop()`.
- If `skipWs == true`: `subscribe` / `getSubscriptions` throw `HypeError`; some `unsubscribe` paths no-op; listener setters return without effect.

## Additional subscriptions

| Class | Type | Parameters |
|-------|------|------------|
| `NotificationSubscription` | `notification` | `user` (dedicated connection) |
| `WebData3Subscription` | `webData3` | `user` |
| `UserTwapSliceFillsSubscription` | `userTwapSliceFills` | `user` |
| `UserTwapHistorySubscription` | `userTwapHistory` | `user` |
| `AllDexsClearinghouseStateSubscription` | `allDexsClearinghouseState` | `user` |
| `OutcomeMetaUpdatesSubscription` | `outcomeMetaUpdates` | — |
| `FastAssetCtxsSubscription` | `fastAssetCtxs` | — |
| `L2Subscription` | `l2` | `c` (coin), optional `s` (nSigFigs), `m` (mantissa) |
| `PacSubscription` | `pac` | — |
| `SacSubscription` | `sac` | — |

`FastAssetCtxsSubscription` replaces the removed `allMids` subscription. The
REST `Info.queryAllMids()` endpoint is unchanged.

### Compressed payloads

`fastAssetCtxs`, compressed `l2` diffs (`data.c`), `pac`, and `sac` send a
base64 string whose bytes are a **raw DEFLATE** stream (RFC 1951, no zlib/gzip
wrapper). Decode with:

```java
import io.github.hyperliquid.sdk.utils.WsCompression;

info.subscribeWithHandle(FastAssetCtxsSubscription.of(), msg -> {
    tools.jackson.databind.JsonNode data =
            WsCompression.decodeBase64RawDeflate(msg.path("data"));
    // data: { "BTC": { "markPx": "...", "midPx": "..." }, ... }
});
```

### Typed callbacks

For uncompressed JSON payloads, `Info.subscribeTyped(...)` extracts `data` and
converts it to the requested type:

```java
info.subscribeTyped(WebData3Subscription.of(address), MyWebData3.class, value -> {
    // value is the converted data object
});
```

It is not suitable for compressed payloads; use `WsCompression` for those.

### Additional routing identifiers

- `webData3:{user}`, `userTwapSliceFills:{user}`, `userTwapHistory:{user}`,
  `allDexsClearinghouseState:{user}`, `notification:{user}`
- `outcomeMetaUpdates`, `fastAssetCtxs`, `pac`, `sac`
- `l2:{coin}` (compressed diffs are routed to all `l2` subscribers; the coin is
  inside the decoded payload)
