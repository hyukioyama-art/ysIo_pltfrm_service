# Testing & TDD Guidelines

## Hard rule: TDD for relationships
When adding or changing relationship logic, do TDD:
1. Write a failing test describing the behavior.
2. Implement the minimal code to pass.
3. Refactor with tests green.

## Hard rule: one relationship instance == one test class
Every relationship type (and any future relationship variant) must have its own dedicated test class.

Examples in this repo:
- `HIDDEN_FROM` → `HiddenFromRelationTest`
- `KNOWN_FRIEND` → `KnownFriendRelationTest`

## Test layout conventions
- Relationship tests: `app/src/test/java/.../relationships/<relation-name>/...Test.kt` (includes `objecttypefunction` specs)
- Access-control tests: `app/src/test/java/.../access/...Test.kt`
- Exclusion engine tests: `app/src/test/java/.../exclusion/...Test.kt`
- Relay integration & unit tests: `relay/src/test/kotlin/com/ysio/relay/RelayApplicationTest.kt` (Ktor `testApplication` with injectable clock), `RelayRateLimiterTest.kt` (`maxBuckets` eviction & IPv4/IPv6 CIDR proxy trust unit tests), and `RelayAnomalyDetectorTest.kt` ($O(1)$ EWMA unit tests)

## Naming
- Prefer behavior naming:
  - `hiddenFrom_makesNodeNotVisibleToViewer()`
  - `getAccessLevel_isFriend_whenTargetMarksRequesterAsKnownFriend()`

## What to test (minimum)
Relationship types:
- Storage: setting + retrieving edge
- Visibility and/or access implications

Access control:
- Excluded nodes always denied
- Hidden-from blocks access
- Known-friend yields expected access level

Auto-exclusion:
- Timeout behavior
- Rebound policy behavior (if present)

## Running tests
- Android unit tests: `./gradlew :app:testDebugUnitTest` (or `./gradlew.bat :app:testDebugUnitTest` on Windows; requires Android SDK)
- Relay JVM tests + SecretScan (no Android SDK required): `JAVA_HOME=/usr/lib/jvm/java-1.21.0-openjdk-amd64 ./gradlew --no-daemon secretScan :relay:test`

## Anti-patterns
- Don’t write multi-behavior “mega tests” that cover multiple relationship types.
- Don’t rely on global state across tests.
