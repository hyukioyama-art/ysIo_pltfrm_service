# Build & Deploy Notes

## Android (`:app`)
### Build
- Debug APK: `./gradlew.bat :app:assembleDebug`
- Unit tests: `./gradlew.bat :app:testDebugUnitTest`

### Release (future)
- Define signing configs via secure mechanisms (CI secrets), never committed.
- Keep `local.properties` untracked.

## Relay server (`:relay`)
### Intent
A minimal relay-only server (Ktor) used for presence + signaling + opaque payload relay.

### Build
- `./gradlew.bat :relay:build`

### Run
- `./gradlew.bat :relay:run`

### Packaging (future)
- Short term: `jpackage` to produce a native installer with bundled runtime.
- Long term: evaluate GraalVM native-image only if needed.

## Docker
There is a top-level `Dockerfile` in the repo. Confirm its intended purpose before using it for production deployments.

## Deployment guardrails
- Prefer immutable releases (tags) over deploying from branches.
- Keep a changelog per release.
