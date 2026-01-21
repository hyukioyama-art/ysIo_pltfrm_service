# Development Report (Jan 2026)

## Summary
- Relationship graph code was reorganized for clearer structure.
- Tests were reorganized to enforce TDD and the rule: **each relationship instance has its own test class**.
- Android unit tests were executed successfully.

---

## Changelog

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
| `Application.kt` | Ktor server with WebSocket relay, presence, and health endpoints |
| Dependencies | Ktor Server (Netty), WebSockets, Content Negotiation, kotlinx-serialization |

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
- Verified: `:relay:build` succeeded (2026-01-21).

## Next engineering steps
- Remove deprecated shims after one stable release.
- Decide if `ArchitectureTest.kt` placeholder should be deleted entirely (it is currently deprecated).
- Add unit tests for `:relay` module (TDD) before adding more features.
- Add CI workflow(s) to run unit tests on PRs.
