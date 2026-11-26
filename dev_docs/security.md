# Security & Secrets Handling

## Principles
- Fail-closed for authentication, proxy trust, and room creation.
- `:relay` remains strictly stateless and ciphertext-opaque; backend never stores plaintext message/voice content and never imports `:app` relationship/exclusion domain logic (`RelationGraph`, `AutoExclusionEngine`).

## Rollout Scope Qualification (Wave 1)
- **Wave 1 (`Sequence T1-B`) qualifies `:relay` strictly for staging / internal WebSocket-client verification first.**
- Direct `:8080` public ingress must remain blocked (container bound to `127.0.0.1:8080` behind a TLS reverse proxy configured in `YSIO_RELAY_TRUSTED_PROXIES`).
- `:app` remains **Alpha** (`MockAuthService` demo issuer, JNI stub, and no live `/party/{code}` E2EE client) and must not be treated as production-authenticated until Wave 2+.

## Secrets
- Never commit secrets, tokens, or production keys.
- Use environment variables or secret managers in CI (`YSIO_RELAY_CREATION_TOKEN`, `YSIO_RELAY_TRUSTED_PROXIES`).

## Repository protections
- `SecretScanPlugin` in `buildSrc` runs decoupled from the Android SDK in `relay-ci` (`./gradlew --no-daemon -PskipAndroid=true secretScan :relay:test`) and fails builds on hardcoded credential patterns.
- Treat any failures from `secretScan` as high-priority.

## Logging
- Do not log secrets (including headers like `X-Relevant-History-Prop` and `X-Relay-Creation-Token`).
- Keep logs structured and minimal.

## Threat model
- Unauthorized party joins (guessing/brute force) and room-code squatting
- Spoofed `X-Forwarded-For` headers attempting rate-limit bypass or bucket-thrashing DoS (`R-07`)
- Replay attempts and connection/frame flooding
- Mutable container tag tampering during deployment

## Implemented relay boundary protections (`:relay`)
- **Fail-closed `X-Relevant-History-Prop` validation** on `/health` (`400`) and `/party/{code}` (`VIOLATED_POLICY`), plus minimum secret length enforcement (`minSecretLength = 8` module default, `16` in `main()` via `YSIO_RELAY_MIN_SECRET_LEN`).
- **Trusted-proxy CIDR `X-Forwarded-For` gating (`R-07`, `RelaySecurity.kt`)**: `X-Forwarded-For` is ignored unless `request.origin.remoteAddress` matches an explicit IPv4/IPv6 IP or CIDR in `YSIO_RELAY_TRUSTED_PROXIES` (empty/fail-closed by default), walking hops right-to-left to strip spoofed client-prepended entries without triggering DNS lookups.
- **Memory-bounded `FixedWindowRateLimiter` (`RelayRateLimiter.kt`)**: enforces HTTP (`429`), WebSocket handshake (`TRY_AGAIN_LATER`), and per-session frame (`VIOLATED_POLICY`) limits with `maxBuckets = 10_000` (`YSIO_RELAY_MAX_BUCKETS`), evicting expired windows first and oldest active windows at capacity so memory stays $O(\text{maxBuckets})$.
- **Anti-squatting room creation controls (`Application.kt`)**: constant-time room secret verification (`MessageDigest.isEqual`), optional constant-time `X-Relay-Creation-Token` check (`YSIO_RELAY_CREATION_TOKEN`) when allocating a new `PartyRoom`, bounded party code length (`64`), and atomic `Semaphore` active-room cap (`maxActiveRooms = 1_024`, `YSIO_RELAY_MAX_ACTIVE_ROOMS`) with leak-free release on room teardown.
- **Bounded WebSocket `maxFrameSize`** (64 KiB default) and **$O(1)$ `MultivariateEwmaEngine`** (`RelayAnomalyDetector.kt`, ADR-0001) disconnecting anomalous opaque transport spikes (`VIOLATED_POLICY`) without inspecting ciphertext.
- **Immutable `@sha256:` container runtime (`Dockerfile.relay`, `release.yml`)**: non-root (`10001:10001`) JRE-21 Alpine container deployed by verified `@sha256:` digest rather than mutable tags.

## Recommended next steps (Wave 2+)
- Short-lived signed/ephemeral room-creation tokens and device-bound identity proofs once `:app` replaces `MockAuthService`.
- End-to-end encrypted `/party/{code}` WebSocket client integration in `:app`.
