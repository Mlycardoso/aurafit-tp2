# Backend AuraFit

Leia tambem `../AGENTS.md`. Estas instrucoes se aplicam a `back/`.

## Base e camadas
- O `pom.xml` define Java 25 e Quarkus 3.38.3, com Maven Wrapper, PostgreSQL, Hibernate ORM/Panache, Bean Validation, Flyway, OIDC, SmallRye Health, OpenAPI, JUnit e RestAssured.
- O pacote base e `br.unitins.tp2`.
- Resource: recebe HTTP, valida DTOs, aplica `@RolesAllowed`/`@PermitAll` e monta a resposta.
- Service: regras de negocio e operacoes transacionais; preserve interfaces e implementacoes existentes.
- Repository: consultas e persistencia com Panache.
- Model: entidades e relacionamentos.
- DTOs/mappers: contratos de entrada/saida e conversao, sem expor entidades indiscriminadamente.
- Integracoes externas ficam atras de services substituiveis nos testes: `KeycloakClient`, `CepService`, `ImagemStorage` (S3) e `OpenFoodFactsClient`.
- Use os mecanismos existentes de `ValidationException`, `UnprocessableException` e os exception mappers. Erros saem como `application/problem+json` (`Problem`), sem stack trace, token ou secret. Nao substitua esses contratos por strings ou respostas genericas.

## Autenticacao e autorizacao
- A API e um servico OIDC (`quarkus.oidc.application-type=service`): valida o bearer JWT do Keycloak e le as roles em `realm_access/roles`. O `principal` e o `sub` do token, ligado a `Usuario.keycloakId`.
- O `AuthService` intermedeia login, cadastro, refresh, logout e `me` pelo `KeycloakClient` (client confidencial `aurafit-api` com password grant e service account `aurafit-admin`). A API nao grava senhas.
- Recuperacao de senha (V9, `RecuperacaoSenhaService`): so conta de CLIENTE ativa (sem ADMIN); `POST /auth/recuperar-senha` responde sempre 202 e manda no maximo 3 links por conta por hora; token aleatorio de 32 bytes, uso unico, 30 min, so o SHA-256 no banco, link com o token no fragmento (`/redefinir-senha#token=`). `POST /auth/redefinir-senha` troca a senha pelo `KeycloakClient.setPassword`, encerra as sessoes (`logoutSessions`) e grava o e-mail SENHA_ALTERADA; token usado, vencido ou substituido = 400 no campo `token`. Pedidos com mais de 7 dias sao apagados. Nginx: zona `aurafit_auth` nos dois.
- Keycloak: o realm exige o primeiro nome e deixa o sobrenome opcional (`deploy/keycloak/user-profile.json`, aplicado pelo `keycloak-init`); `createUser` e `updateUser` dividem o nome completo em primeiro nome e resto. Sem isso o Keycloak marca a conta como incompleta e o login logo apos o cadastro falha (o fake dos testes nao reproduz isso).
- As roles `ADMIN` e `CLIENTE` tem o Keycloak como fonte de verdade; `Usuario.perfis` e uma projecao local sincronizada no CRUD de usuarios e no login.
- Permissoes atuais (confirme nos resources antes de alterar):
  - publico: `/vitrine/*` (DTO `VitrineDTOs.ProdutoVitrine`, sem estoque exato nem fornecedores), leitura de `/categorias` e `/marcas` (exceto `/opcoes`), `GET /produtos/{id}/imagem`, `GET /pedidos/opcoes-entrega`, cotacao de frete (`POST /vitrine/frete`, `GET /vitrine/produtos/{id}/frete`), consultas de CEP e `/auth/login|registro|refresh|recuperar-senha|redefinir-senha`;
  - ADMIN ou CLIENTE: `/auth/logout`, `/auth/me`, `GET /pedidos/{id}` e `GET /pedidos/{id}/pagamento` (o CLIENTE so ve os proprios pedidos; pedido de outro cliente responde 404);
  - CLIENTE: `POST /pedidos`, `POST /pedidos/{id}/pagamentos`, `POST /pedidos/{id}/pagamento/verificar`, `POST /pedidos/{id}/cancelar`, `POST /vitrine/cupons/validar` (zona `aurafit_cupom` do Nginx), `GET /pedidos/meus`, `GET`/`PUT /auth/me/cliente` e `POST /auth/me/senha` (confere a senha atual, avisa por e-mail e encerra as outras sessoes, mantendo a atual pelo claim `sid`);
  - ADMIN: leitura e escrita de `/produtos` (lista com `situacao=ativos|inativos|todos`), `/categorias/opcoes`, `/marcas/opcoes`, escrita de catalogo, imagens, `/fornecedores`, `/clientes`, `/usuarios`, `GET /pedidos`, `GET /pedidos/resumo`, `PATCH /pedidos/{id}/enviar`, `POST /pedidos/{id}/pagamento/aprovar-boleto` (so no simulado), `/fretes` (tabela e frete gratis), `/cupons` e `GET /nutricao/importar/{gtin}`.
- A loja nunca usa `/produtos`: qualquer dado novo para a vitrine entra no DTO publico, sem expor estoque exato, fornecedores ou dados administrativos.
- Regra unica de produto a venda: `Produto.estaAVenda()` (produto, categoria e marca ativos; marca opcional) e, em JPQL, `ProdutoRepository.ORIGEM_A_VENDA` + `CONDICAO_A_VENDA` (com `left join` da marca). Mantenha as duas iguais.
- Paginacao: `page` com `@Min(0)` e `pageSize` com `@Min(1) @Max(100)`, usando as mensagens de `resource/Paginacao`.
- Todo endpoint novo ou alterado precisa de anotacao explicita de acesso. Revise autorizacao por perfil, IDOR (acesso a registro de outro usuario por ID) e dados expostos no DTO de resposta.

## Regras e contratos
- Valide dados no servidor, mesmo que o Angular ja valide. Use restricoes dos DTOs, com mensagens em portugues, e regras de negocio no service.
- Preserve codigos HTTP existentes: alguns cadastros retornam 200, outros 201; nao uniformize sem revisar consumidores e testes.
- Preserve filtros e `PageResponse`: `items`, `page`, `pageSize`, `totalItems`, `totalPages`, com paginas iniciadas em zero. Nem todos os endpoints retornam esse envelope; marcas/categorias tambem possuem consultas em lista.
- Confirme IDs relacionados, rejeite duplicacoes e proteja registros vinculados contra exclusao.
- Produto tem categoria obrigatoria, marca opcional e varios fornecedores via tabela de associacao. Nao invente vinculos para registros antigos.
- Em produto: `idsFornecedores` omitido/null preserva vinculos na edicao; `[]` remove todos; lista preenchida substitui apos validacao de IDs e duplicidade.
- `idMarca` null remove a marca. Nao confunda essa semantica com a da lista de fornecedores.
- SKU e unico e normalizado para maiusculas; e gerado quando necessario. Preserve validacoes de sabor, preco, estoque e peso em gramas.
- `gtin` e opcional (null ou vazio remove), so digitos (8, 12, 13 ou 14), com digito verificador conferido por `service/Gtin` e unico quando preenchido (indice parcial na V5).
- Tabela nutricional (`ProdutoNutricao`, 1:1, chave = id do produto, V5): vai em `ProdutoDTO.nutricao`; null/omitida preserva, `DELETE /produtos/{id}/nutricao` remove. O banco so recusa porcao <= 0, valores negativos e proteina > porcao; regras de sanidade (proteina 50-95%, kcal ~ 4P+4C+9G) sao avisos do admin, nao bloqueio. `importadoEm` e obrigatorio para `OPEN_FOOD_FACTS`. A vitrine expoe a tabela e os calculos so no detalhe, sem datas internas.
- Composicao (V6): `zeroLactose`, `vegano`, `semAcucar` sao Boolean com null = nao informado (gravados como vierem); `ingredientes` ate 4000 caracteres; `alergenos` (lista controlada `Alergeno` com `TipoAlergeno` CONTEM/PODE_CONTER, colecao lazy `produto_alergeno`) segue a semantica de `idsFornecedores` e so e lida no detalhe, na criacao e na edicao.
- Importacao do Open Food Facts (`GET /nutricao/importar/{gtin}`, ADMIN): apenas pre-visualizacao (`ImportacaoOpenFoodFactsDTO`) com tabela, `por100g` (valores por 100 g, sodio em mg; sem a porcao, a tela calcula a tabela com a porcao informada pelo admin), ingredientes, alergenicos, selos e avisos; nada e gravado, o admin revisa e salva pelo `ProdutoDTO` com fonte `OPEN_FOOD_FACTS`. `OpenFoodFactsClient` usa User-Agent `AuraFit-TP/1.0 (projeto academico; <OPENFOODFACTS_CONTATO>)` (o e-mail vem do `.env` e nunca vai para logs), timeout curto, sem redirect e limite de 2 MB; o service mantem cache em memoria (60 min achados, 10 min nao achados) e limite de chamadas por minuto (`aurafit.openfoodfacts.*`). Falhas viram `ServicoExternoException` (404 nao encontrado, 429 limite com `Retry-After`, 503 indisponivel), em problem+json com mensagem amigavel.
- `PATCH /produtos/{id}/inativar` e o DELETE legado inativam, sem apagar fisicamente. Preserve estoque, relacionamentos e reativacao por edicao. Fornecedor segue a mesma regra (`PATCH /fornecedores/{id}/inativar` e DELETE legado). Cliente com pedidos nao pode ser excluido (400 orientando inativar).
- Nao acrescente cascade de exclusao que apague marcas, categorias ou fornecedores ao alterar produtos.
- Delimite transacoes para escritas atomicas. Garanta que colecoes lazy estejam acessiveis durante o mapeamento da resposta; o update de ProdutoResource tem transacao abrangendo a conversao.
- Nao resolva problemas de lazy loading tornando todos os relacionamentos eager. Teste respostas apos criar, editar e consultar.
- Restrinja DTOs ao necessario; nunca retorne senha/hash.

## Pedidos e estoque
- `PedidoService.create` usa o cliente vinculado ao usuario autenticado, exige cliente ativo e produto a venda (`estaAVenda()`), valida o estoque com `LockModeType.PESSIMISTIC_WRITE` e baixa a quantidade na mesma transacao. Estoque insuficiente ou produto indisponivel responde 422. Antes de travar qualquer produto, o pedido aplica o mesmo limite da vitrine (`aurafit.loja.limite-por-item`, 10) somando linhas repetidas do mesmo produto; acima disso, 422.
- O pedido guarda snapshots de nome do cliente, endereco, nome do produto, SKU e preco unitario. Nao recalcule nem altere pedidos antigos a partir do cadastro atual.
- Frete e prazo vem da tabela do back-end (V11, `FreteService`): faixa por UF (ou nacional, `uf` nulo) + faixa de peso + tipo de entrega; a faixa da UF vence a nacional; sobreposicao de faixas ativas da mesma UF e tipo = 409. O pedido usa a UF do endereco do cliente e o peso total (`pesoTotalGramas`) e grava frete e prazo como snapshot. Frete gratis (`frete_config`, linha unica; nulo = desligado) vale para um tipo e compara o subtotal ja com desconto. Prazo em dias uteis (sabado e domingo nao contam, feriados nao). Produto sem peso nao e vendido (`Produto.temPeso()`; vitrine `vendavel=false`, carrinho e pedido 422). `GET /pedidos/opcoes-entrega` mostra so as faixas nacionais; a cotacao por CEP e `POST /vitrine/frete` e `GET /vitrine/produtos/{id}/frete` (publicos, so devolvem cidade e UF, limitados por IP na zona `aurafit_cep` do Nginx). Administracao em `/fretes` e `/fretes/config` (ADMIN). No dev, `FreteDevSeed` cria as faixas nacionais se a tabela estiver vazia; no test, o `import.sql`. A mensagem de estoque insuficiente nao revela a quantidade.
- Cupons (V12, `CupomService`): cadastro em `/cupons` (ADMIN); codigo em maiusculas `[A-Z0-9_-]{3,40}`, unico; PERCENTUAL abaixo de 100% ou VALOR_FIXO com compra minima maior que o desconto (o banco tambem recusa); validade por dias inclusivos em America/Sao_Paulo; limites total e por cliente contam usos RESERVADO + CONFIRMADO (`cupom_uso`, um por pedido; LIBERADO nao conta). Desconto so sobre os produtos, arredondado ao centavo. Cupom usado nao muda de codigo nem e excluido (409; inativar). Inexistente e inativo dao a mesma mensagem ("Cupom invalido.").
- Status: desde a Fase 2.6 o pedido nasce `AGUARDANDO_PAGAMENTO` (`PENDENTE` so nos anteriores); so `PAGO` ou `PENDENTE` (`StatusPedido.A_ENVIAR`) podem ir a `ENVIADO`. `PATCH /pedidos/{id}/enviar` trava o pedido, grava `dataEnvio` e, se ja estiver enviado ou nao estiver pago, responde 409 (`ConflitoException`, problem+json). Pedidos enviados antes da V7 ficam com `dataEnvio` null. O banco recusa pendente com `dataenvio`. Reabrir pedido enviado ainda nao existe.
- Lista do admin (`GET /pedidos`): `status`, `nome` (cliente; so digitos ou `#123` = numero do pedido), `de`/`ate` (AAAA-MM-DD, dias do fuso America/Sao_Paulo sobre `dataHora`; invalida ou `de` > `ate` -> 400), `tipoEntrega`, `atrasados=true` (PAGO ou PENDENTE com prazo antes de hoje em Sao Paulo), `sort` em lista branca (`dataHora|prazoEntrega|total|nomeCliente`) e `dir`. `GET /pedidos/resumo` (ADMIN) devolve a enviar (PAGO + PENDENTE), atrasados e enviados hoje. Os itens sao carregados em lote (`@BatchSize`).
- **Pagamento:** O pagamento usa o Mercado Pago em modo teste (sandbox), pelo Checkout Transparente/API Orders. Dados de cartão nunca passam pelo back-end nem são armazenados: só o token do Mercado Pago, a bandeira e os 4 últimos dígitos. Credenciais só no .env. O valor cobrado é sempre calculado pelo back-end. Nunca registre em log, banco ou resposta o numero do cartao, o CVV ou o token completo. Chamadas a API Orders usam `X-Idempotency-Key`; o webhook valida `x-signature`. O `GatewaySimulado` (escolhido por `PAGAMENTO_GATEWAY` no `.env`) existe para demonstracao e para os testes automaticos; quando ele estiver ativo, a interface mostra o selo "modo demonstracao". Nenhum status de pagamento pode ser mostrado sem vir do gateway configurado. Estado atual (commit 5 da Fase 2.6): fluxo do pedido e pagamento no back-end com o `GatewaySimulado` (`PagamentoService`); o `MercadoPagoGateway`, o webhook e a tela de pagamento ainda nao existem, e a interface continua informando que nenhuma cobranca e feita.
- Fluxo do pagamento (`PagamentoService`, Fase 2.6):
  - criacao: `POST /pedidos` (com `cupom` opcional) trava produtos e depois o cupom, baixa o estoque, grava `reservaExpiraEm` (`PAGAMENTO_RESERVA_MINUTOS`) e um `cupom_uso` RESERVADO. Frete gratis compara o subtotal com desconto;
  - `POST /pedidos/{id}/pagamentos` (PIX, BOLETO com CPF valido ou CARTAO ja tokenizado, ate `PAGAMENTO_MAX_PARCELAS`): transacao 1 trava o pedido, confere status, reserva, tentativa ativa (`uk_pagamento_um_ativo`) e `max-tentativas` (3), grava o `Pagamento` PROCESSANDO com a chave de idempotencia e estende a reserva (Pix: 30 min; boleto: vencimento + `boleto-compensacao-dias`). O gateway e chamado FORA da transacao; a transacao 2 aplica o resultado. Excecao do gateway = resposta desconhecida: fica PROCESSANDO e o job repete com a mesma chave. Recusa definitiva tem de vir como RECUSADO, nunca como excecao;
  - quem altera pedido e pagamento trava primeiro o pedido. APROVADO: pedido PAGO e cupom CONFIRMADO. RECUSADO na ultima tentativa: pedido RECUSADO. EXPIRADO (job) ou CANCELADO (`POST /pedidos/{id}/cancelar`, cliente): cancela no gateway, devolve estoque e libera o cupom; se o gateway responder que ja foi aprovado, vale a aprovacao. Aprovacao com pedido ja encerrado so gera log de aviso (reembolso pelo admin, commit 9);
  - jobs em `PagamentoJobs` (desligados nos testes): `verificar-a-cada` (30 s) consulta PENDENTE parado ha 1 min e repete PROCESSANDO parado ha 30 s; `expirar-a-cada` (1 min) expira pela reserva. `POST .../pagamento/verificar` consulta no maximo a cada 5 s;
  - o CPF do boleto vai so ao gateway: nao e gravado, nao vai para log, outbox ou resposta (teste em `PagamentoServiceTest`). O token do cartao tambem nao e gravado. Logs so com ids e status.

## E-mails (Fase 2.5)
- Outbox (V8, `email_outbox`): `EmailOutboxService.registrar` grava o evento na transacao de quem chama (`MANDATORY`); se a operacao falhar, o e-mail nao existe. Hoje: BOAS_VINDAS no cadastro, PEDIDO_ENVIADO ao marcar como enviado, RECUPERAR_SENHA no pedido de recuperacao e SENHA_ALTERADA na redefinicao e na troca em "Minha conta". Na troca e na redefinicao, grave no banco (outbox, link usado) e faca `flush` ANTES do `setPassword`: se o Keycloak falhar, o rollback desfaz o aviso; se o banco falhar, a senha nao muda. Desde a Fase 2.6 a criacao do pedido nao manda e-mail (PEDIDO_CONFIRMADO ficou para os eventos antigos); o `PagamentoService` grava PEDIDO_AGUARDANDO_PAGAMENTO (Pix ou boleto gerado), PAGAMENTO_APROVADO, PAGAMENTO_RECUSADO e PEDIDO_CANCELADO (EXPIRADO ou CANCELADO). O resumo leva `desconto` e `cupom` quando houver.
- `EmailOutboxPublicador` (job a cada 5 s, `FOR UPDATE SKIP LOCKED`) publica no exchange `aurafit.emails` pelo `EmailBroker` e so marca `enviado_em` depois do ack do broker (publisher confirms); falha = nova tentativa com espera de 5 s a 15 min, e o lote para na primeira falha. Enviados com mais de 7 dias sao apagados. Canal `emails` com `lazy-client` e health desligado: a API sobe e vende com o RabbitMQ fora. A topologia (fila, DLX e DLQ) e do RabbitMQ (`deploy/rabbitmq`), nao da API. Nos testes: conector `smallrye-in-memory` e scheduler desligado. O `EmailBroker` envia numa thread propria, sem contexto do Vert.x (enviar e esperar o ack na thread do job travava a publicacao ate o tempo limite). Entrega e **pelo menos uma vez**: com o broker fora, o conector guarda o envio e o transmite ao reconectar, alem da nova tentativa do outbox; o `notificacoes` descarta duplicatas pelo `eventoId` (`message_id`).
- Na VPS, a API entra no RabbitMQ com usuario proprio (`RABBITMQ_API_USER`, padrao `aurafit-api`), que so pode publicar no exchange `aurafit.emails` (configure `^$`, write `^aurafit\.emails$`, read `^$`). Nao declare filas/exchanges nem consuma pela API: o broker recusa. Os usuarios sao criados a cada boot por `deploy/rabbitmq/iniciar.sh`; no modo dev a API usa o administrador do RabbitMQ local.
- O payload e o envelope versionado de `EmailEventos` (contrato com o servico `notificacoes`): sem senha, CPF, telefone ou endereco completo (so cidade e UF). Links usam `aurafit.public-url`.

## Enderecos e documentos
- Clientes e fornecedores usam CepService; no salvamento o servidor confirma o CEP e reutiliza municipio pelo codigo IBGE e estado pela UF.
- Nao confie em municipio/estado enviados pelo navegador nem crie duplicatas a cada endereco.
- Preserve erros de CEP inexistente e indisponibilidade externa; nao grave endereco parcialmente confirmado.
- ViaCEP fora do ar, com erro ou tempo esgotado (`aurafit.cep.timeout-segundos`): `CepService` lanca `ServicoExternoException` -> 503 em problem+json com `CepService.INDISPONIVEL` ("Nao foi possivel confirmar o CEP agora. Seus dados foram mantidos; ..."). Nada e gravado; o cadastro (`/auth/registro`) confirma o CEP antes de criar a conta no Keycloak, para nao deixar conta orfa. CEPs confirmados ficam em cache em memoria (`aurafit.cep.cache-horas`, 24 h) e continuam funcionando com o ViaCEP fora. Municipio e estado seguem vindo so do servidor: nao ha preenchimento manual nem segundo provedor. Nos testes, `CepServiceFake.FORA_DO_AR` (99999000) simula a queda.
- CPF/CNPJ atualmente possuem verificacoes de formato e regras de duplicidade; nao apresente isso como verificacao de digitos ou consulta a Receita Federal.
- CNPJ aceita formato alfanumerico conforme o DTO atual. Nao restrinja novamente a apenas numeros sem requisito e analise.

## Banco e migrations
- Perfil `prod` (VPS): o schema vem do Flyway (`migrate-at-start`, `validate-on-migrate`) e o Hibernate roda em `validate`. Entidade e migration precisam coincidir exatamente, ou a API nao sobe.
- Perfis `dev` e `test` continuam com o Hibernate gerando o schema (`update` e `drop-and-create`). Por isso, testes verdes nao provam que a migration esta correta: suba a VPS local e confira `docker compose logs api | grep -i flyway`.
- Carga de dados que uma migration faz (como o `INSERT ... SELECT` da V3) nao acontece no dev, onde o Hibernate cria as tabelas vazias. Quando ela for necessaria no dev, repita-a de forma idempotente num observer de `StartupEvent` com `@IfBuildProfile("dev")`, como `MarcaCategoriaDevSeed` (vinculos marca/categoria a partir dos produtos, `ON CONFLICT DO NOTHING`). Nunca para prod ou test.
- Toda mudanca de schema e uma NOVA migration `V<n>__descricao.sql` em `src/main/resources/db/migration`. Nunca edite migrations ja aplicadas (a `V1__schema_inicial.sql` em especial): o Flyway valida os checksums.
- Em cada migration, avalie locks em tabelas grandes, tratamento de dados existentes (duplicatas, nulos), ordem das constraints e como reverter. Faca backup (`deploy/scripts/backup-db.sh`) antes de aplicar na VPS.
- Nunca coloque dados de demonstracao em migration; use `deploy/scripts/seed-demo.sh`.
- `UsuarioSchemaMigration` corrige, na inicializacao e de forma idempotente, a constraint de perfis de bancos antigos; preserve esse comportamento.

## Execucao e seguranca dos testes
Execute a partir de `back/`, com JDK 25 e PostgreSQL disponiveis:

```powershell
.\mvnw.cmd quarkus:dev
.\mvnw.cmd test '-Dquarkus.http.test-port=8082'
```

- Em ambientes Unix, use `./mvnw`. O Wrapper dispensa Maven global.
- API local: `http://localhost:8080`; Swagger: `http://localhost:8080/q/swagger-ui/` (somente dev; no perfil prod o Nginx bloqueia `/api/q/`, exceto health).
- A porta 8082 evita conflito com o exemplo do professor em 8081. Confira portas ocupadas antes de iniciar.
- Confira `application.properties`, overrides e variaveis de ambiente ANTES dos testes.
- Desenvolvimento usa `topicos2db`, geracao `update` e `sql-load-script=no-file`.
- O perfil test usa esquema `aurafit_test`, JDBC com `currentSchema=aurafit_test`, `drop-and-create` e `import.sql`, alem de S3 em `localhost:9000` com bucket proprio. Esses testes recriam tabelas do esquema de testes.
- Nunca remova o isolamento ou aponte testes para tabelas de desenvolvimento/producao, nem para o banco da VPS. Se o destino nao estiver claro, pare e esclareca antes de executar.
- Dev Services esta desabilitado; nao suponha que o banco sera iniciado automaticamente. Contêineres temporarios para testes devem ficar em `127.0.0.1`, com limite de memoria, e ser removidos ao final.
- No perfil test o OIDC fica desligado; use `@TestSecurity` e o `KeycloakClientFake` para simular usuarios e roles.
- Ha credenciais locais no arquivo de configuracao. Nao replique valores em documentacao/logs nem use essa configuracao para publicacao.
- `CepServiceFake` substitui o servico externo nos testes; sucesso desses testes nao comprova disponibilidade real do ViaCEP.
- `OpenFoodFactsClientFake` substitui a API do Open Food Facts nos testes; os testes nunca chamam a API real.
- Cubra cadastro, edicao, consulta, filtros, paginacao, dados invalidos, vinculos, omissao/lista vazia, exclusao protegida, inativacao e autorizacao (401/403/404 por perfil) conforme o escopo.
- Limpe apenas registros ficticios criados pelo teste no esquema isolado. Produtos inativos ainda existem: considere isso na limpeza e em restricoes relacionais.
- Nao execute suites ou comandos destrutivos apenas para conferir documentacao. Relate quando testes nao forem executados.
