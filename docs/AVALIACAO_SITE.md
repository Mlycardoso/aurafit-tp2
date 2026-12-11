# AuraFit: avaliação do site e plano de melhorias

Data da avaliação: 08/12/2026. Base: branch `main` (commit `d386c62`), com a VPS local do Docker Compose rodando e todos os serviços `healthy`.

**Como foi feita a avaliação**

- Leitura do código de `front/` e `back/`, da migration `V1__schema_inicial.sql`, da configuração do Nginx, do `docker-compose.yml` e do realm do Keycloak.
- Testes ao vivo com `curl` em `http://localhost` e `http://localhost/api`, sem token e sem alterar dados.
- Consultas reais às APIs Open Food Facts e USDA FoodData Central.
- Visita às páginas das lojas Growth, Max Titanium, Integralmedica e Dux.

**Limites:** não usei navegador, então não conferi visualmente as telas nem a responsividade. Não fiz login como administrador ou cliente. Não rodei as suítes de testes. A base da VPS tem só 1 produto e 1 categoria de teste, e nenhuma marca.

---

## 1. Resumo executivo

**Estado atual.** A AuraFit já é um e-commerce funcional de ponta a ponta:

- vitrine com busca, filtros, ordenação e paginação;
- página de produto, carrinho e favoritos locais;
- cadastro e login com Keycloak;
- checkout com dois tipos de entrega, criação de pedido com baixa de estoque e trava pessimista;
- "Meus pedidos" para o cliente;
- administração de produtos, marcas, categorias, fornecedores, clientes, usuários e pedidos (com "marcar como enviado").

A infraestrutura de produção é acima da média para um trabalho acadêmico: Nginx como único serviço exposto, CSP, Flyway, health check, backups e rede interna.

**Principais fragilidades**

1. **Produtos inativos são filtrados só no navegador.** A API pública devolve todos os produtos, inclusive inativos, com estoque e fornecedores. A loja baixa o catálogo inteiro e filtra no cliente. Categoria ou marca inativa não esconde nada. Na criação do pedido, o back-end verifica só `produto.ativo`.
2. **Falta robustez básica na API.** `page=-1` gera erro 500, `pageSize` de produtos não tem limite, mensagens de validação do login saem em inglês e não há proteção contra força bruta no login.
3. **A conta do cliente está incompleta.** `/loja/conta` exibe "O acesso à conta ainda não está disponível", mas o checkout manda o cliente para lá. Também não existe recuperação de senha.
4. **Faltam dados nutricionais**, o centro de uma loja de whey. A página do produto diz "Informações nutricionais ainda não cadastradas".
5. **Imagens pesadas:** cerca de 4,4 MB em PNG (logo de 956 KB). Também faltam meta tags, e o `<title>` padrão é "AuraFit | Administração".

**Recomendação central para vencer a competição:** fazer da AuraFit a loja que **ajuda a escolher whey com dados objetivos**, algo que nenhuma das lojas pesquisadas faz bem. As peças são:

- tabela nutricional padronizada, guardada no nosso banco e importada do Open Food Facts por código de barras;
- custo por grama de proteína e ordenação por custo-benefício;
- comparador lado a lado e calculadora de proteína;
- previsão de quando o pote acaba, com o botão "repetir pedido".

No lado técnico, para o professor: dashboard administrativo, status do pedido em tempo real, e-mails de demonstração com Mailpit, CI no GitHub Actions com testes Playwright, e seed de demonstração.

**Esforço total estimado**

| Fase | Conteúdo | Esforço |
|---|---|---|
| 1 | Itens obrigatórios (a–g) e correções | 8 a 11 dias-pessoa |
| 2 | Pacote vencedor de diferenciais | 9 a 12 dias-pessoa |
| 3 | Extras | Conforme a sobra de tempo |

Com 3 pessoas, as fases 1 e 2 cabem em cerca de 3 a 4 semanas.

---

## 2. Levantamento: o que o site faz hoje

### Rotas do front-end

| Rota | Componente | Acesso | Observação |
|---|---|---|---|
| `/` | redireciona para `/loja` | público | |
| `/loja` | `Loja` (catálogo) | público | busca, tipo, marca, sabor, peso, preço máximo, ordenação (nome/preço), 8 por página |
| `/loja/produto/:id` | `Loja` (detalhe) | público | variantes da mesma categoria e marca, quantidade, consulta de CEP (sem frete) |
| `/loja/carrinho` | `Loja` (carrinho) | público | `localStorage` |
| `/loja/favoritos` | `Loja` (favoritos) | público | `localStorage` |
| `/loja/checkout` | `Loja` (checkout) | CLIENTE | NORMAL R$ 14,90 / 7 dias úteis; RÁPIDA R$ 29,90 / 2 dias úteis |
| `/loja/meus-pedidos` | `MeusPedidos` | CLIENTE | lista sem paginação |
| `/loja/conta` | `Loja` (conta) | público | **placeholder:** "acesso à conta ainda não está disponível" |
| `/login`, `/registro` | `Login`, `Registro` | visitante | |
| `/acesso-negado` | `AcessoNegado` | público | |
| `/admin/{produtos,marcas,categorias,fornecedores,clientes,usuarios}` | listas e formulários | ADMIN | |
| `/admin/pedidos` | `AdminPedidos` ("Produtos vendidos") | ADMIN | |
| `/produtos`, `/marcas`… | redirecionamentos legados para `/admin/...` | | |

### Endpoints da API (atrás de `/api` no Nginx)

| Recurso | Público | ADMIN | CLIENTE |
|---|---|---|---|
| `/auth` | `login`, `registro`, `refresh` | `logout`, `me` | `logout`, `me` |
| `/produtos` | `GET` (lista paginada, `/nome/{nome}`, `/{id}`), `GET /{id}/imagem` | `POST`, `PUT`, `PATCH /{id}/inativar`, `DELETE` (inativa), upload/remoção de imagem | |
| `/marcas`, `/categorias` | `GET` (lista **sem envelope**, `pageSize` padrão 100), `/nome`, `/count`, `/{id}` | `POST`, `PUT`, `DELETE` físico (bloqueado se houver produtos) | |
| `/fornecedores` | `GET /cep/{cep}` | `GET` paginado, `/nome/{nome}`, `/cnpj/{cnpj}`, `/{id}`, `POST`, `PUT`, `DELETE` físico | |
| `/clientes` | `GET /cep/{cep}` | CRUD semelhante a fornecedores | |
| `/usuarios` | | CRUD sincronizado com o Keycloak (exclusão = desativação) | |
| `/pedidos` | | `GET` (filtros `status` e `nome`, paginado), `GET /{id}`, `PATCH /{id}/enviar` | `POST`, `GET /meus`, `GET /{id}` (somente os seus) |

### Fluxos conferidos ao vivo (`curl`)

| Teste | Resultado |
|---|---|
| `/loja`, `/admin`, `/login`, `/loja/produto/1` | 200 (SPA) |
| `/api/q/health/ready` | 200 UP |
| Swagger e OpenAPI | 404 em produção (correto) |
| Rotas ADMIN e CLIENTE sem token | 401 com `application/problem+json` em português |
| `GET /api/produtos?page=-1` | **500** |
| `GET /api/produtos?pageSize=100000` | aceito, sem limite |
| `POST /api/auth/login` com corpo inválido | 400, mas mensagens **em inglês** ("must not be blank") |
| 12 logins errados seguidos | 12 × 401, **sem bloqueio nem atraso** |
| `/robots.txt`, `/manifest.webmanifest` | 404 |
| `/sitemap.xml` | 200 devolvendo o `index.html` (falso positivo para buscadores) |
| Cabeçalhos | CSP, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy` e `Permissions-Policy` (com `camera=()`) presentes |
| Consulta de CEP (`/clientes/cep/01001000`) | 200; a API acessa o ViaCEP pela rede `borda` |
| Bundle | chunk principal de cerca de 293 KB; demais chunks pequenos; *lazy loading* por rota funcionando |

---

## 3. Itens obrigatórios

### a) Tela de login

**Como está** ([front/src/app/auth/login.html](../front/src/app/auth/login.html), [login.ts](../front/src/app/auth/login.ts), [auth-page.scss](../front/src/app/auth/auth-page.scss), [AuthResource.java](../back/src/main/java/br/unitins/tp2/resource/AuthResource.java), [AuthDTOs.java](../back/src/main/java/br/unitins/tp2/dto/AuthDTOs.java))

O que já está bom:

- Cartão centralizado com logo, título, texto de apoio, rótulos associados e `autocomplete` correto.
- Botão "Mostrar/Ocultar" senha com `aria-label`.
- Estado "Entrando..." com botão desabilitado e proteção contra duplo envio.
- Mensagens diferentes para 401, falha de rede e erro genérico.
- `returnUrl` protegido contra *open redirect*.
- Links "Criar conta" e "Voltar para a loja".
- Visual coerente com a identidade da loja (rosa `#bc2457`, verde-menta).

**O que falta ou está errado**

| Problema | Gravidade |
|---|---|
| Não existe "Esqueci minha senha". O realm não tem `resetPasswordAllowed` nem SMTP configurado. | Alta |
| Não há proteção contra força bruta: o realm não define `bruteForceProtected`, o Nginx não limita requisições, e 12 tentativas seguidas não tiveram nenhum efeito. | Alta |
| Acessibilidade: os erros de campo não estão ligados ao input (`aria-describedby`/`aria-invalid`), o foco não vai para o alerta nem para o primeiro campo inválido, e o alerta aparece acima do formulário sem foco. | Média |
| Mensagens 400 da API em inglês (`@NotBlank`/`@Email` sem `message`, [AuthDTOs.java:14](../back/src/main/java/br/unitins/tp2/dto/AuthDTOs.java#L14)). | Média |
| Sessão em `sessionStorage`: fechar a aba desloga, e abrir link em nova aba aparece como deslogado. Não há aviso nem opção "manter conectado". | Média |
| Não há aviso de Caps Lock nem ícone de olho (o botão de texto funciona, mas destoa). | Baixa |
| Cadastro ([registro.html](../front/src/app/auth/registro.html)): sem erro por campo (só alerta geral), sem "mostrar senha", sem confirmação de senha, sem preenchimento automático por CEP (existe em fornecedor/cliente), sem CPF. Senha mínima de 15 caracteres sem medidor nem explicação. | Média |
| Sem layout de duas colunas com a imagem da marca. A tela é correta, porém genérica. | Baixa |

**Proposta**

1. **Recuperação de senha pelo Keycloak**, sem guardar senha nem token no nosso banco:
   - Endpoint `POST /auth/recuperar-senha {email}`, que responde **sempre 202**, para não revelar se o e-mail existe.
   - A API chama `PUT /admin/realms/aurafit/users/{id}/execute-actions-email` com `["UPDATE_PASSWORD"]` pelo `KeycloakClient` existente.
   - SMTP do realm apontando para **Mailpit** na rede interna. A interface web do Mailpit fica publicada só por um `location` do Nginx com restrição, ou acessível por `docker compose exec`.
   - Telas: "Esqueci minha senha" (e-mail e confirmação neutra) e link na tela de login.
2. **Força bruta:** `bruteForceProtected: true`, `failureFactor: 5` e espera progressiva no realm (importado na criação; para realm já existente, atualizar pelo `keycloak-init`), mais `limit_req` no Nginx para `/api/auth/` (por exemplo, 5 r/min por IP com *burst* de 5). Na tela, a mensagem para 429 é "Muitas tentativas. Aguarde alguns minutos."
3. **Acessibilidade:** `aria-invalid`, `aria-describedby` e foco programático no alerta (`tabindex="-1"`) ou no primeiro campo inválido; o alerta passa a usar `aria-live="assertive"`.
4. **Mensagens em português** nos DTOs de autenticação.
5. **Cadastro:** erros por campo, mostrar senha, medidor de força com a regra "mínimo 15 caracteres" explicada, CEP com preenchimento automático e confirmação de senha.
6. **Visual opcional:** layout de duas colunas no desktop com a imagem `whey-hero` convertida para WebP, marcada como ilustrativa.

**Testes:** `AuthResourceTest` (recuperar-senha sempre 202, chamada ao fake do Keycloak); `login.spec.ts` (mensagens 401/429/0, foco, mostrar senha); Playwright (login → redirecionamento por perfil).

**Esforço: M** (2 a 3 dias): recuperação de senha com Mailpit 1,5 dia; acessibilidade, mensagens e cadastro 1 dia; força bruta 0,5 dia.

### b) Botão "ir para a loja" no admin

**Como está** ([admin-layout.html:36](../front/src/app/admin/admin-layout.html#L36) e [:56](../front/src/app/admin/admin-layout.html#L56))

- Existem **dois** links "Ver loja": no rodapé da barra lateral, ao lado de um `status-dot` decorativo sem significado, e na barra superior.
- Os dois usam `routerLink="/loja"`, ou seja, **mesma aba e navegação SPA**. A sessão é mantida porque o token fica em memória.
- Uma **nova aba perderia a sessão**: o *refresh token* fica em `sessionStorage`, que não é copiado para abas abertas com `noopener`.
- Na loja, o administrador volta ao painel por um link pequeno "Admin" no cabeçalho ([loja.html:23](../front/src/app/loja/loja.html#L23)).
- Problemas no menu:
  - ícones repetidos: `package-plus` em Fornecedores, Produtos e Marcas; `tags` em Clientes e Categorias;
  - "Produtos vendidos" fica dentro do grupo "Cadastros";
  - ordem pouco lógica (Fornecedores primeiro).

**Proposta**

1. **Um único botão** na barra superior, rótulo **"Ver loja"** com ícone `arrow-up-right`, estilo secundário com contorno rosa, na **mesma aba**. Isso mantém a sessão sem expor o *refresh token* em `localStorage`. Remover o link duplicado e o `status-dot` da lateral.
2. **Barra "modo administrador" na loja** (somente para ADMIN): faixa discreta no topo com "Você está vendo a loja como administrador · **Voltar ao painel**". Ela substitui o link pequeno "Admin" e não aparece para clientes, cumprindo a regra de não expor ferramentas administrativas a clientes.
3. **Links contextuais:**
   - "Ver na loja" no formulário de edição de produto, abrindo `/loja/produto/{id}`;
   - "Editar no painel" na página do produto, visível só para ADMIN.
4. **Menu reorganizado** em grupos: **Vendas** (Pedidos, Dashboard) · **Catálogo** (Produtos, Categorias, Marcas) · **Pessoas** (Clientes, Usuários) · **Compras** (Fornecedores). Ícones distintos, todos do Lucide, já que o projeto usa Lucide em `public/icons/`: `clipboard-list`, `layout-dashboard`, `package`, `folder-tree`, `badge`, `contact`, `user-cog` e `truck`.
5. Se a equipe quiser **nova aba**, será preciso compartilhar a sessão entre abas: `BroadcastChannel` pedindo o token à aba de origem, ou *refresh token* em cookie `HttpOnly` emitido pela API. Isso dá mais trabalho e deve ser decidido conscientemente.

**Esforço: P** (0,5 a 1 dia).

### c) Área de produtos vendidos (pedidos) no admin

**Como está**

- Back-end: [Pedido.java](../back/src/main/java/br/unitins/tp2/model/Pedido.java), [PedidoDTOs.java](../back/src/main/java/br/unitins/tp2/dto/PedidoDTOs.java), [PedidoService.java:94-121](../back/src/main/java/br/unitins/tp2/service/PedidoService.java#L94-L121), [PedidoResource.java](../back/src/main/java/br/unitins/tp2/resource/PedidoResource.java).
- Front-end: [admin-pedidos.html](../front/src/app/admin/admin-pedidos.html), [admin-pedidos.ts](../front/src/app/admin/admin-pedidos.ts).

O pedido guarda um *snapshot* do endereço e do nome do cliente, e cada item guarda nome, SKU e preço unitário, o que é a escolha correta para o histórico. A API já devolve **todos** os campos pedidos:

| Requisito | API (`PedidoDTOs.Response`) | Tela admin |
|---|---|---|
| Data e hora | `dataHora` (`OffsetDateTime`) | ✅ `dd/MM/yyyy HH:mm` |
| Status PENDENTE/ENVIADO e alteração | `status`; `PATCH /{id}/enviar` | ✅ selo e botão "Marcar como enviado" com `confirm()` |
| Prazo e tipo (RÁPIDA/NORMAL) | `prazoEntrega`, `tipoEntrega` | ✅ |
| Endereço completo | cep, logradouro, número, complemento, bairro, município, UF | ✅ (complemento sem separador) |
| Nome completo do cliente | `nomeCliente` | ✅ no título do cartão |
| Itens, quantidades e total | `itens[]`, `total`, `frete` | ⚠️ mostra o **preço unitário** sem subtotal por item; **frete e subtotal não aparecem**; SKU não aparece |

**O que falta**

- **Filtros:** status ✅; nome do cliente ✅ (só com Enter ou botão, sem busca ao digitar); **período (de/até) ❌**; tipo de entrega ❌; **pedidos atrasados** (PENDENTE com prazo vencido) ❌.
- **Ordenação:** fixa em `dataHora desc`. Falta ordenar por prazo (mais urgente), total e cliente.
- **Paginação:** existe (10 por página). Faltam total de registros e escolha do tamanho da página.
- **Status:**
  - não há data de envio, porque `markSent` não registra quando nem quem enviou ([PedidoService.java:117-121](../back/src/main/java/br/unitins/tp2/service/PedidoService.java#L117-L121));
  - não é possível desfazer um envio marcado por engano;
  - `markSent` em pedido já enviado devolve 200 em silêncio.
- **Detalhe do pedido:** não há página `/admin/pedidos/:id` com linha do tempo, dados de contato do cliente e impressão.
- **Experiência:**
  - cartões grandes reduzem a densidade (com 50 pedidos, a tela fica longa);
  - `confirm()` nativo;
  - o filtro de status usa `ngModel` (os demais formulários usam Reactive Forms);
  - o filtro não fica na URL, então o estado se perde ao voltar.
- **Desempenho:** a relação `Pedido.itens` é `EAGER` e a lista é paginada com `page()`. Hoje funciona; com muitos pedidos, convém `JOIN FETCH` em duas etapas ou `@BatchSize`.
- **Índices:** não existem índices em `pedido(status)` e `pedido(datahora)`.

**Proposta**

- **Back-end** (sem quebrar o contrato atual):
  - `GET /pedidos` ganha `de` e `ate` (`LocalDate`, aplicados sobre `dataHora` no fuso `America/Sao_Paulo`), `tipoEntrega`, `atrasados=true`, e `sort` com os valores `dataHora|prazoEntrega|total|nomeCliente` e `dir` com `asc|desc` (lista branca de campos, nunca concatenar texto livre);
  - `PedidoDTOs.Response` ganha `dataEnvio` (campo novo, compatível);
  - `PATCH /{id}/enviar` grava `dataEnvio` e devolve **409** se o pedido já estiver enviado;
  - opcional: `PATCH /{id}/reabrir` (ENVIADO → PENDENTE) com motivo, para correção de engano.
- **Migration `V2__pedido_envio_e_indices.sql`:**
  ```sql
  ALTER TABLE pedido ADD COLUMN dataenvio TIMESTAMP(6) WITH TIME ZONE;
  CREATE INDEX ix_pedido_status_datahora ON pedido (status, datahora DESC);
  CREATE INDEX ix_pedido_prazo ON pedido (prazoentrega) WHERE status = 'PENDENTE';
  ```
  E o campo `public OffsetDateTime dataEnvio;` na entidade, porque o perfil prod usa `validate`.
- **Front-end:**
  - tabela compacta: nº, data/hora, cliente, itens (resumo), total, entrega (tipo e prazo, com selo "atrasado"), status, ações; com linha expansível ou página de detalhe com endereço completo, itens (quantidade × unitário = subtotal), subtotal, frete e total;
  - filtros de status, período, tipo, atrasados e busca ao digitar com `debounce`/`switchMap`, refletidos na URL;
  - ordenação clicável com `aria-sort`;
  - seletor de 10/20/50 por página;
  - contadores no topo: pendentes, atrasados e enviados hoje;
  - diálogo de confirmação acessível no lugar de `confirm()`.
- **Testes:** `PedidoResourceTest` para período, ordenação, atrasados, 409 no reenvio e `dataEnvio`; `admin-pedidos.spec.ts` (ainda não existe); Playwright (cliente compra → admin vê → marca enviado → cliente vê ENVIADO).

**Esforço: M** (2 dias): back-end 1 dia, front-end 1 dia.

### d) API com tabela nutricional

**Como está:** não existe nada. A página do produto diz "Informações nutricionais ainda não cadastradas. Consulte o rótulo do fabricante." ([loja.html:344-346](../front/src/app/loja/loja.html#L344-L346)). O produto **não tem EAN/GTIN**.

**Testes reais com APIs externas** (08/12/2026)

| Fonte | Teste | Resultado | Serve para whey de marca? |
|---|---|---|---|
| **Open Food Facts** (aberta, sem chave; dados sob licença **ODbL**, que exige atribuição e compartilhamento pela mesma licença; imagens sob CC BY-SA) | Busca "whey protein" com país Brasil | **337 produtos**, incluindo Dux, Growth, Max Titanium, Black Skull, Integralmedica, Shark Pro, Pura Vida, Fresh Nutrition e Ultimate Nutrition | **Sim, com curadoria** |
| | EAN `7898930772080` (Growth Whey) | porção 30 g, 23 g de proteína, 127 kcal; ingredientes em português; alérgeno `en:milk`; completude 0,69 | ✅ bom |
| | EAN `7899941201811` (Max Titanium 100% Whey Morango) | porção 30 g, 21 g de proteína; ingredientes; alérgenos; completude 0,55 | ✅ bom |
| | EAN `7896311709519` (Integralmedica "Nutri whey") | porção de **120 g**, 25 g/100 g de proteína e 61 g de carboidrato: parece outro produto ou um cadastro errado; completude 0,30 | ⚠️ **dado suspeito** |
| | Resultados como "Whey Protein Shake 250 ml" e barras de proteína | Aparecem na busca por texto | ⚠️ a busca por texto traz falsos positivos; **usar o EAN** |
| **USDA FoodData Central** (chave gratuita) | "whey protein growth" e "dux nutrition whey" (Branded) | Dezenas de milhares de resultados, **todos de marcas americanas** (Nucare, Reserveage…), nenhuma marca brasileira | ❌ não serve para o nosso catálogo |
| **TACO** (NEPA/UNICAMP; API open source `raulfdm/taco-api`, GraphQL, imagem Docker) | Não executada; avaliada pela documentação | A TACO cobre **alimentos genéricos** (leite, ovo, frango…), não suplementos com marca | ❌ para produtos; ✅ opcional para "receitas com whey" (macros de leite, banana, aveia) |

**Opções**

| Opção | Prós | Contras |
|---|---|---|
| 1. Só banco próprio (cadastro manual) | Simples; sem dependência externa; o admin controla os dados | Digitação trabalhosa e sujeita a erro; não impressiona |
| 2. Só API externa em tempo real | Nenhuma digitação | Página do produto dependente de terceiro (lentidão ou queda); dados errados vão direto para a loja; limite de requisições do OFF; atribuição obrigatória |
| **3. Híbrida (recomendada)** | Dados sempre servidos do **nosso banco**; importação pelo EAN com **revisão humana**; preenchimento manual quando o OFF não tem o produto ou está fora do ar; demonstração impactante (bipar ou digitar o EAN e a tabela aparece) | Um pouco mais de código |

**Recomendação: opção 3 (híbrida).** O Open Food Facts serve como **fonte de importação** e o nosso banco como **fonte da verdade**. A loja nunca consulta o OFF em tempo real.

**Modelagem**

- `Produto` ganha `gtin VARCHAR(14) UNIQUE` (EAN-13, opcional).
- Nova entidade `InformacaoNutricional` (1:1 com `Produto`, tabela `informacao_nutricional`, chave `produto_id`):

| Campo | Tipo | Observação |
|---|---|---|
| `porcaoGramas` | `NUMERIC(6,2)` NOT NULL | ex.: 30 |
| `medidaCaseira` | `VARCHAR(60)` | ex.: "1 dosador" |
| `valorEnergeticoKcal` | `NUMERIC(7,2)` | por porção |
| `proteinasG`, `carboidratosG`, `acucaresTotaisG`, `acucaresAdicionadosG`, `gordurasTotaisG`, `gordurasSaturadasG`, `gordurasTransG`, `fibrasG` | `NUMERIC(6,2)` | por porção |
| `sodioMg` | `NUMERIC(7,2)` | |
| `ingredientes` | `VARCHAR(1000)` | |
| `alergenos` | tabela `informacao_nutricional_alergenos` (enum) | `LEITE`, `SOJA`, `GLUTEN`, `OVO`, `AMENDOIM`… |
| `semLactose`, `vegano`, `semAcucarAdicionado` | `BOOLEAN` | **declarações do rótulo** informadas pelo admin, nunca inferidas |
| `fonte` | `VARCHAR(20)` CHECK (`MANUAL`, `OPEN_FOOD_FACTS`) | |
| `fonteCodigo`, `fonteAtualizadaEm`, `revisadoEm` | | para atribuição e auditoria |

Valores por 100 g, % de proteína, doses por embalagem (`pesoGramas / porcaoGramas`) e custo por 30 g de proteína são **calculados**, não armazenados.

**Migration `V3__tabela_nutricional.sql`**

```sql
ALTER TABLE produto ADD COLUMN gtin VARCHAR(14);
ALTER TABLE produto ADD CONSTRAINT uk_produto_gtin UNIQUE (gtin);
CREATE TABLE informacao_nutricional (
  produto_id BIGINT PRIMARY KEY REFERENCES produto (id),
  porcaogramas NUMERIC(6,2) NOT NULL CHECK (porcaogramas > 0),
  medidacaseira VARCHAR(60),
  valorenergeticokcal NUMERIC(7,2), proteinasg NUMERIC(6,2), carboidratosg NUMERIC(6,2),
  acucarestotaisg NUMERIC(6,2), acucaresadicionadosg NUMERIC(6,2),
  gordurastotaisg NUMERIC(6,2), gordurassaturadasg NUMERIC(6,2), gordurastransg NUMERIC(6,2),
  fibrasg NUMERIC(6,2), sodiomg NUMERIC(7,2),
  ingredientes VARCHAR(1000),
  semlactose BOOLEAN NOT NULL DEFAULT FALSE, vegano BOOLEAN NOT NULL DEFAULT FALSE,
  semacucaradicionado BOOLEAN NOT NULL DEFAULT FALSE,
  fonte VARCHAR(20) NOT NULL CHECK (fonte IN ('MANUAL','OPEN_FOOD_FACTS')),
  fontecodigo VARCHAR(20), fonteatualizadaem TIMESTAMP(6) WITH TIME ZONE,
  revisadoem TIMESTAMP(6) WITH TIME ZONE
);
CREATE TABLE informacao_nutricional_alergenos (
  produto_id BIGINT NOT NULL REFERENCES informacao_nutricional (produto_id),
  alergeno VARCHAR(30) NOT NULL,
  PRIMARY KEY (produto_id, alergeno)
);
```

(A numeração V2/V3 depende da ordem de implementação; o essencial é **nunca editar a V1**.)

**DTOs e endpoints**

- `NutricaoDTO` (entrada, com Bean Validation: valores ≥ 0, proteína ≤ porção) e `NutricaoResponseDTO`, que inclui os campos calculados `por100g` e `doses`.
- `GET /produtos/{id}/nutricao`: público, 404 se não houver cadastro.
- `PUT /produtos/{id}/nutricao`: ADMIN, cria ou substitui; `DELETE`: ADMIN.
- `GET /nutricao/importar/{gtin}`: ADMIN. Consulta `https://world.openfoodfacts.org/api/v2/product/{gtin}.json?fields=...` com `User-Agent` identificando a aplicação e tempo limite de 8 s, e devolve uma **pré-visualização** já convertida, **sem salvar**. Respostas: 404 "não encontrado no Open Food Facts"; 503 em caso de indisponibilidade, com a mensagem "preencha manualmente".
- `ProdutoResponseDTO` ganha `gtin` e um resumo opcional (`proteinaPorPorcaoG`, `porcaoGramas`) para o catálogo calcular o custo-benefício sem N requisições.
- Serviço `OpenFoodFactsClient` (interface e implementação) e um **fake nos testes**, como já é feito com `CepServiceFake` e `KeycloakClientFake`.
- Rede: a API já sai para a internet pela rede `borda` (o ViaCEP funciona). Não há chave a guardar.

**Admin (formulário do produto):** nova seção "Tabela nutricional":

- campo EAN e botão "Buscar no Open Food Facts";
- os dados importados preenchem o formulário destacados como "importado, revise com o rótulo";
- avisos automáticos de consistência: proteína maior que a porção, kcal incoerente com os macros (4/4/9) e completude baixa;
- salvar grava `fonte` e `revisadoEm`.

**Loja (página do produto):**

- tabela no padrão do rótulo brasileiro (RDC 429/2020 e IN 75/2020): "Porção de 30 g (1 dosador)", colunas **100 g** e **porção**;
- destaque visual dos 4 números que importam: **proteína por dose**, **% de proteína**, **doses no pote** e **custo por 30 g de proteína**;
- chips de alérgenos e declarações (sem lactose, vegano), somente quando cadastrados;
- texto fixo: "Informações conforme rótulo do fabricante. Em caso de divergência, vale o rótulo.";
- quando a fonte for OFF: "Dados: Open Food Facts (ODbL)" com link.

**Testes:** validação do DTO; PUT/GET/DELETE; importação com fake (sucesso, 404, 503, dado incompleto); cálculo de derivados; front com pré-visualização e salvamento.

**Esforço: M/G** (3 a 4 dias). Sem a importação do OFF, P/M (1,5 dia).

### e) Inatividade do produto (e de categorias, marcas e fornecedores)

**Como está**

- `Produto.ativo` existe e `PATCH /produtos/{id}/inativar` só muda a flag.
- O back-end **não filtra** inativos em nenhuma listagem ([ProdutoResource.java:34-59](../back/src/main/java/br/unitins/tp2/resource/ProdutoResource.java#L34-L59)).
- A loja baixa **todo o catálogo** (até 100 por página, todas as páginas) e filtra `p.ativo` no navegador ([loja.ts:82-108](../front/src/app/loja/loja.ts#L82-L108), [:164-188](../front/src/app/loja/loja.ts#L164-L188)).
- Categoria e marca têm `ativo`, mas **ninguém na loja considera essas flags**.
- `PedidoService.create` só verifica `produto.ativo` ([PedidoService.java:67](../back/src/main/java/br/unitins/tp2/service/PedidoService.java#L67)).
- Categoria e marca são excluídas fisicamente quando não há produtos, o que é aceitável. Fornecedor é excluído fisicamente quando não há vínculos. Cliente é excluído fisicamente quando não há usuário, mas **não se verifica se há pedidos**: a FK `fk_pedido_cliente` deve gerar erro de integridade, provavelmente devolvido como 500 genérico (não testado ao vivo).

**Regra proposta:** um produto é **vendável** quando `produto.ativo && categoria.ativo && (marca == null || marca.ativo)`. Calcular no back-end e expor como `disponivel` (vendável e com estoque maior que zero) e `vendavel`.

**Cada lugar onde um produto inativo aparece ou poderia aparecer**

| Local | Hoje | Comportamento correto | Mudança |
|---|---|---|---|
| Vitrine (`/loja`) | Esconde (filtro no front); **categoria ou marca inativa não esconde** | **Esconder** os não vendáveis | Back: `GET /produtos` público devolve só vendáveis; `incluirInativos=true` só para ADMIN. Front: deixar de filtrar no cliente |
| Filtros da vitrine (tipos, marcas, sabores, pesos) | **Calculados com inativos** ([loja.ts:73-78](../front/src/app/loja/loja.ts#L73-L78)): pode aparecer um tipo ou marca que só tem produtos inativos e leva a uma lista vazia | Só valores de produtos vendáveis; categoria inativa sai da barra de tipos | Resolvido pelo filtro no back-end; ideal: `GET /categorias?ativas=true` |
| Busca | Igual à vitrine (no cliente) | Esconder | Idem; com busca no servidor, aplicar a mesma regra |
| Página do produto por link direto | Mostra com "Indisponível" e botão desabilitado ✅; a lista de variantes exclui o próprio produto, deixando o `<select>` sem a opção atual | **Mostrar** como "Produto indisponível", sem preço destacado e sem compra, com **sugestões** da mesma categoria e `<meta name="robots" content="noindex">` | Back: `GET /produtos/{id}` público continua devolvendo o inativo (para o link não quebrar), sem `estoque` exato e sem `fornecedores`. Front: incluir o atual nas variantes |
| Carrinho já montado | Mostra "Quantidade indisponível. Ajuste ou remova" e bloqueia "Revisar compra" ✅; produto que sumiu da API vira "Produto não está mais disponível" | **Mostrar como indisponível**, com mensagem clara ("Este produto saiu de linha") e botão "Remover"; total sem o item; checkout bloqueado | Back: endpoint `POST /produtos/disponibilidade {ids}` (ou o `GET /{id}`) para validar o carrinho sem baixar o catálogo |
| Favoritos | Inativo **some sem aviso** | Mostrar como "Indisponível" com opção de remover; "Avise-me" se for implementado | Front |
| Checkout e criação de pedido | Back bloqueia só `produto.ativo` | Bloquear também categoria ou marca inativa (422 com o nome do item) | `PedidoService.create` usa a mesma regra de vendável |
| Pedidos antigos (cliente e admin) | *Snapshot* de nome, SKU e preço ✅ | **Manter no histórico** sempre; link para o produto só se ele estiver vendável; selo "fora de linha" | Front: `ItemResponse` ganha `produtoAtivo` (opcional) |
| Admin: lista de produtos | Mostra todos; selo ativo/inativo (conferir) | Mostrar todos com filtro **Ativos / Inativos / Todos** (padrão: Ativos) e ação **Reativar** explícita (hoje só pelo checkbox na edição) | Back: parâmetro `ativo`. Front: filtro e botão |
| Admin: seletores (produto → categoria, marca, fornecedor) | Mostram "(inativa)" ✅ e permitem escolher | **Nova escolha** só entre ativos; na edição, **manter** a opção inativa já vinculada com aviso | Front e validação no back (rejeitar vínculo **novo** com inativo) |
| Contagens (`/categorias/count`, `/marcas/count`, `totalItems`) | Contam todos | Separar ativos de inativos onde for exibido; a vitrine conta só vendáveis | Back |
| Relatórios e dashboard (futuro) | n/a | Vendas **incluem** produtos hoje inativos (é história); estoque baixo **exclui** inativos | Considerar no dashboard |
| SEO e sitemap (futuro) | n/a | Sitemap só com vendáveis | |

**Categorias, marcas e fornecedores inativos**

| Entidade | Efeito na loja | Efeito no admin | Exclusão |
|---|---|---|---|
| Categoria inativa | Some da navegação; seus produtos ficam não vendáveis (escondidos e bloqueados) | Ao inativar, mostrar "X produtos deixarão de aparecer na loja" e pedir confirmação | Manter a exclusão física só sem produtos (atual) |
| Marca inativa | Produtos da marca ficam não vendáveis; a marca some do filtro | Mesmo aviso | Idem |
| Fornecedor inativo | **Nenhum** (fornecedor é dado interno; hoje vaza pela API pública, ver problema S2) | Não permitir **novo** vínculo; manter vínculos existentes com selo; filtro ativo/inativo na lista | Trocar a exclusão física por **inativação** (`PATCH /fornecedores/{id}/inativar`), coerente com produto |
| Cliente inativo | Não pode comprar (já verificado em `PedidoService.create`) | | **Bloquear a exclusão de cliente com pedidos** (422 em vez de 500) e oferecer a inativação |

**Testes:** vitrine pública sem inativo, sem categoria inativa e sem marca inativa; `GET /{id}` de inativo; pedido rejeitado nos 3 casos; admin com `incluirInativos`; seletor que preserva o vínculo inativo na edição; exclusão de cliente com pedido devolvendo 422.

**Esforço: M** (2 a 3 dias).

### f) Vincular marcas com categorias

**Como está:** `Marca` e `Categoria` são independentes. `Produto` tem `categoria` (obrigatória) e `marca` (opcional). No formulário de produto, as duas listas são independentes ([produto-formulario.html:47-67](../front/src/app/produtos/produto-formulario/produto-formulario.html#L47-L67)).

Há também um problema de paginação: `MarcaService.findAll()` e `CategoriaService.findAll()` do front chamam `GET /marcas` sem paginar, e a API devolve só os primeiros 100 ([MarcaResource.java:32-38](../back/src/main/java/br/unitins/tp2/resource/MarcaResource.java#L32-L38)). Acima de 100 marcas, o seletor seria cortado, contrariando a regra do `front/AGENTS.md`.

**Análise:** no domínio da AuraFit, as categorias são **tipos de whey** (concentrado, isolado, hidrolisado, blend, 3W…). Uma marca como Growth ou Max Titanium vende vários tipos, e cada tipo é vendido por várias marcas. Portanto, o vínculo é **N:N**.

**Recomendação:** tabela de associação `marca_categoria`, seguindo o padrão de `produto_fornecedor` e com chave primária composta.

```sql
-- V4__marca_categoria.sql
CREATE TABLE marca_categoria (
  marca_id BIGINT NOT NULL REFERENCES marca (id),
  categoria_id BIGINT NOT NULL REFERENCES categoria (id),
  CONSTRAINT pk_marca_categoria PRIMARY KEY (marca_id, categoria_id)
);
CREATE INDEX ix_marca_categoria_categoria ON marca_categoria (categoria_id);
-- Deriva os vínculos dos produtos já cadastrados (não inventa dados):
INSERT INTO marca_categoria (marca_id, categoria_id)
SELECT DISTINCT id_marca, id_categoria FROM produto WHERE id_marca IS NOT NULL;
```

- **Entidade:** `Marca` ganha `@ManyToMany @JoinTable(name="marca_categoria") Set<Categoria> categorias`, *lazy*. O `ManyToMany` fica do lado de `Marca`, que é quem edita o vínculo.
- **DTO:** `MarcaDTO` ganha `idsCategorias` com **a mesma semântica de `idsFornecedores`**: `null` preserva, `[]` remove todos, lista substitui após validar IDs e duplicidade. `MarcaResponseDTO` ganha `categorias: [{id, nome, ativo}]`.
- **Regra de negócio** (`ProdutoServiceImpl.copy`): se `idMarca` for informado, a marca precisa estar vinculada a `idCategoria`; caso contrário, 400 no campo `idMarca` com "Esta marca não está vinculada à categoria escolhida". **Exceção para produtos antigos:** na edição, se a combinação já existia e não mudou, aceitar.
- **Proteção:** remover um vínculo marca×categoria usado por produtos devolve 400 com "Há N produtos desta marca nesta categoria".
- **API:**
  - `GET /marcas?categoria={id}` (ou `/categorias/{id}/marcas`) para o seletor;
  - `GET /marcas` e `GET /categorias` passam a aceitar `PageResponse` com um parâmetro opcional (`?paginado=true`) **ou** ganham `/opcoes` que devolve tudo, sem quebrar os consumidores atuais.
- **Telas:**
  - formulário de marca com seleção múltipla de categorias (checkboxes, como fornecedores no produto);
  - lista de marcas com coluna "Categorias";
  - formulário de produto: ao escolher a categoria, o seletor de marca mostra só as marcas vinculadas, com a opção "Mostrar todas as marcas" e o aviso "Esta marca será vinculada à categoria ao salvar" (decisão da equipe: vincular automaticamente ou exigir vínculo prévio; recomendo **exigir**, mais simples de validar);
  - na edição, a marca atual permanece selecionada mesmo se não estiver vinculada.
- **Loja:** o filtro "Marca" passa a depender do "Tipo de whey" escolhido.

**Testes:** CRUD de marca com `idsCategorias` (`null`, `[]`, lista, duplicado, inexistente); produto com marca não vinculada (400); edição de produto antigo (aceita); remoção de vínculo em uso (400); front com filtro por categoria.

**Esforço: M** (2 dias).

### g) Listagem de fornecedores

**Como está:** [FornecedorResource.java:17-36](../back/src/main/java/br/unitins/tp2/resource/FornecedorResource.java#L17-L36), [FornecedorServiceImpl.java:45-60](../back/src/main/java/br/unitins/tp2/service/FornecedorServiceImpl.java#L45-L60), [fornecedor-lista.ts](../front/src/app/fornecedores/fornecedor-lista.ts), [fornecedor.service.ts](../front/src/app/fornecedores/fornecedor.service.ts).

| Recurso | API | Tela |
|---|---|---|
| Busca por nome (contém, sem distinção de maiúsculas) | ✅ `/fornecedores/nome/{nome}` | ✅ ao digitar, com *debounce* de 300 ms e cancelamento |
| Busca por CNPJ | ✅ só **exata** (`/cnpj/{cnpj}`) | ❌ |
| Cidade/UF | ❌ | ❌ (só exibe) |
| Ativo/inativo | ❌ filtro | ⚠️ só o selo |
| Paginação | ✅ `PageResponse`, `pageSize` 1–100 | ✅ fixa em 10 |
| Ordenação | fixa (`nome, id`) | ❌ |
| Exclusão | **física** | botão "Excluir" |

Também faltam: índice em `lower(nome)`, coluna de produtos vinculados e responsividade da tabela no celular (conferir no navegador).

**Proposta**

- **Back-end:**
  - novo `GET /fornecedores` com parâmetros opcionais `q` (nome **ou** CNPJ parcial: se só tiver dígitos e letras, compara também `cnpj like`), `uf`, `municipio`, `ativo` (`true|false`, ausente = todos), `sort` (`nome|cnpj|municipio|dataCadastro`), `dir`, `page` e `pageSize`;
  - consulta montada com `StringBuilder` e parâmetros nomeados, como em `PedidoService.list`, com lista branca de ordenação;
  - manter `/nome/{nome}` como compatibilidade;
  - `GET /estados` (ou UFs presentes em fornecedores) para o filtro;
  - `PATCH /fornecedores/{id}/inativar`, com o `DELETE` físico mantido só quando não há vínculos;
  - `FornecedorResponseDTO` ganha `quantidadeProdutos` (opcional, por *subquery*).
- **Migration (opcional, desempenho):**
  ```sql
  CREATE INDEX ix_fornecedor_nome_lower ON fornecedor (lower(nome));
  CREATE INDEX ix_fornecedor_municipio ON fornecedor (id_municipio);
  ```
- **Front-end:**
  - barra de filtros com busca "Nome ou CNPJ" (máscara via `DocumentoMask`), UF (select), cidade (texto), situação (Todos/Ativos/Inativos) e "Limpar filtros";
  - cabeçalhos ordenáveis com `aria-sort`;
  - seletor de 10/20/50;
  - estado na URL (`?q=&uf=&ativo=&sort=&page=`) para o "voltar" funcionar;
  - página reiniciada ao mudar o filtro;
  - "Excluir" vira "Inativar/Reativar".
- `listarOpcoes()` (usado no formulário de produto) continua carregando todas as páginas.

**Testes:** combinações de filtros, CNPJ parcial, ordenação inválida (400), paginação, inativação; `fornecedor-lista.spec.ts` (já existe; ampliar).

**Esforço: M** (1,5 a 2 dias).

---

## 4. Diferenciais para a competição

Destaque = quanto chama a atenção na apresentação (1 a 5). Esforço: **P** até 1 dia, **M** de 2 a 3 dias, **G** 4 dias ou mais.

### 4.1 Nutrição e escolha (o coração do diferencial)

| # | Diferencial | O que é e por que impressiona | Viabilidade, dependências e riscos | Esforço | Destaque |
|---|---|---|---|---|---|
| N1 | **Raio-X do whey** na página do produto | Proteína por dose, % de proteína, doses no pote, **custo por 30 g de proteína**, a partir da tabela nutricional (item d). Transforma o rótulo em decisão | Só cálculo sobre dados próprios. Risco: dado errado → revisão no admin | P (após d) | 5 |
| N2 | **Ordenar por custo-benefício** (R$ por grama de proteína) e filtro "% mínimo de proteína" | Nenhuma loja pesquisada oferece; para uma loja multimarcas é perfeito | Precisa do resumo nutricional no `ProdutoResponseDTO` | P | 5 |
| N3 | **Comparador lado a lado** (até 3 produtos) | Tabela com preço, proteína, kcal, açúcar, sódio, alérgenos e custo-benefício, destacando o melhor de cada linha | Só front; estado em `localStorage`/URL (compartilhável) | M | 4 |
| N4 | **Calculadora "quanto de proteína eu preciso?"** | Peso, objetivo e frequência de treino resultam em uma faixa de g/dia e **quantos dias o pote dura**, com sugestões ordenadas por custo-benefício | Faixas de referência citadas da literatura, com aviso "não substitui orientação de nutricionista". Risco: parecer recomendação médica; manter linguagem informativa | P | 4 |
| N5 | **Filtros por restrição**: sem lactose, vegano, sem açúcar adicionado, "sem soja" | Muito pedido por quem tem restrição; as lojas filtram por "objetivo", não por alérgeno | Usa as declarações e alérgenos cadastrados (nunca inferidos) | P (após d) | 4 |
| N6 | **"Seu pote acaba em…" e "Repetir pedido"** (ideia própria) | Em "Meus pedidos", com doses por pote e doses por dia (da calculadora), mostra a data estimada do fim do pote e um botão que refaz o carrinho com 1 clique | Front e um campo de preferência local; nenhuma concorrente pesquisada faz isso | P/M | 5 |
| N7 | Quiz "qual whey é para mim" | 4 ou 5 perguntas (restrição, objetivo, orçamento, sabor) que filtram o catálogo | Regras simples, sem IA | P | 3 |
| N8 | Receitas com whey e macros calculados | Receitas com macros somados (whey da tabela e ingredientes pela TACO) | TACO como container é mais um serviço; conteúdo precisa ser escrito | M/G | 2 |

### 4.2 Tecnologia visível

| # | Diferencial | Por que impressiona | Viabilidade e riscos | Esforço | Destaque |
|---|---|---|---|---|---|
| T1 | **Leitura de código de barras pela câmera** (admin importa a tabela nutricional; loja busca o produto) | Demonstração "mágica": aponta o celular para o pote e a tabela aparece | `BarcodeDetector` nativo funciona no Chrome Android e macOS, **não no Firefox nem no Chrome Windows**; *fallback* com a lib `@zxing/browser` (nova dependência) ou campo digitado. Exige mudar `Permissions-Policy` para `camera=(self)` e **HTTPS** no celular (localhost não serve para outro aparelho) | M | 4 |
| T2 | **Status do pedido em tempo real** (SSE) | O admin marca "enviado" e a tela do cliente muda na hora, sem recarregar | Quarkus tem SSE nativo (`Multi` + `@RestStreamElementType`); o Nginx precisa de `proxy_buffering off` nessa rota. Autenticar o *stream* (token via query não é ideal; usar `fetch` com `ReadableStream` e cabeçalho) | M | 4 |
| T3 | **E-mails transacionais com Mailpit** | Confirmação de pedido, "pedido enviado" e recuperação de senha visíveis na caixa do Mailpit durante a apresentação | `quarkus-mailer` e serviço `mailpit` na rede interna; a interface web do Mailpit fica publicada só por `location` restrita no Nginx | P/M | 4 |
| T4 | **PWA instalável** | Ícone na tela inicial e catálogo em cache | `@angular/pwa` (nova dependência); manifest e ícones; cuidado para o *service worker* não guardar respostas autenticadas | P | 3 |
| T5 | **Busca tolerante a erros** (`pg_trgm` + `unaccent`) | "wey isolado chocolat" encontra o produto certo | Migration com `CREATE EXTENSION` (precisa de permissão no Postgres da VPS); move a busca para o servidor (resolve também o problema P1) | M | 3 |
| T6 | Imagens otimizadas (WebP + miniaturas) | Loja rápida no celular; Lighthouse alto | Conversão no upload (Java ImageIO não gera WebP sem lib extra; alternativa: miniatura JPEG reduzida) e conversão estática dos PNGs de `public/` | M | 3 |
| T7 | Modo escuro | Agradável, mas comum | Variáveis CSS; manter o contraste AA | P/M | 2 |
| T8 | Assistente de compra com IA | Chamaria a atenção | **Custo por uso**, chave no `.env`, risco de "alucinar" informação nutricional ou recomendação de saúde, dependência de rede na apresentação. **Recomendo não fazer**: o quiz (N7) com a calculadora (N4) entrega 80% do valor sem risco | M/G | 3 (risco alto) |

### 4.3 Experiência de compra

| # | Diferencial | Observação | Esforço | Destaque |
|---|---|---|---|---|
| E1 | Prazo estimado por CEP na página do produto | Hoje diz "Cotação de frete e prazo ainda indisponíveis". Mostrar NORMAL e RÁPIDA com os valores **que a API já aplica** e a data estimada (cálculo de dias úteis já existe); endpoint `GET /pedidos/cotacao?cep=` para não duplicar valores no front (hoje estão duplicados em [loja.ts:56](../front/src/app/loja/loja.ts#L56)) | P | 3 |
| E2 | Avaliações de clientes | Somente de quem **comprou** (verificado via pedido ENVIADO), com moderação no admin. Nunca semear avaliações falsas | M | 3 |
| E3 | "Avise-me quando chegar" | Depende de e-mail (T3); dispara ao estoque passar de 0 para mais de 0 | M | 3 |
| E4 | Cupons | Tabela de cupons, validação no pedido; conta pontos de regra de negócio | M | 3 |
| E5 | Produtos relacionados | "Mesmo tipo, melhor custo-benefício"; só front | P | 3 |
| E6 | Kits e combos | Exige modelo de produto composto e baixa de estoque de componentes | G | 2 |
| E7 | Pix com QR Code e parcelamento | **Conflita com as regras do projeto** ("não simule pagamento aprovado"; README: pagamento fora do escopo). Se a equipe decidir fazer, gerar só o **QR Code estático de demonstração**, com rótulo explícito "simulação, nenhum valor é cobrado" e sem marcar o pedido como pago | M | 3 (risco de regra) |
| E8 | Lista de desejos por conta | Os favoritos são locais; sincronizar exige tabela e endpoint | M | 2 |

### 4.4 Administração

| # | Diferencial | Observação | Esforço | Destaque |
|---|---|---|---|---|
| A1 | **Dashboard** | Vendas por dia, ticket médio, mais vendidos, pedidos pendentes e atrasados, estoque baixo. Gráficos em **SVG próprio** (sem nova dependência) ou Chart.js. Endpoint `GET /admin/indicadores?de=&ate=` com consultas agregadas | M | 5 |
| A2 | Alertas de estoque baixo | Limite por produto (`estoqueMinimo`, nova coluna) e selo na lista | P | 3 |
| A3 | Exportação CSV | Pedidos e produtos filtrados; `text/csv` no back-end | P | 3 |
| A4 | Log de auditoria | Tabela `auditoria` (quem, quando, entidade, ação, antes e depois em JSON) via `@PreUpdate`/interceptor CDI; tela de consulta | M | 3 |
| A5 | Exportação em PDF | Lib nova (OpenPDF ou impressão do navegador com CSS `@media print`; recomendo **impressão CSS**, que é P) | P | 2 |

### 4.5 Engenharia e infraestrutura (conta pontos com o professor)

| # | Diferencial | Observação | Esforço | Destaque |
|---|---|---|---|---|
| I1 | **CI no GitHub Actions** | *Jobs*: `back` (JDK 25, Postgres como *service*, `mvnw test`) e `front` (`npm ci`, `npm test`, `npm run build`); selo no README. Não existe `.github/` hoje | P | 4 |
| I2 | **Testes end-to-end com Playwright** | 5 fluxos: visitante navega e filtra; cadastro, login e compra; admin marca enviado; admin cadastra produto com nutrição; inativo some da vitrine. Rodar contra o Compose | M | 4 |
| I3 | **Seed de demonstração** | Script ou `docker compose run` que popula categorias, marcas, produtos com **dados fictícios identificados** e imagens ilustrativas. Atenção: nomes e EANs reais só se a equipe decidir, e respeitando "não inventar dados comerciais" | P/M | 5 (para a apresentação) |
| I4 | Rate limiting no Nginx | `limit_req` em `/api/auth/` e `/api/pedidos`; também corrige o problema S1 | P | 3 |
| I5 | Observabilidade | `quarkus-micrometer-registry-prometheus` com Prometheus e Grafana no Compose (rede interna; Grafana atrás do Nginx com senha). Painel de requisições, latência e pedidos/min | M | 3 |
| I6 | HTTPS local | `mkcert` e `listen 443 ssl` no Nginx; habilita câmera (T1) e PWA (T4) no celular | P | 2 |
| I7 | OpenAPI/Swagger em desenvolvimento | Já existe em dev (`/q/swagger-ui`). Falta documentar os DTOs com `@Schema`/`@Operation` e exemplos | P | 2 |
| I8 | Lighthouse e acessibilidade como métrica | Relatório Lighthouse antes e depois na apresentação (desempenho, acessibilidade, SEO) | P | 3 |

### 4.6 Pacote vencedor

**Tese da apresentação:** "A AuraFit ajuda você a escolher o whey certo com números, não com propaganda, e a operação por trás é profissional."

| Ordem | Item | Por quê | Esforço |
|---|---|---|---|
| 1 | **I3: seed de demonstração** | Sem catálogo, nada impressiona. Hoje a VPS tem 1 produto de teste | P/M |
| 2 | **d: tabela nutricional híbrida** (obrigatório) | Base de todos os diferenciais de nutrição | M/G |
| 3 | **N1 + N2: Raio-X e ordenação por custo-benefício** | Maior impacto por esforço | P |
| 4 | **N5: filtros por restrição** | Reaproveita o item d | P |
| 5 | **N3: comparador** | Momento "uau" visual | M |
| 6 | **N4 + N6: calculadora, "seu pote acaba em…" e repetir pedido** | Diferencial original; ninguém faz | P/M |
| 7 | **A1: dashboard admin** | O professor avalia o admin; gráficos vendem | M |
| 8 | **T3: Mailpit com e-mails** (reaproveita a recuperação de senha do item a) | Demonstração tangível de fluxo completo | P/M |
| 9 | **T2: status em tempo real (SSE)** | Duas janelas lado a lado na apresentação | M |
| 10 | **I1 + I2: CI e Playwright** | Qualidade comprovável; selo verde no README | M |
| Opcional | **T1: código de barras pela câmera** | Se sobrar tempo e houver HTTPS (I6); demonstrar no Chrome Android | M |

**Fora do pacote, por risco ou custo:** assistente com IA (T8), Pix simulado (E7, conflita com as regras), kits (E6) e receitas (N8).

---

## 5. Avaliação geral por área

### Experiência na loja

- **Bom:**
  - identidade visual consistente;
  - *skip link*;
  - estados de carregamento, erro e vazio;
  - favoritos com `aria-pressed`;
  - filtros por tipo, marca, sabor, peso e preço;
  - variantes por sabor e peso;
  - carrinho com limite de estoque;
  - checkout que bloqueia quantidade indisponível;
  - confirmação do pedido;
  - imagens com `loading="lazy"` no catálogo;
  - avisos honestos ("imagem ilustrativa", "pagamento fora da aplicação").
- **Falta:**
  - tabela nutricional;
  - frete e prazo na página do produto;
  - ordenação por custo-benefício, mais vendidos e novidades;
  - produtos relacionados;
  - filtros na URL (só `busca` e `tipo` vão para a URL; marca, sabor e peso se perdem ao voltar);
  - página "Minha conta" funcional;
  - breadcrumbs;
  - rodapé com política de privacidade, trocas e contato.
- **Errado:**
  - catálogo inteiro baixado e filtrado no navegador (problema P1);
  - filtros calculados com produtos inativos;
  - `/loja/conta` exibe um *placeholder* e é o destino do link "Conferir dados da conta" no checkout ([loja.html:432](../front/src/app/loja/loja.html#L432), [:462-470](../front/src/app/loja/loja.html#L462-L470));
  - valores de frete duplicados no front;
  - variantes sem o próprio produto quando ele está inativo;
  - **todas** as páginas da loja são o mesmo componente `Loja` (495 linhas de HTML), o que dificulta testes e manutenção.

### Conta do cliente

- **Bom:** cadastro com endereço validado pelo servidor; login; "Meus pedidos" com itens e status; sessão renovada por *refresh token*.
- **Falta:**
  - recuperação de senha;
  - edição de dados e endereço (o cliente não consegue mudar o endereço, e o pedido sempre usa o endereço do cadastro);
  - mais de um endereço;
  - troca de senha;
  - exclusão da conta e exportação dos dados (LGPD);
  - paginação e detalhe em "Meus pedidos";
  - "manter conectado".
- **Errado:** a página "Minha conta" diz que o acesso não está disponível, contradizendo o login existente.

### Administração

- **Bom:**
  - CRUDs completos com paginação, busca ao digitar com cancelamento e erros da API exibidos;
  - inativação de produto com confirmação;
  - upload de imagem com validação;
  - pedidos com filtro e alteração de status;
  - usuários sincronizados com o Keycloak.
- **Falta:**
  - dashboard e indicadores;
  - alerta de estoque baixo;
  - filtros de ativo/inativo;
  - ordenação nas tabelas;
  - exportação;
  - auditoria;
  - detalhe do pedido;
  - filtro por período;
  - ação "Reativar" explícita.
- **Errado:**
  - menu com ícones repetidos e grupo "Cadastros" contendo pedidos;
  - dois links "Ver loja";
  - `confirm()` nativo para ações destrutivas;
  - seletores de marca e categoria limitados a 100 itens.

### Visual e usabilidade

- **Bom:** paleta coerente; textos em português claros e simpáticos; estados vazios com ação ("Limpar filtros", "Explorar wheys").
- **Falta:** componente de diálogo de confirmação; *toasts* padronizados no admin; *skeletons* no carregamento (hoje só há texto ou *spinner*).
- **Errado:**
  - estilos inline extensos (`meus-pedidos.ts` tem todo o CSS em uma linha);
  - cores do admin (`#e93670`) diferentes do rosa da loja (`#bc2457`);
  - `<title>` padrão do `index.html` é "AuraFit | Administração" (aparece antes do roteador aplicar o título).
- **Não verificado:** responsividade real no celular (sem navegador nesta avaliação).

### Acessibilidade (WCAG 2.1 AA)

- **Bom:** `lang="pt-BR"`; *skip link*; rótulos na maioria dos campos; `aria-label` em botões de ícone; `aria-live` no carregamento; `role="alert"` nos erros; foco visível nos campos de autenticação.
- **Falta ou está errado:**
  - erros de campo sem `aria-describedby`/`aria-invalid`;
  - foco não vai para o erro;
  - `<select>` de ordenação com `aria-label` e `<label>` ao mesmo tempo (redundante);
  - cabeçalhos de tabela sem `scope`;
  - paginação sem `aria-current`;
  - *toast* que some em 4 s (WCAG 2.2.1: dar tempo ou permitir pausar);
  - `confirm()` nativo;
  - contraste a medir: `#7b8493` sobre branco em textos de 12 px no admin fica perto de 4,0:1, **abaixo de 4,5:1**;
  - ícones decorativos corretos (`alt=""`), mas há `alt="Editar"` em imagem dentro de link que já tem `title` (preferir `aria-label` no link).

### Desempenho

- **Bom:** *lazy loading* por rota; chunk principal de cerca de 293 KB; gzip e cache *immutable* para JS e CSS com *hash*; índices nas FKs.
- **Errado:**
  - imagens de `public/` em PNG enormes: `whey-hero.png` 1,9 MB, `whey-pouch.png` 1,6 MB, `logo-aurafit.png` 956 KB (o logo aparece em 48 px);
  - a loja baixa todos os produtos;
  - `GET /produtos` sem limite de `pageSize`;
  - a imagem do produto é servida pela API lendo o S3 inteiro a cada requisição com `Cache-Control: no-cache`, embora a URL já seja versionada (`?v=`), o que permitiria `max-age=31536000, immutable` ([ProdutoImagemResource.java:37](../back/src/main/java/br/unitins/tp2/resource/ProdutoImagemResource.java#L37));
  - `Pedido.itens` com `EAGER`;
  - sem índice em `pedido.status/datahora` nem em `lower(nome)`.

### SEO e compartilhamento

- **Falta:**
  - `meta description`;
  - Open Graph e Twitter Card;
  - `robots.txt`;
  - `sitemap.xml` (hoje devolve o HTML do SPA com 200);
  - títulos por produto (todas as páginas da loja usam "AuraFit | Whey protein");
  - URL amigável (`/loja/produto/12` → `/loja/produto/12-whey-isolado-chocolate-900g`);
  - dados estruturados `schema.org/Product` com `offers`;
  - `canonical`.
- **Limitação:** SPA sem SSR. Para Open Graph funcionar em WhatsApp e redes sociais, seria preciso SSR (`@angular/ssr`) ou pré-renderização das páginas de produto. Para o trabalho, títulos e meta tags com `Title`/`Meta` do Angular e um sitemap gerado pela API já contam pontos.

### Segurança e LGPD

- **Bom:**
  - autorização por perfil no back-end (`@RolesAllowed`), não só no front;
  - Keycloak guarda as senhas;
  - CSP restritiva e cabeçalhos de segurança;
  - Nginx como único serviço exposto;
  - Swagger e `/q` bloqueados em produção;
  - `returnUrl` seguro;
  - DTOs de usuário sem senha e `toString` protegido;
  - pedido de outro cliente devolve 404.
- **Falta ou está errado:** ver a seção 6 (S1 a S6). Também faltam:
  - política de privacidade e termos;
  - consentimento no cadastro (checkbox e registro de data);
  - aviso de armazenamento local (o carrinho usa `localStorage`; não é cookie de rastreamento, então basta um aviso, sem banner de cookies, desde que não haja analytics);
  - meios para o titular acessar, corrigir e excluir os dados.

### Qualidade do código

- **Bom:**
  - camadas claras (resource, service, repository, DTO);
  - `Problem` (RFC 7807) padronizado;
  - fakes para serviços externos;
  - 49 testes `@Test` no back-end e 42 casos `it()` no front-end;
  - código Angular moderno (signals, standalone, controle de fluxo `@if`/`@for`).
- **Errado ou a melhorar:**
  - componente `Loja` monolítico;
  - estilos inline;
  - `ProdutoServiceImpl` com nomes totalmente qualificados no meio do código;
  - mistura de entidades com campos públicos (`Cliente`, `Pedido`) e com *getters* (`Produto`, `Marca`);
  - `PedidoService` sem interface (os outros services têm);
  - envelope de paginação inconsistente (marcas e categorias devolvem lista);
  - mensagens sem acento no back-end ("nao encontrado").
- **Testes que faltam:** `AdminPedidos`, `Login`, `Registro`, `MeusPedidos`, guards e interceptor; paginação inválida; vitrine pública sem inativos; exclusão de cliente com pedidos.
- **Documentação desatualizada:** o `AGENTS.md` da raiz diz que "a administração ainda não tem controle de acesso efetivo" e "não implemente login… pedidos", mas o código já tem Keycloak, `@RolesAllowed` e pedidos. O `front/AGENTS.md` diz que as URLs apontam para `http://localhost:8080`, mas hoje vêm de `environment.apiBaseUrl`. Vale atualizar para não confundir quem implementar.

---

## 6. Problemas encontrados, por gravidade

| ID | Gravidade | Problema | Onde |
|---|---|---|---|
| S1 | **Alta** | Login sem proteção contra força bruta (Keycloak sem `bruteForceProtected`, Nginx sem `limit_req`); 12 tentativas seguidas sem efeito | `keycloak/aurafit-realm.json`, [deploy/nginx/default.conf](../deploy/nginx/default.conf) |
| S2 | **Alta** | API pública de produtos devolve **inativos**, **estoque exato** e **nomes dos fornecedores** (dado interno de compras) | [ProdutoResource.java:34-59](../back/src/main/java/br/unitins/tp2/resource/ProdutoResource.java#L34-L59), [ProdutoResponseDTO.java:16-31](../back/src/main/java/br/unitins/tp2/dto/ProdutoResponseDTO.java#L16-L31) |
| P1 | **Alta** | A loja baixa o catálogo inteiro e filtra, busca, ordena e pagina no navegador; categoria e marca inativas são ignoradas | [loja.ts:82-111](../front/src/app/loja/loja.ts#L82-L111), [:164-188](../front/src/app/loja/loja.ts#L164-L188) |
| B1 | **Alta** | Criação de pedido aceita produto de categoria ou marca inativa | [PedidoService.java:67](../back/src/main/java/br/unitins/tp2/service/PedidoService.java#L67) |
| U1 | **Alta** | "Minha conta" é um *placeholder* e o checkout leva até ela; não há como corrigir o endereço de entrega | [loja.html:432](../front/src/app/loja/loja.html#L432), [:462-470](../front/src/app/loja/loja.html#L462-L470) |
| U2 | **Alta** | Não existe recuperação de senha | `login.html`, realm |
| B2 | Média | `GET /produtos?page=-1` devolve 500; `pageSize` sem limite em produtos, marcas e categorias | [ProdutoResource.java:36-38](../back/src/main/java/br/unitins/tp2/resource/ProdutoResource.java#L36-L38), [MarcaResource.java:34-36](../back/src/main/java/br/unitins/tp2/resource/MarcaResource.java#L34-L36), [CategoriaResource.java:34-36](../back/src/main/java/br/unitins/tp2/resource/CategoriaResource.java#L34-L36) |
| B3 | Média | Exclusão física de cliente com pedidos deve violar `fk_pedido_cliente` e virar erro genérico (não testado ao vivo) | [ClienteServiceImpl.java:29-36](../back/src/main/java/br/unitins/tp2/service/ClienteServiceImpl.java#L29-L36) |
| B4 | Média | Seletores de marca e categoria do formulário de produto cortados em 100 itens (`GET` sem paginação) | [marca.service.ts](../front/src/app/marcas/marca.service.ts), [MarcaResource.java:32-38](../back/src/main/java/br/unitins/tp2/resource/MarcaResource.java#L32-L38) |
| B5 | Média | `produto_fornecedor` sem chave primária: o banco permite vínculo duplicado (o service impede, o banco não) | [V1__schema_inicial.sql:123-128](../back/src/main/resources/db/migration/V1__schema_inicial.sql#L123-L128) |
| B6 | Média | Marcar como enviado não registra data; reenvio devolve 200 silencioso; sem desfazer | [PedidoService.java:116-121](../back/src/main/java/br/unitins/tp2/service/PedidoService.java#L116-L121) |
| U3 | Média | Admin de pedidos sem subtotal por item, frete e filtro de período | [admin-pedidos.html:15-16](../front/src/app/admin/admin-pedidos.html#L15-L16) |
| U4 | Média | Mensagens de validação do login em inglês | [AuthDTOs.java:14-18](../back/src/main/java/br/unitins/tp2/dto/AuthDTOs.java#L14-L18) |
| D1 | Média | Imagens estáticas de 4,4 MB em PNG | `front/public/*.png` |
| D2 | Média | Imagem de produto com `no-cache` apesar da URL versionada | [ProdutoImagemResource.java:37](../back/src/main/java/br/unitins/tp2/resource/ProdutoImagemResource.java#L37) |
| SEO1 | Média | `<title>` padrão "Administração"; sem meta description e Open Graph; `sitemap.xml` falso | [front/src/index.html](../front/src/index.html) |
| A11Y1 | Média | Erros de formulário não associados aos campos; foco não gerenciado; contraste `#7b8493` em 12 px | `auth/*.html`, `admin-pedidos.scss` |
| U5 | Baixa | Filtros da vitrine incluem valores de produtos inativos | [loja.ts:73-78](../front/src/app/loja/loja.ts#L73-L78) |
| U6 | Baixa | Frete (14,90/29,90) e prazos duplicados no front e no back | [loja.ts:56](../front/src/app/loja/loja.ts#L56), [loja.html:435-436](../front/src/app/loja/loja.html#L435-L436), [PedidoService.java:37-38](../back/src/main/java/br/unitins/tp2/service/PedidoService.java#L37-L38) |
| U7 | Baixa | Dois "Ver loja" no admin, ícones repetidos no menu, `status-dot` sem significado | [admin-layout.html:10-36](../front/src/app/admin/admin-layout.html#L10-L36) |
| U8 | Baixa | Variante atual some do seletor quando o produto está inativo | [loja.ts:126-136](../front/src/app/loja/loja.ts#L126-L136) |
| Q1 | Baixa | `AGENTS.md` da raiz e do front desatualizados em relação a login, pedidos e URL da API | `AGENTS.md`, `front/AGENTS.md` |

---

## 7. Recursos que faltam, comparados com o mercado

Lojas consultadas em 08/12/2026: Growth (gsuplementos.com.br), Max Titanium (maxtitanium.com.br), Integralmedica (integralmedica.com.br) e Dux (duxhumanhealth.com). Os recursos foram descritos sem copiar textos nem identidade visual. A busca pela página não captura tudo (conteúdo carregado depois ou truncado).

| Recurso | Growth | Max Titanium | Integralmedica | Dux | AuraFit |
|---|---|---|---|---|---|
| Frete grátis acima de um valor | ✅ | ✅ | ✅ | aviso de pedido mínimo | ❌ |
| Cálculo de frete por CEP | seletor de estado | seletor de região | não visto | ✅ | ❌ (só consulta endereço) |
| Desconto no Pix ou boleto | ✅ | ✅ | ✅ | não visto | ❌ |
| Parcelamento | ✅ até 6x | ✅ | ✅ | ✅ | ❌ |
| Cupons | não visto | não visto | ✅ | ✅ | ❌ |
| Kits e combos | ✅ | ✅ (com brinde) | ✅ | ✅ | ❌ |
| Avaliações de clientes | ✅ | ✅ | não visto | ✅ | ❌ |
| Cashback ou fidelidade | ✅ | ✅ | ✅ | não visto | ❌ |
| Assinatura (compra recorrente) | não visto | ✅ | ✅ | não visto | ❌ |
| Favoritos | ✅ | não visto | ✅ | não visto | ✅ (local) |
| Avise-me quando voltar | não visto | não visto | ✅ | indicador de esgotado | ❌ |
| Mais vendidos e lançamentos | ✅ | ✅ | ✅ | ✅ | ❌ |
| Navegação por objetivo | por benefício | ✅ | ✅ | não visto | ❌ |
| Calculadora | ✅ (whey) | não visto | não visto | não visto | ❌ |
| Atendimento com nutricionista | ✅ | não visto | não visto | não visto | ❌ |
| Blog e receitas | ✅ | ✅ | ✅ | não visto | ❌ |
| Rastreamento de pedido | não visto | ✅ | ✅ | não visto | ✅ status interno |
| Variações de sabor e tamanho | ✅ | ✅ | ✅ | ✅ | ✅ (sabor e peso) |

**O que nenhuma delas faz bem (as oportunidades da AuraFit)**

Todas são lojas de **marca própria**: comparar com a concorrência não interessa a elas. Por isso:

1. **Custo por grama de proteína e ordenação por custo-benefício entre marcas**: nenhuma oferece.
2. **Comparador lado a lado** com dados nutricionais padronizados por porção: nenhuma oferece.
3. **Filtro por restrição alimentar e alérgenos** (sem lactose, vegano, sem soja): elas filtram por "objetivo", não por restrição.
4. **Previsão de fim do pote e recompra com 1 clique**: só as assinaturas se aproximam, mas exigem compromisso.
5. **Tabela nutricional estruturada e pesquisável**: em geral vem como imagem do rótulo (não verificado em todas).
6. **Transparência da fonte dos dados**: com "dados do rótulo, importados do Open Food Facts e revisados em [data]", a AuraFit vira a loja multimarcas "honesta".

**O que não vale perseguir no trabalho:** parcelamento e Pix reais, cashback, assinatura, atendimento com nutricionista e marketplace. São caros, dependem de integrações financeiras e esbarram nas regras do projeto.

---

## 8. Tabela de melhorias

| # | Melhoria | Área | Impacto | Esforço | Prioridade |
|---|---|---|---|---|---|
| 1 | Regra de produto vendável no back-end: vitrine pública sem inativos, categoria e marca inativas, pedido validando tudo, DTO público sem fornecedores e estoque exato (e) | back, loja | Alto | M | **P1** |
| 2 | Tabela nutricional híbrida com GTIN, cadastro no admin, importação do OFF e exibição na loja (d) | back, admin, loja | Alto | M/G | **P1** |
| 3 | Admin de pedidos: período, tipo, atrasados, ordenação, subtotal e frete, `dataEnvio`, 409 no reenvio, índices (c) | back, admin | Alto | M | **P1** |
| 4 | Fornecedores: filtros (nome/CNPJ, UF, cidade, ativo), ordenação, tamanho de página, inativação (g) | back, admin | Médio | M | **P1** |
| 5 | Marca × Categoria N:N com filtro no formulário de produto (f) | back, admin, loja | Médio | M | **P1** |
| 6 | Login e cadastro: recuperação de senha (Keycloak + Mailpit), força bruta, acessibilidade, mensagens em português (a) | back, loja, infra | Alto | M | **P1** |
| 7 | Botão "Ver loja" único, barra "modo administrador" na loja, menu reorganizado (b) | admin, loja | Médio | P | **P1** |
| 8 | "Minha conta": ver e editar dados e endereço, trocar senha | loja, back | Alto | M | **P1** |
| 9 | Paginação validada (`@Min`/`@Max`) em produtos, marcas e categorias; endpoint de opções sem corte em 100 | back, admin | Médio | P | **P1** |
| 10 | Seed de demonstração com dados fictícios identificados | infra | Alto | P/M | **P1** |
| 11 | Raio-X, ordenação por custo-benefício, filtros por restrição | loja | Alto | P | **P2** |
| 12 | Comparador lado a lado | loja | Alto | M | **P2** |
| 13 | Calculadora de proteína, "seu pote acaba em…" e repetir pedido | loja | Alto | P/M | **P2** |
| 14 | Dashboard admin com indicadores e estoque baixo | back, admin | Alto | M | **P2** |
| 15 | E-mails de pedido e envio no Mailpit | back, infra | Médio | P/M | **P2** |
| 16 | Status do pedido em tempo real (SSE) | back, loja, admin, infra | Médio | M | **P2** |
| 17 | CI no GitHub Actions e Playwright (5 fluxos) | infra | Alto (professor) | M | **P2** |
| 18 | Imagens otimizadas (WebP estático, cache *immutable* na imagem do produto) | loja, back | Médio | P/M | **P2** |
| 19 | SEO: títulos e meta por página, `robots.txt`, sitemap pela API, JSON-LD de produto | loja, back | Médio | P/M | **P2** |
| 20 | Rate limiting no Nginx | infra | Médio | P | **P2** |
| 21 | LGPD: política de privacidade, consentimento no cadastro, aviso de armazenamento local | loja | Médio | P | **P2** |
| 22 | Exclusão de cliente com pedidos devolvendo 422 e inativação | back | Médio | P | **P2** |
| 23 | PK em `produto_fornecedor` (migration) | back | Baixo | P | **P3** |
| 24 | Prazo e frete estimados por CEP na página do produto (com valores vindos da API) | loja, back | Médio | P | **P3** |
| 25 | Código de barras pela câmera com HTTPS local | admin, loja, infra | Médio | M | **P3** |
| 26 | Busca tolerante a erros (`pg_trgm`/`unaccent`) no servidor | back | Médio | M | **P3** |
| 27 | Avaliações verificadas e avise-me | loja, back | Médio | M | **P3** |
| 28 | PWA | loja | Baixo/Médio | P | **P3** |
| 29 | Exportação CSV e impressão de pedido | admin | Baixo | P | **P3** |
| 30 | Auditoria | back, admin | Médio | M | **P3** |
| 31 | Observabilidade (Prometheus e Grafana) | infra | Médio (professor) | M | **P3** |
| 32 | Quebrar o componente `Loja` em páginas (catálogo, detalhe, carrinho, checkout, conta) | loja | Médio (manutenção) | M | **P3** |
| 33 | Atualizar `AGENTS.md` (raiz e front) com o estado real | docs | Baixo | P | **P3** |

---

## 9. Plano em 3 fases

Estimativas em dias de uma pessoa, já com testes. **Cabe no prazo de um trabalho acadêmico (3 a 4 semanas, 3 pessoas): as fases 1 e 2.** A fase 3 é bônus.

### Fase 1: itens obrigatórios e correções (8 a 11 dias-pessoa)

Ordem sugerida, por dependências:

1. **Base:**
   - validação de paginação e endpoints de opções (#9);
   - migrations de índices e PK de `produto_fornecedor` (#23 adiantado, porque é pequeno);
   - seed de demonstração (#10). A seed vem antes de tudo, para todos testarem com dados.
2. **e) Inatividade** (#1): muda o contrato público de produtos, então entra cedo, antes dos diferenciais da loja.
3. **f) Marca × Categoria** (#5) e **g) Fornecedores** (#4): podem andar em paralelo.
4. **c) Pedidos no admin** (#3).
5. **d) Tabela nutricional** (#2): primeiro o cadastro manual e a exibição; depois a importação do OFF.
6. **a) Login** (#6), com o Mailpit adiantado, e **b) "Ver loja"** (#7).
7. **"Minha conta"** (#8) e exclusão de cliente com pedidos (#22).

**Divisão sugerida para 3 pessoas:** (A) back-end de e, f, g e c; (B) front-end admin de b, c, f e g; (C) item d de ponta a ponta, mais a e "Minha conta".

### Fase 2: pacote vencedor (9 a 12 dias-pessoa)

1. Raio-X, ordenação por custo-benefício e filtros por restrição (#11).
2. Comparador (#12).
3. Calculadora, "seu pote acaba em…" e repetir pedido (#13).
4. Dashboard admin (#14).
5. E-mails no Mailpit (#15) e SSE (#16).
6. CI e Playwright (#17). Configurar o CI **no início** da fase e escrever os testes Playwright no fim, sobre as telas prontas.
7. Ajustes de desempenho, SEO, LGPD e rate limiting (#18 a #21).
8. Ensaio da apresentação: roteiro com duas janelas (cliente e admin), Mailpit aberto, Lighthouse antes e depois e selo do CI.

### Fase 3: extras, se sobrar tempo

Código de barras pela câmera com HTTPS local (#25), busca tolerante a erros (#26), avaliações e avise-me (#27), PWA (#28), CSV e impressão (#29), auditoria (#30), observabilidade (#31), refatoração do componente `Loja` (#32) e documentação (#33).

**Não recomendado:** assistente com IA (custo, risco de informação nutricional incorreta, depende da rede na apresentação), Pix ou pagamento simulado (conflita com as regras do projeto) e kits (modelo de dados caro).

---

## 10. Lembretes técnicos

- **Banco:** qualquer mudança exige uma **nova migration Flyway** (`V2__...`, `V3__...`) em `back/src/main/resources/db/migration`. **Nunca edite a `V1__schema_inicial.sql`**: o Flyway valida os *checksums* e a API não sobe.
  - Em produção, o Hibernate roda com `validate`: entidade e migration precisam bater exatamente.
  - Em dev, o perfil usa `update`, e em test, `drop-and-create`. Passar nos testes **não prova** que a migration está certa: suba a VPS local (`docker compose up -d --build`) e confira `docker compose logs api | grep -i flyway`.
  - Faça backup antes (`bash deploy/scripts/backup-db.sh`).
- **Chaves de APIs externas:** vão no `.env` (com nome documentado no `.env.example`, sem valor) e entram na API por `${VARIAVEL}` no `application.properties`. **Nunca vão para o Git.** O Open Food Facts não exige chave, mas pede um `User-Agent` identificando a aplicação. Se a USDA for usada, a chave vai para o `.env`.
- **Novos serviços** (Mailpit, Prometheus, Grafana, TACO): entram na rede `interna` do `docker-compose.yml`, **sem `ports:`**. Só o **Nginx** continua publicado. Interfaces web de apoio, se necessárias, passam por um `location` do Nginx com restrição (senha ou IP). A API já tem saída para a internet pela rede `borda` (é assim que acessa o ViaCEP e acessaria o Open Food Facts).
- **Câmera e PWA:** exigem mudar `Permissions-Policy` (hoje `camera=()`) e HTTPS para uso em outro aparelho.
- **Contratos:** ao mudar DTOs, ajustar juntos DTO Java, model e service Angular, formulários e testes das duas aplicações. Preserve a semântica de `null` × `[]` em listas de IDs.
- **Dados:** demonstrações e testes com dados fictícios identificados; não inventar avaliações, descontos, selos ou benefícios nutricionais; dados nutricionais sempre "conforme rótulo".
- **Testes:** rode `.\mvnw.cmd test '-Dquarkus.http.test-port=8082'` só depois de conferir que o perfil test aponta para o schema `aurafit_test`. No front: `npm test -- --watch=false` e `npm run build`.

---

### Fontes externas consultadas

- Open Food Facts API: `world.openfoodfacts.org/api/v2/product/{ean}.json` e busca `cgi/search.pl` (consultas feitas em 08/12/2026)
- USDA FoodData Central: `api.nal.usda.gov/fdc/v1/foods/search` (`DEMO_KEY`)
- TACO API (raulfdm): https://github.com/raulfdm/taco-api
- Growth Supplements: https://www.gsuplementos.com.br/
- Max Titanium: https://www.maxtitanium.com.br/
- Integralmedica: https://www.integralmedica.com.br/
- Dux: https://www.duxhumanhealth.com/
- Reclame Aqui sobre o cashback da Growth: https://www.reclameaqui.com.br/empresa/growth-supplementos/conteudos/cashback-g-pontos-programa-de-pontos-da-growth_IllYHh3u-JvevrGg/
