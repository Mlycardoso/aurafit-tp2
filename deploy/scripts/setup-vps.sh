#!/usr/bin/env bash
# Bootstrap idempotente da VPS local da AuraFit.
#  - valida Docker, Docker Compose e OpenSSL;
#  - cria/completa o .env a partir do .env.example com senhas fortes aleatórias;
#  - nunca sobrescreve valores já existentes no .env;
#  - valida o docker-compose.yml com as variáveis geradas.
# Uso: bash deploy/scripts/setup-vps.sh
source "$(dirname "$0")/lib.sh"

info "Verificando dependências"
command -v docker >/dev/null  || fail "Docker não encontrado. Instale o Docker Desktop/Engine."
docker info >/dev/null 2>&1   || fail "O daemon do Docker não está respondendo. Abra o Docker Desktop."
docker compose version >/dev/null 2>&1 || fail "Docker Compose v2 não encontrado."
command -v openssl >/dev/null || fail "OpenSSL não encontrado (no Windows, use o Git Bash)."
ok "$(docker --version)"
ok "$(docker compose version)"
ok "$(openssl version)"

[ -f .env.example ] || fail ".env.example ausente na raiz do projeto."

# Senha forte: 40 caracteres alfanuméricos aleatórios (~238 bits), sem símbolos que
# precisem de escape em shell, URLs JDBC ou na linha de comando do kcadm.
strong() { local s; s="$(openssl rand -base64 64 | tr -dc 'A-Za-z0-9')"; printf '%s' "${s:0:40}"; }
generate() {
  case "$1" in
    S3_ACCESS_KEY) printf 'aurafit%s' "$(openssl rand -hex 10)" ;;
    *) strong ;;
  esac
}

created=0
[ -f .env ] || { : > .env; created=1; }
chmod 600 .env 2>/dev/null || true

tmp="$(mktemp)"
generated=()
while IFS= read -r line || [ -n "$line" ]; do
  line="${line%$'\r'}"
  if [[ "$line" =~ ^([A-Z0-9_]+)=(.*)$ ]]; then
    key="${BASH_REMATCH[1]}"; default="${BASH_REMATCH[2]}"
    current="$(env_value "$key")"
    if [ -n "$current" ]; then
      value="$current"
    elif [ -n "$default" ]; then
      value="$default"
    elif [ "$key" = "OPENFOODFACTS_CONTATO" ]; then
      value=""   # opcional e preenchido pelo usuário (e-mail de contato); não é segredo nem é gerado
    else
      value="$(generate "$key")"; generated+=("$key")
    fi
    printf '%s=%s\n' "$key" "$value" >> "$tmp"
  else
    printf '%s\n' "$line" >> "$tmp"
  fi
done < .env.example
# Preserva variáveis extras que o usuário tenha adicionado ao .env.
while IFS= read -r line || [ -n "$line" ]; do
  line="${line%$'\r'}"
  [[ "$line" =~ ^([A-Z0-9_]+)= ]] || continue
  grep -qE "^${BASH_REMATCH[1]}=" .env.example || printf '%s\n' "$line" >> "$tmp"
done < .env
cat "$tmp" > .env && rm -f "$tmp"
chmod 600 .env 2>/dev/null || true

if [ "$created" = 1 ]; then ok ".env criado"; else ok ".env já existia: valores atuais preservados"; fi
if [ "${#generated[@]}" -gt 0 ]; then
  ok "Segredos gerados agora: ${generated[*]}"
else
  ok "Nenhum segredo novo precisou ser gerado"
fi
[ -n "$(env_value OPENFOODFACTS_CONTATO)" ] || info "OPENFOODFACTS_CONTATO vazio: preencha no .env um e-mail de contato para o User-Agent do Open Food Facts (opcional)."
if [ "$(env_value PAGAMENTO_GATEWAY)" = "mercadopago" ]; then
  { [ -n "$(env_value MP_PUBLIC_KEY)" ] && [ -n "$(env_value MP_ACCESS_TOKEN)" ]; } && ok "Credenciais do Mercado Pago preenchidas (use só as de TESTE)" \
    || info "Aviso: PAGAMENTO_GATEWAY=mercadopago com MP_PUBLIC_KEY ou MP_ACCESS_TOKEN vazio; a API não sobe."
elif [ -n "$(env_value MP_ACCESS_TOKEN)$(env_value MP_PUBLIC_KEY)" ]; then
  info "Aviso: MP_PUBLIC_KEY/MP_ACCESS_TOKEN preenchidos, mas o gateway é simulado; nada é cobrado."
fi
[ -n "$(env_value MP_WEBHOOK_SECRET)" ] || info "MP_WEBHOOK_SECRET vazio: webhook do Mercado Pago desativado até configurar o segredo de teste."
info "Chaves criptográficas: a API não assina tokens (o Keycloak emite e assina os JWT"
info "e guarda as próprias chaves no banco dele), então não há chave RSA para gerar."

mkdir -p backups
git check-ignore -q .env 2>/dev/null && ok ".env está ignorado pelo Git" || info "Aviso: confira se o .env está no .gitignore"

info "Validando docker compose config"
docker compose config -q && ok "docker-compose.yml válido"
info "Próximo passo: docker compose up -d --build"
