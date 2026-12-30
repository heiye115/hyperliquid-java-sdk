# HyperliquidClient

**Class:** `io.github.hyperliquid.sdk.HyperliquidClient`

Facade that wires read-only `Info`, one or more alias-bound `Exchange` instances, and a shared HTTP client. Multiple wallets are supported; aliases are case-insensitive and stored in **lowercase**.

## Package responsibilities

- `config`: `CacheConfig`, `HttpLogMode`
- `error`: `HypeError`
- `http`: `HypeHttpClient`
- `model`: typed requests, responses, subscriptions, and wallet models
- `utils`: `JSONUtil`, `NumberUtils`, `Signing`, `WsCompression`, and `Constants`
- `websocket`: `WebsocketManager`

## Static methods

| Method | Description |
|--------|-------------|
| `static Builder builder()` | Creates a `Builder` for fluent construction |

## Instance methods — accessors

| Method | Returns | Description |
|--------|---------|-------------|
| `Info getInfo()` | `Info` | Read-only query API |
| `Map<String, Exchange> getExchangesByAlias()` | Immutable snapshot | Alias → `Exchange`, insertion order preserved |
| `List<ApiWallet> getApiWallets()` | Immutable snapshot | Currently registered API wallets |
| `Exchange getExchange()` | `Exchange` | **First** `Exchange` in insertion order; throws `HypeError` if none |
| `Exchange getExchange(String alias)` | `Exchange` | By alias; throws `HypeError` if missing (lists available aliases) |
| `boolean hasWallet(String alias)` | `boolean` | Whether alias exists; `null`/blank → false |
| `Set<String> getAvailableAddresses()` | `Set<String>` | All primary wallet addresses (immutable set) |
| `int getWalletCount()` | `int` | Number of wallets |
| `String getSingleAddress()` | `String` | Primary address of the **first** wallet; throws if empty |
| `void close()` | void | Releases owned WebSocket/HTTP resources; intended terminal operation |

## Instance methods — add/remove wallets at runtime

Duplicate wallets (same alias, same primary address, or same private key) are **ignored** (idempotent).

| Method | Description |
|--------|-------------|
| `HyperliquidClient addApiWallet(ApiWallet apiWallet)` | Adds a wallet; validates and normalizes key and alias |
| `HyperliquidClient addApiWallet(String primaryWalletAddress, String apiWalletPrivateKey)` | Same; alias defaults to normalized primary if omitted |
| `HyperliquidClient addApiWallet(String alias, String primaryWalletAddress, String apiWalletPrivateKey)` | Explicit alias |
| `HyperliquidClient addPrivateKey(String privateKey)` | Key only; primary derived from key; alias = normalized primary |
| `HyperliquidClient addPrivateKey(String alias, String privateKey)` | Key + alias |
| `HyperliquidClient removeWallet(String alias)` | Remove by alias; throws if missing |
| `boolean removeWalletIfExists(String alias)` | Returns true if removed; false if absent; blank alias throws |

Private key rules: non-empty hex, **64 characters** (`0x` allowed), must pass secp256k1 validation, or `HypeError`.

## External signing (two-step flow — no wallet required)

A plain `HyperliquidClient.builder().build()` (no wallets at all) supports the full hardware-wallet / KMS / browser-plugin workflow: **build → sign externally → submit**.

| Method | Description |
|--------|-------------|
| `SignRequest buildSignRequest(Map<String, Object> action)` | Generic builder; routes known user-signed types automatically, everything else goes the L1 path. The action must carry its timestamp field (`nonce`, or `time` for usdSend/spotSend/withdraw3) |
| `SignRequest buildSignRequest(Map<String, Object> action, long nonce)` | Explicit nonce for L1 actions (e.g. `noop`) |
| `ApproveAgentSignRequest buildApproveAgentSignRequest(String name)` | approveAgent; SDK generates the agent key — persist `getAgentPrivateKey()` |
| `ApproveAgentSignRequest buildApproveAgentSignRequest(String name, String agentAddress)` | approveAgent for an existing agent address |
| `SignRequest buildUserSetAbstractionSignRequest(String user, UserAbstractionMode mode)` | userSetAbstraction (mirrors `Exchange.userSetAbstraction`) |
| `SignRequest buildUserSetAbstractionSignRequest(String user, UserAbstractionMode mode, String signatureChainId)` | With custom EIP-712 `signatureChainId` |
| `SignRequest buildApproveBuilderFeeSignRequest(String builder, String maxFeeRate)` | approveBuilderFee (mirrors `Exchange.approveBuilderFee`) |
| `SignRequest buildUsdSendSignRequest(String destination, String amount)` | USDC transfer (mirrors `Exchange.usdSend`) |
| `SignRequest buildSpotSendSignRequest(String destination, String token, String amount)` | Spot token transfer (mirrors `Exchange.spotSend`) |
| `SignRequest buildWithdraw3SignRequest(String destination, String amount)` | Bridge withdraw (mirrors `Exchange.withdraw3`) |
| `JsonNode postSignedAction(Map<String, Object> action, long nonce, Map<String, Object> signature)` | Submit step: the exact `getAction()` + `getNonce()` from the sign request plus the external `{r,s,v}` |
| `JsonNode postSignedAction(Map<String, Object> action, long nonce, Map<String, Object> signature, String vaultAddress, Long expiresAfter)` | Submit with explicit vault/expiry (L1 flows where the vault participates in the action hash) |

**Usage:** `SignRequest.getTypedDataJson()` is a complete standard EIP-712 document — sign it with a hardware wallet, KMS, or a browser plugin via `eth_signTypedData_v4` (OneKey/MetaMask display the Hyperliquid domain and chainId for auditing), then submit the `{r,s,v}` result. Verify the signer on your side with `Signing.recoverFromTypedData(typedDataJson, signature)`.

**Semantics:**
- Always submit `SignRequest.getAction()` as returned — for `approveAgent` with a null name it differs from the signed message (`agentName: ""` is signed but dropped on submit).
- EIP-712 domains: L1 = `Exchange`/chainId `1337` (phantom agent); user-signed = `HyperliquidSignTransaction`/chainId `0x66eee`. Both are the official design.
- L1 vault/expiry must match between build and submit (both are part of the action hash).

## Builder (`HyperliquidClient.Builder`)

| Method | Description |
|--------|-------------|
| `Builder baseUrl(String baseUrl)` | API root URL; default `Constants.MAINNET_API_URL` |
| `Builder testNetUrl()` | Sets `Constants.TESTNET_API_URL` |
| `Builder mainNetUrl()` | Explicitly sets `Constants.MAINNET_API_URL` |
| `Builder httpLogMode(HttpLogMode mode)` | HTTP log level; default `BASIC`, `FULL` is opt-in |
| `Builder autoWarmUpCache(boolean enabled)` | Whether `build()` warms caches; default `true` |
| `Builder timeout(int timeout)` | Connect/read/write timeout in **seconds**; default 10 |
| `Builder skipWs(boolean skipWs)` | If true, WebSocket is not initialized (`Info` WS features throw or no-op) |
| `Builder okHttpClient(OkHttpClient client)` | Custom client; otherwise built from `timeout` |
| `Builder disableAutoWarmUpCache()` | Skips `info.warmUpCache()` on `build()` (default runs it; failure logs warn only) |
| `Builder queryPerpDexs(List<String> perpDexs)` | Preload builder-deployed perp DEX metadata (e.g., `List.of("xyz")` for `xyz:SP500` WebSocket subscriptions) |
| `Builder addPerpDex(String dex)` | Add a single DEX name to the preload list |
| `Builder addPrivateKey(String privateKey)` | Add one wallet |
| `Builder addPrivateKey(String alias, String privateKey)` | Key + alias |
| `Builder addPrivateKeys(List<String> pks)` | Add many keys |
| `Builder addApiWallet(ApiWallet apiWallet)` | Add `ApiWallet` |
| `Builder addApiWallet(String primaryWalletAddress, String apiWalletPrivateKey)` | Primary + key |
| `Builder addApiWallet(String alias, String primaryWalletAddress, String apiWalletPrivateKey)` | Alias + primary + key |
| `Builder addApiWallets(List<ApiWallet> apiWallets)` | Batch add |
| `HyperliquidClient build()` | Normalizes wallets, constructs `Info`/`Exchange`, optional warm-up; bad key → `HypeError` |

## ApiWallet (summary)

**Class:** `io.github.hyperliquid.sdk.model.wallet.ApiWallet`

- Fields: `alias`, `primaryWalletAddress`, `apiWalletPrivateKey`; `Credentials` injected during normalization.
- Constructors: `ApiWallet(alias, primary, pk)`, `ApiWallet(primary, pk)`, `ApiWallet(pk)`.

## Sign request models (summary)

- `SignRequest` (`io.github.hyperliquid.sdk.model.sign.SignRequest`): carries the submit-shape `action`, `nonce`, the EIP-712 `typedDataJson`, and `primaryType`.
- `ApproveAgentSignRequest` (`io.github.hyperliquid.sdk.model.approve.ApproveAgentSignRequest extends SignRequest`): adds `agentPrivateKey` (null when the agent address was supplied) and `agentAddress`.
