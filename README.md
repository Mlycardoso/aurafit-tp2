<p align="center">
  <img src="front/public/logo-aurafit.png" alt="Logo AuraFit" width="200" />
</p>

<h1 align="center">AuraFit</h1>

<p align="center">
  Uma experiência dedicada ao whey protein.
</p>

<p align="center">
  Angular · Quarkus · PostgreSQL
</p>

## Sobre

A AuraFit é uma plataforma web para uma loja especializada exclusivamente em whey protein. Reúne uma vitrine de produtos e uma área administrativa para organizar o catálogo e gerenciar clientes e usuários.

A identidade visual combina rosa, verde-menta e superfícies claras, com foco na apresentação dos produtos e na facilidade de navegação.

**Status:** loja e administração com autenticação Keycloak, criação e acompanhamento de pedidos, e e-mails transacionais (Fase 2.5): boas-vindas, pedido recebido, pedido enviado, recuperação e alteração de senha.

**Pagamento (Fase 2.6):** checkout com frete por CEP, cupom e pagamento na própria tela, usando o Mercado Pago em modo teste (sandbox), pelo Checkout Transparente/API Orders (Pix, cartão de crédito e boleto), junto com o frete por tabela e os cupons.

- Dados de cartão nunca passam pelo back-end nem são armazenados: só o token do Mercado Pago, a bandeira e os 4 últimos dígitos.
- Credenciais só no `.env`.
- O valor cobrado é sempre calculado pelo back-end, e nenhum status de pagamento aparece sem vir do gateway configurado.
- O gateway simulado (`PAGAMENTO_GATEWAY` no `.env`) serve para demonstração e testes; com ele ativo, a interface mostra o selo "modo demonstração".

**O que existe hoje:**

- **Checkout e pagamento:** Mercado Pago em sandbox (Pix com QR e copia-e-cola, cartão pelo Card Payment Brick, boleto) e um gateway simulado para demonstração e testes. O pedido reserva o estoque e o cupom até o pagamento e expira se não for pago no prazo.
- **Frete:** tabela por UF e faixa de peso, com entrega Normal ou Rápida e frete grátis configurável no admin.
- **Cupons:** cadastrados pelo admin, validados no checkout e com limite de uso.
- **E-mails:** a API publica eventos no RabbitMQ; o serviço `notificacoes/` envia os e-mails (no ambiente local, para o Mailpit).
- **Recuperação de senha:** link por e-mail, válido por 30 minutos e de uso único.
- **Visual novo (Fase 3.5):** cabeçalho com busca e ícones de Conta, Favoritos e Carrinho; cards por sabor; nova home; telas de acesso em duas colunas; menu do admin agrupado.

### Como demonstrar

1. **Pix aprovado (sandbox):** crie uma conta de cliente cujo primeiro nome seja `APRO` (por exemplo, "APRO Teste"). O Pix gerado é aprovado sozinho em alguns segundos; use "Verificar pagamento".
2. **Cartão:** use o Visa de teste `4235 6477 2802 5682`, CVV `123`, validade futura. Com o titular `APRO` o cartão é aprovado; com `OTHE` é recusado.
3. **Boleto:** informe um CPF válido. O boleto é gerado com link e linha digitável e fica pendente.
4. **Sem internet:** no `.env`, troque para `PAGAMENTO_GATEWAY=simulado` e recrie a API (`docker compose up -d api`). A tela passa a mostrar o selo "modo demonstração", com cartões de teste próprios.

## Recursos Atuais

### Administração

- Gestão de produtos, categorias, marcas, clientes e usuários.
- Pesquisa por nome, paginação e edição dos cadastros.
- Produtos vinculados a categorias, marcas e fornecedores, com preço, estoque, SKU único, sabor e peso em gramas.
- Inativação e reativação de produtos, preservando os cadastros e seus vínculos.
- Consulta de endereço por CEP, com município e estado estruturados.
- Validações no front-end e no back-end.
- Autorização administrativa por role ADMIN via Keycloak.
- Cadastro e gerenciamento de usuários sincronizados com o Keycloak; senhas não ficam no banco da loja.

### Loja

- Catálogo integrado à API pública `/vitrine`, com busca ao digitar, filtros, ordenação e paginação no servidor (estado na URL) e carrinho conferido pela API.
- Página de produto com preço, disponibilidade e quantidade.
- Carrinho e favoritos armazenados no navegador.
- Consulta de endereço por CEP, seleção de entrega e finalização do pedido.
- Acompanhamento de pedidos pelo cliente e pela administração.
- "Minha conta": dados do cliente, troca de senha, exportacao dos dados pessoais em JSON e solicitacao de exclusao com confirmacao da senha atual; a exclusao anonimiza dados pessoais e preserva os pedidos.
- Recuperação de senha por link de uso único enviado por e-mail.
- E-mails transacionais pelo serviço `notificacoes`, via fila RabbitMQ (veja [docs/EMAILS.md](docs/EMAILS.md)).
- Interface adaptada para computador e celular.

As imagens conceituais de whey são ilustrativas. Consulte o [guia de autenticação Keycloak](KEYCLOAK.md), os [detalhes da loja](INTEGRACOES-LOJA.md) e o [guia S3](TRABALHO-05-S3.md).

## Admin, privacidade e SEO

O painel ADMIN abre na Visão geral, com indicadores de vendas e pedidos; Relatórios oferece filtros, gráficos acessíveis e exportações CSV/PDF. No detalhe de pedido pago, o ADMIN pode solicitar reembolso integral pelo gateway; o checkout e o histórico mostram o estado informado pelo gateway. A loja tem preferências locais de cookies, sitemap e metadados estruturados de produto. O webhook do Mercado Pago precisa de `MP_WEBHOOK_SECRET` configurado no `.env`; consulte [operação do webhook](docs/DEPLOY_VPS_LOCAL.md#webhook-do-mercado-pago).

## Tecnologias

| Camada | Tecnologias |
| --- | --- |
| Front-end | Angular 22, TypeScript, SCSS e RxJS |
| Back-end | Java 25, Quarkus e API REST |
| Persistência | PostgreSQL e Hibernate ORM com Panache |
| Mensageria e e-mail | RabbitMQ (outbox na API), serviço Quarkus `notificacoes`, templates Qute e SMTP (Mailpit na VPS local) |
| Documentação da API | OpenAPI e Swagger UI |
| Testes | Vitest, JUnit e RestAssured |

## Organização

```text
aurafit-tp2/
├── front/                 Aplicação Angular
│   ├── public/            Logo, imagens e ícones
│   └── src/app/
│       ├── admin/         Layout e rotas administrativas
│       ├── loja/          Vitrine e fluxo de compra
│       ├── produtos/      Componentes, model e service de produtos
│       ├── categorias/    Cadastro de categorias
│       ├── marcas/        Cadastro de marcas
│       ├── clientes/      Cadastro de clientes e endereço
│       ├── usuarios/      Cadastro de usuários e perfis
│       └── shared/        Recursos compartilhados
├── back/                  API Quarkus e testes de integração
├── notificacoes/          Serviço Quarkus de e-mails (fila -> SMTP)
└── deploy/                Nginx, RabbitMQ, Keycloak, Postgres e scripts da VPS local
```

Front-end, API e `notificacoes` são aplicações independentes, mantidas no mesmo repositório:

- o Angular se comunica com a API por HTTP;
- a API aplica as regras de negócio, acessa o PostgreSQL e publica os eventos de e-mail no RabbitMQ;
- o `notificacoes` consome esses eventos e envia os e-mails.

## Acesso Local

### VPS local (Docker Compose + Nginx)

Simulação de produção com o Nginx como único serviço publicado. No Git Bash, na raiz do projeto:

```bash
bash deploy/scripts/setup-vps.sh
docker compose up -d --build
```

Loja em `http://localhost/loja` e administração em `http://localhost/admin`. Administrador inicial: `admin@aurafit.local`, com a senha `AURAFIT_ADMIN_PASSWORD` do `.env` (troque com `bash deploy/scripts/trocar-senha-admin.sh`). Comandos de operação, backup, restauração, e-mails (fila, DLQ e Mailpit) e o checklist para a nuvem estão em [docs/DEPLOY_VPS_LOCAL.md](docs/DEPLOY_VPS_LOCAL.md). Para ver os e-mails capturados, suba os painéis locais com `docker compose -f docker-compose.yml -f compose.dev.yaml up -d` e abra `http://127.0.0.1:8025`.

### Execução pelo VS Code

Subida local no Windows/PowerShell, nesta ordem:

1. Inicie o Docker Desktop e o PostgreSQL local (banco `topicos2db`, usuário `topicos2`).
2. Na raiz, `./iniciar-storage.ps1`.
3. Na raiz, `./iniciar-keycloak.ps1` e depois `./configurar-keycloak.ps1`; a segunda etapa grava a configuração necessária em `back/.env` e exibe a senha do admin uma vez. Na primeira vez, rode também `./corrigir-perfil-keycloak.ps1` (sobrenome opcional no cadastro). Veja [KEYCLOAK.md](KEYCLOAK.md).
4. Em `back/`, `./mvnw.cmd quarkus:dev`. `DB_USERNAME`, `DB_PASSWORD` e `DB_URL` podem ser definidos no ambiente; os padrões são para desenvolvimento local. No modo dev o schema vem do Hibernate, não do Flyway; a cada subida, a API recria os vínculos marca/categoria a partir dos produtos existentes (a mesma carga da migration V3), sem duplicar.
5. Em `front/`, `npm start -- --host 127.0.0.1`.
6. Opcional, para os e-mails: `./iniciar-rabbitmq.ps1` na raiz (RabbitMQ e Mailpit locais) e `./mvnw.cmd quarkus:dev` em `notificacoes/` (porta 8081). Os e-mails aparecem em http://localhost:8025. Sem o RabbitMQ, a loja funciona normalmente e os e-mails esperam no outbox.

Para configurar storage e seus limites de upload, veja [TRABALHO-05-S3.md](TRABALHO-05-S3.md).
Se o login de uma instalação antiga falhar ao salvar o perfil `ADMIN`, consulte [Banco antigo: erro ao salvar o perfil ADMIN](KEYCLOAK.md#banco-antigo-erro-ao-salvar-o-perfil-admin).

| Área | Endereço |
| --- | --- |
| Loja | http://localhost:4200/loja |
| Administração | http://localhost:4200/admin (requer role ADMIN) |
| Swagger UI | http://localhost:8080/q/swagger-ui/ |
| Keycloak | http://127.0.0.1:8081 |
| Mailpit (opcional) | http://localhost:8025 |

O Keycloak usa volume persistente em modo de desenvolvimento. A configuração não deve ser exposta publicamente como produção.

Avaliações são permitidas uma vez por produto a clientes com pedido enviado e só aparecem na vitrine após aprovação do ADMIN. Em "Minha conta", o cliente pode exportar cadastro, pedidos, avaliações e cupons usados em JSON. A exclusão requer a senha atual, bloqueia pedidos aguardando pagamento ou envio e anonimiza os dados pessoais do cadastro e dos snapshots de entrega, preservando cidade, UF e os registros comerciais dos pedidos.
