#!/usr/bin/env bash
# Bootstrap idempotente do Keycloak para a VPS local (serviço keycloak-init).
# - O realm "aurafit" e o usuário admin@aurafit.local vêm do import (keycloak/aurafit-realm.json),
#   que o Keycloak só aplica quando o realm ainda não existe.
# - Este script alinha os secrets dos clients com o .env e define a senha inicial do
#   administrador apenas se ele ainda não tiver senha (não sobrescreve uma troca posterior).
# Nenhum segredo é impresso no log.
set -euo pipefail

KC=/opt/keycloak/bin/kcadm.sh
CFG=(--config /tmp/kcadm.config)
SERVER="${KEYCLOAK_INTERNAL_URL:-http://keycloak:8080}"
REALM="${KEYCLOAK_REALM:-aurafit}"
ADMIN_EMAIL="${AURAFIT_ADMIN_EMAIL:-admin@aurafit.local}"

: "${KC_BOOTSTRAP_ADMIN_USERNAME:?}" "${KC_BOOTSTRAP_ADMIN_PASSWORD:?}"
: "${KEYCLOAK_API_CLIENT_SECRET:?}" "${KEYCLOAK_ADMIN_CLIENT_SECRET:?}" "${AURAFIT_ADMIN_PASSWORD:?}"

echo "[keycloak-init] aguardando o realm ${REALM}..."
for _ in $(seq 1 90); do
  if "$KC" config credentials "${CFG[@]}" --server "$SERVER" --realm master \
       --user "$KC_BOOTSTRAP_ADMIN_USERNAME" --password "$KC_BOOTSTRAP_ADMIN_PASSWORD" >/dev/null 2>&1 \
     && "$KC" get "realms/${REALM}" "${CFG[@]}" --fields realm >/dev/null 2>&1; then
    READY=1; break
  fi
  sleep 2
done
[ "${READY:-0}" = 1 ] || { echo "[keycloak-init] ERRO: Keycloak/realm indisponível." >&2; exit 1; }

client_id() {
  "$KC" get clients "${CFG[@]}" -r "$REALM" -q "clientId=$1" --fields id --format csv --noquotes | head -n1
}
for pair in "aurafit-api:KEYCLOAK_API_CLIENT_SECRET" "aurafit-admin:KEYCLOAK_ADMIN_CLIENT_SECRET"; do
  name="${pair%%:*}"; var="${pair#*:}"
  id="$(client_id "$name")"
  [ -n "$id" ] || { echo "[keycloak-init] ERRO: client $name ausente." >&2; exit 1; }
  "$KC" update "clients/$id" "${CFG[@]}" -r "$REALM" -s "secret=${!var}"
  echo "[keycloak-init] secret do client $name alinhado com o .env"
done

# Proteção contra força bruta: o import só vale para realm novo, então aplica também aos existentes.
"$KC" update "realms/${REALM}" "${CFG[@]}" \
  -s bruteForceProtected=true -s permanentLockout=false -s failureFactor=5 \
  -s waitIncrementSeconds=60 -s maxFailureWaitSeconds=900 -s minimumQuickLoginWaitSeconds=60 \
  -s quickLoginCheckMilliSeconds=1000 -s maxDeltaTimeSeconds=43200
echo "[keycloak-init] proteção contra força bruta do realm ${REALM} aplicada."

# Perfil de usuario: sobrenome opcional. A loja guarda o nome completo num campo so e a API o divide
# em nome/sobrenome; sem isso, nome de uma palavra deixava a conta "incompleta" (VERIFY_PROFILE) e o
# login logo apos o cadastro falhava. O primeiro nome continua obrigatorio.
"$KC" update users/profile "${CFG[@]}" -r "$REALM" -f /opt/aurafit/user-profile.json
echo "[keycloak-init] perfil de usuario do realm ${REALM} aplicado (sobrenome opcional)."

uid="$("$KC" get users "${CFG[@]}" -r "$REALM" -q "username=${ADMIN_EMAIL}" -q exact=true \
        --fields id --format csv --noquotes | head -n1)"
[ -n "$uid" ] || { echo "[keycloak-init] ERRO: usuário ${ADMIN_EMAIL} ausente no realm." >&2; exit 1; }
if "$KC" get "users/$uid/credentials" "${CFG[@]}" -r "$REALM" | grep -q '"type" *: *"password"'; then
  echo "[keycloak-init] ${ADMIN_EMAIL} já possui senha; mantida."
else
  "$KC" set-password "${CFG[@]}" -r "$REALM" --userid "$uid" --new-password "$AURAFIT_ADMIN_PASSWORD"
  echo "[keycloak-init] senha inicial de ${ADMIN_EMAIL} definida (AURAFIT_ADMIN_PASSWORD do .env)."
fi
# Eventos LOGIN_ERROR do listener jboss-logging incluem username; manter log de eventos desativado.
"$KC" update events/config "${CFG[@]}" -r "$REALM" -s eventsEnabled=false -s 'eventsListeners=[]'
echo "[keycloak-init] eventos do realm sem listener de log."
echo "[keycloak-init] concluído."
