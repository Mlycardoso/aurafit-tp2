#!/usr/bin/env bash
# Funções comuns dos scripts da VPS local. Uso: source "$(dirname "$0")/lib.sh"
set -euo pipefail
# Git Bash (Windows): não converter caminhos como /var/lib nos argumentos do docker.
export MSYS_NO_PATHCONV=1
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

info() { printf '\033[1;34m[aurafit]\033[0m %s\n' "$*"; }
ok()   { printf '\033[1;32m[ ok ]\033[0m %s\n' "$*"; }
fail() { printf '\033[1;31m[erro]\033[0m %s\n' "$*" >&2; exit 1; }

env_value() { # env_value CHAVE -> valor no .env (vazio se ausente)
  [ -f .env ] || return 0
  { grep -E "^$1=" .env || true; } | tail -n1 | cut -d= -f2- | tr -d '\r'
}

require_stack() {
  [ -f .env ] || fail ".env não encontrado. Rode: bash deploy/scripts/setup-vps.sh"
  docker compose ps --status running --services 2>/dev/null | grep -qx db \
    || fail "O serviço db não está rodando. Suba a stack: docker compose up -d"
}

# Espera todos os serviços ficarem healthy e o keycloak-init (tarefa única) encerrar com sucesso.
wait_stack() {
  local st
  for _ in $(seq 1 "${1:-72}"); do
    st="$(docker compose ps -a --format '{{.Service}} {{.State}} {{.Health}} {{.ExitCode}}')"
    if echo "$st" | grep -qE '^keycloak-init exited .* [1-9]'; then echo "$st"; return 1; fi
    if ! echo "$st" | grep -qiE 'starting|unhealthy|created|restarting' \
       && echo "$st" | grep -qE '^keycloak-init exited' \
       && [ "$(echo "$st" | grep -cE ' running healthy ')" -ge 5 ]; then return 0; fi
    sleep 5
  done
  echo "$st"; return 1
}
