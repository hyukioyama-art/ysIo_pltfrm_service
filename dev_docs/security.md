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

## Recommended next steps (not implemented yet)
- Rate limiting at the relay boundary.
- Strong invite secrets (high entropy), short-lived, limited use.
- Optional device-bound identity proof for higher assurance.
