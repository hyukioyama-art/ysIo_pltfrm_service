# Overview

## Repository modules
- `:app` — Android application (Kotlin/Gradle). This is the primary buildable artifact today.
- `:relay` — Kotlin/JVM relay server (Ktor) intended to be packaged as a native executable later.

## High-level product intent
- Private group communication: text + push-to-talk voice.
- Server is intended to be *relay-only* (opaque payload). Clients own encryption and storage.

## Key domain concepts (current codebase)
- `RelationGraph` — stores relationship edges between nodes.
- `RelationType` — currently `KNOWN_FRIEND`, `HIDDEN_FROM`.
- `AccessControlService` — decides whether a requester may access a target.
- `AutoExclusionEngine` — enforces verification/timeout and exclusion policies.

## Current structure snapshot
- Android sources live under `app/src/uee/java/...`.
- Unit tests live under `app/src/test/java/...`.

## Guiding principles
- Fail-closed by default for security-sensitive decisions.
- Test-first development (TDD) for relationship logic and security rules.
- Small, focused classes; prefer explicit models and clear invariants.
