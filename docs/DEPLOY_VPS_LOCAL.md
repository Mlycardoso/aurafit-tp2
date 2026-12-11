# AuraFit — VPS local com Docker Compose

Simula no seu computador uma VPS de produção da AuraFit. O **Nginx é o único serviço com porta no host**; banco, Keycloak, armazenamento de imagens, fila, serviço de e-mails e API ficam em rede privada.

```
navegador ──► :80 nginx ──(rede borda)──► api (Quarkus, perfil prod)
                 │ serve o Angular             │
                 └ /api/* ─────────────────────┘
                                   (rede interna, sem saída)
                         api ──► db (PostgreSQL 18: bancos aurafit, keycloak e notificacoes)
                         api ──► keycloak (login e roles)
                         api ──► rustfs (S3, imagens dos produtos)
                         api ──► rabbitmq ──► notificacoes ──► mailpit (SMTP de teste)
```

| Serviço | Imagem | Porta no host | Persistência | Memória |
|---|---|---|---|---|
| `nginx` | build de `front/` (Angular + nginx) | `${HTTP_PORT:-80}` | — | — |
| `api` | build de `back/` (`maven:3.9-eclipse-temurin-25` → runtime `ubi9/openjdk-25-runtime`, usuário 185) | nenhuma | — | — |
| `db` | `postgres:18` | nenhuma | volume `aurafit_pgdata` | — |
| `keycloak` | `keycloak:26.4.5` (`start`, banco no Postgres) | nenhuma | banco `keycloak` | — |
| `rustfs` | `rustfs/rustfs` | nenhuma | volume `aurafit_uploads` | — |
| `rabbitmq` | `rabbitmq:4.2-management-alpine` (fila de e-mails) | nenhuma | volume `rabbitmq_data` | 384 MB |
| `notificacoes` | build de `notificacoes/` (mesma base da API, usuário 185) | nenhuma | banco `notificacoes` | 256 MB |
| `mailpit` | `axllent/mailpit` (SMTP de teste, guarda até 500 e-mails) | nenhuma | — | 64 MB |
| `keycloak-init` | tarefa única de bootstrap | nenhuma | — | — |
| `db-init` | tarefa única: cria o banco e o usuário `notificacoes` | nenhuma | — | — |

Uso medido na VPS local, em 10/12/2026, em repouso: `rabbitmq` 116 MB, `notificacoes` 164 MB, `mailpit` 36 MB, `api` 327 MB e `keycloak` 692 MB.

O modo de desenvolvimento não muda: `ng serve` (4200), `quarkus dev` (8080), `compose.keycloak.yaml` e `compose.storage.yaml` continuam como descrito no `README.md` e no `KEYCLOAK.md`.

## Pré-requisitos

- Docker Desktop (Windows/macOS) ou Docker Engine + Compose v2 (Linux).
- Bash e OpenSSL. **No Windows, rode os scripts no Git Bash**, na raiz do projeto.
- Porta 80 livre. Se estiver ocupada, troque `HTTP_PORT` no `.env` e acesse `http://localhost:<porta>`.

## Primeira subida

```bash
bash deploy/scripts/setup-vps.sh     # valida Docker/OpenSSL, gera o .env e valida o compose
docker compose up -d --build         # build e subida (a primeira vez demora alguns minutos)
docker compose ps                    # todos healthy; keycloak-init e db-init terminam com "Exited (0)"
```

Ordem de subida:

- `db` → `keycloak` → `keycloak-init` → `rustfs` → `api` → `nginx`;
- `db` → `db-init` → `notificacoes` (com o `mailpit`);
- `rabbitmq` sobe em paralelo.

A dependência é por `depends_on` com `service_healthy` (ou `service_completed_successfully` nas tarefas), e todos usam `restart: unless-stopped`. A API não depende do RabbitMQ: com a fila fora do ar, ela continua vendendo e os e-mails esperam no outbox (veja "E-mails").

- Loja: `http://localhost/loja`
- Administração: `http://localhost/admin`
- Saúde da API (inclui a conexão com o banco): `http://localhost/api/q/health/ready`

## Administrador inicial

O seed já existe e é idempotente:

1. O realm `aurafit` (`keycloak/aurafit-realm.json`) importa `admin@aurafit.local` com a role `ADMIN`. O Keycloak só importa quando o realm ainda não existe.
2. O `keycloak-init` define a senha inicial **somente se o usuário ainda não tiver senha**. A senha fica com o hash do próprio Keycloak, o mesmo usado em todos os logins: a API não guarda senhas.
3. No primeiro login, a API cria o registro local do usuário com o perfil `ADMIN`.

Credenciais iniciais:

- E-mail: `admin@aurafit.local` (variável `AURAFIT_ADMIN_EMAIL`)
- Senha: valor de `AURAFIT_ADMIN_PASSWORD` no `.env`. Para ver: `grep AURAFIT_ADMIN_PASSWORD .env`

**Troque a senha no primeiro acesso:**

```bash
bash deploy/scripts/trocar-senha-admin.sh
```

Depois da troca, o valor do `.env` vale só como senha inicial. A troca não pode ser exigida pelo próprio Keycloak (senha "temporária"), porque o login passa pela API com o fluxo de senha e o Keycloak recusa esse fluxo enquanto houver uma ação pendente.

## Operação do dia a dia

| Ação | Comando |
|---|---|
| Subir / atualizar | `docker compose up -d --build` |
| Estado e saúde | `docker compose ps` |
| Logs (todos / um serviço) | `docker compose logs -f` / `docker compose logs -f api` |
| Migrations aplicadas | `docker compose logs api \| grep -i flyway` |
| Reiniciar | `docker compose restart` (o `keycloak-init` roda de novo e termina em `Exited (0)`; é idempotente) |
| Parar sem perder dados | `docker compose down` |
| Apagar **tudo**, inclusive dados | `docker compose down -v` (faça backup antes) |
| Console do banco | `docker compose exec db psql -U aurafit -d aurafit` |

### Atualizar sem perder dados

```bash
git pull
bash deploy/scripts/backup-db.sh      # sempre antes de atualizar
docker compose up -d --build          # recria só as imagens que mudaram; os volumes permanecem
docker compose logs api | grep -i flyway
```

Mudança no banco = **nova migration** em `back/src/main/resources/db/migration` (`V2__descricao.sql`, `V3__...`). Nunca edite uma migration já aplicada: o Flyway valida os checksums e a API não sobe. Em produção o Hibernate só valida (`validate`) o schema contra as entidades. O `notificacoes` tem migrations próprias, em `notificacoes/src/main/resources/db/migration`, no banco dele.

## Problemas comuns

### RustFS fica `unhealthy` depois de reiniciar

Em algumas reinicializações com `docker compose restart`, o healthcheck do RustFS pode continuar como `unhealthy`. Recrie somente esse contêiner:

```bash
docker compose up -d --force-recreate rustfs
```

### Webhook do Mercado Pago

O endpoint `/api/pagamentos/webhook` valida `x-signature` com o segredo `MP_WEBHOOK_SECRET`, exige `data.id` e `x-request-id` e aceita timestamp com tolerância de cinco minutos. Após validar, a API consulta a order diretamente no Mercado Pago; o job periódico de consulta continua como contingência. A VPS local não é alcançável pela internet, então um teste real exige um túnel temporário (por exemplo, ngrok), que não é versionado. Use credenciais e segredo de teste no `.env`.

## E-mails (RabbitMQ, notificacoes e Mailpit)

Fluxo, garantias e contrato das mensagens: `docs/EMAILS.md`. Na VPS local, todo e-mail vai para o Mailpit, e nada sai para a internet.

**Ver os e-mails e a fila.** Os painéis só sobem com o compose opcional de desenvolvimento, com porta apenas em `127.0.0.1`:

```bash
docker compose -f docker-compose.yml -f compose.dev.yaml up -d
```

- Mailpit, caixa de todos os e-mails: `http://127.0.0.1:8025`.
- RabbitMQ: `http://127.0.0.1:15672`, com `RABBITMQ_USER` e a senha `RABBITMQ_PASSWORD` do `.env`.

Para fechar os painéis, rode `docker compose up -d` sem o arquivo extra.

**Usuários do RabbitMQ.** Cada aplicação usa só o que precisa:

| Usuário (`.env`) | Uso | Permissões |
|---|---|---|
| `RABBITMQ_USER` (`aurafit`) | Administrador: painel e operação | Tudo; criado no primeiro boot do volume |
| `RABBITMQ_API_USER` (`aurafit-api`) | API | Só publica no exchange `aurafit.emails` |
| `RABBITMQ_NOTIFICACOES_USER` (`aurafit-notificacoes`) | `notificacoes` | Consome `aurafit.emails`, lê a DLQ e publica só no exchange `aurafit.emails` |

- O `deploy/rabbitmq/iniciar.sh` recria os usuários das aplicações e suas permissões a cada boot do `rabbitmq`. Para trocar a senha de um deles, edite o `.env` e rode `docker compose up -d rabbitmq api notificacoes`.
- Os usuários das aplicações não têm tag e não entram no painel.
- A senha do administrador só é lida no primeiro boot do volume. Para trocá-la, rode `docker compose exec rabbitmq rabbitmqctl change_password aurafit "<nova senha>"` e grave o mesmo valor no `.env`.

**Comandos úteis:**

| Ação | Comando |
|---|---|
| Filas: mensagens prontas, em entrega e consumidores | `docker compose exec rabbitmq rabbitmqctl list_queues name messages_ready messages_unacknowledged consumers` |
| E-mails ainda não publicados pela API | `docker compose exec db psql -U aurafit -d aurafit -c "select tipo, tentativas, proxima_tentativa from email_outbox where enviado_em is null"` |
| Logs do serviço de e-mails | `docker compose logs -f notificacoes` |

**Reprocessar a DLQ.** Primeiro corrija a causa: SMTP fora do ar ou template com erro. Depois mova as mensagens de volta para a fila com um shovel, que se apaga sozinho ao terminar:

```bash
docker compose exec rabbitmq rabbitmqctl set_parameter shovel reprocessar-dlq '{"src-protocol":"amqp091","src-uri":"amqp://","src-queue":"aurafit.emails.dlq","src-delete-after":"queue-length","dest-protocol":"amqp091","dest-uri":"amqp://","dest-exchange":"aurafit.emails","dest-exchange-key":"email"}'
```

E-mails que já tinham sido enviados não são reenviados, porque o `notificacoes` descarta o mesmo `eventoId`. Mensagens inválidas voltam para a DLQ. As mensagens da DLQ expiram em 14 dias.

**Roteiro de demonstração** (com o Mailpit aberto ao lado):

1. Cadastre um cliente na loja e veja o e-mail de boas-vindas.
2. Faça um pedido para receber "Recebemos seu pedido". No admin, marque-o como enviado para receber "está a caminho".
3. Use "Esqueci minha senha" e abra o link do e-mail. Depois de redefinir, chega o aviso de senha alterada.
4. Pare a fila e mostre que a loja continua vendendo (próximo item).

**Testes de falha** (feitos na validação da Fase 2.5):

- `docker compose stop notificacoes`: as mensagens esperam na fila e são enviadas quando ele volta.
- `docker compose stop rabbitmq`: os pedidos continuam respondendo 201 e o outbox é publicado quando a fila volta.

**SMTP real (nuvem).** Troque o Mailpit por um provedor transacional, configurando o serviço `notificacoes` no compose:

1. Variáveis: `SMTP_HOST`, `SMTP_PORT` (587), `SMTP_START_TLS=REQUIRED`, `SMTP_USER` e `SMTP_PASSWORD`. Coloque os segredos no `.env`, no `.env.example` sem valor e no `setup-vps.sh`.
2. Remetente: `MAIL_FROM`, com um domínio seu que tenha SPF, DKIM e DMARC configurados no provedor.
3. Rede: o `notificacoes` hoje só está na rede `interna`, que não tem saída. Acrescente uma rede com saída apenas para ele, como a `borda`, e mantenha-o sem porta publicada.
4. Remova o serviço `mailpit` e o `depends_on` correspondente.
5. `PUBLIC_URL` deve ser o endereço HTTPS da loja. Os links dos e-mails usam essa URL, e o `notificacoes` recusa links de outro endereço.

## Segredos

- O `.env` é gerado pelo `setup-vps.sh` com senhas aleatórias de 40 caracteres, permissão `600`, e está no `.gitignore`. O modelo versionado é o `.env.example`, sem valores.
- Rodar o `setup-vps.sh` de novo não altera valores existentes, só completa o que faltar. É assim que uma atualização recebe senhas novas, como `NOTIFICACOES_DB_PASSWORD`, `RABBITMQ_API_PASSWORD` e `RABBITMQ_NOTIFICACOES_PASSWORD` na Fase 2.5. Rode-o antes do `docker compose up -d --build`; sem ele, o compose para com "Execute deploy/scripts/setup-vps.sh".
- Chaves criptográficas: a API não assina tokens. O Keycloak emite e assina os JWT e guarda as chaves no banco dele; a API valida pela chave pública (JWKS). Por isso não há chave RSA nem Docker Secret de chave para gerar.
- Ignorados pelo Git: `.env`, `.env.*` (exceto `.env.example`), `backups/`, `deploy/secrets/`, `*.pem`, `*.key`, `*.p12`, `*.sql.gz`, `*.dump`.

## Backup e restauração

```bash
bash deploy/scripts/backup-db.sh        # backups/AAAAMMDD-HHMMSS/{aurafit,keycloak}.sql.gz + SHA256SUMS
bash deploy/scripts/backup-uploads.sh backups/AAAAMMDD-HHMMSS   # opcional: imagens (uploads.tar.gz)
bash deploy/scripts/restore-db.sh backups/AAAAMMDD-HHMMSS        # pede confirmação
```

- O backup inclui o banco `keycloak`, porque os clientes cadastrados (e as senhas) ficam lá, ligados à tabela `usuario`.
- O banco `notificacoes` fica de fora porque guarda apenas os `eventoId` já enviados, para descartar repetições por 30 dias. Ao restaurar, ele continua como está. Se for recriado vazio, o único risco é repetir um e-mail cujo evento ainda esteja na fila.
- As mensagens do RabbitMQ (volume `rabbitmq_data`) não entram no backup. Os eventos ainda não publicados ficam no outbox do banco `aurafit`, que é copiado.
- Backups com mais de `BACKUP_RETENTION_DAYS` dias (padrão 14) são removidos automaticamente.
- Copie a pasta `backups/` para fora do computador (outro disco ou nuvem): backup no mesmo disco não protege contra perda do disco.
- Restaurar manualmente um banco:
  `gzip -dc backups/<data>/aurafit.sql.gz | docker compose exec -T db psql -U aurafit -d aurafit`

## Checklist para uma VPS Linux na nuvem com HTTPS

1. **Servidor:** Ubuntu LTS atualizado, usuário sem root com `sudo`, login SSH só por chave, `PasswordAuthentication no`.
2. **Firewall:** `ufw allow OpenSSH`, `ufw allow 80,443/tcp`, `ufw enable`. Nenhuma outra porta aberta.
3. **Docker:** Docker Engine + plugin Compose oficiais. Usuário no grupo `docker`.
4. **DNS:** registro A/AAAA do domínio apontando para o IP da VPS.
5. **Código e segredos:** `git clone`, `bash deploy/scripts/setup-vps.sh` (gera um `.env` novo, nunca copie o local), `PUBLIC_URL=https://seu-dominio`.
6. **HTTPS:** terminar TLS no Nginx, com Certbot/Let's Encrypt e renovação automática, ou um proxy com ACME (Caddy/Traefik) na frente.
   - `listen 443 ssl` com o certificado montado somente leitura, redirecionamento 80 → 443 e `Strict-Transport-Security`.
   - Publicar `443:443` no serviço `nginx` (continua sendo o único serviço exposto).
   - O Nginx já envia `X-Forwarded-Proto`, e a API confia nele vindo da rede `borda`.
7. **E-mail:** trocar o Mailpit por um SMTP real (seção "E-mails"), com SPF, DKIM e DMARC no domínio do remetente. Não publique os painéis do `compose.dev.yaml` na nuvem.
8. **Keycloak:** continua interno. Se o console de administração precisar ficar acessível, publique-o atrás do Nginx com HTTPS e restrição de IP, nunca a porta 8080 direta.
9. **Primeiro acesso:** `bash deploy/scripts/trocar-senha-admin.sh` e conferir `docker compose ps`.
10. **Backups:** cron diário (`0 3 * * * cd /opt/aurafit && bash deploy/scripts/backup-db.sh`) e cópia para fora da VPS (outro provedor ou bucket). Teste a restauração periodicamente.
11. **Atualizações:** seguir “Atualizar sem perder dados”, sempre com backup antes. Atualizar o SO com `unattended-upgrades`.
12. **Monitoramento:** `docker compose logs`, alerta externo em `https://seu-dominio/api/q/health/ready` e alerta de espaço em disco.

## CSP e Mercado Pago

Os headers ficam em `deploy/nginx/snippets/security-headers.conf`. A `Content-Security-Policy` aplicada libera o necessario para o Card Payment Brick (`sdk.mercadopago.com`, `*.mercadopago.com`, `*.mercadolibre.com`, `*.mlstatic.com`) e `img-src data:` para o QR do Pix. Uma `Content-Security-Policy-Report-Only` mais estrita registra no console do navegador o que seria bloqueado; depois de uma compra com cartao no sandbox sem avisos, a regra aplicada pode ser apertada para ela.
