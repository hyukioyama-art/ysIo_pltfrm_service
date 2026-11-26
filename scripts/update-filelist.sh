#!/usr/bin/env bash
set -euo pipefail

# Atualiza uma lista determinística de arquivos versionados do repositório (para auditoria/CI).
# Saída: FILELIST.md (ordenada em ordem ASCII C reproduzível, sem wall-clock volátil).

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_FILE="$ROOT_DIR/FILELIST.md"

cd "$ROOT_DIR"

echo "# File list" > "$OUT_FILE"
echo "" >> "$OUT_FILE"
echo "Gerado automaticamente via \`scripts/update-filelist.sh\` (determinístico)." >> "$OUT_FILE"
echo "" >> "$OUT_FILE"

echo "## Files" >> "$OUT_FILE"
echo "" >> "$OUT_FILE"

# inclui apenas arquivos versionados
# ignora build outputs e pastas pesadas

git ls-files \
  | grep -vE '^(app/build/|relay/build/|buildSrc/build/|build/|\.gradle/|\.idea/|app/\.cxx/|app/\.externalNativeBuild/)' \
  | LC_ALL=C sort \
  | sed 's/^/- `/' \
  | sed 's/$/`/' \
  >> "$OUT_FILE"
