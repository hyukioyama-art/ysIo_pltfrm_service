# Local Development

## Prerequisites (Windows)
- JDK installed (Android Studio usually provides one; `JAVA_HOME` recommended).
- Android SDK + build tools (via Android Studio).
- Git.

## Common Gradle commands
From repo root:
- Run Android unit tests: `./gradlew.bat :app:testDebugUnitTest`
- Build Android debug APK: `./gradlew.bat :app:assembleDebug`
- Run full Android checks (slower): `./gradlew.bat :app:check`

Relay module (`:relay`) (when you want to validate it):
- Build: `./gradlew.bat :relay:build`
- Run (dev): `./gradlew.bat :relay:run`

## IDE
- Android Studio is recommended for the Android module.
- VS Code works well for quick edits and JVM module work.

## Environment variables
Relay server supports:
- `YSIO_RELAY_HOST` (default `0.0.0.0`)
- `YSIO_RELAY_PORT` (default `8080`)

## Troubleshooting
- If Gradle sync or Kotlin plugin resolution errors happen, prefer using the root-managed plugin versions (don’t pin Kotlin plugin versions per-module unless necessary).
