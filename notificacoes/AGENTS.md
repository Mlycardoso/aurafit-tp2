# Servico notificacoes (AuraFit)

Leia tambem `../AGENTS.md`. Estas instrucoes se aplicam a `notificacoes/`.

## O que e
- Aplicacao Quarkus 3.38.3 / Java 25 separada da API (Fase 2.5). Consome a fila `aurafit.emails` do RabbitMQ e envia os e-mails por SMTP (Mailpit na VPS local). Nao tem endpoint HTTP alem de `/q/health`.
- Na VPS, entra no RabbitMQ com usuario proprio (`RABBITMQ_NOTIFICACOES_USER`, padrao `aurafit-notificacoes`): le `aurafit.emails` e `aurafit.emails.dlq` e pode publicar so no exchange `aurafit.emails` (para republicar da DLQ); nao declara nada (configure `^$`). Os usuarios sao criados a cada boot por `deploy/rabbitmq/iniciar.sh`.
- Pacote base `br.unitins.aurafit.notificacoes`. Sem Hibernate: JDBC simples numa tabela so.
- O contrato das mensagens (envelope versao 1) esta em `Eventos.java`, espelho de `back/.../dto/EmailEventos.java`, e em `docs/EMAILS.md`. Mudou um campo? Mude os tres juntos. Campos desconhecidos sao ignorados (a API pode acrescentar campos antes deste servico).

## Fluxo
- `EmailConsumidor` recebe a mensagem e processa numa thread propria (`aurafit-email-envio`), fora do contexto do Vert.x: com `@Blocking`, o `Mailer` bloqueante travava esperando o mesmo contexto. Os testes com o conector em memoria nao pegam esse problema; confira no RabbitMQ real.
- `LeitorEventos` valida: versao 1, tipo conhecido, endereco sem CR/LF nem separadores, campos obrigatorios, e links internos comecando pela `PUBLIC_URL` (boleto: so `https://`). Invalido = `EventoInvalido` = nack direto para a DLQ, sem nova tentativa.
- `RegistroEnvios` (banco `notificacoes`, tabela `email_enviado`) descarta duplicatas pelo `eventoId`: a entrega e "pelo menos uma vez". Guarda so id, tipo e hora; registros com mais de 30 dias sao apagados.
- `EnvioEmail` tenta de novo com espera exponencial (2, 4, 8 e 16 s); se o SMTP continuar fora, nack e a mensagem vai para `aurafit.emails.dlq` (14 dias). Reprocessamento: shovel descrito em `docs/DEPLOY_VPS_LOCAL.md`.
- Templates Qute em `src/main/resources/templates/emails/`: um `.html` e um `.txt` por tipo (nome do tipo em minusculas), com `base` e `_pedido`. Inclua sempre com a extensao (`emails/base.txt`), senao o Qute escolhe o `.html`. O `.html` escapa os valores; o `.txt` nao tem HTML.

## Regras
- Logs so com `eventoId` e tipo: nunca endereco, nome ou links (o de recuperacao de senha e secreto).
- Textos sem inventar recursos da loja; e-mails de pagamento so sao disparados pela API a partir da Fase 2.6.
- Schema do banco `notificacoes`: nova migration Flyway em `src/main/resources/db/migration` (nunca edite a V1 aplicada).
- Testes: `@QuarkusTest` com conector em memoria, `MockMailbox` e PostgreSQL de teste (schema `notificacoes_test`). Use enderecos `@example.com` e dados ficticios.
- Modo dev: `.\iniciar-rabbitmq.ps1` (RabbitMQ e Mailpit) e `.\mvnw.cmd quarkus:dev` nesta pasta (porta 8081; banco local `topicos2db`, schema `notificacoes`). Caixa do Mailpit: http://localhost:8025.
