# Project Knowledge Base (for AI maintainer sessions)

> Regenerated from source analysis on 2026-12-25 @ commit a8a1d4a (v0.2.26).

## Identity
- Repo: `heiye115/hyperliquid-java-sdk` — Apache-2.0, Maven Central: `io.github.heiye115:hyperliquid-java-sdk`
- Version line: `0.2.26` (pom.xml) ↔ dev branch `dev/0.2.26`
- **Branch policy: `master` = production, owner-merge only. `dev/0.2.26` = development baseline. All AI changes → task branch → PR → dev/0.2.26.**
- No CI configured — local Maven gates are the quality bar.

## Build & test
- Java 21+ (virtual threads), Maven. Local JDK: 25 (compatible target 21).
- `mvn compile` / `mvn test` / `mvn test -Dtest=ClassName#method`
- Test classes: CoreValidationTest, SigningTrailingZerosTest, HyperliquidClientTest,
  OrderTest, ModifyOrderTrackingTest, BigDecimalCloseMigrationTest, UsabilityApiTest,
  ExternalSigningTest, WebsocketTest (may need live endpoints — exclude from default gate)
- Testnet endpoint: `https://api.hyperliquid-testnet.xyz` (Constants.TESTNET_API_URL)
- Mainnet endpoint: `https://api.hyperliquid.xyz` — NEVER automated against.

## Architecture (facade)
```
HyperliquidClient.builder()          ← only entry point, multi-wallet alias routing
├── Info            POST /info       read-only, Caffeine caches
├── Exchange        POST /exchange   per-wallet, EIP-712 signed writes
└── WebsocketManager OkHttp WS       auto-reconnect, exp backoff 1s→30s
```

### Order signing pipeline (critical correctness area)
```
OrderRequest → ensureAssetId (Info.nameToAsset, "dex:SYMBOL" supported)
→ formatOrderSize/Price (string quantize: floor to szDecimals, price ×10^8,
  strip trailing zeros — REQUIRED for signature correctness, not cosmetic)
→ Signing.orderRequestToOrderActionWire (MessagePack, quantized ×10^8)
→ Signing.signL1Action (keccak256 + EIP-712 "HyperliquidSignTransaction")
→ Exchange.postAction
```

### Asset ID rules
- perp DEX: 0–9999; spot: 10000–109999 (10000+index); builder-deployed DEX: 110000+ (110000+(dexIndex-1)*10000)

### WebSocket model
- Shared connection: 14 sub types (allMids, l2Book, bbo, trades, candle, activeAssetCtx,
  activeAssetData, userFills, userFundings, userNonFundingLedgerUpdates, openOrders,
  clearinghouseState, spotState, twapStates)
- Dedicated per-user connections: orderUpdates, userEvents (server messages lack user field)
- Reconnect: exp backoff 1s→30s, optional HTTP HEAD probe, resubscribe after reconnect
- Callbacks run on virtual threads — must not throw; use CallbackErrorListener as backstop

### Caches
| cache | TTL | notes |
|---|---|---|
| metaCache | 240 min | perp universe, per-dex keys |
| spotMetaCache | 240 min | |
| allMidsCache | 1 s | pricing/slippage; not for HFT (use WS) |
| coinToAssetCache | permanent | coin → global asset id |
| assetToSzDecimalsCache | permanent | asset id → szDecimals |

### Error model (must preserve in reviews)
- `HypeError` → `ClientHypeError` (4xx) / `ServerHypeError` (5xx)
- `NotSentHypeError` — failed before POST; order NOT sent; safe to retry
- `ActionRejectedHypeError` — exchange `status:"err"`; message carries reason

### Public-API rules for PR review
- Sizes/prices are STRINGS end-to-end; never accept double-typed parameters
- Trailing-zero stripping is signature-critical — any change here = HIGH RISK
- TWAP orders have no cloid (manage via twapId); trailingStop retracement is
  `retracementPct` XOR `retracementPx`
- Subscriptions go through Info (remaps coin fields); never raw WebsocketManager
- Builder fee: `order(req, Map.of("b", builder, "f", fee))`

## Review risk map (paths → policy)
| path | policy |
|---|---|
| `utils/Signing.java` | HIGH RISK — owner review mandatory |
| `**/wallet/**`, anything with key/sign/msgpack | HIGH RISK |
| `model/**` field/type changes | compat review (Jackson 3.x tools.jackson) |
| `websocket/**` reconnect/subscribe logic | careful review + WebsocketTest |
| `docs/**`, `examples/**`, `README*` | low risk, tests optional |
| deps upgrades in pom.xml | verify CVE/compat + full mvn test |

## Issue triage notes
- User language: CJK-dominant → reply zh, else en
- Common question topics: builder fee, TWAP, subaccounts, WebSocket reconnect,
  spot naming (`@1` style pairs), testnet usage — answer with README/API-ref links
- Bug repro order: unit → mock → integration → testnet (only if env confirmed
  `https://api.hyperliquid-testnet.xyz`); production endpoints are forbidden

## AI Maintainer policy (2026-12-26)
- Runtime state: `~/.local/state/hyperliquid-maintainer`
- Schedule: launchd label `com.heiye115.hyperliquid-maintainer`, default every 30 minutes
- Development branch: `dev/0.2.26`; master is owner-merge only
- Offline merge gate: see `maintainer/config.json:test_include`
- Deep fixes use disposable task-branch worktrees and never self-merge owner-authored PRs
- High-risk owners-only paths: Signing, wallet/private key, MessagePack, core order types

## Known test environment notes (2026-12-25)
- Offline-safe gate set: CoreValidationTest(5), SigningTrailingZerosTest(5),
  BigDecimalCloseMigrationTest(2), UsabilityApiTest(9), ExternalSigningTest(7),
  OrderTest(36, self-skip offline), ModifyOrderTrackingTest(5) — all green.
- `HyperliquidClientTest` hits LIVE mainnet endpoints (26 tests fail offline) —
  excluded from the default merge gate; run manually when reviewing PRs that
  touch Info/caching logic, and treat failures as data-mismatch, not code bugs.
- `WebsocketTest` may need live endpoints — excluded by default.
- JDK 25 warns: msgpack-core 0.9.12 uses sun.misc.Unsafe (JEP 471 deprecation);
  harmless today, track for JDK removal.
