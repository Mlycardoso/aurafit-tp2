# AuraFit: progresso das fases de implementação

Arquivo de controle do trabalho. **Leia antes de qualquer ação ao retomar.**
Última atualização: 10/12/2026, início da Fase 2.6 (plano aprovado).

**Ordem final das fases:** 0 ✓, 1 ✓, 2, 2.5, 3, 3.5, 4, 5, 6 (opcional).

Documentos de referência: `docs/AVALIACAO_SITE.md` (itens a–g, problemas S/P/B/U/D/SEO/A11Y/Q, 33 melhorias), `docs/SEO_AURAFIT.md`, `docs/ANALISE_CONCORRENCIA.md`, `docs/DEPLOY_VPS_LOCAL.md`, `README.md`, `KEYCLOAK.md`, `INTEGRACOES-LOJA.md` e os três `AGENTS.md`.

## Fases e status

| Fase | Conteúdo | Branch | Status |
|---|---|---|---|
| 0 | Preparação: AGENTS.md atualizados, docs registrados, dados de teste removidos da VPS | `feat/fase-0-preparacao` (commits `46a93b6`, `aa57433`) | **Concluída e aprovada**. Sem merge |
| 1 | Segurança, consistência e base (itens 1.1 a 1.9) | `feat/fase-1-seguranca` (12 commits, até `8380fbd`) | **Concluída e aprovada** (09/12). Sem merge |
| 2 | Itens obrigatórios a–g e "Minha conta" | `feat/fase-2-obrigatorios` (a partir da fase 1) | **Concluída e aprovada** (10/12). Sem merge |
| 2.5 | E-mails assíncronos com RabbitMQ, serviço `notificacoes/` e Mailpit; recuperação de senha | `feat/fase-2.5-emails` (a partir da fase 2) | **Concluída e aprovada** (10/12). Sem merge |
| 2.6 | Checkout completo com Mercado Pago (sandbox), frete por CEP e cupons | `feat/fase-2.6-checkout` (a partir da 2.5) | **Em andamento** (plano aprovado em 10/12) |
| 3 | Vitrine, SEO (só itens 1 a 6 do `docs/SEO_AURAFIT.md`, sem SSR), desempenho, limite de CEP, páginas institucionais e aviso de cookies | `feat/fase-3-vitrine-seo` | Pendente |
| 3.5 | Layout, design system e animações (refinar a identidade, não redesenhar) | `feat/fase-3.5-design` | Pendente |
| 4 | Diferencial "A AuraFit faz a conta por você" (pacote vencedor); 4.1 = catálogo de demonstração com produtos e fotos reais; avaliações de compradores | `feat/fase-4-diferenciais` | Pendente |
| 5 | Fechamento: docs, validação da VPS do zero, roteiro de apresentação, avaliação atualizada | `feat/fase-5-fechamento` | Pendente |
| 6 (opcional) | SSR / pré-renderização da loja, depois do fechamento; plano e aprovação antes de mexer no Dockerfile do front, no compose ou no Nginx | `feat/fase-6-ssr` | Opcional, só se sobrar tempo |

**Ordem das fases (10/12/2026):** 2.5 → 2.6 → 3 → 3.5 → 4 → 5 → 6 (opcional).

**Ritual de cada fase:** plano detalhado, aprovação do usuário, implementação com commits pequenos e testes:
- `ng test --watch=false` e `ng build --configuration production`;
- back com `mvnw.cmd` via **PowerShell** (o `./mvnw` do Git Bash não acha o Maven no cache);
- `docker compose up -d --build` com todos healthy e só a porta 80;
- testes HTTP: login do admin, rota autenticada, upload de imagem, backup e restart;
- revisão de segurança dos endpoints e migrations;
- **no fechamento, suítes completas de uma vez** (back e front), não arquivo por arquivo. Se faltar memória, parar a stack da VPS e os contêineres temporários durante os testes e subir de novo para a validação. Teste que só falha na suíte completa é investigado (ordem, estado compartilhado, tempo) e corrigido antes de pedir aprovação.

Ao final: resumo e **esperar aprovação** antes da próxima fase.

## Decisões já tomadas pelo usuário

Não perguntar de novo.

1. **Senha mínima de 10 caracteres** (hoje é 15), com **medidor de força** no cadastro. Ajustar o back (`AuthDTOs`), a política de senha do realm (se houver), o front e os testes. Fase 2a.
2. **Endereço continua obrigatório no cadastro**, com **CEP no topo** do bloco de endereço preenchendo logradouro, bairro e cidade pelo ViaCEP que o back já usa. **Não mudar o modelo `Cliente`.** Fase 2a.
3. **SSR / pré-renderização: não na Fase 3.** Na 3.3, implementar só os itens 1 a 6 do `docs/SEO_AURAFIT.md`. O SSR é a **Fase 6 opcional**, depois do fechamento: apresentar o plano e esperar aprovação antes de mexer no Dockerfile do front, no compose ou no Nginx.
4. **API pública da loja separada com prefixo `/vitrine`** (`/vitrine/produtos`, `/vitrine/produtos/{id}`, `/vitrine/filtros`, `/vitrine/carrinho/validar`), com DTO público. **`/produtos` passa a ser só ADMIN** (DTO completo, filtro de situação).
5. **Produto fora de venda acessado por link direto:** `200` com `vendavel: false`; a tela mostra "Indisponível". Esses produtos ficam **fora do sitemap** e a página recebe **`<meta name="robots" content="noindex">`** (implementar com o SEO da Fase 3).
6. **Branches empilhadas:** cada fase nasce da branch da fase anterior, começando em `feat/fase-0-preparacao`. Entram na `main` em ordem, **só quando o usuário pedir**.
7. **Recuperação de senha movida para a Fase 2.5.** Feita pela API (opção C, ver "Fase 2.5"), não pelas páginas do Keycloak: o 2.5.5 original (SMTP do realm e `resetPasswordAllowed`) foi substituído.
8. **Fase 2.5 = e-mails via RabbitMQ** com serviço separado `notificacoes/` e Mailpit. Especificação final na seção "Fase 2.5" abaixo. Recomendação já dada ao usuário para a publicação após o commit: **outbox** (tabela na mesma transação + `quarkus-scheduler`), porque a compra não pode falhar com o RabbitMQ fora e a mensagem precisa ser reenviada. Medir a memória da stack (Docker com cerca de 3,6 GB), avisar se precisar aumentar e fazer os builds um de cada vez.
9. Fase 0: dados de teste removidos **pelo banco**, após backup (`backups/20261208-143227`). Testes do back com **contêineres temporários** de Postgres 18 (384 MB) e RustFS (256 MB) em 127.0.0.1, removidos depois, junto com seus volumes anônimos. **Nunca tocar nos volumes `evolution_*`** (outro projeto).
10. **Fase 1, acréscimos:** versionar este `docs/PROGRESSO_FASES.md` no commit de documentação (11). No fim da fase, remover os contêineres temporários de teste e os volumes deles e confirmar a memória livre do Docker (cerca de 3,6 GB no total), porque a Fase 2.5 adiciona serviços.
11. **Limpeza:** `front/public/produtos/`, `docs/design/gerar-embalagens.js` e `docs/design/catalogo-aurafit-fotos.jpg` eram testes de outra ferramenta, descartados pelo usuário. Não versionar; apagados em 08/12 com autorização. A pasta `docs/design/` volta a ser usada na Fase 3.5 (capturas de antes e depois).
12. **Proposta visual aprovada (10/12/2026):** `docs/design/proposta/` (revisão 2) é a **referência visual oficial da Fase 3.5**; começar por `docs/design/proposta/index.html` e pelas capturas em `capturas/` (1440 e 375 px). Versionada em commit próprio (`f72a027`). O `docs/design/AuraFit-proposta-v2.zip` repete a pasta e fica no `.gitignore`. Fora dos commits: `configurar-keycloak.ps1`, `front-dev.log` e `_to_delete/`.
13. **Limite por IP na consulta de CEP: começo da Fase 3** (ver "Fase 3: acréscimo").
14. **Mudança de escopo (10/12/2026): a AuraFit passa a funcionar como loja de verdade.** A regra "nunca simule pagamento" valia para a primeira entrega; pagamento e recursos de e-commerce entram no escopo (Fase 2.6). Regra registrada nos três `AGENTS.md`: *O pagamento usa o Mercado Pago em modo teste (sandbox), pelo Checkout Transparente/API Orders. Dados de cartão nunca passam pelo back-end nem são armazenados: só o token do Mercado Pago, a bandeira e os 4 últimos dígitos. Credenciais só no .env. O valor cobrado é sempre calculado pelo back-end.* README, `KEYCLOAK.md` e `INTEGRACOES-LOJA.md` dizem que o pagamento ainda não está implementado e entra na 2.6. Na Fase 2.5, esses três docs passaram a ter a regra completa (gateway simulado com selo "modo demonstração", credenciais só no `.env`, nenhum status sem o gateway).
15. **Fase 2.5, decisões do fechamento (10/12/2026):**
    - Correção do cadastro no Keycloak real: sobrenome opcional (`deploy/keycloak/user-profile.json`) e separação do nome completo, com testes unitários. No Keycloak de dev, só o script separado `corrigir-perfil-keycloak.ps1`, que a Emily roda uma vez. `configurar-keycloak.ps1` não muda.
    - RabbitMQ com usuários próprios: a API só publica, e o `notificacoes` só consome a fila e lê/republica a DLQ.
    - Troca de senha em "Minha conta" avisa por e-mail (outbox) e encerra as outras sessões, mantendo a atual.

## Fase 2.6: checkout completo com Mercado Pago, frete e cupons (decidido em 10/12/2026)

**Plano aprovado em 10/12/2026** (prevalece sobre a especificação abaixo onde divergirem). Resumo:

- **Modelo:**
  - V10: status do pedido e tabela `pagamento` (uma linha por tentativa; nunca token, número ou CVV);
  - V11: `faixa_frete` por UF/país e faixa de peso, mais `frete_config`;
  - V12: `cupom` e `cupom_uso` (RESERVADO, CONFIRMADO, LIBERADO).
- **Status do pedido:**
  - AGUARDANDO_PAGAMENTO → PAGO → ENVIADO;
  - AGUARDANDO_PAGAMENTO → RECUSADO, EXPIRADO ou CANCELADO;
  - PAGO → CANCELADO, com reembolso;
  - PENDENTE fica só para pedidos anteriores à 2.6.
- **Fluxo:** `POST /pedidos` reserva o estoque. `POST /pedidos/{id}/pagamentos` chama o gateway fora da transação, com `X-Idempotency-Key` gravada antes. Um job consulta os pendentes e expira as reservas. O webhook valida a assinatura e sempre consulta a order no gateway.
- **Decisões do usuário:**
  1. Até 3 tentativas de pagamento no mesmo pedido enquanto a reserva vale; depois disso, ou na expiração, o pedido vira RECUSADO/EXPIRADO e o estoque volta.
  2. Produto sem peso não pode ser vendido ("frete indisponível"), com aviso no admin.
  3. O desconto do cupom vale só sobre os produtos.
  4. A V11 cria a faixa nacional com os valores atuais (Normal R$ 14,90 em 7 dias úteis; Rápida R$ 29,90 em 2), com frete grátis desligado.
  5. Reserva do boleto de 3 dias e até 6 parcelas, configuráveis no `.env`.
- **Ajustes do usuário:**
  - **Cartão no `GatewaySimulado`:** aceita só os números dos cartões de teste publicados pelo Mercado Pago. Qualquer outro é recusado com "no modo demonstração, use um cartão de teste". A tela lista os cartões de teste, e mesmo assim só a bandeira e os 4 últimos dígitos saem do navegador.
  - **Ponto de controle:** depois do commit 5 (fluxo, jobs e e-mails com o simulado), parar e enviar um relatório antes do `MercadoPagoGateway`.
  - **Limite do frete:** `POST /vitrine/frete` e `GET /vitrine/produtos/{id}/frete` consultam o CEP e usam a zona de limite por IP do CEP, criada já aqui.
  - **CPF do boleto:** digitado na hora, enviado ao Mercado Pago e não gravado. Os testes confirmam que ele não aparece em logs da API e do Nginx, nem no outbox ou nos e-mails.
  - **Gateway padrão:** `simulado`. O `setup-vps.sh` avisa quando `MP_PUBLIC_KEY` e `MP_ACCESS_TOKEN` estiverem preenchidas e `PAGAMENTO_GATEWAY=mercadopago` puder ser usado; a Emily ajusta o `.env`.
- **Passo 0, Mercado Pago:** confirmar antes de usar:
  - a URL da SDK (pista: `https://sdk.mercadopago.com/js/v2`);
  - a assinatura do webhook (pista: HMAC-SHA256 com a chave secreta sobre `id:[data.id];request-id:[x-request-id];ts:[ts];`, comparada com o `v1`);
  - os domínios da CSP, levantados com `Content-Security-Policy-Report-Only` no dev (abordagem aprovada).
- **Commits previstos:**
  1. reteste da DLQ e teste da falha do banco;
  2. V10 e simulado;
  3. V11, frete e admin;
  4. V12, cupons e admin;
  5. fluxo, jobs e e-mails (**ponto de controle**);
  6. `MercadoPagoGateway` e webhook;
  7. checkout no front com o simulado;
  8. Brick e CSP;
  9. cancelamento e reembolso no admin;
  10. docs.

**Andamento:**
- Commit 3 (V11, frete e admin), em 10/12:
  - tabela `faixa_frete` (UF ou nacional, faixa de peso, tipo) e `frete_config` (frete grátis, desligado);
  - o pedido usa a UF do cadastro e o peso total; produto sem peso não é vendido;
  - cotação pública `POST /vitrine/frete` e `GET /vitrine/produtos/{id}/frete`, com a zona `aurafit_cep` do Nginx;
  - tela `/admin/fretes` e aviso "Sem peso: fora da loja" na lista de produtos;
  - V11 aplicada na VPS (backup `backups/20261210-212623`) e e2e pelo Nginx com o ViaCEP real.
- Commit 4 (V12, cupons e admin), em 10/12:
  - `cupom` e `cupom_uso` (RESERVADO, CONFIRMADO, LIBERADO); limites contam reservados + confirmados;
  - `POST /vitrine/cupons/validar` (CLIENTE), com a zona `aurafit_cupom` do Nginx (10 por minuto por IP, folga de 5);
  - tela `/admin/cupons`;
  - decisão de implementação: percentual abaixo de 100% e valor fixo com compra mínima maior que o desconto, para o pedido nunca ficar com produtos de graça (o pagamento exige valor maior que zero);
  - V12 aplicada na VPS (backup `backups/20261210-221340`) e e2e pelo Nginx;
  - o cupom entra no pedido no commit 5, junto com o fluxo de pagamento.
- Commit 5 (fluxo do pedido, jobs e e-mails com o simulado), em 10/12, sem migration:
  - o pedido nasce AGUARDANDO_PAGAMENTO, com o estoque reservado por 30 min e o cupom RESERVADO;
  - `POST /pedidos/{id}/pagamentos` (Pix, boleto com CPF, cartão tokenizado), `GET /pedidos/{id}/pagamento`, `POST .../pagamento/verificar`, `POST /pedidos/{id}/cancelar` e, só no simulado, `POST .../pagamento/aprovar-boleto` (ADMIN);
  - até 3 tentativas; a recusa na última encerra o pedido como RECUSADO. Pix estende a reserva por 30 min; boleto, até o vencimento mais 3 dias de compensação;
  - jobs: consulta das tentativas em aberto e expiração (cancela no gateway, devolve estoque, libera o cupom e manda o e-mail). Se o gateway já aprovou, vale a aprovação;
  - e-mails de pagamento disparados; o resumo mostra o desconto do cupom. A criação do pedido não manda mais "Recebemos seu pedido";
  - o CPF do boleto vai só ao gateway: os testes confirmam que ele não aparece em log, outbox, banco nem resposta;
  - telas: rótulos dos novos status, desconto no detalhe e contador "A enviar" no admin.
- Commit 6 (`MercadoPagoGateway`), em 11/12: Pix, cartão e boleto pela API Orders, testados com servidor HTTP simulado; credenciais `MP_PUBLIC_KEY` e `MP_ACCESS_TOKEN` no `.env` (o `setup-vps.sh` avisa). Webhook e reembolso pelo admin (commit 9) foram cortados por prazo.
- **Pendência (corte do commit 9):** se o gateway aprovar um pagamento depois que o pedido expirou ou foi cancelado, a API só registra um aviso no log ("precisa de reembolso"). O reembolso é feito à mão no painel do Mercado Pago.
- Commit 7, em 11/12: checkout com frete pelo CEP do cliente, cupom e pagamento na tela (Pix com QR e verificação, cartão pelo Card Payment Brick ou cartões de teste no modo demonstração, boleto); "Meus pedidos" retoma o pagamento pendente.
- Commit 8, em 11/12: CSP do Nginx libera o Mercado Pago; uma política Report-Only mais estrita fica no console até ser validada com o sandbox real.
- Correção, em 11/12: `MP_PUBLIC_KEY` e `MP_ACCESS_TOKEN` vazios no Docker impediam a API de subir; agora são opcionais.
- Validação final em 11/12: back 178, notificacoes 8 e front 187 testes passando; build do front ok; E2E na VPS local (modo demonstração) com Pix, cartão aprovado e recusado, boleto, cupom, cancelamento e expiração, e limpeza dos dados fictícios. Sandbox real do Mercado Pago testado em 11/12: Pix aprovado (cliente com primeiro nome APRO), cartão Visa de teste APRO aprovado e OTHE recusado, boleto gerado com link e linha digitável; o cartão Mastercard de teste 5031... volta 422 no sandbox. O nome do pagador agora vai em todas as formas.
- Fase 3.5 (início, na mesma branch por prazo): tokens da proposta em `styles.scss`, animações leves com `prefers-reduced-motion`, hover dos cards e links de ajuda no rodapé (`/loja/termos`, `/loja/privacidade`, `/loja/trocas`, `/loja/faq`, `/loja/contato`; as páginas vêm da branch `feat/catalogo-institucional`).
- Fase 3.5 (estrutura, 11/12): cabeçalho com busca e ícones Conta, Favoritos e Carrinho (com o número de itens); cards com linha da marca, mesma altura, sombra sem borda, faixa da cor do sabor e "Adicionar" no rodapé; hero com a foto ao lado do card de destaque (primeiro produto vendável); login, cadastro, recuperar e redefinir senha em duas colunas com o painel rosa; favoritos vazio com chamada para a loja; menu do admin em Visão geral, Catálogo e Pessoas. Capturas em `docs/design/fase-3.5/` (1440 e 375 px), feitas com produtos fictícios "E2E" removidos depois. Orçamento de estilo por componente subiu para 24 kB.
- **Lacuna até o commit 7:** o checkout cria o pedido, mas ainda não tem a etapa de pagamento. O pedido feito pela loja fica aguardando pagamento e expira em 30 min, devolvendo o estoque. A confirmação já diz "Aguardando pagamento".
- O checkout ainda mostra as faixas nacionais de `GET /pedidos/opcoes-entrega`. A cotação por CEP entra na tela no commit 7. Até lá, uma faixa de UF cadastrada no admin muda o valor cobrado sem aparecer antes no checkout.

**Pendências herdadas da 2.5:**
- **Reteste da DLQ com os usuários próprios (feito em 10/12, commit 1):**
  - com o SMTP parado, um evento fictício foi para a DLQ depois das novas tentativas;
  - o shovel documentado republicou o evento pela conexão interna do broker e o e-mail chegou ao Mailpit;
  - a DLQ e a fila ficaram vazias, o shovel se apagou sozinho e o consumidor `aurafit-notificacoes` continuou na fila;
  - o evento fictício foi limpo do `email_enviado` e do Mailpit.
- **Teste da falha do banco na troca de senha (feito, commit 1):**
  - um gatilho, só no schema de teste, recusa a inserção de SENHA_ALTERADA no outbox;
  - a senha do Keycloak não muda e nenhuma sessão é encerrada;
  - para confirmar que o teste pega o erro, a ordem antiga foi restaurada de propósito e ele falhou.
- **Fase 5 (LGPD):** e-mail de quem erra o login no log do Keycloak; avaliar diminuir o nível de log do evento ou mascarar o dado.
- **Fase 5:** documentar na seção de problemas do `DEPLOY_VPS_LOCAL.md` o sintoma do RustFS unhealthy depois do `docker compose restart` e a solução (recriar só o contêiner).
- **Fase 3, Política de privacidade:** precisa dizer que o CPF e o endereço são compartilhados com o Mercado Pago para emitir o boleto.

- **Fluxo:** carrinho → endereço → frete → cupom → pagamento → confirmação.
- **Formas de pagamento:** Pix (QR Code e copia-e-cola, expira em 30 min), cartão de crédito com parcelamento e boleto. SDK JS v2 do Mercado Pago (Payment Brick ou Card Payment Brick) só para gerar o token do cartão. CSP do Nginx liberando só os domínios do Mercado Pago necessários, documentados.
- **Back-end:** order na API Orders com `X-Idempotency-Key`; status AGUARDANDO_PAGAMENTO, PAGO, RECUSADO, EXPIRADO, CANCELADO, depois o fluxo de envio que já existe; estoque reservado ao criar o pedido e devolvido quando o pagamento for recusado ou expirar, ou o pedido for cancelado; job que consulta o status das orders pendentes e botão "verificar pagamento" para o cliente; `POST /pagamentos/webhook` com validação de `x-signature` (pronto para a nuvem, sem depender dele localmente); admin cancela e reembolsa pela API.
- **Gateway com reserva:** interface `GatewayPagamento` com `MercadoPagoGateway` (padrão) e `GatewaySimulado`, escolhidos por `PAGAMENTO_GATEWAY` no `.env`. O simulado devolve os mesmos status: cartão aprova ou recusa pelo nome do titular, Pix aprova sozinho após alguns segundos, boleto fica pendente até aprovação manual no admin. Com o simulado ativo, a interface mostra o selo "modo demonstração". Os testes automáticos usam o simulado.
- **Frete por CEP:** tabela por região/UF e faixa de peso, com prazo e frete grátis acima de um valor configurável; aparece no produto, no carrinho e no checkout; calculado só no back-end.
- **Cupons:** cadastro no admin (percentual ou valor fixo, validade, limite total e por cliente, valor mínimo); validação no back-end; o uso só conta quando o pagamento é aprovado.
- **Banco:** novas migrations a partir da próxima versão livre, nunca editando as já aplicadas.
- **Credenciais:** `MP_PUBLIC_KEY`, `MP_ACCESS_TOKEN` e `MP_WEBHOOK_SECRET` no `.env.example` sem valor; o `setup-vps.sh` avisa se estiverem vazias. A Emily cria a conta e coloca as credenciais de teste no `.env`.
- **E-mails:** dispara os eventos de pagamento criados na 2.5.
- **Testes:** cartão APRO e recusado, Pix aprovado, expiração devolvendo estoque, cupom inválido ou esgotado; Mercado Pago mockado nos testes automáticos; teste manual com o sandbox real no fim da fase.

## Fase 3: acréscimo (decidido em 10/12/2026)

- **3.0 Limite por IP na consulta pública de CEP** (`/api/clientes/cep/` e `/api/fornecedores/cep/`), no começo da fase: usar a zona `aurafit_cep` do Nginx, criada na 2.6 (commit 3) para a cotação de frete (30 por minuto por IP, burst de 10, `limit_req_status 429`), separada de `aurafit_auth` e `aurafit_refresh`. No front, um 429 do CEP mostra a mesma mensagem amigável do 503 e mantém os dados do formulário.
- **Páginas institucionais:** Termos de uso, Política de privacidade (LGPD), Trocas e devoluções, FAQ e Contato; aviso de cookies com recusa dos não essenciais; links no rodapé e no sitemap.

## Fase 4: acréscimo (decidido em 10/12/2026) — avaliações de compradores

- Só quem tem pedido entregue daquele produto pode avaliar, uma vez por produto. Moderação no admin.
- Nota média no produto e no card, com `aggregateRating` no JSON-LD só quando houver avaliações reais. Nada de avaliações falsas no seed.

## Fase 4.2: requisito registrado em 10/12/2026 (métricas do raio-X)

- As métricas do raio-X (**proteína por dose, preço por dose, preço por 10 g de proteína, doses por pote**) precisam aparecer na **listagem** da vitrine, não só no detalhe, e permitir **ordenação no servidor** (no `Ordem` da `VitrineService`, com lista branca).
- Sem uma consulta por produto: um único `LEFT JOIN` em `produto_nutricao` na consulta da listagem (ou colunas calculadas/geradas), com produtos sem tabela no fim da ordenação e métricas nulas.
- Hoje (passo 9) a listagem devolve `nutricao: null` justamente para não fazer N+1; a Fase 4.2 troca isso pelo JOIN.

## Fase 2.5: e-mails assíncronos com RabbitMQ (entre a Fase 2 e a Fase 2.6; pedido do professor)

**Plano aprovado em 10/12/2026**, com estes pontos (prevalecem sobre a especificação abaixo onde divergirem):
- **Recuperação de senha: opção C** (pela API, não pelas páginas do Keycloak, que não são publicadas e quebrariam "o navegador nunca fala com o Keycloak"): token aleatório de uso único, 30 min, só o hash no banco; link com `#token=` (fragmento, fora dos logs e do Referer); e-mail pela fila; nova senha pelo admin API do Keycloak; encerra as sessões do usuário; e-mail "senha alterada"; só contas CLIENTE (o admin usa `trocar-senha-admin.sh`); resposta sempre 202 (sem enumerar contas); limite `aurafit_auth` no Nginx. Exceção aceita ao 2.5.2: a mensagem de recuperação leva o link com o token (vale 30 min e uma vez; nenhum serviço loga o conteúdo).
- **Outbox** na mesma transação + `quarkus-scheduler` com `FOR UPDATE SKIP LOCKED`, marcando como enviado só após a confirmação do RabbitMQ; linhas enviadas apagadas após 7 dias.
- **Idempotência do `notificacoes`:** banco `notificacoes` separado, com usuário próprio, no mesmo PostgreSQL, criado por uma tarefa `db-init` idempotente (o `initdb` só roda com volume novo).
- **Ajustes do usuário:** (1) a API **não** depende do RabbitMQ para subir (sem `depends_on` com `service_healthy`); o outbox cobre o RabbitMQ fora do ar; (2) RabbitMQ com `vm_memory_high_watermark.absolute` explícito, coerente com os 384 MB do contêiner; (3) `notificacoes` com `JAVA_OPTS` `-XX:MaxRAMPercentage=70` para respeitar os 256 MB; (4) tipos de evento e templates de pagamento já nesta fase: **pedido aguardando pagamento** (com o Pix copia-e-cola ou o link do boleto, que não são segredos), **pagamento aprovado**, **pagamento recusado** e **pedido expirado ou cancelado**. Eles passam a ser disparados na 2.6.
- Commits previstos: outbox (V8); publicação no RabbitMQ; serviço `notificacoes` com templates, retentativas e DLQ (com Mailpit e `db-init`); recuperação de senha (V9); docs.

A API publica mensagens de e-mail numa fila do RabbitMQ; um serviço separado de notificações consome a fila e envia por SMTP (Mailpit na VPS).

- **2.5.1 Compose:** `rabbitmq` (imagem oficial com management), `notificacoes` e `mailpit`, só na rede interna, sem porta publicada, com healthcheck, `restart: unless-stopped` e limite de memória. A API depende do `rabbitmq` healthy. Credenciais no `.env`, no `.env.example` e no `setup-vps.sh`. Painéis web (RabbitMQ 15672, Mailpit 8025) só num `compose.dev.yaml` opcional em 127.0.0.1. Para o modo dev, `compose.rabbitmq.yaml` no padrão do `compose.keycloak.yaml`.
- **2.5.2 Mensagem:** JSON versionado na fila `aurafit.emails`: tipo (BOAS_VINDAS, PEDIDO_CONFIRMADO, PEDIDO_ENVIADO), id único do evento, destinatário e dados mínimos para o template. Nada de senha ou token.
- **2.5.3 API:** extensão `io.quarkus:quarkus-messaging-rabbitmq` (versão do BOM; é preview, cobrir com testes). Publicar só **depois do commit** (AFTER_SUCCESS ou outbox; recomendar e justificar). Publicar no cadastro de cliente, na criação do pedido e no pedido marcado como enviado. Com o RabbitMQ fora, a compra **não pode falhar**.
- **2.5.4 Serviço `notificacoes/`:** projeto Quarkus pequeno (rabbitmq + `quarkus-mailer` + health), Dockerfile multi-stage, usuário não-root. Templates HTML (Qute) em português com a identidade da AuraFit, mais versão em texto puro. Consumidor idempotente, novas tentativas com espera e dead-letter queue `aurafit.emails.dlq`.
- **2.5.5 Recuperação de senha pelo Keycloak:** SMTP do realm `aurafit` apontando para o Mailpit (via `keycloak-init`, sem segredo no Git) e `resetPasswordAllowed` ativo.
- **2.5.6 Testes:** conector em memória (smallrye-in-memory) na API e no `notificacoes`; ponta a ponta na VPS (cadastro e pedido geram e-mails no Mailpit); resiliência: parar o `notificacoes`, fazer um pedido, conferir a mensagem esperando na fila, subir o serviço e conferir o envio.
- **2.5.7 Docs:** fluxo, filas, Mailpit, reprocessamento da DLQ e roteiro de demonstração no `DEPLOY_VPS_LOCAL.md` e no `README`.
- Os itens 4.7 (e-mails) e 4.8 (tempo real) da Fase 4 passam a se apoiar nesta fase. Ao fim, validação completa da VPS e aprovação.

### Resultado da Fase 2.5 (10/12/2026)

**Commits** (branch `feat/fase-2.5-emails`): `c6f10ae` outbox (V8), `4a518b5` publicação com confirmação, `b2d37b5` serviço `notificacoes`, `ea3415a` cadastro com sobrenome opcional, `a3c25c7` painéis do `compose.dev`, `0843606` recuperação de senha (V9), `f3afaf0` separação do nome e `corrigir-perfil-keycloak.ps1`, `7d0f1c8` troca de senha com aviso e encerramento das outras sessões, `c22b259` usuários próprios do RabbitMQ, `83e76ab` banco antes do Keycloak na troca de senha, e o commit de docs (`docs/EMAILS.md`, `DEPLOY_VPS_LOCAL.md`, README, `KEYCLOAK.md`, `INTEGRACOES-LOJA.md`, este arquivo).

**Verificado na revisão atual:**
- Suítes completas: back com 134 testes, `notificacoes` com 7 e front com 172 testes em 35 arquivos, além do build de produção.
- VPS: todos os serviços healthy, só a porta 80 publicada, V9 aplicada.
- E2E: cadastro, pedido e "enviado" geram e-mail no Mailpit em 2 a 9 s. Na troca de senha, a outra sessão recebe 401, a atual continua válida e o aviso chega. Recuperação: 16 de 16 verificações.
- `notificacoes` parado: a mensagem espera na fila e é enviada 7 s depois de ele voltar.
- RabbitMQ parado: o pedido responde 201 (218 ms), o evento fica no outbox e é publicado quando a fila volta.
- DLQ: o shovel de reprocessamento funciona (testado antes dos usuários próprios; ele usa a conexão interna do broker, que não depende deles).
- Usuários do RabbitMQ: `aurafit-api` e `aurafit-notificacoes` sem acesso ao painel (401), com permissões conferidas.
- Memória em repouso: `rabbitmq` 115 MB de 384, `notificacoes` 168 de 256, `mailpit` 7 de 64.
- E-mails de pedido conferidos em 375 px, sem rolagem horizontal.
- Limpeza: contas `e2e-…@example.com` removidas do Keycloak e do banco, junto com produtos, pedidos, outbox, `email_enviado` e Mailpit. Contêineres temporários de teste removidos com os volumes. Backups `backups/20261210-172726` (antes da V9), `20261210-181948` e `20261210-183721` (antes da limpeza).

**Pronto para a Fase 2.6:** tipos `PEDIDO_AGUARDANDO_PAGAMENTO` (Pix copia-e-cola ou link do boleto), `PAGAMENTO_APROVADO`, `PAGAMENTO_RECUSADO` e `PEDIDO_CANCELADO` (EXPIRADO/CANCELADO). Eles já estão no enum, no CHECK da V8, nos records de `EmailEventos`, na validação e nos templates do `notificacoes` (testados) e em `docs/EMAILS.md`. A 2.6 só precisa chamar `emails.registrar(...)` nas transições de pagamento.

**Pendências observadas** (encaixadas na seção da Fase 2.6, "Pendências herdadas da 2.5"):
- O Keycloak registra o e-mail (username) nos eventos LOGIN_ERROR do próprio log. É o comportamento padrão dele, não vem da API. Vai para a Fase 5.
- O Docker Desktop perdeu o snapshot do `rustfs` num `docker compose restart` (o exec falhava). O container foi recriado sem perda de dados. A documentação entra na Fase 5.

## Fase 3.5: layout, design system e animações (entre a Fase 3 e a Fase 4)

Refinar a identidade atual (rosa `#bc2457`, verde-menta, tipografia pesada), **não redesenhar**. Nada de visual genérico.

**Referência oficial (decidido em 10/12/2026):** a proposta aprovada em `docs/design/proposta/` (revisão 2). Onde ela e os itens 3.5.x abaixo divergirem, vale a proposta com os pontos desta lista:
- **Tokens:** cores, tipografia, raios, sombras e espaçamentos de `estilos.css`, **incluindo o bloco "Revisão 2"**, viram variáveis CSS globais no Angular. Não copiar o CSS da proposta inteiro para os componentes.
- **Cabeçalho da loja:** busca e ícones de Conta, Favoritos e Carrinho; número do carrinho vindo do estado real; `aria-label` nos ícones; sempre "Carrinho", nunca "Sacola".
- **Card de produto:** mesma altura na grade, sem borda e com sombra; linha da marca; foto com fundo neutro e faixa na cor do sabor; chip de sabor sem esticar; botão "Adicionar" no rodapé.
- **Home:** hero com a foto do produto (fundo transparente e sombra) e o card de destaque ao lado; no celular, os dois empilhados.
- **Login, cadastro e recuperar senha:** duas colunas com o painel rosa da marca; no celular, o painel vira uma faixa no topo ou some.
- **Favoritos:** estado vazio com chamada para a loja.
- **Admin:** menu agrupado em Visão geral, Catálogo e Pessoas.
- **Textos:** nenhum texto de protótipo ("exemplo", "demonstração"); cada botão diz a ação real.
- **Raio-X e comparador:** visual da proposta com dados reais da API, métricas da listagem num JOIN único (ver Fase 4.2).
- **Regras que continuam valendo:** fotos de marcas reais só em `deploy/seed-demo/imagens/` (no `.gitignore`); nada de simular pagamento; `prefers-reduced-motion` nas animações; contraste mínimo de 4,5:1; áreas de toque com pelo menos 44 px; nenhuma rolagem horizontal em 375 px.
- **Fechamento da 3.5:** comparar as capturas das telas reais com as da proposta e listar as diferenças, com o motivo de cada uma.
- Observação ao implementar: o README da proposta cita marcas reais como texto de exemplo e "senha de 15" no cadastro antigo; nas telas reais valem os dados da API e a senha mínima de 10.

- **3.5.1 Tokens** em `front/src/styles.scss`: cores; espaçamento 4/8/12/16/24/32/48; só 3 raios; 2 sombras; movimento `--motion-rapido: 120ms`, `--motion-base: 200ms`, `--motion-lento: 320ms`, `cubic-bezier(0.2, 0, 0, 1)`. Substituir os valores fixos na loja, no login/cadastro e no admin. Unificar a cor do `.eyebrow` (hoje `#008c9e` no global e rosa na loja). Atenção: o budget `anyComponentStyle` do `loja.scss` está no limite (14,21 kB); trocar valores por tokens deve reduzir o tamanho, mas ajuste o budget se for preciso e justifique.
- **3.5.2 Fonte:** o CSS pede Inter, mas ela não é carregada. Embutir em `front/public/fonts` (WOFF2, `@font-face`, `font-display: swap`, só os pesos usados), sem serviço externo (CSP `font-src 'self'`).
- **3.5.3 Animações** (só `transform` e `opacity`, com os tokens de movimento, mantendo o `prefers-reduced-motion` que já existe):
  - esqueletos de carregamento no lugar do spinner (carrinho e favoritos sem o carregamento do catálogo);
  - "Adicionar" com ✓ por cerca de 1 s, contador do carrinho com "pulo" e toast deslizando;
  - coração de favorito com "pop"; card sobe 2 px com sombra no hover;
  - transição entre páginas com `withViewTransitions()` e a foto do card indo até a página do produto;
  - botões com estado pressionado; gavetas e menus deslizando, com foco preso e Esc;
  - componente de número animado para o raio-X e o dashboard.
- **3.5.4 Layout e estados:**
  - favoritos vazio sem filtros e paginação, com "Salve seus wheys preferidos tocando no ♡" e "Explorar wheys";
  - vitrine sem resultados com mensagem própria e sem paginação de 1 página;
  - H1 do banner com a proposta (ex.: "Escolha seu whey pelo que ele entrega.") em vez de só "AuraFit.";
  - faixa de benefícios com frete, prazo e custo por dose;
  - barra de categorias com as categorias reais (ou removida);
  - logo só com o símbolo no ícone;
  - no desktop, "Entrar" e "Criar conta" num ícone de conta com menu;
  - mesmos tokens e estados no admin.
- **3.5.5 Acessibilidade:** contraste AA, foco visível, alvos de toque ≥ 44×44 px, nada só por cor.
- **3.5.6 Desempenho:** nada de animar width/height/top/left; sem biblioteca nova de animação.
- **3.5.7 Validação:** 375 px, 768 px e 1440 px, com teclado e com reduced-motion. Capturas de antes e depois em `docs/design/` e padrões em `docs/DESIGN.md`.

## Item 4.1 (substitui o anterior): catálogo de demonstração com produtos e fotos reais

O site não será publicado, então usaremos produtos e fotos reais das marcas, mas **as fotos nunca entram no Git** (o repositório é público).

- **4.1.1** Pasta `deploy/seed-demo/`: `catalogo.json` (versionado, sem imagens) e `imagens/` (no `.gitignore`; adicionar e confirmar com `git check-ignore` **antes** de baixar).
- **4.1.2** Cerca de 20 wheys de Growth Supplements, Max Titanium, Integralmedica e Dux Nutrition, mais 2 ou 3 da AuraFit (marca da casa, com a ilustração `front/public/whey-pouch.png`). Cobrir concentrado, isolado, hidrolisado e blend/3W, vários sabores, potes, refis e doses. No `catalogo.json`, para cada um: marca, nome, tipo, sabor, pesoGramas, sku gerado, EAN, preço de referência (site oficial, com data), descrição curta escrita por nós, tabela nutricional por porção (porção g, kcal, proteínas, carboidratos, açúcares, gorduras, sódio mg), flags (zeroLactose, vegano, semAcucar), alérgenos, fonteDados, fonteImagem, arquivoImagem.
- **4.1.3 Dados:** Open Food Facts primeiro, **confirmados no rótulo oficial**. Regras de sanidade: porção de 15 a 60 g; proteína entre 50% e 95% da porção; kcal ≈ 4P + 4C + 9G (±15%). Há erros conhecidos no Open Food Facts (Integralmedica com porção de 120 g; isolado com 7,8 g de proteína em 30 g). Sem dado confiável, o produto fica de fora.
- **4.1.4 Fotos:** foto principal de cada produto (site oficial ou Open Food Facts) em `deploy/seed-demo/imagens/<sku>.jpg`, em JPEG (o back só aceita PNG/JPEG), quadrada, fundo branco, até 1200 px e menos de 1 MB, sem pessoas, com a fonte anotada.
- **4.1.5** `deploy/scripts/seed-demo.sh` idempotente (fora das migrations): login admin (senha do `.env` para variável, sem exibir); cria marcas, categorias, fornecedores fictícios, vínculos marca×categoria, produtos e tabela nutricional; envia as fotos pelo `POST /api/produtos/{id}/imagem`; atualiza pelo sku em vez de duplicar; opção `--sem-imagens`; cria clientes e pedidos de exemplo para o dashboard.
- **4.1.6** O `import.sql` dos testes não pode depender do seed.
- **4.1.7** Documentar o seed, as fontes e o aviso de que as fotos são de terceiros, para demonstração acadêmica, fora do Git.
- 4.1.2 a 4.1.4 (coleta) podem ser adiantados numa sessão separada sem conflitar com as fases; o 4.1.5 depende da Fase 2.

## Regras gerais (todas as fases)

- Mudança de schema = **nova migration Flyway** (`V2__`, `V3__`…) em `back/src/main/resources/db/migration`. **Nunca editar a V1.** Dev e test continuam com o Hibernate gerando o schema.
- **Dados de demonstração nunca em migration**: só em `deploy/scripts/seed-demo.sh`, executado quando o usuário pedir.
- **Segredos só no `.env`** (nunca no Git e nunca exibidos). Toda variável nova vai também para o `.env.example` e para o `setup-vps.sh`.
- **Só o Nginx publica porta.** Serviços novos ficam na rede interna; painéis web só em `compose.dev.yaml` em 127.0.0.1.
- **Não simular pagamento** (nada de Pix, cartão ou "pagamento aprovado").
- Modo dev (`ng serve` 4200 + `quarkus dev` 8080) precisa continuar funcionando.
- **Preservar `configurar-keycloak.ps1`** (alteração local do usuário, nunca registrar) e **não registrar `front-dev.log`**.
- **Não fazer push nem merge sem o usuário pedir.**
- Commits pequenos, em português, com Conventional Commits e o rodapé `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Alterações do próprio usuário vão sem o rodapé.
- Testes no back (Quarkus) e no front (Vitest) para cada regra nova. Conferir telas em 375 px e no desktop, seguindo a identidade visual atual.
- Revisar a segurança de cada endpoint (perfil, IDOR, dados expostos) e de cada migration (locks, reversibilidade, dados existentes).
- Não mostrar o conteúdo do `.env`. A senha do admin (`AURAFIT_ADMIN_PASSWORD`, ainda a original) é lida direto para variável pelo script de testes HTTP (cópia em scratchpad: `testes-http.sh`, que só imprime códigos HTTP).

## Ponto atual da Fase 1

**Feito:**
- Branch `feat/fase-1-seguranca` criada a partir de `feat/fase-0-preparacao`.
- Commit `f4be507` (`fix: oculta sku, sabor e peso vazios na lista de produtos`): a alteração do usuário em `produto-lista.html`, sem rodapé.
- `5973335` commit 2 (regra de venda: `Produto.estaAVenda()`, `ProdutoRepository.ORIGEM_A_VENDA`/`CONDICAO_A_VENDA`, pedido recusa categoria/marca inativa, mensagem sem quantidade).
- `c9b6856` commit 3 (back da vitrine: `VitrineDTOs`, `VitrineService`, `VitrineResource`, `VitrineResourceTest`; `aurafit.loja.*` no `application.properties`). Com `ids`, a lista devolve também produtos fora de venda (`vendavel=false`), para os favoritos; esgotados vão para o fim da lista.
- `54b3b65` commit 4 (`/produtos` só ADMIN + `situacao`; loja usa `/vitrine` com estado na URL: `busca, categoria, marca, sabor, peso, precoMax, ordenar, pagina`; `loja/vitrine.service.ts`; carrinho validado no servidor; seletor de situação no admin).
- Testes no commit 4: back 59/59, front 66/66, build de produção sem aviso. O budget `anyComponentStyle` (14,21 kB) está no limite do `loja.scss`: não acrescente CSS nele sem compensar.
- Testes do back: script `testes-back.ps1` no scratchpad (sobe `aurafit-test-pg`/`aurafit-test-s3` se preciso; credenciais aleatórias em `cred-testes.txt` no scratchpad). **Remover os contêineres e volumes anônimos ao fim da fase.**
- 08/12: o disco C: chegou a 0 MB livres durante a fase (provável crescimento do Docker); o usuário liberou espaço. Conferir espaço antes de builds grandes.
- Pendência a perguntar no resumo: o limite de 10 por produto vale na vitrine e no carrinho, mas o `POST /pedidos` não o aplica (não alterei a regra de pedido sem pedido explícito).

**Desenho aprovado e a implementar:**

| Item | O que fazer |
|---|---|
| 1.1 Regra de venda | `Produto` à venda = `ativo && categoria.ativo && (marca == null \|\| marca.ativo)`. Método na entidade (não use nome de getter, ex.: `estaAVenda()`) e trecho JPQL com `left join p.marca m` (o join implícito excluiria produtos sem marca). Usar em vitrine, busca, filtros, detalhe, `PedidoService.create` (corrige B1) e validação do carrinho. A mensagem de estoque insuficiente deixa de mostrar a quantidade exata. Histórico de pedidos intocado |
| 1.2 DTO público | `VitrineDTOs.ProdutoVitrine` sem estoque e sem fornecedores: id, nome, descricao, preco, sku, sabor, pesoGramas, imagemUrl, categoria{id,nome}, marca{id,nome}, `disponibilidade` (DISPONIVEL, ULTIMAS_UNIDADES quando estoque ≤ `aurafit.loja.ultimas-unidades`=5, ESGOTADO, INDISPONIVEL), `vendavel`, `limiteCompra` (`aurafit.loja.limite-por-item`=10 quando disponível, 0 caso contrário). `/produtos`, `/produtos/{id}` e `/produtos/nome/{nome}`: remover `@PermitAll` (só ADMIN) e adicionar `situacao=ativos\|inativos\|todos` (padrão: todos; valor inválido dá 400). `GET /produtos/{id}/imagem` continua público |
| 1.3 Vitrine no servidor | `VitrineResource @Path("/vitrine") @PermitAll`. **`GET /produtos`** com `q` (nome, categoria e marca, sem diferenciar acento nem caixa, via `FUNCTION('translate', lower(...), :de, :para)`, sem a extensão unaccent), `categoria` (id), `marca` (id), `sabor`, `peso`, `precoMax`, `ordenar=nome\|menor-preco\|maior-preco`, `ids` (vírgulas, no máximo 100), `page` e `pageSize` (padrão 12). **`GET /produtos/{id}`**: 200 com `vendavel`, 404 se não existir. **`GET /filtros`**: categorias, marcas, sabores, pesos e preço mínimo/máximo, só de produtos à venda (U5). **`POST /carrinho/validar`**: `{itens:[{produtoId, quantidade 1..99}]}` com até 50 itens; devolve `{itens:[{produtoId, quantidade, produto: ProdutoVitrine\|null, atende, mensagem}], valido, subtotal}`. **Front:** novo `loja/vitrine.service.ts`; `loja.ts` deixa de baixar tudo; filtros e página na URL (ids de categoria e marca); busca com 300 ms de espera e `switchMap`; favoritos via `ids`; carrinho e checkout revalidados por `/vitrine/carrinho/validar` sempre que o carrinho mudar; detalhe via `/vitrine/produtos/{id}`; variantes via `?categoria=&marca=`; `LojaState.add/quantity` usam `vendavel` e `limiteCompra`; reescrever `loja.spec.ts` e `loja-state.spec.ts` |
| 1.4 Paginação | `@Min(0)` em page e `@Min(1) @Max(100)` em pageSize, com mensagens em português, em **todos** os resources (produtos, marcas, categorias, clientes, fornecedores, usuários, pedidos, vitrine). Renomear os parâmetros Java `size` para `pageSize`. Ajustar `ConstraintViolationExceptionMapper.lastProperty` para aceitar `ElementKind.PARAMETER` (hoje vira "unknown"). **Conferir na prática** se o mapper do Quarkus (`ResteasyReactiveViolationException`) não toma a frente do nosso; se tomar, mapear também essa classe. Novos `GET /categorias/opcoes` e `GET /marcas/opcoes` (ADMIN, lista completa ordenada, inclusive inativos); `produto-formulario.ts` passa a usá-los (B4) |
| 1.5 Força bruta | `keycloak/aurafit-realm.json`: `bruteForceProtected: true`, `failureFactor: 5`, `waitIncrementSeconds: 60`, `maxFailureWaitSeconds: 900`, `minimumQuickLoginWaitSeconds: 60`, `quickLoginCheckMilliSeconds: 1000`, `maxDeltaTimeSeconds: 43200`, `permanentLockout: false`. `deploy/keycloak/init.sh`: `kcadm update realms/$REALM -s ...` com os mesmos valores (idempotente). Nginx (`deploy/nginx/default.conf`, contexto http no topo): `limit_req_zone $binary_remote_addr zone=aurafit_auth:10m rate=5r/m;`, `location = /api/auth/login` e `= /api/auth/registro` com `limit_req zone=aurafit_auth burst=5 nodelay; limit_req_status 429;` e `include` do `proxy-api.conf`; `error_page 429` para uma location nomeada que devolve `application/problem+json` com "Muitas tentativas. Aguarde um minuto e tente novamente." Front: login e registro tratam 429. **Não testar o bloqueio na conta real do admin**: conferir a configuração com `kcadm get realms/aurafit` e o 429 com curl (e aguardar 1 min antes de logar de novo). Documentar como aplicar num realm de dev antigo |
| 1.6 Migration V2 | `V2__pk_produto_fornecedor.sql`: remover duplicatas (`DELETE ... USING ... a.ctid < b.ctid`), `ADD CONSTRAINT pk_produto_fornecedor PRIMARY KEY (produto_id, fornecedor_id)`, `DROP INDEX IF EXISTS ix_produto_fornecedor_pid`. SQL de reversão em comentário. Entidade sem mudança |
| 1.7 Cliente e fornecedor | Cliente com pedidos: `ValidationException` no campo `cliente` com "Este cliente tem pedidos e não pode ser excluído. Desmarque 'Cliente ativo' para inativá-lo." (B3). Fornecedor: `DELETE` passa a **inativar** e ganha `PATCH /fornecedores/{id}/inativar`; o front troca "Excluir" por "Inativar" (reativar pela edição). Ajustar `FornecedorResourceTest` (a linha 79 esperava 400 com vínculo) |
| 1.8 Mensagens e frete | `quarkus.default-locale=pt-BR` e `quarkus.locales=pt-BR`; mensagens explícitas em `AuthDTOs` (U4). `TipoEntrega` com `frete` e `diasUteis` (NORMAL 14,90/7, RAPIDA 29,90/2); o cálculo de dias úteis vai para o enum ou um utilitário. `GET /pedidos/opcoes-entrega` (`@PermitAll`) devolve `[{tipo, nome, frete, diasUteis, prazoEstimado}]`. O checkout do front consome essa rota e os valores fixos saem de `loja.ts` e `loja.html` (U6) |
| 1.9 Cache | `ProdutoImagemResource.visualizar` recebe `@QueryParam("v")`: se igual à versão atual (`chave.substring(lastIndexOf('/')+1)`), `Cache-Control: public, max-age=31536000, immutable`; senão, `no-cache`. Expor a versão atual pelo `ProdutoImagemService` |
| Docs | Atualizar a tabela de permissões do `KEYCLOAK.md`, o `back/AGENTS.md` (permissões) e o `INTEGRACOES-LOJA.md` (catálogo no servidor) |
| Admin (front) | `produto-lista`: select de situação (preservar o `@if` do usuário). `produto.service.findAll(nome, page, pageSize, situacao)`. `categoria.service` e `marca.service` com `opcoes()`. `fornecedor.service.inativar()`. `pedido.service.opcoesEntrega()` |

**Testes a escrever:**
- **Back:** regra de venda (produto, categoria e marca inativos) na vitrine, nos filtros, no detalhe e no pedido; DTO público sem `estoque` e `fornecedores`; `/produtos` com 401 sem login, 403 como CLIENTE e 200 como ADMIN; `situacao`; filtros, ordenação, `ids` e paginação da vitrine; carrinho/validar; 400 de paginação em cada recurso; `/opcoes`; cliente com pedido recusado; fornecedor inativado; mensagens em português; opções de entrega; cabeçalhos de cache. Os testes existentes que leem `/produtos` sem login (`AuraFitResourceTest`, `AdministrativoResourceTest`, `FornecedorResourceTest`, `ProdutoCadastroTest`, `ProdutoImagemResourceTest`) passam a usar `@TestSecurity(roles ADMIN)` ou a vitrine. Verificar `PedidoServiceTest` por mensagens alteradas.
- **Front:** vitrine e URL, carrinho validado, filtro de situação, 429 no login e no registro, frete vindo da API, inativação de fornecedor.
- **VPS:** rebuild, V2 em `flyway_schema_history` (2 linhas), 429 do Nginx, configuração do realm, testes HTTP, backup e restart.

**Commits previstos** (o 1º já foi feito):
1. ✅ alteração do usuário (`f4be507`)
2. ✅ `feat: regra unica de produto a venda no back-end` (`5973335`)
3. ✅ `feat: api publica da vitrine com dto sem estoque exato e fornecedores` (`c9b6856`)
4. ✅ `feat: vitrine com busca, filtros e paginacao no servidor` (`54b3b65`)
5. ✅ `fix: valida paginacao e adiciona opcoes de marcas e categorias` (`4088754`; back 63/63, front 66/66; o mapper próprio já responde às violações de parâmetro, sem mapper extra)
6. ✅ `feat: protecao contra forca bruta no login` (`54d6022`; nginx -t ok)
7. ✅ `fix: chave primaria em produto_fornecedor (V2)` (`de31f6e`; testada em banco descartável com duplicatas)
8. ✅ `fix: bloqueia exclusao de cliente com pedidos e inativa fornecedor` (`367aba7`; testes usam `FornecedorTestCleanup` para apagar no banco de teste)
9. ✅ `fix: mensagens em portugues e frete com fonte unica` (`f389bb6`; `GET /pedidos/opcoes-entrega`)
10. ✅ `perf: cache imutavel da imagem versionada` (`682c2e5`)
11. ✅ `docs: atualiza permissoes e contrato da vitrine` (inclui versionar este `docs/PROGRESSO_FASES.md`)

**Validação da Fase 1 (09/12/2026), concluída:**
- Contêineres temporários de teste removidos com os volumes anônimos (`docker rm -f -v`); Docker com 3,7 GB de memória.
- Backups: `backups/20261208-153730` (antes da V2) e `backups/20261209-142152` (depois).
- O Docker Desktop estava fechado em 09/12; foi reaberto. Disco com cerca de 20 GB livres.
- `docker compose up -d` com imagens `api` e `nginx` reconstruídas uma de cada vez: 5 serviços healthy, só a porta 80. Flyway: V1 e V2 com sucesso. `keycloak-init` aplicou a força bruta; `kcadm` confirma `bruteForceProtected=true`, `failureFactor=5`, 60 s a 900 s.
- HTTP pelo Nginx: `/api/vitrine/produtos` e `/filtros` 200, DTO público sem `estoque`/`fornecedores`; `/api/produtos` e `/categorias/opcoes` 401 sem login e 200 com o admin; `pageSize=0` 400 em problem+json; `/pedidos/opcoes-entrega` com 14,90/7 e 29,90/2; `PATCH /fornecedores/{id}/inativar` e `DELETE` 401 sem login.
- Upload de imagem num produto temporário `TESTE-FASE1` (catálogo da VPS está vazio): `?v=` atual → `immutable`, sem `v` → `no-cache`; imagem apagada pela API, produto e categoria apagados pelo banco (só os ids criados).
- 429: 6 tentativas com e-mail inexistente passam, depois 429 problem+json com `Retry-After: 60`.
- Restart da stack: todos healthy e login do admin 200.
- Revisão de segurança: endpoints novos com anotação explícita (classe `@RolesAllowed("ADMIN")` + `@PermitAll` só nas leituras públicas); o limite do Nginx usa `$binary_remote_addr` (não confia em `X-Forwarded-For`); `?v=` só escolhe o cabeçalho de cache; V2 sem perda de dados além de duplicatas.
- Observações para a Fase 2: o limite por IP não cobre `/auth/refresh`; a leitura pública de `/categorias` e `/marcas` ainda lista inativas (a vitrine usa `/vitrine/filtros`, que filtra).

Fase 1 aprovada pelo usuário em 09/12/2026.

## Plano da Fase 2 (aprovado em 09/12/2026)

Branch `feat/fase-2-obrigatorios`, criada a partir de `feat/fase-1-seguranca`. Fonte: `docs/AVALIACAO_SITE.md`, seção 3 (itens a–g) e "Conta do cliente". O que a Fase 1 já entregou não se repete (força bruta, mensagens dos DTOs de auth, regra de venda, vitrine pública, `/opcoes`, inativação de fornecedor, cliente com pedidos).

Migrations novas, numeradas na ordem dos commits (o Flyway recusa versão menor criada depois de uma maior já aplicada; `out-of-order` fica desligado): **V3** `marca_categoria` (passo 7), **V4** índices de fornecedor (passo 8), **V5** tabela nutricional + `gtin` (passo 9), **V6** composição e alergênicos (passo 9b, pedido em 10/12/2026), **V7** pedido (`dataenvio` + índices, passo 11). A primeira versão deste plano numerava pela ordem dos itens; renumerado em 09/12/2026, antes de qualquer uma ser criada, e de novo em 10/12/2026 (pedidos V6 → V7, para a V6 de composição). Cada uma testada antes num banco descartável.

### 2a. Conta e acesso
1. ✅ (`1262e0e`) `feat: senha minima de 10 caracteres com medidor de forca` — `AuthDTOs` (min 10, mensagem), `passwordPolicy` do realm se existir (hoje não há; não criar uma mais rígida que a API), front com medidor (comprimento + variedade de caracteres, só orientação; o bloqueio é o mínimo de 10), mostrar senha e confirmação de senha.
2. ✅ (`9d04539`) `feat: cadastro com erros por campo e cep preenchendo o endereco` — CEP no topo do bloco de endereço, `GET /clientes/cep/{cep}` preenche logradouro, bairro e cidade; erros do problem+json ligados a cada campo; `aria-invalid`, `aria-describedby` e foco no primeiro campo inválido (login e cadastro). Modelo `Cliente` intacto.
3. ✅ (`a9b3593`) `feat: minha conta do cliente` — nova rota `/loja/conta` (CLIENTE): ver e editar dados e endereço (`GET`/`PUT /auth/me/cliente`, sempre o cliente do token, sem id na URL, CPF e e-mail não editáveis) e trocar senha (`POST /auth/me/senha`: confere a senha atual com um login no Keycloak e troca pelo `KeycloakClient`; resposta 204, sem token). Remove o texto "O acesso à conta ainda não está disponível".
4. ✅ (`7889806`) `feat: meus pedidos com paginacao e detalhe` — `GET /pedidos/meus` ganha `page`/`pageSize` (contrato novo em `PageResponse`, front ajustado) e o detalhe usa o `GET /pedidos/{id}` existente.
5. ✅ (`8352d75`) `feat: ver loja unico e barra de administrador na loja` — item b: um único "Ver loja" no topo, sem o `status-dot`; faixa "Você está vendo a loja como administrador · Voltar ao painel" só para ADMIN; "Ver na loja" na edição do produto e "Editar no painel" na página do produto (só ADMIN); menu em grupos Vendas, Catálogo, Pessoas, Compras, com ícones distintos.
   - Conferência visual do bloco 2a (09/12/2026): build de produção no Chrome headless, com a API respondida por dados fictícios (nenhum dado da VPS tocado), em 1366 px e 375 px: cadastro, login, Minha conta, Meus pedidos e detalhe, loja como ADMIN, página do produto com a faixa, pedidos e edição de produto no painel. Sem rolagem horizontal. Corrigido em `a685370`: caixa de alerta vazia no login e no cadastro (`.alert` anulava `hidden`) e cores de status de "Meus pedidos" alinhadas ao painel.
   - Observado para o passo 6 (resolvido em `87cc10c`): a página do produto dizia "Cotação de frete e prazo ainda indisponíveis.", embora `GET /pedidos/opcoes-entrega` exista.

### 2b. Catálogo
6. ✅ (`68fcbf9` + `87cc10c`) `feat: inativos no carrinho e nos favoritos com aviso` — item e (resto): favoritos e carrinho mostram "Indisponível" com "Remover"; página do produto inclui a variante atual no seletor (U8); sugestões da mesma categoria; no admin, filtro e botão "Reativar" em categorias e marcas, aviso "X produtos deixarão de aparecer na loja" ao inativar; seletores do produto só oferecem ativos para vínculo novo e mantêm o vínculo inativo já existente.
   - Dividido em dois commits: `68fcbf9` (admin + API: `GET /categorias|marcas/{id}/produtos-a-venda` para o aviso; vínculo novo com categoria ou marca inativa → 400 em `idCategoria`/`idMarca`; vínculo atual inativo aceito) e `87cc10c` (loja). O seletor de variantes já incluía a atual (U8), sem mudança. A página do produto agora mostra o frete e o prazo fixos de `GET /pedidos/opcoes-entrega`.
   - Testes: back 76/76; front 103/103; build de produção limpo. Conferência visual (mock, 1366 e 375 px): favoritos, carrinho, produto com sugestões, categorias e marcas no admin.
   - O aviso de orçamento de `anyComponentStyle` subiu de 14,21 kB para 15 kB (erro continua em 16 kB): `loja.scss` está no limite. **Pendente na Fase 3.5:** dividir o componente da loja (catálogo, produto, carrinho).
7. ✅ (`80f2353`) `feat: vinculo entre marcas e categorias (V3)` — item f: `marca_categoria` N:N com PK composta, derivando os vínculos dos produtos existentes; `MarcaDTO.idsCategorias` com a semântica de `idsFornecedores`; produto com marca não vinculada à categoria → 400 (produto antigo sem mudança de marca/categoria é aceito); remover vínculo usado por produtos → 400; seletor de marca filtrado pela categoria; filtro "Marca" da vitrine depende do tipo.
   - V3 testada antes num banco de rascunho dentro do contêiner de teste (V1 + V2 + dados fictícios + V3): par marca/categoria repetido vira um vínculo só, produto sem marca não gera vínculo; o rascunho foi apagado.
   - `Marca.categorias` com carga imediata (`EAGER` + `SUBSELECT`): o DTO é montado fora da transação do PUT. Excluir categoria sem produtos remove antes os vínculos com marcas.
   - Seletor de marca do produto: só marcas vinculadas à categoria escolhida (mais a já selecionada, para o campo não ficar vazio); marca sem vínculo mostra aviso com link para `/admin/marcas/editar/{id}`. Na loja, trocar o tipo recarrega `GET /vitrine/filtros?categoria=` e descarta a marca que não existe nele.
   - Testes: back 77/77 (`MarcaCategoriaTest` novo); front 106/106; build de produção limpo. Conferência visual (mock, 1366 e 375 px): edição de marca, produto novo e produto legado com marca sem vínculo.
8. ✅ (`771a30d`) `feat: listagem de fornecedores com filtros e ordenacao (V4)` — V4 (`ix_fornecedor_municipio`, `ix_fornecedor_nome_lower`) testada em banco descartável; `PATCH /fornecedores/{id}/reativar`; parâmetros inválidos de ordenação/situação → 400; tela conferida em 1366 e 375 px sem rolagem horizontal. Item g: `GET /fornecedores` com `q` (nome ou CNPJ parcial), `uf`, `municipio`, `situacao`, `sort` (lista branca), `dir`; `quantidadeProdutos`; tela com filtros na URL, ordenação com `aria-sort`, 10/20/50 por página, Inativar/Reativar.
9. ✅ (`bdd6d10`) `feat: tabela nutricional e gtin do produto (V5)` — conforme os cuidados pedidos em 09/12/2026, que substituem o plano original abaixo:
   - `produto.gtin` VARCHAR(14): só dígitos (8, 12, 13 ou 14), CHECK de formato no banco, dígito verificador no back (`Gtin`) e no front (`shared/gtin.ts`), único quando preenchido (`ux_produto_gtin ... WHERE gtin IS NOT NULL`). Null ou vazio remove.
   - `produto_nutricao` 1:1 (`produto_id` PK e FK, `ON DELETE CASCADE`), valores NUMERIC por porção com a unidade no nome (`porcao_g`, `valor_energetico_kcal`, `sodio_mg`...), `fonte` MANUAL | OPEN_FOOD_FACTS, `importado_em` (obrigatório só para OFF, CHECK no banco) e `atualizado_em`.
   - CHECKs: porção > 0, nutrientes >= 0, proteína <= porção. Sanidade (porção 15–60 g, proteína 50–95%, kcal ≈ 4P+4C+9G ±15%, açúcares <= carboidratos, saturadas + trans <= totais) só como **aviso** no formulário do admin (`produtos/nutricao.ts`).
   - Contrato: a tabela vai no próprio `ProdutoDTO.nutricao` (null/omitida preserva, como `idsFornecedores`); `DELETE /produtos/{id}/nutricao` (ADMIN) remove. Resposta admin com a tabela no detalhe, na criação e na edição (null nas listas).
   - Vitrine: `gtin` e `nutricao` (tabela + `proteinaPorDoseG`, `percentualProteina`, `dosesPorEmbalagem` e `fonte` para a atribuição ODbL) só em `/vitrine/produtos/{id}`; sem datas nem dados internos. Componente `loja/tabela-nutricional.ts`.
   - Diferenças do plano original: sem endpoint `GET /produtos/{id}/nutricao` separado, sem valores por 100 g e sem resumo nutricional no DTO das listas da vitrine (evita uma consulta por produto); podem entrar depois se necessário.
   - V5 testada em banco descartável (V1–V5; 8 violações recusadas pela constraint certa; dois GTIN nulos aceitos; cascade ao apagar produto). Dev: o Hibernate cria tabela e coluna, mas não o índice parcial nem o CHECK de formato do GTIN; a unicidade fica garantida pelo service.
   - Plano original — item d, parte 1: `InformacaoNutricional` 1:1, `gtin` único opcional; `GET /produtos/{id}/nutricao` público (só produto à venda), `PUT`/`DELETE` ADMIN; valores por 100 g, % de proteína e doses calculados; seção no formulário do admin com avisos de consistência (proteína > porção, kcal fora de 4P+4C+9G ±15%); tabela no padrão do rótulo na página do produto; resumo (`proteinaPorPorcaoG`, `porcaoGramas`) no DTO da vitrine.
9b. ✅ (`9dacb4e`) `feat: composicao e alergenicos do produto (V6)` — pedido em 10/12/2026, antes do passo 10, para os filtros da Fase 4.3. Não edita a V5.
   - `produto.zero_lactose`, `vegano`, `sem_acucar`: BOOLEAN anulável (NULL = não informado, diferente de FALSE); `ingredientes` VARCHAR(4000) (texto livre; VARCHAR para casar com o Hibernate em `validate`).
   - `produto_alergeno (produto_id, alergeno, tipo)`: PK (produto, alergeno), FK com `ON DELETE CASCADE`, CHECK da lista controlada (LEITE, SOJA, GLUTEN, OVO, AMENDOIM, CASTANHAS, PEIXE, CRUSTACEOS, LATEX; castanhas agrupa as oleaginosas) e do tipo (CONTEM, PODE_CONTER, como "contém" e "pode conter" do rótulo); índice por alergeno para o filtro "sem X".
   - Contrato: selos e ingredientes gravados como vierem (null limpa); `alergenos` null/omitido preserva, `[]` remove, lista substitui (repetido → 400). Admin: alergênicos só no detalhe/criação/edição (nas listas, null). Vitrine: selos também nas listas; ingredientes e alergênicos só no detalhe.
   - Tela: admin com três selos tri-estado, ingredientes e um campo por alergênico; loja com selos confirmados, frases no estilo do rótulo ("Alérgicos: contém leite. Pode conter soja.") e ingredientes, com aviso para conferir a embalagem.
   - V6 testada em banco descartável (V1–V6: repetido, fora da lista, tipo inválido e texto > 4000 recusados; selos NULL por padrão; cascade).
10. ✅ (`fa429de`) `feat: importacao do open food facts em pre-visualizacao` — só o back-end (pré-visualização); a tela do admin que consome o endpoint fica pendente. 96 testes da API verdes. Na API real, o OFF pode responder "produto encontrado" sem dados (tratado como 404) e muitos produtos só têm valores por 100 g (a porção fica em branco, com aviso). **Acréscimos de 10/12/2026** (substituem o que divergir no texto abaixo):
   - a importação também preenche **alergênicos** (`allergens_tags` → CONTEM, `traces_tags` → PODE_CONTER, só os da lista controlada), **ingredientes** e **selos** (`labels_tags`: vegano, sem lactose, sem açúcar) quando existirem; sempre só pré-visualização, com revisão do admin antes de salvar;
   - `User-Agent` identificado, como o Open Food Facts recomenda: `AuraFit-TP/1.0 (projeto academico; <e-mail de contato>)`, com o e-mail vindo de variável nova no `.env` (sem valor no `.env.example` e no `setup-vps.sh`); nunca registrar o e-mail em logs;
   - tempo limite curto, cache das consultas, limite de chamadas e mensagem amigável quando o serviço estiver indisponível.
   Texto original — `feat: importacao da tabela nutricional pelo open food facts` — item d, parte 2: `GET /nutricao/importar/{gtin}` ADMIN, só pré-visualização (não salva), tempo limite de 8 s, 404/503 com "preencha manualmente", `User-Agent` genérico sem dados pessoais, fake nos testes; atribuição ODbL na loja quando a fonte for OFF.

### 2c. Pedidos no admin
11. ✅ (`97892e3`) `feat: pedidos no admin com filtros, envio datado e detalhe (V7)` — V7 testada em banco descartável com pedidos existentes (enviado antigo fica sem data; pendente com data é recusado). Busca só com dígitos ou `#123` = número do pedido. Reabrir pedido continua fora (decisão 4). Conferido em 1366 e 375 px sem rolagem horizontal. Item c: `dataEnvio`; reenvio → 409; filtros `de`/`ate` (America/Sao_Paulo), `tipoEntrega`, `atrasados`, `sort`/`dir` com lista branca; tabela compacta com subtotal por item, frete e SKU, filtros na URL, 10/20/50, contadores (pendentes, atrasados, enviados hoje), diálogo acessível no lugar de `confirm()`, página `/admin/pedidos/:id`.
11b. ✅ (`baa5c87`) `feat: tela de importacao do open food facts no produto` — a API passou a devolver `por100g`; selos só viram "Sim"; campos sem dados (ingredientes, alergênicos, medida caseira) mantêm o atual; conferido em 1366 e 375 px. Pedido em 10/12/2026, ainda na Fase 2: no formulário do produto, campo GTIN + botão "Buscar no Open Food Facts"; pré-visualização lado a lado (valores atuais × importados), avisos de sanidade, alergênicos fora da lista destacados, botões "Aplicar ao formulário" e "Descartar"; nada é salvo até o admin salvar o produto. Sem porção no OFF, mas com valores por 100 g: pedir só a porção em gramas e calcular a tabela por porção a partir dos valores por 100 g. Mensagens amigáveis para 404, 429 e 503; atribuição ODbL.
11c. ✅ `fix: cep indisponivel responde 503 e mantem os dados do formulario` — pedido em 10/12/2026 e revisto pelo usuário no mesmo dia: **mantida a regra** (cidade e UF só do servidor; sem preenchimento manual, sem V8). ViaCEP com falha ou tempo esgotado → 503 em problem+json com "Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos." (antes, em prod, virava 500). Cache em memória de 24 h dos CEPs confirmados. Cadastro e "Minha conta" mantêm tudo o que foi digitado e oferecem "Tentar novamente"; ao enviar com o CEP não confirmado, a tela consulta de novo e, se confirmar, segue com o envio. Corrigido também: o cadastro criava a conta no Keycloak antes de validar o CEP (conta órfã em caso de erro). Segundo provedor (BrasilAPI) não entrou: exigiria mapear nome de cidade para código IBGE, fora do "só se for simples". Testes: `CepServiceTest` (servidor HTTP local: erro, tempo esgotado, conexão recusada, cache e expiração) e `ContaClienteResourceTest` (503 sem criar conta, nova tentativa → 201; "Minha conta" não altera nada).
12. ✅ (`39d028c`) `fix: limite por produto no pedido e refresh com limite de tentativas` — `POST /pedidos` aplica o limite de 10 por produto (`aurafit.loja.limite-por-item`, o mesmo da vitrine), somando linhas repetidas do mesmo produto, antes de travar o estoque (422). Nginx: zona própria para `/api/auth/refresh` (20/min por IP, folga de 20; login segue com 5/min); configuração conferida com `nginx -t`. No Angular, 429 no refresh não encerra a sessão (antes, qualquer falha na renovação levava ao login). Testes: `PedidoServiceTest` (11 unidades, 6+5 em linhas repetidas, 10 aceito; estoque intacto) e `auth.interceptor.spec.ts` (novo).
13. ✅ `docs: atualiza contratos da fase 2` — `KEYCLOAK.md` (reenvio → 409 com data de envio, limite por produto, limite do refresh) e `INTEGRACOES-LOJA.md` (CEP indisponível → 503 mantendo os dados, limite conferido no pedido, dados nutricionais já não estão fora do escopo); versiona este arquivo.

**Fora da Fase 2 (proposta):** exclusão de conta e exportação de dados (LGPD) e "manter conectado" vão para a Fase 5 ou para a lista de extras; recuperação de senha já está na Fase 2.5; vários endereços não entram (modelo `Cliente` intacto).

**Decisões do usuário (09/12/2026, plano aprovado):**
1. **Marca × categoria: exigir o vínculo antes** de cadastrar o produto. No formulário, se a marca não estiver vinculada à categoria, mostrar a mensagem com **link para a tela de vínculos** (edição da marca). O seed (4.1.5) cria os vínculos antes dos produtos.
2. **Importação do Open Food Facts: incluir.** Consulta feita **pelo back-end** (o CSP do front é `connect-src 'self'`), só pré-visualiza, aplica as **regras de sanidade do 4.1.3** (porção 15–60 g; proteína 50–95% da porção; kcal ≈ 4P+4C+9G ±15%) como avisos, e o admin revisa antes de salvar.
3. **Commit 12: incluir os dois.** Limite de 10 por produto também no `POST /pedidos`; limite de tentativas no `/auth/refresh` **mais folgado** que o do login (cada aba renova o token sozinha).
4. **Reabrir pedido enviado: fica para depois.**
5. LGPD (exclusão e exportação) e "manter conectado" vão para a **Fase 5**. Lá, excluir conta de cliente com pedidos deve **anonimizar** os dados, não apagar.
6. **Edição de produto com categoria ou marca inativada:** o seletor continua mostrando o vínculo atual, marcado como inativo (o campo nunca abre vazio); só vínculos **novos** ficam restritos a itens ativos (também validado no back).

**Ajuste de testes no fechamento:** `8a2956f` `test: limita workers do vitest para a suite completa ficar estavel`. A suíte completa do front falhava com timeouts aleatórios de 5 s (6 de 162, em arquivos diferentes, inclusive funções puras): o Vitest abria 12 workers com jsdom e a máquina entrava em swap. Com `maxWorkers: 3` em `front/vitest-base.config.ts` (`runnerConfig: true`), três rodadas seguidas passaram 162/162 em 6 a 10 s (antes, 67 s). O tempo limite não foi aumentado.

**Validação da Fase 2 (10/12/2026), concluída:**
- Suítes completas de uma vez: back 113/113 (`mvnw.cmd test`) e front 162/162 em três rodadas seguidas (inclui `cliente-formulario.spec`); `ng build --configuration production` sem erros. A stack da VPS ficou parada durante os testes (`docker compose stop`, volumes preservados).
- Backups antes da subida: `backups/20261210-153742` (bancos; dump com V1 e V2) e `backups/20261210-153747` (uploads).
- `docker compose up -d --build`: Flyway validou 7 migrations e aplicou V3 a V7 sobre a V2; Hibernate `validate` (perfil prod) subiu sem erro. 5 serviços healthy, só a porta 80 publicada.
- HTTP pelo Nginx: `/healthz` e `/api/q/health` 200; `/api/q/metrics` 404; `/api/vitrine/produtos` 200; CEP real 200; `/pedidos/resumo`, `/nutricao/importar` e `POST /pedidos` 401 sem login. Com o admin: resumo, filtros e ordenação de pedidos 200; `sort` fora da lista e data inválida 400; fornecedores ordenados 200; GTIN inválido 400.
- Produto temporário `TESTE-FASE2` (catálogo da VPS vazio) com tabela nutricional, alergênico e GTIN: 201; GTIN repetido recusado; upload de imagem 200 e leitura pública `image/png`; vitrine sem `estoque`, com tabela e `limiteCompra` 10. Limpeza: imagem apagada pela API; produto (a API só inativa) e categoria apagados pelo banco, só os ids criados, numa transação; catálogo voltou a 0.
- Limite do refresh: 45 chamadas seguidas → 22 × 401 e 23 × 429 problem+json com `Retry-After: 60`; o login continuou com a própria cota (zonas separadas).
- Restart da stack: todos healthy e login do admin ok.
- Contêineres temporários de teste removidos com os volumes (`docker rm -f -v aurafit-test-pg aurafit-test-s3`).
- Revisão de segurança (diff `8380fbd..HEAD`): endpoints novos com papel explícito (classe `@RolesAllowed("ADMIN")`; `/auth/me/*` com `CLIENTE` e dados pelo token; `GET /pedidos/{id}` devolve 404 para pedido de outro cliente); ordenações dinâmicas por lista branca; GTIN validado antes de montar a URL do Open Food Facts; sem `innerHTML`; logs sem dados pessoais (CEP e OFF registram só o motivo); `ContaClienteRequest` não aceita e-mail, situação ou papel; troca de senha confere a atual pelo Keycloak (conta no bloqueio por força bruta) e tem o limite do login no Nginx.
- Observação (anterior à fase): a consulta pública de CEP não tem limite por IP; o cache de 24 h reduz chamadas ao ViaCEP. Fica como sugestão para a Fase 3 ou 5.

## Entrega pós-fase (11/12/2026)

- Implementados: reembolso integral no ADMIN com chave idempotente, retorno de estoque/cupom e outbox; dashboard ADMIN; relatórios com CSV/PDF; aviso de cookies; sitemap, robots e JSON-LD; limite separado para consultas públicas de CEP; webhook MP com consulta autoritativa da order e tolerância de cinco minutos.
- O dashboard considera PAGO/ENVIADO como vendas e usa `pagamento.aprovado_em` quando existe; cancelados/expirados do mês usam `pedido.datahora`, pois não há timestamp de encerramento. O ranking por marca usa o vínculo atual do produto, pois o pedido não guarda snapshot da marca.
- Avaliações de compradores e os fluxos LGPD de exportação/exclusão ainda não foram implementados nesta entrega.
- Verificação final: suíte Angular 211/211; `npm run build` concluído; back 195/195 e `mvn package` concluídos com PostgreSQL/RustFS temporários e porta HTTP de teste 18081.
- O teste end-to-end na VPS local não foi executado nesta entrega. Não remover/recriar dados da stack ativa; a rota webhook também exige um túnel externo para receber eventos reais.

## Observações do ambiente

- Java 25 e Node 24 instalados; `front/node_modules` presente. Sem PostgreSQL local na porta 5432: os testes do back usam contêineres temporários (comandos da Fase 0, executados pelo PowerShell com `mvnw.cmd`, passando `-D%test.quarkus.datasource.jdbc.url=jdbc:postgresql://127.0.0.1:55432/topicos2db?currentSchema=aurafit_test` e as variáveis `DB_USERNAME`, `DB_PASSWORD`, `S3_ENDPOINT`, `S3_ACCESS_KEY` e `S3_SECRET_KEY`; gerar credenciais aleatórias e nunca exibi-las).
- Baseline da Fase 0: front com 60 testes e back com 42, todos passando.
- Stack da VPS: cerca de 0,9 GB de memória em uso; Docker com cerca de 3,6 GB.


## Avalia??es de compradores e LGPD (12/12/2026)

- Implementadas avalia??es verificadas por pedido ENVIADO, modera??o ADMIN, resumo p?blico em lote e exporta??o/exclus?o de dados de CLIENTE com anonimiza??o de snapshots, descarte do outbox pendente e desativa??o no Keycloak. Migrations novas: V15 e V16.
- Verifica??es finais: su?te Angular 213/213; su?te completa do back executada com PostgreSQL/RustFS tempor?rios isolados; `npm run build` e `mvn package -DskipTests` conclu?ram.
- VPS local: os servi?os foram encontrados healthy, mas a atualiza??o e o smoke test ficaram bloqueados porque `backup-db.sh` n?o conseguiu acessar o daemon Docker; migrations V15/V16 n?o foram aplicadas ? base ativa. Backup obrigat?rio antes da atualiza??o n?o foi produzido.
