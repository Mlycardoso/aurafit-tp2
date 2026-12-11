# Roteiro de demonstração (cerca de 5 minutos)

## Antes da apresentação (uma vez)
1. Docker Desktop ligado e `docker compose up -d --build` na raiz. Todos os serviços `healthy` em `docker compose ps`.
2. Catálogo: `node deploy/seed-demo/seed-demo.mjs` (as fotos ficam só em `deploy/seed-demo/imagens/` e `novas-fotos/`, fora do Git).
3. No admin (`http://localhost/admin`):
   - **Fretes:** ligar o frete grátis a partir de **R$ 299,00** (entrega normal).
   - **Cupons:** criar **AURAFIT10**, 10%, mínimo R$ 100, limite 50, válido por 30 dias.
4. Criar a conta de cliente **"Apro Demonstração"** em `http://localhost/loja/cadastro`
   (o sandbox do Mercado Pago só aprova o Pix sozinho quando o primeiro nome é APRO).
5. Deixar abertos em abas: a loja, o admin (Pedidos) e o Mailpit (`docker compose -f docker-compose.yml -f compose.dev.yaml up -d` publica o painel em `http://127.0.0.1:8025`).
6. Sem internet: `PAGAMENTO_GATEWAY=simulado` no `.env` e `docker compose up -d api`. Aparece o selo "modo demonstração".

## Roteiro
1. **Vitrine (30 s):** fotos reais, filtros e a ordem **"Melhor custo-benefício"**. Mostrar o selo "R$ … por g de proteína" nos cards. O destaque do topo é o melhor custo-benefício da loja.
2. **Raio-X (30 s):** abrir um produto: proteína por dose, % de proteína, preço por grama, tabela nutricional e frete pelo CEP.
3. **Calculadora (40 s):** 70 kg, ganhar massa, atividade moderada → meta diária, doses e os 3 wheys recomendados.
4. **Comparador (30 s):** marcar 3 wheys em "Comparar" e mostrar o melhor valor de cada linha destacado.
5. **Compra (90 s):** carrinho → checkout → barra "faltam R$ … para o frete grátis" → cupom **AURAFIT10** → pagar com **Pix** (QR e copia-e-cola; aprova em segundos) ou **cartão Visa de teste** com titular **APRO** (aprova) / **OTHE** (recusa).
6. **E-mails (20 s):** no Mailpit, "aguardando pagamento" e "pagamento aprovado", entregues pelo RabbitMQ.
7. **Admin (40 s):** o pedido como **Pago**, marcar como enviado e o e-mail "pedido enviado" chegando.
8. **Arquitetura (30 s, se perguntarem):** só o Nginx publicado; API Quarkus, PostgreSQL com Flyway, Keycloak, RabbitMQ com outbox e DLQ, serviço de notificações, RustFS (S3) e Mercado Pago sandbox com gateway simulado de reserva.

## Se algo der errado
- Pagamento não aprova: conferir o primeiro nome APRO ou trocar para o simulado.
- Página sem estilo novo: `docker compose up -d --build nginx` e Ctrl + F5.
- Serviço `unhealthy`: `docker compose up -d --force-recreate <serviço>`.
