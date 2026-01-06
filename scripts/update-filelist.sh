#!/usr/bin/env bash
set -euo pipefail

# Atualiza uma lista de arquivos do repositório (para self-hosted deploy/auditoria)
# Saída: FILELIST.md (ordenada)

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_FILE="$ROOT_DIR/FILELIST.md"

cd "$ROOT_DIR"

echo "# File list" > "$OUT_FILE"
echo "" >> "$OUT_FILE"
echo "Gerado automaticamente em: $(date -u +"%Y-%m-%dT%H:%M:%SZ")" >> "$OUT_FILE"
echo "" >> "$OUT_FILE"

echo "## Files" >> "$OUT_FILE"
echo "" >> "$OUT_FILE"

# inclui apenas arquivos versionados
# ignora build outputs e pastas pesadas

git ls-files \
  | grep -vE '^(app/build/|build/|\.gradle/|\.idea/|app/\.cxx/|app/\.externalNativeBuild/|app/\.cxx/)' \
  | sort \
  | sed 's/^/- `/' \
  | sed 's/$/`/' \
  >> "$OUT_FILE"

