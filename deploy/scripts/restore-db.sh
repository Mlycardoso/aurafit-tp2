#!/usr/bin/env bash
# Restaura um backup gerado por backup-db.sh (e, se existir, uploads.tar.gz).
# Uso: bash deploy/scripts/restore-db.sh backups/AAAAMMDD-HHMMSS [--yes]
source "$(dirname "$0")/lib.sh"
dir="${1:-}"; [ -n "$dir" ] && [ -d "$dir" ] || fail "Informe a pasta do backup. Ex.: backups/20261205-120000"
require_stack
db_user="$(env_value POSTGRES_USER)"; db_user="${db_user:-aurafit}"
db_app="$(env_value POSTGRES_DB)";    db_app="${db_app:-aurafit}"
[ -f "$dir/$db_app.sql.gz" ] || fail "$dir/$db_app.sql.gz não encontrado."
(cd "$dir" && sha256sum -c SHA256SUMS) || fail "Checksum inválido em $dir"

if [ "${2:-}" != "--yes" ]; then
  read -r -p "Isto SUBSTITUI os dados atuais pelos de $dir. Digite RESTAURAR para continuar: " answer
  [ "$answer" = "RESTAURAR" ] || fail "Cancelado."
fi

info "Parando nginx, api, keycloak-init e keycloak (o banco continua no ar)"
docker compose stop nginx api keycloak-init keycloak >/dev/null
for db in "$db_app" keycloak; do
  [ -f "$dir/$db.sql.gz" ] || continue
  info "Restaurando $db"
  gzip -dc "$dir/$db.sql.gz" | docker compose exec -T db psql -q -v ON_ERROR_STOP=1 -U "$db_user" -d "$db" >/dev/null
  ok "$db restaurado"
done
if [ -f "$dir/uploads.tar.gz" ]; then
  vol="$(docker volume ls -q --filter label=com.docker.compose.project=aurafit --filter label=com.docker.compose.volume=uploads)"
  docker compose stop rustfs >/dev/null
  docker run --rm -i -v "$vol:/data" alpine:3.22 sh -c 'find /data -mindepth 1 -delete && tar xzf - -C /data' < "$dir/uploads.tar.gz"
  ok "Imagens restauradas"
fi
info "Subindo a stack novamente (aguarda os healthchecks)"
docker compose up -d >/dev/null
wait_stack || fail "A stack não ficou saudável. Veja: docker compose ps -a"
ok "Restauração concluída. Acompanhe: docker compose ps"
