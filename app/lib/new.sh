#!/bin/bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

# 0. Atualiza file list (auditoria/self-hosted)
if [[ -f "scripts/update-filelist.sh" ]]; then
  bash scripts/update-filelist.sh
fi

# 1. Check for unsaved changes
if [[ -z $(git status -s) ]]; then
  echo "Nothing to commit. Working tree clean."
  exit 0
fi

# 2. (Opcional) Fail fast antes de commitar
if [[ "${FAST_DEPLOY_SKIP_CHECKS:-0}" != "1" ]]; then
  ./gradlew --no-daemon secretScan
  ./gradlew --no-daemon :app:testDebugUnitTest
fi

# 3. Add all changes (including new files)
git add .

# Evita commit vazio (por exemplo, quando só o build gerou lixo ignorado)
if git diff --cached --quiet; then
  echo "No staged changes after add. Aborting."
  exit 0
fi

# 4. Commit with a timestamped message
TIMESTAMP=$(date +"%Y-%m-%d %H:%M:%S")
echo "Committing changes for deploy at $TIMESTAMP..."
git commit -m "Fast Deploy: Auto-update $TIMESTAMP"

# 5. Push to main (Triggers CI/CD)
echo "Pushing to remote..."
git push origin main

echo "Deploy Triggered!"
