#!/usr/bin/env bash
set -euo pipefail

# Defaults (sobrescreva via variáveis de ambiente)
REMOTE_USER="${REMOTE_USER:-SEU_USUARIO}"
REMOTE_HOST="${REMOTE_HOST:-SEU_HOST_OU_IP}"
REMOTE_PORT="${REMOTE_PORT:-22}"

TAG="${TAG:-ysIo-sclPtlf}"
IMAGE="${IMAGE:-hyukiody/secure-io-engine:${TAG}}"
NAME="${NAME:-ysio-sclptlf}"
PORT_MAP="${PORT_MAP:-8080:80}"

# Verbosidade opcional
VERBOSE="${VERBOSE:-0}"                # 1 = bash -x local
SSH_VERBOSE="${SSH_VERBOSE:-0}"        # 1 = ssh -vvv
CURL_VERBOSE="${CURL_VERBOSE:-0}"      # 1 = curl -v
WGET_VERBOSE="${WGET_VERBOSE:-0}"      # 1 = wget -d
HTTP_RETRIES="${HTTP_RETRIES:-20}"     # tentativas
HTTP_SLEEP_SECS="${HTTP_SLEEP_SECS:-1}"# espera entre tentativas
HTTP_TIMEOUT_SECS="${HTTP_TIMEOUT_SECS:-3}"
HTTP_PATH="${HTTP_PATH:-/}"

if [[ "${VERBOSE}" == "1" ]]; then
  set -x
fi

# Aceita PORT_MAP como "HOST:CONT" ou "IP:HOST:CONT"
_host_part="${PORT_MAP%%:*}"
_rest="${PORT_MAP#*:}"
if [[ "${_rest}" == "${PORT_MAP}" ]]; then
  echo "PORT_MAP inválido: ${PORT_MAP}. Use HOST:CONT ou IP:HOST:CONT" >&2
  exit 2
fi
if [[ "${_rest}" == *:* ]]; then
  HOST_IP="${_host_part}"
  HOST_PORT="${_rest%%:*}"
  # CONT_PORT="${_rest#*:}" # reservado (não usado no script hoje)
else
  HOST_IP="localhost"
  HOST_PORT="${_host_part}"
  # CONT_PORT="${_rest}"    # reservado (não usado no script hoje)
fi

fail_placeholder() {
  local name="$1" value="$2"
  if [[ "$value" == SEU_* ]] || [[ -z "$value" ]]; then
    echo "Defina a variável ${name} (valor atual: '${value}')" >&2
    exit 2
  fi
}

fail_placeholder REMOTE_USER "${REMOTE_USER}"
fail_placeholder REMOTE_HOST "${REMOTE_HOST}"

SSH_FLAGS=("-p" "${REMOTE_PORT}" "-o" "StrictHostKeyChecking=accept-new")
if [[ "${SSH_VERBOSE}" == "1" ]]; then
  SSH_FLAGS+=("-vvv")
fi

CURL_FLAGS=("-fsSI" "--max-time" "${HTTP_TIMEOUT_SECS}")
if [[ "${CURL_VERBOSE}" == "1" ]]; then
  CURL_FLAGS=("-v" "-sS" "-I" "--max-time" "${HTTP_TIMEOUT_SECS}")
fi

WGET_FLAGS=("-S" "--spider" "--timeout=${HTTP_TIMEOUT_SECS}")
if [[ "${WGET_VERBOSE}" == "1" ]]; then
  WGET_FLAGS=("-d" "-S" "--spider" "--timeout=${HTTP_TIMEOUT_SECS}")
fi

echo "== Target =="
echo "REMOTE=${REMOTE_USER}@${REMOTE_HOST}:${REMOTE_PORT}"
echo "IMAGE=${IMAGE}"
echo "NAME=${NAME}"
echo "PORT_MAP=${PORT_MAP}"
echo "HTTP=http://${HOST_IP}:${HOST_PORT}${HTTP_PATH}"
echo

ssh "${SSH_FLAGS[@]}" "${REMOTE_USER}@${REMOTE_HOST}" bash -lc "
set -euo pipefail

echo '== Remote Docker =='
docker version
docker info >/dev/null

echo '== Image present + digest =='
docker image inspect \"${IMAGE}\" --format 'Id={{.Id}} RepoDigests={{json .RepoDigests}}' >/dev/null 2>&1 || {
  echo 'Image não encontrada localmente, fazendo pull...'
  docker pull \"${IMAGE}\"
}
docker image inspect \"${IMAGE}\" --format 'Id={{.Id}} RepoDigests={{json .RepoDigests}}'

echo '== Container status (se existir) =='
if docker ps -a --format '{{.Names}}' | grep -qx \"${NAME}\"; then
  docker container inspect \"${NAME}\" --format 'Name={{.Name}} Image={{.Config.Image}} ImageId={{.Image}} State={{.State.Status}}'
  echo '-- last logs --'
  docker logs --tail 120 \"${NAME}\" || true
else
  echo \"Container ${NAME} não existe.\"
fi

echo '== HTTP check =='
url=\"http://${HOST_IP}:${HOST_PORT}${HTTP_PATH}\"

echo \"URL=\${url}\"
for i in \"\$(seq 1 ${HTTP_RETRIES})\"; do
  if command -v curl >/dev/null 2>&1; then
    if curl ${CURL_FLAGS[*]} \"\${url}\" | head -n 20; then
      echo 'HTTP OK'
      exit 0
    fi
  else
    if wget ${WGET_FLAGS[*]} \"\${url}\" 2>&1 | head -n 30; then
      echo 'HTTP OK'
      exit 0
    fi
  fi
  echo \"HTTP ainda indisponível (tentativa \${i}/${HTTP_RETRIES}); aguardando ${HTTP_SLEEP_SECS}s...\"
  sleep ${HTTP_SLEEP_SECS}
done

echo 'HTTP check falhou.' >&2
exit 1
"

echo
echo "== Done =="
