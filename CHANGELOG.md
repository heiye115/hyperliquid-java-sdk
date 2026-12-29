# Changelog

All notable changes to this project are documented in this file.
This project adheres to [Semantic Versioning](https://semver.org/).

## [0.3.0] - 2026-12-29

0.3.0 is a **breaking release**. It removes every compatibility/deprecated API,
normalizes public names to the official Hyperliquid endpoint/action names, and
closes the official-documentation coverage gap.

### Added

#### Info endpoints (15)

- `userAuthState`
- `activeAssetData`
- `allPerpMetas`
- `perpAnnotation`
- `perpCategories`
- `perpConciseAnnotations`
- `perpDexLimits`
- `perpsAtOpenInterestCap` (with and without `dex`)
- `predictedFundings`
- `tokenDetails`
- `spotPairDeployAuctionStatus`
- `outcomeMeta`
- `outcomeTemplates`
- `settledOutcome`
- `outcomeDeployerLimits`

Each endpoint has a typed response model under `io.github.hyperliquid.sdk.model.info`.

#### Exchange actions (4)

- `cDeposit(long wei)` — user-signed `cDeposit`
- `cWithdraw(long wei)` — user-signed `cWithdraw`
- `agentSendAsset(...)` — L1 agent-signed cross-DEX send
- `sendToEvmWithData(...)` — user-signed Core → EVM transfer with `ICoreReceiveWithData` calldata

EIP-712 support was added for `HyperliquidTransaction:CDeposit`,
`HyperliquidTransaction:CWithdraw`, and
`HyperliquidTransaction:SendToEvmWithData`.

#### WebSocket subscriptions (10)

- `notification` (dedicated per-user connection)
- `webData3`
- `userTwapSliceFills`
- `userTwapHistory`
- `allDexsClearinghouseState`
- `outcomeMetaUpdates`
- `fastAssetCtxs`
- `l2`
- `pac`
- `sac`

Also added:

- `WsCompression` — base64 + raw DEFLATE (RFC 1951) decoder for compressed payloads.
- `Info.subscribeTyped(Subscription, Class<T>, Consumer<T>)` and `TypeReference<T>` variant.

#### Usability and operations

- Default `HttpLogMode` is now `BASIC`; `FULL` is explicit opt-in.
- `HyperliquidClient.close()` releases SDK-owned OkHttp dispatcher/connection pool resources.
- Every request sends `User-Agent: hyperliquid-java-sdk/0.3.0`.
- `HypeHttpClient` rejects a null log mode instead of silently falling back to `FULL`.
- Address validation is always strict (exactly 20 bytes); the truncation/padding compatibility mode and the unimplemented `-Dhyperliquid.address.strict` property were removed.

### Fixed

- `Exchange.cancel`, `Exchange.cancelOrders`, `Exchange.cancelByCloid`, and
  `Exchange.cancelByCloids` now send the official `cancels` action field
  instead of the invalid `cancelOrders` field.

### Changed (breaking)

| 0.2.26 | 0.3.0 |
|---|---|
| `Info.queryReferralState` | `Info.referral` |
| `Info.querySubAccounts` | `Info.subAccounts` |
| `Info.queryUserToMultiSigSigners` | `Info.userToMultiSigSigners` |
| `Info.queryPerpDeployAuctionStatus` | `Info.perpDeployAuctionStatus` |
| `Info.querySpotDeployAuctionStatus` | `Info.spotDeployState` |
| `Info.queryUserDexAbstractionState` | removed; use `Info.userAbstraction` |
| `Info.userState` | removed; use `Info.clearinghouseState` |
| `Info.userStakingSummary` | `Info.delegatorSummary` |
| `Info.userStakingDelegations` | `Info.delegations` |
| `Info.userStakingRewards` | `Info.delegatorRewards` |
| `Info.extraAgents` | removed; use `Info.userAuthState` |
| `Info.userFundingHistory(address, int/String coin, ...)` | removed (server-side filtering is unsupported) |
| `Exchange.usdTransfer` | `Exchange.usdSend` |
| `Exchange.spotTransfer` | `Exchange.spotSend` |
| `Exchange.withdrawFromBridge` | `Exchange.withdraw3` |
| `Exchange.cancels(List<CancelRequest>)` | `Exchange.cancelOrders(List<CancelRequest>)` |
| `Exchange.bulkOrderRequests` / `bulkOrderGroup` | removed; use `Exchange.bulkOrders(...)` |
| `Exchange.updateIsolatedMargin(String amount, String coin)` | removed; use `updateIsolatedMargin(String coin, BigDecimal amount)` |
| `BulkOrder` | `BulkOrderResponse` |
| `Cancel` | `CancelResponse` |
| `ModifyOrder` | `ModifyOrderResponse` |
| `TwapOrder` | `TwapOrderResponse` |
| `UpdateLeverage` | `UpdateLeverageResponse` |
| `ApproveBuilderFee` | `ApproveBuilderFeeResponse` |
| `ApproveAgent` | `ApproveAgentResponse` |
| `UserSetAbstraction` | `UserSetAbstractionResponse` |
| `AgentSetAbstraction` | `AgentSetAbstractionResponse` |
| `HistoricalOrders` | `HistoricalOrder` |
| `AllMidsSubscription` | removed; use `FastAssetCtxsSubscription` (REST `Info.allMids()` stays) |
| `Info.subscribe(JsonNode, ...)` / `unsubscribe(JsonNode)` | removed; use `subscribeWithHandle(JsonNode, ...)` / `unsubscribe(ActiveSubscription)` |
| `WebsocketManager.subscribe(JsonNode, ...)` / `unsubscribe(JsonNode)` | removed; use `subscribeWithHandle(JsonNode, ...)` |
| `ActiveSubscription(JsonNode, MessageCallback)` | removed; use the 3-argument constructor |
| `Signing.setStrictAddressLength` / `isStrictAddressLength` | removed; addresses are always exactly 20 bytes |

`Order` is intentionally kept as the central order response model; `OrderRequest` remains the request type.

### Dependencies

| Dependency | 0.2.26 | 0.3.0 |
|---|---|---|
| Jackson | 3.3.0 | 3.3.1 |
| Web3j | 6.1.0 | 6.2.0 |
| MessagePack | 0.9.12 | 0.9.15 |
| JUnit | 5.11.4 | 5.14.5 |
| OkHttp | 5.5.1 | 5.5.1 |
| Bouncy Castle | 1.87 | 1.87 |
| Caffeine | 3.3.1 | 3.3.1 |
| SLF4J | 2.0.20 | 2.0.20 |

Maven plugins were refreshed (Compiler 3.16.0, Surefire 3.7.0, Jar 3.5.1,
Javadoc 3.12.0, Source 3.5.0, Central Publishing 0.12.0). Added
`maven-enforcer-plugin`, `project.build.outputTimestamp`, and a `security`
profile with OWASP dependency-check (NVD API key recommended).

### Security

mvnrepository reports 19 CVEs for 0.2.26, resolved through
`org.web3j:crypto 6.1.0 → io.consensys.tuweni:tuweni-bytes 2.8.0 → io.vertx:vertx-core 5.1.6 → com.fasterxml.jackson.core:jackson-core 2.21.5`
(Vert.x HTTP/gRPC/client CVEs plus jackson-core DoS CVEs). Two facts matter:

1. **mvnrepository's resolver does not honor POM exclusions** (its own footnote:
   *"exclusions and dependency management in your project can change the result"*).
   The published 0.2.26 POM already excluded `io.vertx:vertx-core` from
   `org.web3j:crypto`, so a standard Maven consumer of 0.2.26 never resolved
   vertx-core or the jackson 2.x parser jars.
2. Regardless, 0.3.0 hardens the shipped graph further:
   - `org.web3j:crypto` upgraded 6.1.0 → **6.2.0**.
   - Transitive exclusions widened: `com.fasterxml.jackson.core:*`,
     `io.vertx:*`, and `org.connid:*` (junk runtime transitives of
     `tuweni-bytes` that are unused at runtime) are now removed from the
     resolved graph of every consumer.
   - A build-time `bannedDependencies` enforcer rule now **fails the build** if
     `io.vertx:*`, `com.fasterxml.jackson.core:jackson-core`,
     `com.fasterxml.jackson.core:jackson-databind`, or `org.connid:*` ever
     reappear in the resolved graph, so this cannot regress silently.
   - The jackson-core CVEs (CVE-2026-89425 / 89407 / 68498) affect jackson-core
     **2.21.x**; the SDK ships `tools.jackson.core:jackson-core` **3.3.1**, a
     different artifact line.
   - tuweni-bytes 2.8.0 is the latest release; web3j 6.2.0 pins it as `runtime`.

Result: the 0.3.0 resolved graph contains **zero** artifacts from the reported
CVE chain. OSV reports no known vulnerabilities for any artifact shipped in the
0.3.0 runtime graph (Vert.x 5.1.6 was included in the same query as a control
and does match, confirming the check works).


### Dependency audit (bytecode-level)

A `jdeps -verbose:class` audit cross-checks every shipped jar against the
bytecode the SDK actually loads, plus `mvn dependency:analyze` (direct deps) and
OSV (known CVEs). Findings for the 0.3.0 graph:

| Artifact | Verdict | Evidence |
|---|---|---|
| `org.web3j:crypto` | keep | SDK loads `Credentials`, `ECKeyPair`, `Keys`, `Sign`, `StructuredDataEncoder` |
| `org.web3j:utils` | keep | SDK loads `Numeric`, `Hash` |
| `org.web3j:abi` | keep | `StructuredDataEncoder` (EIP-712) references it at runtime |
| `org.web3j:rlp` | keep | `Sign` and `StructuredDataEncoder` reference it at runtime |
| `io.consensys.tuweni:tuweni-bytes` / `-units` | keep | back `RawTransaction` / `TransactionDecoder` on the transitive API surface; pure Java, no CVEs |
| `io.consensys.protocols:jc-kzg-4844` | **excluded** | only `BlobUtils` (EIP-4844 blob flow) uses it; ships 5 platform native libs (`.so`/`.dll`/`.dylib`) a trading SDK never loads |
| `org.bouncycastle:bcutil-jdk18on` | **excluded** | orphan: 0 references from `crypto`, `utils`, and `bcprov`; carries OER/ITS/large ASN.1 modules |
| `org.connid:framework(-internal)` | **excluded** | tuweni junk transitives, unused |
| `io.vertx:vertx-core` | **excluded** | tuweni POM declares it; no code path uses it |
| Jackson 2.x parser jars | **excluded** | CVE-carrying; SDK uses tools.jackson 3.x |

Runtime requirement discovered by the audit (and confirmed by test failures when
removed): `rlp` and `abi` are required by classes the SDK loads, so they are
kept despite being unused by SDK bytecode directly. Consumers who need EIP-4844
blob transactions should declare `io.consensys.protocols:jc-kzg-4844` themselves.

Result: `web3j:crypto` / `web3j:utils` now resolve with **zero transitive
dependencies** except `tuweni` (runtime); the shipped graph contains no native
libraries. The enforcer `bannedDependencies` rule guards the exclusions above.


### Migration notes

- **Info names:** remove `query` prefixes and use the official type name.
- **Staking:** `delegatorSummary`, `delegations`, `delegatorRewards`.
- **Transfers:** `usdSend`, `spotSend`, `withdraw3`.
- **Batch cancel:** `cancelOrders`.
- **Response models:** add the `Response` suffix where listed above.
- **WebSocket:** `AllMidsSubscription` is replaced by `FastAssetCtxsSubscription`;
  decode compressed payloads with `WsCompression.decodeBase64RawDeflate(...)`.
- **Logging:** if you relied on full request/response bodies, set
  `.httpLogMode(HttpLogMode.FULL)` explicitly.
- **Address validation:** non-20-byte addresses are rejected; fix the input
  instead of relying on truncation/padding.

## [0.2.26] - 2026-11-28

- Bouncy Castle 1.86 → 1.87 (PBES1/PKCS#12 PBE iteration count fix).
- Jackson 2.x → tools.jackson 3.3.0.
- Typed Info/Exchange APIs, borrow/lend queries, external signing flow,
  `approveAgent`, `modifyOrderTracked`, and documentation sync.

## [0.2.25] - 2026-11-01

- WebSocket subscription model refactor and reconnect fixes.
- TWAP orders, priority grouping, multi-sig support.
- Python SDK 0.24.1 parity fixes.
