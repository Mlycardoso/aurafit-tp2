#!/usr/bin/env bash
# Tarefa db-init do docker-compose.yml: roda a cada subida e e idempotente.
# Cria (se faltar) o banco e o usuario "notificacoes" no mesmo PostgreSQL e alinha a senha com o .env.
# Diferente de initdb/, que so roda com o volume vazio, isto tambem atualiza uma VPS ja instalada.
set -euo pipefail

: "${NOTIFICACOES_DB_PASSWORD:?NOTIFICACOES_DB_PASSWORD não definido}"
export PGPASSWORD="$POSTGRES_PASSWORD"

psql -v ON_ERROR_STOP=1 -h db -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
     --set=senha="$NOTIFICACOES_DB_PASSWORD" --set=banco_app="$POSTGRES_DB" <<'SQL'
SELECT 'CREATE ROLE notificacoes LOGIN'
 WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'notificacoes')\gexec
ALTER ROLE notificacoes WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'senha';
SELECT 'CREATE DATABASE notificacoes OWNER notificacoes'
 WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'notificacoes')\gexec
REVOKE ALL ON DATABASE notificacoes FROM PUBLIC;
-- O usuario notificacoes nao conecta no banco da loja (o dono, POSTGRES_USER, continua com acesso).
REVOKE CONNECT ON DATABASE :"banco_app" FROM PUBLIC;
SQL
echo "[db-init] banco notificacoes pronto"
