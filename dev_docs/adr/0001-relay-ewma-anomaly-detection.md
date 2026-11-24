# ADR-0001: Graduate O(1) EWMA Multivariate Anomaly Detection into `:relay`

**Date:** 2026-11-24  
**Status:** Accepted  
**Domain:** `Ω4` (`ysIo-platform-service`, `:relay` module)  
**Source Prototype:** `sandbox/local_dev/local_dev_anti/passive_exhange_node_module/src/analysis/HeuristicEngine.ts`

---

## Context
The `:relay` WebSocket server is strictly stateless and ciphertext-opaque: it must never inspect encrypted `RelayPayload` contents or couple to `:app` relationship/exclusion logic (`RelationGraph`, `AutoExclusionEngine`). While fixed-window rate limiting (`FixedWindowRateLimiter`) caps hard request and frame ceilings, stealthy burst floods (e.g., sudden payload-size spikes or room-join surges below the hard cap) require lightweight statistical anomaly detection with bounded memory and $O(1)$ per-event latency.

## Decision
Graduate `MultivariateHeuristicEngine` from `sandbox/.../HeuristicEngine.ts` into `:relay` as `com.ysio.relay.MultivariateEwmaEngine` (`RelayAnomalyDetector.kt`):

1. **Algorithmic Invariant ($O(1)$ per metric, $O(d)$ per vector):**
   - For each numeric dimension $x_t$:
     $$\delta_t = x_t - s_{t-1}, \quad s_t = \alpha x_t + (1 - \alpha) s_{t-1}, \quad v_t = (1 - \alpha)(v_{t-1} + \alpha \delta_t^2)$$
   - Anomaly condition after `minSamples` warmup observations: $|\delta_t| > k \cdot \max(\sqrt{v_{t-1}}, \sigma_{\min})$.
2. **Strict Ciphertext Opacity:**
   - The engine accepts **only** numeric transport metadata (`frameBytes`, `roomMembers`), never payload strings, headers, or user identifiers.
3. **Fail-Closed Enforcement:**
   - Each `PartyRoom` maintains an isolated `MultivariateEwmaEngine`. When `RelayAnomalyConfig.enabled` is true and a frame triggers an anomaly after warmup, the offending WebSocket session is closed with `CloseReason.Codes.VIOLATED_POLICY` (`"anomalous traffic detected"`) without broadcasting the anomalous frame.

## Consequences
- **Positive:** Zero heap growth per message ($O(1)$ state per dimension), zero external dependencies, zero plaintext/ciphertext inspection, and deterministic unit/integration testability.
- **Trade-off:** Requires `minSamples` warmup frames per room before statistical enforcement activates; hard ceilings remain protected from frame 1 by `FixedWindowRateLimiter`.
