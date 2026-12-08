#!/usr/bin/env bash
# Executado pela imagem oficial do PostgreSQL somente na primeira inicialização
# (volume vazio). Cria um banco e um usuário exclusivos para o Keycloak.
# O banco da aplicação (POSTGRES_DB) é criado pela própria imagem e o schema
# vem das migrations Flyway do backend.
set -euo pipefail

: "${KEYCLOAK_DB_PASSWORD:?KEYCLOAK_DB_PASSWORD não definido}"

psql -v ON_ERROR_STOP=1 \
     --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
     --set=kc_pass="$KEYCLOAK_DB_PASSWORD" <<'SQL'
CREATE ROLE keycloak LOGIN PASSWORD :'kc_pass';
CREATE DATABASE keycloak OWNER keycloak;
REVOKE ALL ON DATABASE keycloak FROM PUBLIC;
SQL
