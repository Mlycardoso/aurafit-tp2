#!/usr/bin/env bash
# Backup das imagens de produtos (volume do RustFS). Complementa o backup-db.sh.
# Uso: bash deploy/scripts/backup-uploads.sh [pasta-de-backup]
source "$(dirname "$0")/lib.sh"
require_stack
dir="${1:-backups/$(date +%Y%m%d-%H%M%S)}"
mkdir -p "$dir"
vol="$(docker volume ls -q --filter label=com.docker.compose.project=aurafit --filter label=com.docker.compose.volume=uploads)"
[ -n "$vol" ] || fail "Volume de uploads não encontrado."
info "Pausando o RustFS para uma cópia consistente"
docker compose stop rustfs >/dev/null
trap 'docker compose start rustfs >/dev/null' EXIT
docker run --rm -v "$vol:/data:ro" alpine:3.22 tar czf - -C /data . > "$dir/uploads.tar.gz"
gzip -t "$dir/uploads.tar.gz"
ok "$(du -h "$dir/uploads.tar.gz" | cut -f1)  $dir/uploads.tar.gz"
