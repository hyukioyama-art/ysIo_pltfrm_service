# `ysIo-platform-service` ($\Omega_4$) — Stateless Ciphertext-Opaque Party Relay & Access-Graph Client

Kotlin multi-project repository strictly decoupling a **production-hardened, stateless Ktor Netty WebSocket `:relay` server** from the client-side relationship/auto-exclusion Android application (`:app`, held in Alpha).

---

## 1. Subproject Architecture & Isolation Boundary

| Module | Status | Role & Enforced Security Invariants |
| :--- | :--- | :--- |
| **`:relay`** (`relay/`) | **Production-Ready (`17/17` `:relay:test` PASS)** | Stateless ciphertext-opaque Ktor Netty WebSocket server (`GET /health`, `WS /party/{code}`) with **zero disk/DB persistence** and **zero `:app` social/exclusion logic**:<br/>• `TrustedProxyMatcher` (`RelaySecurity.kt`): numeric IPv4/IPv6 CIDR matching (`0` DNS lookups), ignoring `X-Forwarded-For` unless `remoteAddress` is in `YSIO_RELAY_TRUSTED_PROXIES` and walking hops right-to-left.<br/>• `FixedWindowRateLimiter`: bounded `maxBuckets = 10_000` (`LinkedHashMap` eviction) across HTTP and WebSocket frames.<br/>• Fail-closed `X-Relevant-History-Prop` (`>= YSIO_RELAY_MIN_SECRET_LEN` bytes, constant-time `MessageDigest.isEqual` on both `/health` and `/party/{code}`), optional `X-Relay-Creation-Token` anti-squatting guard, `Semaphore(1024)` room cap, and $O(1)$ `MultivariateEwmaEngine` flood breaker ([ADR-0001](dev_docs/adr/0001-relay-ewma-anomaly-detection.md)). |
| **`:app`** (`app/`) | **Held Alpha** | Android client housing `RelationGraph`, `AutoExclusionEngine`, and E2EE framing. Held in Alpha until `MockAuthService` is replaced and live `/party/{code}` client transport is wired. Never leak `:app` domain classes into `:relay`. |

---

## 2. Build, Test & Container Staging (`:relay`, JDK 21 — No Android SDK Required)

```bash
# 1. Run secret scan & :relay unit/security suite (17/17 tests)
./gradlew --no-daemon -PskipAndroid=true secretScan :relay:test :relay:installDist

# 2. Build @sha256:-pinned rootless relay container (USER ysio)
docker build -f Dockerfile.relay -t ysio-relay:v1 .

# 3. Run hardened relay container & verify fail-closed header enforcement
RELAY_SECRET="$(head -c 24 /dev/urandom | base64 | tr -d '\n')"
docker run --rm -p 127.0.0.1:18080:8080 \
  -e YSIO_RELAY_TRUSTED_PROXIES="127.0.0.1/32" \
  -e YSIO_RELAY_MIN_SECRET_LEN="16" \
  -e YSIO_RELAY_CREATION_TOKEN="${RELAY_SECRET}" \
  ysio-relay:v1
# GET /health without X-Relevant-History-Prop -> 400 Bad Request
# GET /health with X-Relevant-History-Prop (>= 16 chars) -> 200 OK
```

## 3. Android Client Build (`:app` — Alpha)

Requires JDK 21 + Android SDK (`ANDROID_HOME`):
```bash
./gradlew :app:assembleDebug
./gradlew check
```
