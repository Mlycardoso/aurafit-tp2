#!/bin/sh
# AuraFit - sobe o RabbitMQ e importa a topologia (exchanges, filas e DLQ de definitions.json).
# O usuario da aplicacao e criado pelo proprio broker no primeiro boot (RABBITMQ_DEFAULT_USER/PASS);
# a importacao e idempotente e roda a cada inicio. O healthcheck so fica verde depois dela.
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
if [ "$pronto" = 1 ] && rabbitmqctl -q import_definitions /etc/rabbitmq/definitions.json; then
  touch /tmp/aurafit-topologia-ok
else
  echo "[aurafit] nao foi possivel importar a topologia do RabbitMQ" >&2
fi
wait "$pid"
