# Frontend AuraFit

Leia tambem `../AGENTS.md`. Estas instrucoes se aplicam a `front/`.

## Base e estrutura
- A configuracao atual usa Angular 22.1, TypeScript 6.0, RxJS 7.8, SCSS, Vitest e jsdom. Confira `package.json` e o lockfile antes de atualizar versoes.
- Use componentes standalone e os padroes locais de signals, injecao e formularios reativos. Preserve a organizacao por funcionalidade; nao mova tudo para pastas globais de components/models/services.
- `app.routes.ts` separa `/admin`, `/loja`, `/login`, `/registro` e `/acesso-negado`; cada area tem suas rotas. `admin/admin-layout.*` concentra menu e layout administrativo.
- `/admin` inicia em Visao geral; dashboard e relatorios sao rotas ADMIN. A loja usa `CookiesService` (decisao versionada no navegador) e `SeoService` para metadados e JSON-LD; comentarios ou dados do usuario nunca entram em `innerHTML`.
- Preserve os redirecionamentos legados definidos no roteador, links de cancelar/voltar/editar e parametros de IDs. Nao suponha que todas as entidades tenham alias legado.
- A raiz abre a loja. Nao exponha ferramentas administrativas na navegacao de clientes; atalhos para o painel so aparecem para quem tem a role `ADMIN`.

## Autenticacao e sessao
- `auth/auth.service.ts` chama somente a API (`/auth/login`, `/auth/registro`, `/auth/refresh`, `/auth/logout`, `/auth/me`); o navegador nao fala com o Keycloak.
- O access token fica em memoria; o refresh token fica em `sessionStorage` (por aba) e a sessao e restaurada no `provideAppInitializer`. Abrir uma nova aba sem `opener` nao herda a sessao. Nunca guarde senha no navegador nem mova tokens para `localStorage` sem decisao explicita.
- `auth.interceptor.ts` envia o bearer apenas para a URL da API, tenta um refresh apos 401 e leva a `/acesso-negado` em 403. Refresh recusado encerra a sessao; 429 no refresh (limite do Nginx, mais folgado que o do login) so falha a chamada e mantem a sessao.
- `authGuard`, `roleGuard` (com `data.roles`) e `guestGuard` protegem as rotas. Eles melhoram a navegacao, mas a autorizacao real e a do back-end.
- `/admin` exige `ADMIN`; `/loja/checkout` e `/loja/meus-pedidos` exigem `CLIENTE`.

## Dados e formularios
- Use services HTTP para comunicacao com a API. Nao coloque requisicoes em templates; novas chamadas devem seguir os services existentes.
- A URL da API vem de `src/environments/`: `http://localhost:8080` em desenvolvimento (`ng serve`) e `/api` no build de producao, atras do Nginx da VPS. Use `API_BASE_URL` de `auth/auth.service.ts`; nao escreva hosts ou portas nos services. Ao mudar origem ou porta, revise CORS no back-end.
- Mantenha models e payloads coerentes com os DTOs Java; null, campo omitido e lista vazia podem ter efeitos diferentes.
- Use Reactive Forms, validacoes e mensagens por campo. Mostre erros da API com os helpers de `shared/`; validacao no navegador nao substitui a do servidor.
- Reutilize `DocumentoMask` e `DocumentoPipe` de `shared/documento-mask.ts`. Mascara nao valida digitos verificadores nem situacao cadastral.
- Em edicao, preserve os dados e vinculos carregados, inclusive opcoes inativas. Nao substitua silenciosamente selecoes por valores padrao.
- Carregue todas as paginas necessarias para seletores; nao corte opcoes na primeira pagina. Fornecedores usam `listarOpcoes()`.
- Para fornecedores do produto, envie IDs selecionados; lista vazia remove vinculos. Nao transforme uma falha de carregamento em lista vazia enviada ao salvar.
- Trate carregamento, erro, ausencia de resultados, salvamento e exclusao/inativacao; evite submissao repetida e bloqueie salvamento quando a carga inicial falhar.
- Preserve busca ao digitar com cancelamento de requisicoes anteriores. Reinicie a pagina ao mudar filtro e ajuste-a ao remover o ultimo item.
- Teste CEP valido, inexistente e indisponivel; nao mantenha municipio/UF confirmados para um CEP que foi alterado.

## Importacao do Open Food Facts (admin)
- No formulario do produto, "Buscar no Open Food Facts" (GTIN valido) abre `produtos/importacao-off-painel.ts`: comparacao atual x importado, avisos de sanidade, alergenicos fora da lista destacados, atribuicao ODbL. So "Aplicar ao formulario" altera os campos; nada e gravado ate salvar o produto. Regras puras em `produtos/importacao-off.ts`: sem a porcao, pede a porcao do rotulo e calcula pela tabela por 100 g; selos so viram "Sim"; campos sem dados (ingredientes, alergenicos, medida caseira) mantem o atual.

## Loja, carrinho e pedidos
- Carrinho e favoritos persistem no `localStorage` por ID de produto; nao os apresente como sincronizados com a conta.
- A loja usa so a API publica `/vitrine` (`loja/vitrine.service.ts`): busca, filtros, ordenacao e paginacao no servidor, com o estado na URL; o carrinho e validado em `POST /vitrine/carrinho/validar`. Nao use `ProdutoService` (`/produtos`, somente ADMIN) na loja.
- O checkout cria um pedido real na API (`pedidos/pedido.service.ts`) com entrega NORMAL ou RAPIDA, usando o endereco do cadastro do cliente. Frete e prazo vem da tabela de frete da API (`GET /pedidos/opcoes-entrega` mostra as faixas nacionais; o valor cobrado usa a UF do cadastro e o peso do pedido); nao fixe valores no front. A tabela e o frete gratis sao editados em `/admin/fretes` (`fretes/`) e os cupons em `/admin/cupons` (`cupons/`; datas AAAA-MM-DD sem passar por `Date`); produto ativo sem peso aparece na lista do admin como "Sem peso: fora da loja". O back-end valida produto e estoque e e a fonte de verdade de frete, prazo e total.
- **Pagamento:** O pagamento usa o Mercado Pago em modo teste (sandbox), pelo Checkout Transparente/API Orders. Dados de cartão nunca passam pelo back-end nem são armazenados: só o token do Mercado Pago, a bandeira e os 4 últimos dígitos. Credenciais só no .env. O valor cobrado é sempre calculado pelo back-end. No front, a SDK JS v2 do Mercado Pago (Payment Brick ou Card Payment Brick) serve so para gerar o token do cartao; o numero do cartao nunca vai para a nossa API. O `GatewaySimulado` (escolhido por `PAGAMENTO_GATEWAY` no `.env`) existe para demonstracao e para os testes automaticos; quando ele estiver ativo, a interface mostra o selo "modo demonstracao". Nenhum status de pagamento pode ser mostrado sem vir do gateway configurado. Estado atual (commit 7 da Fase 2.6): o checkout cota o frete pelo CEP do cliente, aplica cupom e, depois de criar o pedido, mostra o componente `app-pagamento-pedido` (Pix com QR e verificacao, cartao pelo Card Payment Brick ou cartoes de teste no modo demonstracao, boleto); "Meus pedidos" mostra o mesmo componente enquanto o pedido aguarda pagamento.
- "Meus pedidos" mostra apenas os pedidos do cliente autenticado; a administracao acompanha pedidos em `/admin/pedidos`. Rotulos dos status em `STATUS_PEDIDO`/`rotuloStatus` (`pedidos/pedido.service.ts`); "Marcar enviado" so para `podeSerEnviado` (PAGO ou PENDENTE antigo), a mesma regra da API. O contador "A enviar" filtra PAGO.
- `/admin/pedidos`: filtros, ordem, pagina e tamanho na URL; contadores de `GET /pedidos/resumo`; "atrasado" usa a data de hoje em America/Sao_Paulo (`estaAtrasado`, mesma regra da API). O detalhe fica em `/admin/pedidos/:id` (linha do tempo, itens com subtotal, impressao). Marcar como enviado passa pelo dialogo `shared/confirmacao.ts` (`<dialog>` modal) em vez de `confirm()`; o 409 mostra a mensagem da API e recarrega.

## Interface
- Preserve logo, rosa como destaque, verde-menta como apoio, branco/cinza-claro e textos grafite.
- Use os icones Lucide existentes em `public/icons/` (ou novos icones Lucide no mesmo formato), labels associados, nomes acessiveis para botoes, foco visivel e navegacao por teclado.
- Mantenha telas administrativas claras e funcionais, sem composicao promocional. Nao coloque referencias academicas ou explicacoes tecnicas na interface.
- Verifique desktop e celular (375 px), especialmente tabelas, formularios, seletores e mensagens longas. Evite sobreposicao, corte de texto e mudancas de layout no carregamento.
- Respeite movimento reduzido. Nao adicione animacoes pesadas, sombras ou gradientes excessivos.
- Imagens conceituais devem permanecer identificadas como ilustrativas. Nao invente avaliacoes (so de compradores reais), descontos (so cupons do admin), selos, beneficios nutricionais ou condicoes comerciais.
- A loja prioriza sabor/peso estruturados e tem compatibilidade com nomes antigos; isso nao constitui um sistema completo de variacoes.

## Comandos e verificacao
Execute a partir de `front/`:

```powershell
npm ci
npm start -- --host 127.0.0.1
npm test -- --watch=false
npm run build
```

- A suite roda inteira de uma vez (`npm test -- --watch=false`). `vitest-base.config.ts` (lido por `runnerConfig: true` no `angular.json`) limita o Vitest a 3 workers: com um worker por nucleo, cada um com jsdom, a falta de memoria causava timeouts aleatorios de 5 s. Nao aumente o tempo limite para esconder lentidao.
- `npm ci` instala as dependencias do lockfile; nao e necessario repeti-lo em toda alteracao.
- Use o CLI local pelos scripts npm, sem exigir instalacao global.
- O acesso usual em desenvolvimento e `http://127.0.0.1:4200/loja` ou `/admin`; na VPS local, `http://localhost/loja`. Nao encerre um servidor desconhecido para liberar porta.
- O `Dockerfile` do front gera o build de producao servido pelo Nginx; mudancas em `public/` e em rotas afetam tambem `deploy/nginx/default.conf` (cache e `try_files`).
- Adicione testes de componentes, services e rotas conforme a mudanca. Use mocks HTTP e dados ficticios.
- Valide criar/editar, selecoes persistidas, cancelamento, filtros, paginacao e erros nos fluxos afetados.
- Em mudancas visuais, confira a interface no navegador em desktop e celular; build/testes nao substituem essa verificacao.


## Avaliacoes e privacidade (12/12/2026)
- A pagina de produto usa `AvaliacoesService`, apresenta resumo e pagina de avaliacoes aprovadas e so mostra formulario quando a API confirma compra elegivel. Comentarios ficam em interpolacao de texto; nao usar `innerHTML`.
- A tela ADMIN `/admin/avaliacoes` filtra status e atualiza a avaliacao depois de aprovar ou confirmar ocultacao.
- Em Minha conta, exportacao usa resposta Blob autenticada; exclusao exige senha e confirmacao, limpa sessao local e navega para a despedida. A API impede exclusao com pedido aguardando pagamento ou envio.
