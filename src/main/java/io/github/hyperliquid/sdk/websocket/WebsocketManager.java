package io.github.hyperliquid.sdk.websocket;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import io.github.hyperliquid.sdk.model.subscription.ActiveSubscription;
import io.github.hyperliquid.sdk.model.subscription.Subscription;
import io.github.hyperliquid.sdk.utils.JSONUtil;
import okhttp3.*;
import okio.ByteString;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Manages a single WebSocket connection to Hyperliquid's public WS API ({@code wss://host/ws}).
 * <p>
 * Responsibilities: connect/reconnect with exponential backoff, resubscribe after reconnect,
 * route incoming messages to callbacks by subscription identifier, optional HTTP HEAD network probing
 * while disconnected, and periodic application-level {@code ping} frames.
 * </p>
 */
public class WebsocketManager {

    /**
     * Logger
     */
    private static final Logger log = LoggerFactory.getLogger(WebsocketManager.class);

    /**
     * Original API root URL (http/https), used for network availability detection
     */
    private final String baseUrl;
    /**
     * WebSocket connection URL (derived from baseUrl)
     */
    private final String wsUrl;
    /**
     * Network detection URL (optional, overrides baseUrl for detection if set)
     */
    private String probeUrl;
    /**
     * Whether to disable network detection (considered always available if disabled)
     */
    private boolean probeDisabled = false;
    /**
     * WebSocket main client (used to establish and manage WS connections)
     */
    private final OkHttpClient client;
    /**
     * Current WebSocket connection instance
     */
    private WebSocket webSocket;
    /**
     * Whether the manager has been stopped (no reconnection after stop)
     */
    private volatile boolean stopped = false;
    /**
     * Whether the current connection is established
     */
    private volatile boolean connected = false;

    /**
     * Guard flag to ensure disconnect is handled exactly once per connection attempt.
     * Reset in connect(), claimed in onFailure/onClosed. Prevents both double-reconnect
     * (OkHttp may call both callbacks) and missed reconnect on first connection failure.
     */
    private volatile boolean disconnectClaimed = false;

    /**
     * Number of reconnection attempts made
     */
    private volatile int reconnectAttempts = 0;
    /**
     * Current reconnection delay in milliseconds (exponential backoff), initial 1s (configurable)
     */
    private volatile long backoffMs = 1_000L;
    /**
     * Initial reconnection delay in milliseconds (reset to this value after successful connection)
     */
    private volatile long initialBackoffMs = backoffMs;
    /**
     * Internal maximum backoff limit in milliseconds (fixed at 30s)
     */
    private final long maxBackoffMs = 30_000L;
    /**
     * Externally configured maximum backoff limit in milliseconds (does not exceed internal limit)
     */
    private volatile long configMaxBackoffMs = maxBackoffMs;
    /**
     * Reference to scheduled reconnection task
     */
    private volatile ScheduledFuture<?> reconnectFuture;


    /**
     * Current network detection status (true means available)
     */
    private volatile boolean networkAvailable = true;
    /**
     * Network status check interval in seconds (default 5 seconds)
     */
    private int networkCheckIntervalSeconds = 5;
    /**
     * Network monitoring task reference (periodic detection when disconnected)
     */
    private volatile ScheduledFuture<?> networkMonitorFuture;
    /**
     * Lightweight HTTP client for network detection (short timeout)
     */
    private final OkHttpClient networkClient;

    /**
     * Active subscription collection, stored and deduplicated by identifier
     */
    private final Map<String, ActiveSubscription> subscriptions = new ConcurrentHashMap<>();
    /**
     * Scheduled task scheduler (used for heartbeats, reconnection, network monitoring, and dedicated-close).
     * <p>
     * Design principle: scheduler owns "time" (delays, periods), NOT execution throughput.
     * A single platform thread is sufficient because all scheduled tasks are non-blocking
     * (reconnect triggers, ping sends, dedicated-close checks). Heavy I/O and user callbacks
     * are dispatched to virtual threads via {@link #callbackExecutor}, so the scheduler
     * thread is never held up by blocking work.
     * </p>
     */
    private final ScheduledThreadPoolExecutor scheduler = createScheduler();

    private static ScheduledThreadPoolExecutor createScheduler() {
        ScheduledThreadPoolExecutor exec = new ScheduledThreadPoolExecutor(
                1,
                Thread.ofPlatform().name("ws-scheduler").factory()
        );
        exec.setRemoveOnCancelPolicy(true); // Prevent memory leaks from cancelled tasks
        return exec;
    }

    /**
     * Virtual-thread-per-task executor for dispatching user callbacks.
     * <p>
     * Design principle: virtual threads own "execution" — they are lightweight, cheap to create,
     * and ideal for I/O-bound user callbacks that may block. This keeps the OkHttp WS reader thread
     * free to continue processing inbound frames while callbacks run concurrently.
     * </p>
     * <p>
     * Note: {@code newVirtualThreadPerTaskExecutor()} does NOT support scheduling;
     * that is why the scheduler remains a {@link ScheduledThreadPoolExecutor}.
     * </p>
     */
    private final ExecutorService callbackExecutor = Executors.newVirtualThreadPerTaskExecutor();
    /**
     * Global subscription-id generator — shared across ALL WebsocketManager instances
     * (main + dedicated) so that every subscriptionId is JVM-unique.
     * This prevents routing collisions when subscriptionRouting maps ids from
     * different connections.
     */
    private static final AtomicLong GLOBAL_SUB_ID = new AtomicLong(0L);

    // ======================== Dedicated connection support ========================
    // For subscriptions whose server messages lack a user field (orderUpdates, userEvents),
    // each user gets a dedicated WebSocket connection so messages are naturally isolated.
    // Key strategy: per-user ("user:0x..."), not per-subscription-type — both orderUpdates
    // and userEvents for the same wallet share one WebSocket, reducing connection count.

    /**
     * Whether this manager is a dedicated (per-user) connection.
     * Dedicated managers never create sub-dedicated connections, preventing recursion.
     */
    private final boolean isDedicated;

    /**
     * Dedicated connection pool. Key = "user:0x..." — one WebSocket per wallet address.
     */
    private final Map<String, WebsocketManager> dedicatedConnections = new ConcurrentHashMap<>();

    /**
     * Reference count per dedicated key (number of active subscriptions on that connection),
     * used for idle-close decisions.
     */
    private final Map<String, AtomicInteger> dedicatedRefCount = new ConcurrentHashMap<>();

    /**
     * Maps a globally-unique subscriptionId to the WebsocketManager that owns it
     * (either this main manager or a dedicated one). Used to route unsubscribe calls.
     */
    private final Map<Long, WebsocketManager> subscriptionRouting = new ConcurrentHashMap<>();

    /**
     * Connection status listener: used to notify connection, disconnection, reconnection, and network status changes.
     */
    public interface ConnectionListener {
        /**
         * Connection is being established (includes reconnection process)
         */
        void onConnecting(String url);

        /**
         * Connection established
         */
        void onConnected(String url);

        /**
         * Connection disconnected (code/reason/cause may be null)
         */
        void onDisconnected(String url, int code, String reason, Throwable cause);

        /**
         * Entering reconnection: attempt is the attempt number (starting from 1), nextDelayMs is the delay in milliseconds for the next attempt
         */
        void onReconnecting(String url, int attempt, long nextDelayMs);

        /**
         * Reconnection failed: exceeded maximum attempts
         */
        void onReconnectFailed(String url, int attempted, Throwable lastError);

        /**
         * Network unavailable
         */
        void onNetworkUnavailable(String url);

        /**
         * Network recovered
         */
        void onNetworkAvailable(String url);
    }

    /**
     * Connection listener collection (thread-safe)
     */
    private final List<ConnectionListener> connectionListeners = Collections.synchronizedList(new ArrayList<>());

    /**
     * Listeners notified by THIS manager only — not copied onto dedicated
     * connections. Lets a caller tell the main socket apart from the per-user
     * dedicated ones, which {@link #connectionListeners} cannot: a dedicated
     * manager reports the same wsUrl.
     */
    private final List<ConnectionListener> ownConnectionListeners = Collections.synchronizedList(new ArrayList<>());

    /**
     * Listeners attached to dedicated connections only (existing and future
     * ones), never notified by the main manager. See
     * {@link #addDedicatedConnectionListener}.
     */
    private final List<ConnectionListener> dedicatedConnectionListeners = Collections.synchronizedList(new ArrayList<>());

    /**
     * Invoked for each inbound JSON message whose channel matches an active subscription.
     */
    public interface MessageCallback {
        /**
         * @param msg Parsed WebSocket payload (channel-specific structure)
         */
        void onMessage(JsonNode msg);
    }

    /**
     * Callback exception listener interface.
     * When user callbacks throw exceptions, the framework captures and notifies this listener.
     */
    public interface CallbackErrorListener {
        /**
         * Triggered when user callback throws an exception.
         *
         * @param url        Current WebSocket URL
         * @param identifier Subscription identifier (generated by subscriptionToIdentifier/wsMsgToIdentifier)
         * @param message    Message that caused the exception (raw JSON)
         * @param error      Exception object
         */
        void onCallbackError(String url, String identifier, JsonNode message, Throwable error);
    }

    /**
     * Callback exception listener collection (thread-safe)
     */
    private final List<CallbackErrorListener> callbackErrorListeners = Collections.synchronizedList(new ArrayList<>());

    /**
     * Public constructor — creates a main (non-dedicated) WebSocket manager.
     *
     * @param baseUrl API root URL (http/https), automatically converted to ws/wss
     */
    public WebsocketManager(String baseUrl) {
        this(baseUrl, false);
    }

    /**
     * Internal constructor supporting both main and dedicated instances.
     *
     * @param baseUrl     API root URL
     * @param isDedicated true for dedicated per-user connections (no sub-dedicated routing)
     */
    private WebsocketManager(String baseUrl, boolean isDedicated) {
        this.baseUrl = baseUrl;
        this.isDedicated = isDedicated;
        String scheme = baseUrl.startsWith("https") ? "wss" : "ws";
        String tail = baseUrl.replaceFirst("https?", "");
        this.wsUrl = scheme + tail + "/ws";
        this.probeUrl = null;
        this.client = new OkHttpClient.Builder()
                .pingInterval(Duration.ofSeconds(20))
                .readTimeout(Duration.ofSeconds(0)) // WebSocket does not set readTimeout
                .build();
        // Lightweight client for network connectivity check (short timeout)
        this.networkClient = new OkHttpClient.Builder()
                .connectTimeout(Duration.ofSeconds(3))
                .readTimeout(Duration.ofSeconds(3))
                .callTimeout(Duration.ofSeconds(5))
                .build();
        // A dedicated manager is started by createDedicatedManager() only after it
        // has inherited the listeners — connecting here would let its first
        // onConnecting/onConnected fire before anyone is attached.
        if (!isDedicated) {
            connect();
            startPing();
        }
    }

    /**
     * Create a dedicated per-user WebSocket manager that inherits all configuration
     * (backoff, probe, listeners) from this main manager. Dedicated managers have
     * {@code isDedicated=true} so they never create sub-dedicated connections.
     */
    private WebsocketManager createDedicatedManager() {
        WebsocketManager ws = new WebsocketManager(baseUrl, true);

        // Inherit backoff configuration
        ws.setReconnectBackoffMs(initialBackoffMs, configMaxBackoffMs);

        // Inherit network probe configuration
        ws.setNetworkCheckIntervalSeconds(networkCheckIntervalSeconds);
        ws.setNetworkProbeDisabled(probeDisabled);
        if (probeUrl != null) {
            ws.setNetworkProbeUrl(probeUrl);
        }

        // Copy connection listeners (thread-safe iteration via synchronized list)
        synchronized (connectionListeners) {
            for (ConnectionListener l : connectionListeners) {
                ws.addConnectionListener(l);
            }
        }

        // Copy dedicated-connection listeners (existing and future dedicated sockets)
        synchronized (dedicatedConnectionListeners) {
            for (ConnectionListener l : dedicatedConnectionListeners) {
                ws.addConnectionListener(l);
            }
        }

        // Copy callback error listeners
        synchronized (callbackErrorListeners) {
            for (CallbackErrorListener l : callbackErrorListeners) {
                ws.addCallbackErrorListener(l);
            }
        }

        // Connect only now that configuration and listeners are in place; a
        // dedicated manager must not fire its first onConnecting/onConnected
        // before anyone is attached to observe them.
        ws.connect();
        ws.startPing();
        return ws;
    }

    /**
     * Establish (or re-establish) WebSocket connection.
     * Will automatically resend all subscriptions in onOpen.
     */
    private void connect() {
        disconnectClaimed = false;
        notifyConnecting();
        Request request = new Request.Builder().url(wsUrl).build();
        this.webSocket = client.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(@NotNull WebSocket webSocket, @NotNull Response response) {
                connected = true;
                reconnectAttempts = 0;
                backoffMs = initialBackoffMs;
                stopNetworkMonitor();
                log.debug("WebSocket connected url={} activeSubscriptions={}",
                        wsUrl, subscriptions.size());
                notifyConnected();
                // Re-subscribe
                for (ActiveSubscription activeSubscription : subscriptions.values()) {
                    sendSubscribe(activeSubscription.subscription);
                }
            }

            @Override
            public void onMessage(@NotNull WebSocket webSocket, @NotNull String text) {
                try {
                    JsonNode msg = JSONUtil.readTree(text);
                    String identifier = toIdentifier(msg);
                    if (identifier == null || !subscriptions.containsKey(identifier)) return;
                    ActiveSubscription activeSubscription = subscriptions.get(identifier);
                    callbackExecutor.execute(() -> {
                        try {
                            activeSubscription.callback.onMessage(msg);
                        } catch (Exception cbEx) {
                            log.warn("WebSocket callback exception identifier={}", identifier, cbEx);
                            notifyCallbackError(identifier, msg, cbEx);
                        }
                    });
                } catch (JacksonException e) {
                    log.debug("Failed to parse WebSocket message length={}", text.length(), e);
                }
            }

            @Override
            public void onMessage(@NotNull WebSocket webSocket, @NotNull ByteString bytes) {
                onMessage(webSocket, bytes.utf8());
            }

            @Override
            public void onFailure(@NotNull WebSocket webSocket, @NotNull Throwable t, Response response) {
                // Guard: claim disconnect exactly once per connection attempt.
                // OkHttp may call both onFailure and onClosed for the same disconnect event;
                // disconnectClaimed ensures we don't double-reconnect, and also handles the
                // case where the first connection attempt fails (connected is still false).
                if (!disconnectClaimed) {
                    disconnectClaimed = true;
                    connected = false;
                    int httpStatus = response == null ? -1 : response.code();
                    if (stopped) {
                        log.debug("WebSocket connection failed after stop url={} httpStatus={}",
                                wsUrl, httpStatus, t);
                    } else {
                        log.warn("WebSocket connection failed url={} httpStatus={}",
                                wsUrl, httpStatus, t);
                    }
                    notifyDisconnected(-1, String.valueOf(t), t);
                    if (!stopped) {
                        scheduleReconnect(t, null, null);
                    }
                }
            }

            @Override
            public void onClosing(@NotNull WebSocket webSocket, int code, @NotNull String reason) {
                webSocket.close(code, reason);
            }

            @Override
            public void onClosed(@NotNull WebSocket webSocket, int code, @NotNull String reason) {
                // Guard: claim disconnect exactly once per connection attempt.
                // Prevents double-reconnect when onFailure has already handled the disconnect.
                if (!disconnectClaimed) {
                    disconnectClaimed = true;
                    connected = false;
                    if (stopped) {
                        log.debug("WebSocket closed after stop url={} code={} reason={}",
                                wsUrl, code, reason);
                    } else {
                        log.warn("WebSocket disconnected url={} code={} reason={}",
                                wsUrl, code, reason);
                    }
                    notifyDisconnected(code, reason, null);
                    if (!stopped) {
                        scheduleReconnect(null, code, reason);
                    }
                }
            }
        });
    }

    private void startPing() {
        scheduler.scheduleAtFixedRate(this::sendPing, 20, 20, TimeUnit.SECONDS);
    }

    /**
     * Send ping message (internal method, automatically called by timer)
     */
    private void sendPing() {
        if (webSocket != null && connected) {
            Map<String, Object> payload = Map.of("method", "ping");
            try {
                webSocket.send(JSONUtil.writeValueAsString(payload));
            } catch (Exception e) {
                log.debug("Failed to send ping message", e);
            }
        }
    }

    /**
     * Stop and close connection, including all dedicated connections.
     */
    public void stop() {
        stopped = true;

        // Stop all dedicated connections first
        for (Map.Entry<String, WebsocketManager> entry : dedicatedConnections.entrySet()) {
            entry.getValue().stop();
        }
        dedicatedConnections.clear();
        subscriptionRouting.clear();
        dedicatedRefCount.clear();

        // CancelOrdersResponse all scheduled tasks first
        cancelTask(reconnectFuture);
        cancelTask(networkMonitorFuture);

        // Close WebSocket connection
        if (webSocket != null) {
            try {
                webSocket.close(1000, "stop");
            } catch (Exception e) {
                log.debug("Error while closing WebSocket on stop", e);
            }
            webSocket = null;
        }

        // Gracefully shut down callback executor (virtual threads)
        try {
            callbackExecutor.shutdown();
            if (!callbackExecutor.awaitTermination(2, TimeUnit.SECONDS)) {
                callbackExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            callbackExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }

        // Gracefully shut down scheduler
        try {
            scheduler.shutdown();
            if (!scheduler.awaitTermination(2, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }

        // Close OkHttpClient resources (release connection pool and thread pool)
        try {
            client.dispatcher().executorService().shutdown();
            client.connectionPool().evictAll();
        } catch (Exception e) {
            log.debug("Error while shutting down WebSocket client", e);
        }

        try {
            networkClient.dispatcher().executorService().shutdown();
            networkClient.connectionPool().evictAll();
        } catch (Exception e) {
            log.debug("Error while shutting down network client", e);
        }
    }

    /**
     * Schedule a reconnection attempt (with exponential backoff, unlimited retries until success).
     * Initial 1s, maximum 30s, unlimited retries; also starts network monitoring, triggers immediate reconnection when network recovers.
     */
    private synchronized void scheduleReconnect(Throwable cause, Integer code, String reason) {
        if (stopped || scheduler.isShutdown())
            return;
        // Conservatively close old connection resources
        if (webSocket != null) {
            try {
                webSocket.close(1001, "reconnect");
            } catch (Exception e) {
                log.debug("Error while closing WebSocket for reconnect", e);
            }
            webSocket = null;
        }

        long nextDelay = backoffMs + (long) (Math.random() * 250L); // Small jitter
        notifyReconnecting(reconnectAttempts + 1, nextDelay);

        cancelTask(reconnectFuture);
        reconnectFuture = scheduler.schedule(() -> {
            if (!stopped) {
                connect();
            }
        }, nextDelay, TimeUnit.MILLISECONDS);
        log.debug("WebSocket reconnect scheduled url={} attempt={} delayMs={}",
                wsUrl, reconnectAttempts + 1, nextDelay);

        reconnectAttempts++;
        // Backoff growth is constrained by two limits: internal limit and external configuration limit
        backoffMs = Math.min(Math.min(maxBackoffMs, configMaxBackoffMs), backoffMs * 2);

        startNetworkMonitor();
    }

    /**
     * Start network status monitoring (only runs when disconnected)
     */
    private synchronized void startNetworkMonitor() {
        if (networkMonitorFuture != null && !networkMonitorFuture.isCancelled())
            return;
        networkMonitorFuture = scheduler.scheduleWithFixedDelay(() -> {
            boolean ok = isNetworkAvailable();
            if (ok) {
                if (!networkAvailable) {
                    networkAvailable = true;
                    notifyNetworkAvailable();
                }
                // Network available and currently not connected: attempt quick reconnection (reset backoff and count)
                if (!connected && !stopped) {
                    // Synchronize to avoid race with scheduleReconnect() on reconnectFuture
                    synchronized (WebsocketManager.this) {
                        if (!stopped && !scheduler.isShutdown()) {
                            backoffMs = initialBackoffMs;
                            reconnectAttempts = 0;
                            cancelTask(reconnectFuture);
                            notifyReconnecting(1, 0);
                            reconnectFuture = scheduler.schedule(this::connect, 0, TimeUnit.MILLISECONDS);
                        }
                    }
                }
            } else {
                if (networkAvailable) {
                    networkAvailable = false;
                    notifyNetworkUnavailable();
                }
            }
        }, 0, networkCheckIntervalSeconds, TimeUnit.SECONDS);
    }

    /**
     * Stop network status monitoring
     */
    private synchronized void stopNetworkMonitor() {
        if (networkMonitorFuture != null) {
            networkMonitorFuture.cancel(false);
            networkMonitorFuture = null;
        }
        networkAvailable = true; // Consider available by default when stopping monitoring
    }

    /**
     * Enhanced network availability detection: HEAD request to baseUrl, allows 2xx/3xx, supports retry
     */
    private boolean isNetworkAvailable() {
        if (probeDisabled) {
            return true;
        }
        String url = probeUrl != null ? probeUrl : baseUrl;
        int maxRetries = 2;
        long retryDelayMs = 100;

        for (int attempt = 0; attempt < maxRetries; attempt++) {
            try {
                Request req = new Request.Builder().url(url).head().build();
                try (Response resp = networkClient.newCall(req).execute()) {
                    if (resp.code() < 400) {
                        return true;
                    }
                }
            } catch (Exception e) {
                // Only return false on the last attempt failure
                if (attempt == maxRetries - 1) {
                    log.debug("Network probe failed url={} retries={} error={}",
                            url, maxRetries, e.toString());
                    return false;
                }
                // Not the last attempt, wait and retry
                try {
                    Thread.sleep(retryDelayMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
        return false;
    }

    /**
     * Overrides the URL used for HTTP HEAD network probes while disconnected (default: {@link #baseUrl}).
     *
     * @param url Full URL reachable from the client (e.g. {@code https://api.hyperliquid.xyz})
     */
    public void setNetworkProbeUrl(String url) {
        this.probeUrl = url;
    }

    /**
     * When {@code true}, skips HTTP probing and treats the network as always available for reconnect logic.
     *
     * @param disabled {@code true} to disable probes
     */
    public void setNetworkProbeDisabled(boolean disabled) {
        this.probeDisabled = disabled;
    }

    /**
     * Add connection status listener
     */
    public void addConnectionListener(ConnectionListener l) {
        if (l != null)
            connectionListeners.add(l);
    }

    /**
     * Whether this (main) manager's socket is currently open.
     *
     * @return true when the WebSocket is connected
     */
    public boolean isConnected() {
        return connected;
    }

    /**
     * Add a listener notified by this (main) connection only — unlike
     * {@link #addConnectionListener}, it is not inherited by dedicated per-user
     * connections, so its events always describe the main socket.
     *
     * @param l Connection listener (null is ignored)
     */
    public void addOwnConnectionListener(ConnectionListener l) {
        if (l != null)
            ownConnectionListeners.add(l);
    }

    /**
     * Add a listener attached to every dedicated per-user connection
     * (orderUpdates/userEvents) — those already open and those created later —
     * and never notified by the main connection.
     *
     * @param l Connection listener (null is ignored)
     */
    public void addDedicatedConnectionListener(ConnectionListener l) {
        if (l == null)
            return;
        dedicatedConnectionListeners.add(l);
        for (WebsocketManager dedicated : dedicatedConnections.values()) {
            dedicated.addConnectionListener(l);
        }
    }

    /**
     * Remove connection status listener
     */
    public void removeConnectionListener(ConnectionListener l) {
        if (l != null)
            connectionListeners.remove(l);
    }

    /**
     * Add callback exception listener
     */
    public void addCallbackErrorListener(CallbackErrorListener l) {
        if (l != null)
            callbackErrorListeners.add(l);
    }

    /**
     * Remove callback exception listener
     */
    public void removeCallbackErrorListener(CallbackErrorListener l) {
        if (l != null)
            callbackErrorListeners.remove(l);
    }

    /**
     * Set network monitoring check interval in seconds (default 5)
     */
    public void setNetworkCheckIntervalSeconds(int seconds) {
        this.networkCheckIntervalSeconds = Math.max(1, seconds);
    }

    /**
     * Set reconnection exponential backoff parameters.
     *
     * @param initialMs Initial reconnection delay in milliseconds (recommended 500ms~2000ms)
     * @param maxMs     Maximum reconnection delay in milliseconds (recommended not to exceed 30000ms)
     */
    public void setReconnectBackoffMs(long initialMs, long maxMs) {
        long init = Math.max(100, initialMs);
        long max = Math.max(init, maxMs);
        this.initialBackoffMs = init;
        this.backoffMs = init;
        this.configMaxBackoffMs = Math.min(maxBackoffMs, max);
    }

    /**
     * Safely cancel scheduled task
     */
    private void cancelTask(ScheduledFuture<?> future) {
        if (future != null && !future.isCancelled()) {
            future.cancel(false);
        }
    }

    /**
     * Generic listener notification method (defensive, single listener exception does not affect others)
     */
    private <T> void notifyListeners(List<T> listeners, java.util.function.Consumer<T> action) {
        synchronized (listeners) {
            for (T listener : listeners) {
                try {
                    action.accept(listener);
                } catch (Exception e) {
                    log.warn("Listener callback threw exception listener={}", listener, e);
                }
            }
        }
    }

    // Listener notification wrapper (use generic method to reduce duplicate code)
    private void notifyConnecting() {
        notifyListeners(connectionListeners, l -> l.onConnecting(wsUrl));
        notifyListeners(ownConnectionListeners, l -> l.onConnecting(wsUrl));
    }

    private void notifyConnected() {
        notifyListeners(connectionListeners, l -> l.onConnected(wsUrl));
        notifyListeners(ownConnectionListeners, l -> l.onConnected(wsUrl));
    }

    private void notifyDisconnected(int code, String reason, Throwable cause) {
        notifyListeners(connectionListeners, l -> l.onDisconnected(wsUrl, code, reason, cause));
        notifyListeners(ownConnectionListeners, l -> l.onDisconnected(wsUrl, code, reason, cause));
    }

    private void notifyReconnecting(int attempt, long nextDelayMs) {
        notifyListeners(connectionListeners, l -> l.onReconnecting(wsUrl, attempt, nextDelayMs));
    }

    private void notifyNetworkUnavailable() {
        log.debug("WebSocket network became unavailable url={}", wsUrl);
        notifyListeners(connectionListeners, l -> l.onNetworkUnavailable(wsUrl));
    }

    private void notifyNetworkAvailable() {
        log.debug("WebSocket network became available url={}", wsUrl);
        notifyListeners(connectionListeners, l -> l.onNetworkAvailable(wsUrl));
    }

    /**
     * Notify: user callback exception
     */
    private void notifyCallbackError(String identifier, JsonNode msg, Throwable error) {
        notifyListeners(callbackErrorListeners, l -> l.onCallbackError(wsUrl, identifier, msg, error));
    }

    /**
     * Subscribe to messages (type-safe version, using Subscription entity class).
     *
     * @param subscription Subscription object (Subscription entity class)
     * @param callback     Callback
     */
    public void subscribe(Subscription subscription, MessageCallback callback) {
        subscribeWithHandle(subscription, callback);
    }

    /**
     * Type-safe subscribe that returns an {@link ActiveSubscription} for later {@link #unsubscribe(ActiveSubscription)}.
     *
     * @param subscription Typed subscription model
     * @param callback     Message callback
     * @return ActiveSubscription identifying this registration
     * @throws IllegalStateException    If {@link #stop()} was called
     * @throws IllegalArgumentException If {@code subscription} or {@code callback} is null
     */
    public ActiveSubscription subscribeWithHandle(Subscription subscription, MessageCallback callback) {
        if (stopped) {
            throw new IllegalStateException("WebsocketManager has been stopped, cannot subscribe");
        }
        if (subscription == null) {
            throw new IllegalArgumentException("subscription cannot be null");
        }
        if (callback == null) {
            throw new IllegalArgumentException("callback cannot be null");
        }
        JsonNode jsonNode = JSONUtil.convertValue(subscription, JsonNode.class);
        return subscribeWithHandle(jsonNode, callback);
    }


    /**
     * Determine whether a subscription requires a dedicated connection.
     * <p>
     * Server messages for orderUpdates and userEvents do not include a user field,
     * so they cannot be multiplexed on a shared connection. Each user gets its own
     * dedicated WebSocket connection instead.
     * </p>
     */
    private boolean requiresDedicatedConnection(JsonNode subscription) {
        if (!subscription.has("type")) return false;
        String type = subscription.get("type").asString();
        return "orderUpdates".equals(type) || "userEvents".equals(type) || "notification".equals(type);
    }

    /**
     * Build the per-user dedicated connection key from a subscription JSON.
     * Format: "user:0x..." — both orderUpdates and userEvents for the same wallet
     * share one dedicated connection.
     *
     * @throws IllegalArgumentException if the subscription lacks a user field
     */
    private String buildDedicatedKey(JsonNode subscription) {
        JsonNode userNode = subscription.get("user");
        if (userNode == null || !userNode.isTextual()) {
            String type = subscription.has("type") ? subscription.get("type").asString() : "unknown";
            throw new IllegalArgumentException(type + " subscription requires a user field");
        }
        return "user:" + userNode.asString().toLowerCase(Locale.ROOT);
    }

    /**
     * Subscribe with a raw JSON subscription object and return an ActiveSubscription for targeted unsubscribe.
     *
     * @param subscription Subscription JSON (e.g. {@code {"type":"l2Book","coin":"BTC"}})
     * @param callback     Message callback
     * @return ActiveSubscription with unique {@link ActiveSubscription#getSubscriptionId()}
     * @throws IllegalStateException    If {@link #stop()} was called
     * @throws IllegalArgumentException If {@code subscription} or {@code callback} is null
     */
    public ActiveSubscription subscribeWithHandle(JsonNode subscription, MessageCallback callback) {
        if (stopped) {
            throw new IllegalStateException("WebsocketManager has been stopped, cannot subscribe");
        }
        if (subscription == null) {
            throw new IllegalArgumentException("subscription cannot be null");
        }
        if (callback == null) {
            throw new IllegalArgumentException("callback cannot be null");
        }

        // Dedicated connection routing for subscriptions whose server messages lack user field.
        // Only the main (non-dedicated) manager creates dedicated connections; dedicated managers
        // handle subscriptions directly, preventing recursion.
        if (!isDedicated && requiresDedicatedConnection(subscription)) {
            String dedicatedKey = buildDedicatedKey(subscription);
            WebsocketManager dedicated = dedicatedConnections.computeIfAbsent(dedicatedKey, k -> {
                log.debug("Creating dedicated WebSocket connection key={}", k);
                return createDedicatedManager();
            });
            // Atomic init + increment via single computeIfAbsent
            dedicatedRefCount.computeIfAbsent(dedicatedKey, key -> new AtomicInteger(0)).incrementAndGet();
            ActiveSubscription activeSub = dedicated.subscribeWithHandle(subscription, callback);
            subscriptionRouting.put(activeSub.subscriptionId, dedicated);
            return activeSub;
        }

        String identifier = toIdentifier(subscription);
        if (subscriptions.containsKey(identifier)) {
            return subscriptions.get(identifier);
        }
        long subscriptionId = GLOBAL_SUB_ID.incrementAndGet();
        ActiveSubscription activeSub = new ActiveSubscription(subscription, callback, subscriptionId);
        // Put before sendSubscribe: ensures the entry is visible to onOpen's resubscribe loop
        // and closes the dedup window for concurrent subscribeWithHandle calls.
        subscriptions.put(identifier, activeSub);
        sendSubscribe(subscription);
        return activeSub;
    }

    private void sendSubscribe(JsonNode subscription) {
        if (webSocket == null || !connected) {
            log.debug("Skipped subscribe because WebSocket is not connected identifier={}",
                    toIdentifier(subscription));
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("method", "subscribe");
        payload.put("subscription", subscription);
        try {
            boolean queued = webSocket.send(JSONUtil.writeValueAsString(payload));
            if (!queued) {
                log.warn("Failed to queue subscribe message identifier={}", toIdentifier(subscription));
            }
        } catch (Exception e) {
            log.warn("Failed to send subscribe message identifier={}", toIdentifier(subscription), e);
        }
    }

    /**
     * Unsubscribe (type-safe version, using Subscription entity class).
     *
     * @param subscription Subscription object (Subscription entity class)
     */
    public void unsubscribe(Subscription subscription) {
        if (subscription == null) {
            throw new IllegalArgumentException("subscription cannot be null");
        }

        // Convert Subscription object to JsonNode
        JsonNode jsonNode = JSONUtil.convertValue(subscription, JsonNode.class);
        unsubscribe(jsonNode);
    }

    /**
     * Unsubscribe using a raw subscription JSON object.
     *
     * @param subscription Subscription object
     */
    void unsubscribe(JsonNode subscription) {
        if (subscription == null) {
            throw new IllegalArgumentException("subscription cannot be null");
        }

        // Try dedicated connection first (only on main manager, never on dedicated)
        if (!isDedicated && requiresDedicatedConnection(subscription)) {
            String dedicatedKey = buildDedicatedKey(subscription);
            WebsocketManager dedicated = dedicatedConnections.get(dedicatedKey);
            if (dedicated != null) {
                dedicated.unsubscribe(subscription);
                AtomicInteger ref = dedicatedRefCount.get(dedicatedKey);
                if (ref != null && ref.decrementAndGet() <= 0) {
                    scheduleDedicatedClose(dedicatedKey, dedicated);
                }
                return;
            }
        }

        // Main connection
        String identifier = toIdentifier(subscription);
        subscriptions.remove(identifier);
        sendUnsubscribe(subscription);
    }

    /**
     * Removes the subscription entry with the given locally generated id.
     *
     * @param subscriptionId Value from {@link ActiveSubscription#getSubscriptionId()} (must be {@code > 0})
     * @return {@code true} if an entry was removed
     */
    public boolean unsubscribe(long subscriptionId) {
        if (subscriptionId <= 0) {
            return false;
        }

        // Check if this subscription belongs to a dedicated connection (only on main manager)
        WebsocketManager dedicated = subscriptionRouting.remove(subscriptionId);
        if (dedicated != null && dedicated != this) {
            boolean removed = dedicated.unsubscribe(subscriptionId);
            if (removed) {
                // Find the dedicatedKey for ref-count management
                for (Map.Entry<String, WebsocketManager> entry : dedicatedConnections.entrySet()) {
                    if (entry.getValue() == dedicated) {
                        AtomicInteger ref = dedicatedRefCount.get(entry.getKey());
                        if (ref != null && ref.decrementAndGet() <= 0) {
                            scheduleDedicatedClose(entry.getKey(), dedicated);
                        }
                        break;
                    }
                }
            }
            return removed;
        }

        // Main connection: find and remove the subscription by id
        String matchedKey = null;
        ActiveSubscription matched = null;
        for (Map.Entry<String, ActiveSubscription> entry : subscriptions.entrySet()) {
            if (entry.getValue().subscriptionId == subscriptionId) {
                matchedKey = entry.getKey();
                matched = entry.getValue();
                break;
            }
        }
        if (matched == null) {
            return false;
        }
        subscriptions.remove(matchedKey);
        subscriptionRouting.remove(subscriptionId);
        sendUnsubscribe(matched.subscription);
        return true;
    }

    /**
     * Convenience for {@link #unsubscribe(long)} using {@link ActiveSubscription#getSubscriptionId()}.
     *
     * @param activeSub Non-null ActiveSubscription from {@link #subscribeWithHandle}
     * @return {@code false} if {@code activeSub} is null or no matching entry exists
     */
    public boolean unsubscribe(ActiveSubscription activeSub) {
        if (activeSub == null) {
            return false;
        }
        return unsubscribe(activeSub.subscriptionId);
    }

    private void sendUnsubscribe(JsonNode subscription) {
        if (webSocket == null || !connected) {
            log.debug("Skipped unsubscribe because WebSocket is not connected identifier={}",
                    toIdentifier(subscription));
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("method", "unsubscribe");
        payload.put("subscription", subscription);
        try {
            boolean queued = webSocket.send(JSONUtil.writeValueAsString(payload));
            if (!queued) {
                log.warn("Failed to queue unsubscribe message identifier={}", toIdentifier(subscription));
            }
        } catch (Exception e) {
            log.warn("Failed to send unsubscribe message identifier={}", toIdentifier(subscription), e);
        }
    }

    /**
     * Unified identifier extraction for both subscription objects (have "type" field)
     * and server messages (have "channel" field).
     * <p>
     * Channel identifier conventions:
     * - l2Book:{coin}, trades:{coin}, bbo:{coin}, candle:{coin},{interval}
     * - userEvents, orderUpdates, allMids
     * - userFills:{user}, userFundings:{user}, userNonFundingLedgerUpdates:{user}, webData2:{user}
     * - activeAssetCtx:{coin}, activeAssetData:{coin},{user}, openOrders:{user}
     * - coin can be string or integer; strings are uniformly converted to lowercase.
     * </p>
     *
     * @param jsonNode A subscription JSON (has "type") or a server message (has "channel")
     * @return Identifier string for subscription deduplication and message routing
     */
    private String toIdentifier(JsonNode jsonNode) {
        if (jsonNode == null) return "unknown";
        boolean isSubscription = jsonNode.has("type");
        boolean isChannel = jsonNode.has("channel");

        String type = null;
        if (isSubscription) {
            type = jsonNode.get("type").asString();
        } else if (isChannel) {
            JsonNode channelNode = jsonNode.get("channel");
            if (channelNode.isTextual()) {
                type = channelNode.asString();
            } else if (channelNode.isObject() && channelNode.has("type")) {
                type = channelNode.get("type").asString();
            }
            // Skip non-subscription messages
            if ("pong".equals(type)) return null;
        }
        if (type == null) return "unknown";

        // Server sends "user" channel for userEvents subscriptions
        if (!isSubscription && "user".equals(type)) {
            return "userEvents";
        }

        switch (type) {
            case "orderUpdates":
            case "userEvents":
                return type;
            case "allMids": {
                if (isSubscription) {
                    if (!jsonNode.has("dex")) return type;
                    String dex = jsonNode.get("dex").asString();
                    if (dex == null || dex.isEmpty()) return type;
                    return buildIdentifier(type, dex.toLowerCase(Locale.ROOT));
                }
                JsonNode data = jsonNode.get("data");
                if (data != null && data.has("dex")) {
                    String dex = data.get("dex").asString();
                    if (dex != null && !dex.isEmpty()) {
                        return buildIdentifier(type, dex.toLowerCase(Locale.ROOT));
                    }
                }
                return type;
            }
            case "l2Book":
            case "bbo":
                return buildIdentifier(type, extractCoinIdentifier(coinField(jsonNode, isSubscription)));
            case "trades": {
                JsonNode coinNode;
                if (isSubscription) {
                    coinNode = jsonNode.get("coin");
                } else {
                    JsonNode trades = jsonNode.get("data");
                    coinNode = null;
                    if (trades != null && trades.isArray() && !trades.isEmpty()) {
                        coinNode = trades.get(0).get("coin");
                    }
                }
                return buildIdentifier(type, extractCoinIdentifier(coinNode));
            }
            case "candle": {
                if (isSubscription) {
                    String coinKey = extractCoinIdentifier(jsonNode.get("coin"));
                    String interval = jsonNode.has("interval") ? jsonNode.get("interval").asString() : null;
                    if (coinKey != null && interval != null)
                        return buildIdentifier(type, coinKey + "," + interval);
                } else {
                    JsonNode data = jsonNode.get("data");
                    if (data != null) {
                        String s = data.path("s").asString(null);
                        String i = data.path("i").asString(null);
                        if (s != null && i != null)
                            return buildIdentifier(type, s.toLowerCase(Locale.ROOT) + "," + i);
                    }
                }
                return type;
            }
            case "userFills": {
                if (isSubscription) {
                    return buildIdentifier(type, extractUserString(jsonNode.get("user")));
                }
                // Message side: data structure differs from standard userField pattern
                JsonNode data = jsonNode.get("data");
                String user = (data != null && data.isObject() && data.has("user"))
                        ? data.get("user").asString().toLowerCase(Locale.ROOT) : null;
                return buildIdentifier(type, user);
            }
            case "webData2":
            case "openOrders":
            case "clearinghouseState":
            case "spotState":
            case "userNonFundingLedgerUpdates":
            case "userFundings":
                return buildIdentifier(type, extractUserString(userField(jsonNode, isSubscription)));
            case "activeAssetCtx":
            case "activeSpotAssetCtx": {
                String normalizedType = "activeSpotAssetCtx".equals(type) ? "activeAssetCtx" : type;
                String coinKey = extractCoinIdentifier(coinField(jsonNode, isSubscription));
                return buildIdentifier(normalizedType, coinKey != null ? coinKey : "unknown");
            }
            case "activeAssetData": {
                // Message side uses get() not path() — null vs MissingNode affects branching
                JsonNode coinNode, userNode;
                if (isSubscription) {
                    coinNode = jsonNode.get("coin");
                    userNode = jsonNode.get("user");
                } else {
                    JsonNode data = jsonNode.get("data");
                    coinNode = data != null ? data.get("coin") : null;
                    userNode = data != null ? data.get("user") : null;
                }
                String coinKey = extractCoinIdentifier(coinNode);
                String user = extractUserString(userNode);
                if (coinKey != null && user != null)
                    return buildIdentifier(type, coinKey + "," + user);
                return type;
            }
            case "notification":
                return buildIdentifier(type, extractUserString(userField(jsonNode, isSubscription)));
            case "webData3": {
                if (isSubscription) {
                    return buildIdentifier(type, extractUserString(jsonNode.get("user")));
                }
                JsonNode data = jsonNode.get("data");
                String user = data != null ? extractUserString(data.path("userState").path("user")) : null;
                return buildIdentifier(type, user);
            }
            case "userTwapSliceFills":
            case "userTwapHistory":
            case "allDexsClearinghouseState":
                return buildIdentifier(type, extractUserString(userField(jsonNode, isSubscription)));
            case "outcomeMetaUpdates":
            case "fastAssetCtxs":
            case "pac":
            case "sac":
                return type;
            case "l2": {
                if (isSubscription) {
                    return buildIdentifier(type, extractCoinIdentifier(jsonNode.get("c")));
                }
                JsonNode data = jsonNode.get("data");
                if (data == null) return type;
                if (data.has("s")) {
                    return buildIdentifier(type, extractCoinIdentifier(data.path("s").path("coin")));
                }
                if (data.has("u")) {
                    return buildIdentifier(type, extractCoinIdentifier(data.path("u").path("c")));
                }
                // Compressed diff: the coin is inside the decoded payload; route to all l2 subscribers.
                return type;
            }
            case "twapStates": {
                // twapStates pushes {dex, user, states} on every update; the message
                // carries user (+dex), so identifiers can be multiplexed per user/dex
                // on the shared connection instead of colliding under a bare type key.
                String user = extractUserString(userField(jsonNode, isSubscription));
                if (user != null) {
                    JsonNode dexNode = isSubscription ? jsonNode.get("dex") : jsonNode.path("data").path("dex");
                    String dex = (dexNode != null && dexNode.isTextual()) ? dexNode.asString() : null;
                    return dex == null || dex.isEmpty()
                            ? buildIdentifier(type, user)
                            : buildIdentifier(type, user + ":" + dex);
                }
                return type;
            }
            default:
                return type;
        }
    }

    /**
     * Extract coin field: subscription reads top-level "coin", message reads data.coin.
     */
    private JsonNode coinField(JsonNode jsonNode, boolean isSubscription) {
        return isSubscription ? jsonNode.get("coin") : jsonNode.path("data").path("coin");
    }

    /**
     * Extract user field: subscription reads top-level "user", message reads data.user.
     */
    private JsonNode userField(JsonNode jsonNode, boolean isSubscription) {
        return isSubscription ? jsonNode.get("user") : jsonNode.path("data").path("user");
    }

    /**
     * Extract lowercase user string from a user JsonNode, returns null if absent or non-textual.
     */
    private String extractUserString(JsonNode userNode) {
        return (userNode != null && userNode.isTextual()) ? userNode.asString().toLowerCase(Locale.ROOT) : null;
    }

    /**
     * Extract Coin identifier (encapsulates duplicate logic)
     */
    private String extractCoinIdentifier(JsonNode coinNode) {
        if (coinNode == null) return null;
        return coinNode.isNumber()
                ? String.valueOf(coinNode.asInt())
                : coinNode.asString().toLowerCase(Locale.ROOT);
    }

    /**
     * Build identifier string from type and suffix.
     */
    private String buildIdentifier(String type, String suffix) {
        if (suffix == null) return type;
        return type + ":" + suffix;
    }

    /**
     * Schedule delayed close of an idle dedicated connection.
     * If a new subscription arrives before the delay expires, the ref-count will
     * go back above zero and the close will be aborted.
     */
    private void scheduleDedicatedClose(String key, WebsocketManager dedicated) {
        if (scheduler.isShutdown()) {
            // Scheduler already shut down — close immediately instead of scheduling
            log.debug("Closing dedicated WebSocket connection immediately schedulerShutdown=true key={}", key);
            subscriptionRouting.entrySet().removeIf(e -> e.getValue() == dedicated);
            dedicated.stop();
            dedicatedConnections.remove(key);
            dedicatedRefCount.remove(key);
            return;
        }
        scheduler.schedule(() -> {
            AtomicInteger ref = dedicatedRefCount.get(key);
            if (ref != null && ref.get() <= 0) {
                log.debug("Closing idle dedicated WebSocket connection key={}", key);
                // Clean up subscriptionRouting — remove all entries pointing to this dedicated manager
                // to prevent memory leaks and stale routing after the connection is closed.
                subscriptionRouting.entrySet().removeIf(e -> e.getValue() == dedicated);
                dedicated.stop();
                dedicatedConnections.remove(key);
                dedicatedRefCount.remove(key);
            }
        }, 30, TimeUnit.SECONDS);
    }

    /**
     * Get a copy of all current subscriptions, including those on dedicated connections.
     *
     * @return A map of subscription identifiers to active subscriptions
     */
    public Map<String, ActiveSubscription> getSubscriptions() {
        Map<String, ActiveSubscription> copy = new HashMap<>(subscriptions);
        // Merge subscriptions from dedicated connections
        for (Map.Entry<String, WebsocketManager> entry : dedicatedConnections.entrySet()) {
            Map<String, ActiveSubscription> dedicatedSubs = entry.getValue().getSubscriptions();
            for (Map.Entry<String, ActiveSubscription> sub : dedicatedSubs.entrySet()) {
                copy.merge(sub.getKey(), sub.getValue(), (existing, newSub) -> newSub);
            }
        }
        return copy;
    }

    /**
     * Get subscriptions by identifier.
     *
     * @param identifier The subscription identifier
     * @return A list of active subscriptions for the given identifier, or empty list if none
     */
    public ActiveSubscription getSubscriptionsByIdentifier(String identifier) {
        return subscriptions.get(identifier);
    }

    /**
     * Check if there are any active subscriptions.
     *
     * @return true if there are active subscriptions, false otherwise
     */
    public boolean hasSubscriptions() {
        return !subscriptions.isEmpty();
    }

    /**
     * Get the count of active subscription identifiers.
     *
     * @return The number of unique subscription identifiers
     */
    public int getSubscriptionCount() {
        return subscriptions.size();
    }
}
