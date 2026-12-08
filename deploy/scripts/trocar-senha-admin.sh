#!/usr/bin/env bash
# Troca a senha do administrador da AuraFit no Keycloak (recomendado no primeiro acesso).
# A senha é lida sem eco e não fica gravada em arquivo nem no histórico.
# Uso: bash deploy/scripts/trocar-senha-admin.sh
source "$(dirname "$0")/lib.sh"
require_stack
email="$(env_value AURAFIT_ADMIN_EMAIL)"; email="${email:-admin@aurafit.local}"
read -r -s -p "Nova senha para $email (mín. 12 caracteres): " p1; echo
read -r -s -p "Repita a nova senha: " p2; echo
[ "$p1" = "$p2" ] || fail "As senhas não conferem."
[ "${#p1}" -ge 12 ] || fail "Use pelo menos 12 caracteres."
printf '%s' "$p1" | docker compose exec -T -e ADMIN_EMAIL="$email" keycloak bash -c '
  set -euo pipefail
  IFS= read -r NOVA
  KC=/opt/keycloak/bin/kcadm.sh; CFG="--config /tmp/kcadm-troca.config"
  $KC config credentials $CFG --server http://localhost:8080 --realm master \
      --user "$KC_BOOTSTRAP_ADMIN_USERNAME" --password "$KC_BOOTSTRAP_ADMIN_PASSWORD" >/dev/null
  $KC set-password $CFG -r aurafit --username "$ADMIN_EMAIL" --new-password "$NOVA"
  rm -f /tmp/kcadm-troca.config'
ok "Senha de $email alterada. O valor de AURAFIT_ADMIN_PASSWORD no .env passa a ser apenas a senha inicial."
