#!/usr/bin/env bash
# Backup compactado dos bancos da VPS local: aplicação (aurafit) e Keycloak.
# Gera backups/AAAAMMDD-HHMMSS/{aurafit,keycloak}.sql.gz + SHA256SUMS.
# Uso: bash deploy/scripts/backup-db.sh
source "$(dirname "$0")/lib.sh"
require_stack

db_user="$(env_value POSTGRES_USER)"; db_user="${db_user:-aurafit}"
db_app="$(env_value POSTGRES_DB)";    db_app="${db_app:-aurafit}"
retention="$(env_value BACKUP_RETENTION_DAYS)"; retention="${retention:-14}"
stamp="$(date +%Y%m%d-%H%M%S)"
dir="backups/$stamp"
mkdir -p "$dir"

for db in "$db_app" keycloak; do
  out="$dir/$db.sql.gz"
  info "pg_dump $db -> $out"
  docker compose exec -T db pg_dump -U "$db_user" -d "$db" --clean --if-exists --no-privileges \
    | gzip -9 > "$out"
  gzip -t "$out" || fail "Arquivo corrompido: $out"
  [ "$(gzip -dc "$out" | head -c 100 | wc -c)" -gt 0 ] || fail "Dump vazio: $out"
  ok "$(du -h "$out" | cut -f1)  $out"
done
(cd "$dir" && sha256sum ./*.sql.gz > SHA256SUMS)
ok "Checksums em $dir/SHA256SUMS"

if [[ "$retention" =~ ^[0-9]+$ ]] && [ "$retention" -gt 0 ]; then
  find backups -mindepth 1 -maxdepth 1 -type d -name '20*' -mtime +"$retention" -print -exec rm -rf {} + \
    | sed 's/^/[aurafit] removido backup antigo: /' || true
fi
ok "Backup concluído: $dir"
