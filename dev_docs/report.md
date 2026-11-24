# Development Report (Updated Nov 2026)

## Summary
- Relationship graph code was reorganized for clearer structure.
- Tests enforce TDD across both `:app` (one test class per relationship instance) and `:relay` (Ktor `testApplication` integration suite).
- `chore/split-android` converged onto `main` (`v0.2.1` tagged; `chore/split-dart` retired).

---

## Changelog

### Unreleased (post-v0.2.1) - 2026-11-24: `:relay` TDD Suite & Boundary Hardening

#### Added
- **`RelayAnomalyDetector.kt` + `dev_docs/adr/0001-relay-ewma-anomaly-detection.md`** — graduated $O(1)$ per-dimension `MultivariateEwmaEngine` from `sandbox/.../HeuristicEngine.ts` into `:relay` to detect room/payload flood spikes using strictly numeric transport metadata (zero ciphertext inspection).
- **`RelayAnomalyDetectorTest.kt`** — 3 unit tests covering steady-state convergence, sudden spike detection, and baseline reset, plus live Ktor WebSocket flood-disconnect integration test in `RelayApplicationTest.kt` (11 total `:relay` tests).
- **`RelayRateLimiter.kt`** — stateless, ciphertext-opaque `FixedWindowRateLimiter` and `RelayRateLimitConfig` enforcing HTTP (`429`), WebSocket handshake (`TRY_AGAIN_LATER`), and per-session frame (`VIOLATED_POLICY`) limits with injectable clock.
- **`RelayApplicationTest.kt`** — 7 deterministic Ktor `testApplication` tests covering `X-Relevant-History-Prop` fail-closed checks, constant-time room secret rejection, `PartyRoom` isolation, opaque `RelayPayload` broadcast without sender self-echo, and HTTP/WS boundary rate limiting.
- **`HealthResponse` DTO** in `Protocol.kt` for typed `kotlinx.serialization` responses on `/health`.

#### Changed
- Refactored `Application.kt` into `Application.relayModule(...)` with per-module `PartyRoom` state, constant-time secret comparison (`MessageDigest.isEqual`), and bounded `maxFrameSize` (64 KiB default).
- Converged `chore/split-android` onto `main`, tagged `v0.2.1`, and retired `chore/split-dart`.

#### Removed
- Pruned all 7 `@Deprecated typealias` migration shims (`domain.interfaces.ServiceInterfaces.kt`, `domain.models.NodeModels.kt`, `data.StandardAccessControlService.kt`, `data.BasicAutoExclusionEngine.kt`, `data.MockAuthService.kt`, `data.ServiceHealthClient.kt`, `data.InMemoryRelationGraph.kt`) and deprecated `ArchitectureTest.kt` after tagging `v0.2.1` on `main`.

#### Fixed
- Resolved latent `kotlinx.serialization` failure on `GET /health` caused by untyped `Map<String, Any>` responses.

---

### v0.2.1 - 2026-01-21: Relay Build Fix

#### Fixed
- **Relay plugin resolution** - registered `kotlin-jvm` and `kotlin-serialization` plugins in root `build.gradle.kts` with `apply false`; relay module now references them without version conflicts.
- **Missing import** - added `contentOrNull` import to `relay/Application.kt`.
- Relay module now builds successfully alongside app module.

---

### v0.2.0 - 2026-01-21: Domain-Driven Package Reorganization

#### Added
- **ObjectTypeFunctionRelation abstraction** - new interface in `domain.relationships` for object/function-based access rules.
- **InMemoryObjectTypeFunctionRelation** - in-memory implementation under `data.relationships`.
- **ObjectTypeFunctionRelationTest** - TDD spec covering rule registration and allow/deny semantics.
- New domain subpackages:
  - `domain.access` - `AccessLevel`, `AccessControlService`
  - `domain.auth` - `AuthService`, `Credentials`, `AuthToken`
  - `domain.nodes` - `UserNode`, `NodeStatus`
  - `domain.relationships` - `RelationType`, `Relation`, `RelationGraph`, `ObjectTypeFunctionRelation`
  - `domain.exclusion` - `AutoExclusionEngine`, `ReboundPolicy`
- New data subpackages:
  - `data.access` - `StandardAccessControlService`
  - `data.auth` - `MockAuthService`
  - `data.exclusion` - `BasicAutoExclusionEngine`
  - `data.health` - `ServiceHealthClient`, `HealthResult`

#### Changed
- Moved interfaces/models from consolidated files (`ServiceInterfaces.kt`, `NodeModels.kt`) into dedicated domain subpackages.
- Moved data implementations from `data/` root into `data/<area>/` folders.
- Updated all test imports to reference new package paths.
- Updated `MainActivity.kt` imports to new locations.
- Refreshed `dev_docs/code-organization.md` and `dev_docs/testing.md` to reflect new layout.

#### Deprecated
- Legacy files converted to `@Deprecated typealias` shims for backward compatibility:
  - `domain.interfaces.ServiceInterfaces.kt`
  - `domain.models.NodeModels.kt`
  - `data.StandardAccessControlService.kt`
  - `data.BasicAutoExclusionEngine.kt`
  - `data.MockAuthService.kt`
  - `data.ServiceHealthClient.kt`
  - `data.InMemoryRelationGraph.kt` (existing shim retained)

#### Fixed
- Import consistency across app and test sources.

---

## Feature Listing

### Domain Layer (`domain/`)
| Package | Artifact | Description |
|---------|----------|-------------|
| `domain.relationships` | `RelationType` | Enum: `KNOWN_FRIEND`, `HIDDEN_FROM` |
| | `Relation` | Edge model (from, to, type) |
| | `RelationGraph` | Interface for edge storage/visibility |
| | `ObjectTypeFunctionRelation` | Interface for (objectType, function) access rules |
| `domain.access` | `AccessLevel` | Enum: `PUBLIC`, `FRIEND`, `PRIVATE`, `BLOCKED` |
| | `AccessControlService` | Interface for access decisions |
| `domain.nodes` | `NodeStatus` | Enum: `ACTIVE`, `PENDING`, `EXCLUDED`, `VERIFIED` |
| | `UserNode` | Node model (id, publicKey, status, lastVerified) |
| `domain.auth` | `AuthService` | Interface for auth operations |
| | `Credentials` | Login payload |
| | `AuthToken` | Token + expiry |
| `domain.exclusion` | `AutoExclusionEngine` | Interface for exclusion/rebound lifecycle |
| | `ReboundPolicy` | Strategy for node recovery |

### Data Layer (`data/`)
| Package | Artifact | Description |
|---------|----------|-------------|
| `data.relationships` | `InMemoryRelationGraph` | ConcurrentHashMap-backed graph |
| | `InMemoryObjectTypeFunctionRelation` | Rule registry for object/function access |
| `data.access` | `StandardAccessControlService` | Graph + status-based access control |
| `data.exclusion` | `BasicAutoExclusionEngine` | Timeout + rebound verification engine |
| `data.auth` | `MockAuthService` | Demo JWT-style token issuer |
| `data.health` | `ServiceHealthClient` | HTTP health-check client |
| | `HealthResult` | Response model |

### Relay Module (`relay/`)
| Component | Description |
|-----------|-------------|
| `Application.kt` | Ktor `relayModule` with stateless WebSocket relay, `PartyRoom` isolation, constant-time secret check, and typed `/health` |
| `Protocol.kt` | Serializable WebSocket envelopes (`ClientHello`, `ServerWelcome`, `PresenceUpdate`, `Heartbeat`, `RelayPayload`) and `HealthResponse` |
| `RelayRateLimiter.kt` | Stateless `FixedWindowRateLimiter` and `RelayRateLimitConfig` for HTTP, WS handshake, and WS frame boundaries |
| `RelayAnomalyDetector.kt` | Graduated $O(1)$ `MultivariateEwmaEngine` and `RelayAnomalyConfig` for opaque transport anomaly detection (ADR-0001) |
| `RelayApplicationTest.kt` | 8 Ktor `testApplication` integration tests (fail-closed headers, room isolation, opaque broadcast, rate limiting, EWMA spike disconnect) |
| `RelayAnomalyDetectorTest.kt` | 3 unit tests for $O(1)$ EWMA convergence, spike detection, and state reset |
| Dependencies | Ktor Server (Netty), WebSockets, Content Negotiation, kotlinx-serialization, Ktor Server Test Host |

### Test Coverage (`app/src/test/`)
| Folder | Tests |
|--------|-------|
| `relationships/knownfriend` | `KnownFriendRelationTest` |
| `relationships/hiddenfrom` | `HiddenFromRelationTest` |
| `relationships/objecttypefunction` | `ObjectTypeFunctionRelationTest` |
| `access` | `AccessControlKnownFriendTest`, `AccessControlHiddenFromTest`, `AccessControlExcludedNodesTest` |
| `exclusion` | `AutoExclusionTimeoutTest`, `ReboundPolicyVipTest` |

---

## Build/verification
- Verified: `:app:testDebugUnitTest` succeeded (2026-01-21).
- Verified: `:relay:test` succeeded — 11/11 tests passing (`RelayApplicationTest` 8 + `RelayAnomalyDetectorTest` 3) (2026-11-24).

## Next engineering steps
- Add CI workflow(s) to run `:relay:test` and `:app:testDebugUnitTest` on PRs.
- Evaluate short-lived high-entropy invite secrets and optional device-bound identity proofs.
