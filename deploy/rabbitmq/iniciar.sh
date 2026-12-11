#!/bin/sh
# AuraFit - sobe o RabbitMQ e importa a topologia (exchanges, filas e DLQ de definitions.json).
# O administrador (painel e operacao) e criado pelo proprio broker no primeiro boot
# (RABBITMQ_DEFAULT_USER/PASS). Na VPS, a API e o notificacoes tem usuarios proprios, com permissoes
# minimas, criados ou atualizados a cada inicio (garantir_usuario). A importacao tambem e idempotente.
# O healthcheck so fica verde depois da topologia e dos usuarios.
set -u
rm -f /tmp/aurafit-topologia-ok
docker-entrypoint.sh rabbitmq-server &
pid=$!

# Parada limpa: repassa o sinal e espera o broker gravar as filas antes de sair.
parar() { kill -TERM "$pid" 2>/dev/null; wait "$pid"; exit $?; }
trap parar TERM INT

# O rabbitmqctl (root) nao pode rodar antes de o broker criar o cookie do Erlang: senao ele cria o
# arquivo como root e o broker (usuario rabbitmq) nao consegue le-lo.
i=0
while [ ! -s /var/lib/rabbitmq/.erlang.cookie ] && [ "$i" -lt 120 ]; do sleep 1; i=$((i + 1)); done

# await_startup falha se o no ainda nao aceita conexoes (comum ao reiniciar): tenta de novo.
pronto=0
for tentativa in $(seq 1 30); do
  if rabbitmqctl -q await_startup --timeout 10 >/dev/null 2>&1; then pronto=1; break; fi
  sleep 2
done

# Usuarios das aplicacoes (so na VPS; sem as variaveis, como no modo dev, nao faz nada). Sao
# importados como definicoes: o broker calcula o hash da senha, que nunca aparece na linha de
# comando (o rabbitmqctl nao le senha do stdin). O arquivo temporario fica so dentro do conteiner,
# com permissao 600, e e apagado logo depois. Sem tags: nao entram no painel. Permissoes (regex):
# - API: so publica no exchange aurafit.emails (nao declara nem le nada);
# - notificacoes: consome aurafit.emails, le a DLQ e pode republicar no exchange aurafit.emails.
json_texto() { printf '%s' "$1" | sed 's/\\/\\\\/g; s/"/\\"/g'; }
importar_usuarios() {
  if [ -z "${AURAFIT_API_USER:-}" ] || [ -z "${AURAFIT_API_PASSWORD:-}" ] ||
     [ -z "${AURAFIT_NOTIFICACOES_USER:-}" ] || [ -z "${AURAFIT_NOTIFICACOES_PASSWORD:-}" ]; then
    return 0
  fi
  api="$(json_texto "$AURAFIT_API_USER")"; notif="$(json_texto "$AURAFIT_NOTIFICACOES_USER")"
  arquivo=/tmp/aurafit-usuarios.json
  (
    umask 077
    {
      printf '{"users":[{"name":"%s","password":"%s","tags":[]},{"name":"%s","password":"%s","tags":[]}],' \
        "$api" "$(json_texto "$AURAFIT_API_PASSWORD")" "$notif" "$(json_texto "$AURAFIT_NOTIFICACOES_PASSWORD")"
      printf '"permissions":[{"user":"%s","vhost":"/","configure":"^$","write":"^aurafit\\\\.emails$","read":"^$"},' "$api"
      printf '{"user":"%s","vhost":"/","configure":"^$","write":"^aurafit\\\\.emails$","read":"^aurafit\\\\.emails(\\\\.dlq)?$"}]}\n' "$notif"
    } > "$arquivo"
  ) || return 1
  rabbitmqctl -q import_definitions "$arquivo" >/dev/null; resultado=$?
  rm -f "$arquivo"
  return $resultado
}

if [ "$pronto" = 1 ] && rabbitmqctl -q import_definitions /etc/rabbitmq/definitions.json && importar_usuarios; then
  touch /tmp/aurafit-topologia-ok
else
  echo "[aurafit] nao foi possivel importar a topologia ou criar os usuarios do RabbitMQ" >&2
fi
wait "$pid"
