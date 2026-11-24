# Branching, Release, and Deployment Workflow

This repo should be organized so production and deployment operations are predictable.

## Recommended branch model (lightweight)
- `main` — always releasable; protected.
- `develop` (optional) — integration branch if you have many parallel features.
- `feature/<short-desc>` — new user-facing work.
- `chore/<short-desc>` — refactors, docs, tests, build cleanup.
- `fix/<short-desc>` — bug fixes.
- `release/<version>` — stabilization branch for a release (optional).
- `hotfix/<version>` — urgent patch off `main`.

If you prefer simpler ops, you can do trunk-based:
- `main` + short-lived `feature/*` branches only.

## Tagging / versioning
- Use SemVer for server artifacts (`:relay`): `vMAJOR.MINOR.PATCH`.
- Android versioning should follow Play Store constraints (`versionCode`, `versionName`).

## PR expectations
- CI green (tests + build).
- For relationship changes: includes a new or updated *dedicated test class per relationship instance*.
- No secrets in code (SecretScan plugin is present).

## “Prepare to push” checklist
1. `git status` is clean except intended changes.
2. IDE/cache artifacts are ignored.
3. Only source + docs + required configs are staged (documentation updated before pushing).
4. Tests pass: `./gradlew :relay:test --configure-on-demand` and `./gradlew :app:testDebugUnitTest`.

## Current branch state
- `chore/split-android` has been converged onto `main` and tagged `v0.2.1` (`chore/split-dart` retired).
- Active development targets `main` (or short-lived `feature/*` / `chore/*` branches merged into `main`).
