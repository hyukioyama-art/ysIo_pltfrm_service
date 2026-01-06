#!/bin/bash

# 1. Check for unsaved changes
if [[ -z $(git status -s) ]]; then
  echo "Nothing to commit. Working tree clean."
  exit 0
fi

# 2. Add all changes (including new files)
git add .

# 3. Commit with a timestamped message
TIMESTAMP=$(date +"%Y-%m-%d %H:%M:%S")
echo "Committing changes for deploy at $TIMESTAMP..."
git commit -m "🚀 Fast Deploy: Auto-update $TIMESTAMP"

# 4. Push to main (Triggers CI/CD)
echo "Pushing to remote..."
git push origin main

echo "✅ Deploy Triggered!"
