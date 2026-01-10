# Pull Request Checklist

## Must have
- Tests pass (`./gradlew.bat :app:testDebugUnitTest`).
- Relationship logic changes include dedicated tests per relationship instance.
- No unrelated formatting churn.
- No committed secrets.

## Should have
- Clear PR description (what/why).
- Screenshots for UI changes.
- Notes on any behavior changes.

## If touching build/deploy
- Document new env vars.
- Update `dev_docs/build-deploy.md`.
