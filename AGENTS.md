# Instrucoes para agentes - AuraFit

## Escopo e leitura
- A AuraFit e uma loja especializada exclusivamente em whey protein.
- Este repositorio contem tres aplicacoes independentes: Angular em `front/` e API Quarkus em `back/`, comunicando-se por HTTP, e o servico de e-mails `notificacoes/` (Quarkus), que recebe eventos da API pela fila do RabbitMQ. A pasta `deploy/` e o `docker-compose.yml` montam a VPS local.
- Leia este arquivo e o `AGENTS.md` da pasta afetada antes de editar. As instrucoes locais complementam as gerais e prevalecem em detalhes do seu escopo, sem substituir instrucoes superiores.
- Examine o codigo, configuracoes e testes atuais; nao use conversas antigas, README ou documentos de `docs/` como unica fonte de verdade.

## Estado atual (confirme no codigo antes de alterar)
- Autenticacao pelo Keycloak, intermediada pela API: o Angular so chama `/auth/login`, `/auth/registro`, `/auth/refresh`, `/auth/logout` e `/auth/me`; o navegador nunca fala com o Keycloak e a API nao guarda senhas.
- Perfis `ADMIN` e `CLIENTE` (roles do realm `aurafit`). A API aplica `@RolesAllowed`/`@PermitAll` em cada resource; os guards do Angular so melhoram a navegacao e nao substituem a verificacao no back-end.
- Pedidos: o CLIENTE cria pedido com entrega NORMAL ou RAPIDA (e cupom opcional); o estoque e validado e reservado na mesma transacao, com lock pessimista; o pedido nasce AGUARDANDO_PAGAMENTO e expira (estoque e cupom devolvidos) se nao for pago no prazo. O pedido guarda snapshots de cliente, endereco, nome, SKU e preco. O ADMIN lista pedidos e marca como ENVIADO so os pagos.
- Imagens de produto em armazenamento S3 compativel (RustFS na VPS local).
- VPS local: `docker-compose.yml` com Nginx (unico servico publicado), API em perfil `prod`, PostgreSQL 18 (bancos da loja, do Keycloak e do `notificacoes`), Keycloak, RustFS, RabbitMQ, `notificacoes`, Mailpit (SMTP de teste) e as tarefas `keycloak-init` e `db-init`. Guia em `docs/DEPLOY_VPS_LOCAL.md`.
- O Angular obtem a URL da API de `front/src/environments/`: `http://localhost:8080` em desenvolvimento e `/api` no build de producao, atras do Nginx.

## Mapa
- `front/src/app/admin/`: layout, rotas e tela de pedidos da administracao.
- `front/src/app/auth/`: login, cadastro, guards, interceptor e sessao.
- `front/src/app/loja/`: vitrine, produto, carrinho, favoritos, checkout e "Meus pedidos".
- `front/src/app/pedidos/`: service e models de pedidos.
- Pastas de produtos, categorias, marcas, clientes, usuarios e fornecedores: funcionalidades administrativas.
- `front/src/app/shared/`: recursos compartilhados, incluindo erros, paginacao e mascaras.
- `front/public/`: logo, imagens e icones.
- `back/src/main/java/br/unitins/tp2/`: resources, services, repositories, models, DTOs, mappers e integracoes (Keycloak, CEP, S3).
- `back/src/main/resources/`: configuracao; `db/migration/` contem as migrations Flyway do perfil `prod`.
- `back/src/test/`: testes da API e substitutos (`CepServiceFake`, `KeycloakClientFake`).
- `notificacoes/`: servico Quarkus de e-mails (fila `aurafit.emails` -> SMTP), com templates, idempotencia e DLQ; instrucoes em `notificacoes/AGENTS.md`.
- `keycloak/aurafit-realm.json`: realm importado na primeira subida do Keycloak.
- `deploy/`: Nginx, inicializacao do Postgres e do Keycloak, e scripts da VPS (setup, backup, restauracao, troca de senha do admin).
- `docs/`: guia da VPS, avaliacao do site, kit de SEO e analise de concorrencia.
- `INTEGRACOES-LOJA.md` e `KEYCLOAK.md`: limites da loja e detalhes de autenticacao; confirme seu conteudo no codigo.

## Forma de trabalhar
- Verifique `git status` e leia os arquivos afetados antes de editar. Preserve alteracoes do usuario, inclusive em arquivos da mesma tarefa.
- Siga os padroes existentes e limite o escopo ao pedido. Nao reorganize todo o projeto nem introduza frameworks, camadas ou dependencias sem necessidade concreta.
- Preserve funcionalidades administrativas, identidade visual e compatibilidade das rotas.
- Em mudancas de contrato, confira DTOs, respostas, services Angular, models, formularios e testes das duas aplicacoes.
- Nao altere autenticacao, perfis e permissoes, regras de pedido ou movimentacao de estoque sem solicitacao explicita.
- **Pagamento:** O pagamento usa o Mercado Pago em modo teste (sandbox), pelo Checkout Transparente/API Orders. Dados de cartão nunca passam pelo back-end nem são armazenados: só o token do Mercado Pago, a bandeira e os 4 últimos dígitos. Credenciais só no .env. O valor cobrado é sempre calculado pelo back-end. O `GatewaySimulado` (escolhido por `PAGAMENTO_GATEWAY` no `.env`) existe para demonstracao e para os testes automaticos; quando ele estiver ativo, a interface mostra o selo "modo demonstracao". Nenhum status de pagamento pode ser mostrado sem vir do gateway configurado. Estado atual (commit 7 da Fase 2.6): o checkout cota o frete pelo CEP do cliente, aplica cupom e, depois de criar o pedido, mostra o componente `app-pagamento-pedido` (Pix com QR e verificacao, cartao pelo Card Payment Brick ou cartoes de teste no modo demonstracao, boleto); "Meus pedidos" mostra o mesmo componente enquanto o pedido aguarda pagamento.
- Nao invente dados comerciais, marcas, fornecedores, integracoes, avaliacoes (so de compradores reais, Fase 4), descontos (so cupons cadastrados pelo admin, Fase 2.6), resultados de testes ou funcionalidades concluidas.
- Use dados ficticios nos testes e demonstracoes. Nao exponha dados pessoais, senhas, hashes, tokens ou chaves em respostas, logs ou commits.
- Nunca apague ou recrie dados reais para testar. Confira perfil, URL e esquema do banco antes de comandos de teste ou migracao.
- A VPS local simula producao, mas nao esta pronta para dados reais na internet: falta HTTPS e o checklist de nuvem de `docs/DEPLOY_VPS_LOCAL.md`.

## Banco, segredos e Docker
- Toda mudanca de schema e uma NOVA migration Flyway (`V2__...`, `V3__...`) em `back/src/main/resources/db/migration`. Nunca edite migrations ja aplicadas, em especial a `V1__schema_inicial.sql`. Detalhes em `back/AGENTS.md`.
- Dados de demonstracao nunca entram em migration: use um script separado em `deploy/scripts/` (por exemplo, `seed-demo.sh`), executado somente quando solicitado.
- Segredos ficam apenas no `.env` (raiz) ou `back/.env` (modo dev), ambos ignorados pelo Git. Toda variavel nova tambem vai, sem valor, para o `.env.example` e para o `deploy/scripts/setup-vps.sh`. Nunca mostre o conteudo do `.env`.
- No `docker-compose.yml`, somente o Nginx publica porta. Servicos novos entram na rede `interna`; ferramentas com tela web ficam em um compose opcional de desenvolvimento, com porta apenas em `127.0.0.1`.
- O modo de desenvolvimento (`ng serve` na 4200 e `quarkus dev` na 8080) deve continuar funcionando.

## Git e entrega
- Quando solicitado ou autorizado, faca commits pequenos em portugues, com Conventional Commits, por exemplo `feat: vincula fornecedores aos produtos`.
- Preserve a identidade Git configurada; nao invente autoria, coautoria ou credite alteracoes a outra pessoa.
- Nao faca push nem merge sem solicitacao. Nao use reset destrutivo, force push ou descarte de alteracoes sem autorizacao especifica.
- Conclua mudancas de codigo com testes proporcionais ao risco e build quando pertinente. Alteracoes somente documentais exigem conferir caminhos, comandos e diff, nao recriar o banco.
- Informe o que mudou, o que foi realmente verificado, falhas, bloqueios e pendencias. Relatorios antigos de testes nao comprovam a revisao atual.

## Estado e limites a preservar
- Ha codigo e testes para produto-categoria, produto-marca e produto-fornecedores; os detalhes contratuais estao em `back/AGENTS.md`.
- Produtos possuem SKU, sabor e peso em gramas; inativacao preserva dados e vinculos. Nao reintroduza exclusao fisica como comportamento comum.
- Pedidos preservam o historico por snapshot; nao recalcule pedidos antigos a partir do cadastro atual.
- Carrinho e favoritos ficam no navegador e nao sao sincronizados com a conta.
- Frete e prazo vem de uma tabela do back-end por UF e faixa de peso (NORMAL e RAPIDA, com frete gratis configuravel, V11); nao existe cotacao de transportadora. Produto sem peso nao e vendido.
- Antes de declarar um fluxo pronto, examine seus testes e valide a alteracao; existencia de arquivos ou dependencias nao basta.

- Avaliacoes de compradores: somente pedido ENVIADO do produto permite uma avaliacao unica, pendente de moderacao; apenas aprovadas aparecem publicamente com primeiro nome.
- LGPD: CLIENTE exporta JSON em Minha conta; exclusao autenticada anonimiza cadastro e snapshots de entrega e mantem pedidos/itens. Bloqueia pedidos aguardando pagamento ou envio, descarta outbox pendente e desativa Keycloak.
