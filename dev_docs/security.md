# Security & Secrets Handling

## Principles
- Fail-closed for authentication/authorization.
- Backend should not store plaintext message/voice content.

## Secrets
- Never commit secrets, tokens, or production keys.
- Use environment variables or secret managers in CI.

## Repository protections
- A secrets scanning plugin exists in `buildSrc` and is applied opportunistically in the root build.
- Treat any failures from it as high-priority.

## Logging
- Do not log secrets (including headers like `X-Relevant-History-Prop`).
- Keep logs structured and minimal.

## Threat model (starter)
- Unauthorized party joins (guessing/brute force)
- Replay attempts
- Flooding (connection and message)
- Insider abuse

## Implemented relay boundary protections (`:relay`)
- Fail-closed `X-Relevant-History-Prop` validation on `/health` (`400`) and `/party/{code}` (`VIOLATED_POLICY`).
- Constant-time room secret verification (`MessageDigest.isEqual`).
- Bounded WebSocket `maxFrameSize` (64 KiB default).
- Stateless, ciphertext-opaque `FixedWindowRateLimiter` enforcing HTTP (`429`), WebSocket handshake (`TRY_AGAIN_LATER`), and per-session frame (`VIOLATED_POLICY`) budgets.
- $O(1)$ `MultivariateEwmaEngine` (`RelayAnomalyDetector.kt`, ADR-0001) disconnecting anomalous opaque transport spikes (`VIOLATED_POLICY`) without inspecting ciphertext.

## Recommended next steps (not implemented yet)
- Strong invite secrets (high entropy), short-lived, limited use.
- Optional device-bound identity proof for higher assurance.
