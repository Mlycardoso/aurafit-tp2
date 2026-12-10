# Autenticação e autorização AuraFit

O fluxo é **Angular → API Quarkus → Keycloak**. O navegador só conversa com a API. O backend usa `aurafit-api` para password grant, refresh e logout e usa `aurafit-admin` service account para administrar contas.

## Subir no Windows

Pré-requisitos: Docker Desktop, PostgreSQL local acessível em `localhost:5432` com banco `topicos2db` e usuário `topicos2`, JDK 25, Node.js compatível com Angular 22 e npm.

1. Inicie o Docker Desktop e o PostgreSQL usado pelo projeto.
2. Na raiz, rode `./iniciar-storage.ps1` no PowerShell.
3. Rode `./iniciar-keycloak.ps1`. O script completa `back/.env` com valores aleatórios para o administrador master do Keycloak. O arquivo é ignorado pelo Git.
4. Aguarde o Keycloak abrir em `http://127.0.0.1:8081`; no primeiro início ele importa `keycloak/aurafit-realm.json`.
5. Rode `./configurar-keycloak.ps1`. O script lê as credenciais master de `back/.env`, obtém os secrets dos clients `aurafit-api` e `aurafit-admin` pela Admin REST API e grava esses valores no `.env`. Também define uma senha aleatória não temporária para `admin@aurafit.local`, grava-a em `AURAFIT_ADMIN_PASSWORD` e a exibe uma única vez no terminal. Guarde essa senha.
6. Rode `./corrigir-perfil-keycloak.ps1` uma vez (veja "Perfil de usuário" abaixo). Ele torna o sobrenome opcional; sem isso, o cadastro pela loja cria a conta mas o login seguinte falha.
7. Em `back/`, execute `./mvnw.cmd quarkus:dev`.
8. Em `front/`, execute `npm start -- --host 127.0.0.1` e acesse `http://127.0.0.1:4200`.

Como alternativa, os secrets podem ser copiados da console master em **Clients → aurafit-api/aurafit-admin → Credentials**. Defina a senha do admin em **Users → admin@aurafit.local → Credentials → Set password**. Deixe **Temporary** desligado. A ação **Update Password** não pode ficar ativa: o login do admin é intermediado pelo backend usando password grant, que não conclui logins com ações obrigatórias pendentes. A senha não é versionada.

O realm só é importado automaticamente na primeira subida, quando ainda não há realm persistido. Quem já possui o volume `keycloak_data` precisa remover manualmente a ação em **Users → admin@aurafit.local → Details → Required user actions**, ou recriar o volume (o que apaga os dados locais do Keycloak).

O Keycloak usa o modo `start-dev` com H2 no volume nomeado `keycloak_data`; não requer outro PostgreSQL e mantém o realm após reiniciar. As portas estão limitadas a `127.0.0.1`. Para desligar sem apagar os dados, rode `docker compose --env-file back/.env -f compose.keycloak.yaml down`. Evite `down -v`: isso apaga o realm e os usuários locais do Keycloak. O import só aplica automaticamente em um realm ainda inexistente.

## Perfil de usuário (sobrenome opcional)

O Keycloak 26 exige, por padrão, `firstName` e `lastName` para contas comuns. A loja pede só o "nome completo"; quando falta o sobrenome, o Keycloak marca a conta com VERIFY_PROFILE e o password grant do backend falha ("Account is not fully set up"). Por isso:

- A API separa o nome completo: a primeira palavra vai para `firstName` e o restante para `lastName`. Espaços extras são normalizados e acentos são preservados. Um nome sem sobrenome fica só com `firstName`.
- O perfil versionado em `deploy/keycloak/user-profile.json` mantém `firstName` obrigatório e torna `lastName` opcional.
- **VPS:** o `keycloak-init` aplica esse perfil a cada subida (`kcadm.sh update users/profile`), inclusive em realm já existente.
- **Desenvolvimento:** rode `./corrigir-perfil-keycloak.ps1` uma vez, com o Keycloak de `compose.keycloak.yaml` em execução. O script lê as credenciais master de `back/.env` sem exibi-las, copia o `user-profile.json` para o contêiner e executa o mesmo `kcadm.sh update users/profile`. Ele pode ser repetido sem efeito colateral. O `configurar-keycloak.ps1` não muda.

## Variáveis do backend

Os scripts definem identificadores e credenciais locais no `.env`; `configurar-keycloak.ps1` busca os secrets dos clients após o import.

| Variável | Valor padrão / origem |
| --- | --- |
| `KEYCLOAK_SERVER_URL` | `http://127.0.0.1:8081` |
| `KEYCLOAK_AUTH_SERVER_URL` | `http://127.0.0.1:8081/realms/aurafit` |
| `KEYCLOAK_REALM` | `aurafit` |
| `KEYCLOAK_API_CLIENT_ID` | `aurafit-api` |
| `KEYCLOAK_API_CLIENT_SECRET` | Secret exibido na console do client `aurafit-api` |
| `KEYCLOAK_ADMIN_CLIENT_ID` | `aurafit-admin` |
| `KEYCLOAK_ADMIN_CLIENT_SECRET` | Secret exibido na console do client `aurafit-admin` |
| `DB_USERNAME` / `DB_PASSWORD` / `DB_URL` | Usuário, senha e URL do PostgreSQL; padrões locais em `application.properties` |

## Banco antigo: erro ao salvar o perfil ADMIN

Se o log do Quarkus mostrar uma violação da constraint `usuario_perfis_perfil_check` ao salvar um usuário com perfil `ADMIN`, o banco pode ainda ter a regra CHECK da versão antiga do enum. O Hibernate atualiza tabelas existentes, mas não substitui essa constraint automaticamente.

Na inicialização, a aplicação agora verifica essa tabela no schema ativo, converte `ADMINISTRADOR` para `ADMIN`, remove perfis sem suporte e garante a constraint atual. Essa rotina é idempotente; em bancos novos ou sem a tabela, não há alteração. O SQL manual abaixo fica como alternativa para corrigir o banco antes de subir a aplicação ou para uma intervenção administrativa.

Para corrigir manualmente, conecte-se ao banco `topicos2db` como `topicos2` e execute o SQL abaixo, nesta ordem. A constraint antiga precisa ser removida antes de converter os valores; perfis antigos `ATENDENTE` são descartados porque esse perfil não existe mais no modelo.

```sql
ALTER TABLE usuario_perfis DROP CONSTRAINT IF EXISTS usuario_perfis_perfil_check;
UPDATE usuario_perfis SET perfil = 'ADMIN' WHERE perfil = 'ADMINISTRADOR';
DELETE FROM usuario_perfis WHERE perfil NOT IN ('ADMIN', 'CLIENTE');
ALTER TABLE usuario_perfis ADD CONSTRAINT usuario_perfis_perfil_check CHECK (perfil IN ('ADMIN', 'CLIENTE'));
```

No Windows PowerShell, substitua `<versão>` pelo número da pasta PostgreSQL instalada e rode:

```powershell
& "C:\Program Files\PostgreSQL\<versão>\bin\psql.exe" -U topicos2 -d topicos2db
```

Informe a senha do usuário do banco quando solicitado, cole o SQL no prompt `psql` e execute. No pgAdmin, selecione o banco `topicos2db`, abra **Tools → Query Tool**, cole o mesmo SQL e execute-o.

Quarkus roda como OIDC service, valida bearer JWT e lê roles em `realm_access/roles`. O OIDC dev service permanece desativado porque o Docker é iniciado pelos scripts do repositório. O client `aurafit-api` é confidential e tem Direct Access Grants habilitado. O client `aurafit-admin` usa service account, sem fluxo de login de usuário. A service account recebe apenas `manage-users`, `view-users`, `query-users` e `view-realm` de `realm-management`. Não existe client público para o Angular.

## Sessão e credenciais

- A senha só transita em `POST /auth/login`, `POST /auth/registro`, `POST /auth/me/senha` e `POST /auth/redefinir-senha`; o backend não a grava.
- **Troca de senha em "Minha conta"** (`POST /auth/me/senha`, CLIENTE): confere a senha atual e grava a nova no Keycloak. Depois disso, a API encerra as outras sessões da conta e mantém a atual, identificada pelo claim `sid` do token. Também registra no outbox o e-mail "senha alterada", com link para recuperar a senha caso a troca não tenha sido feita pelo titular. Se o encerramento das sessões falhar, a troca continua valendo e a API registra um aviso no log, sem dados da conta.
- **Recuperação de senha:** `POST /auth/recuperar-senha` sempre responde 202, sem revelar se o e-mail existe. Só contas CLIENTE ativas recebem o link, com no máximo 3 pedidos por hora. O link é de uso único, vale por tempo limitado e leva o token no fragmento (`/redefinir-senha#token=...`), que não chega aos logs do Nginx. O banco guarda apenas o SHA-256 do token. `POST /auth/redefinir-senha` grava a nova senha, invalida os outros links da conta, encerra todas as sessões e envia o aviso "senha alterada". O formulário administrativo de usuários não aceita senha. Contas criadas pelo administrador recebem uma senha aleatória temporária no Keycloak e exigem troca antes do login.
- O access token fica em memória no Angular. O refresh token fica em `sessionStorage` para permitir restauração após recarregar a página na mesma aba; fechar a aba encerra essa sessão do navegador. Nenhuma senha é armazenada no navegador.
- O interceptor acrescenta o bearer token às chamadas da API, tenta refresh uma vez após 401 e redireciona para login se a renovação falhar (um 429 do limite de renovações só falha a chamada e mantém a sessão). 403 abre a tela de acesso negado.
- Logout revoga a sessão no Keycloak com o refresh token e remove o token e o usuário do estado local. Carrinho e favoritos continuam no navegador porque são seleções locais sem dados da conta.
- As roles `ADMIN` e `CLIENTE` têm o Keycloak como fonte de verdade. `Usuario.perfis` é uma projeção local para a tabela administrativa, sincronizada pelo CRUD e no login do usuário; alterações feitas diretamente na console são refletidas no registro local no próximo login.
- O realm de desenvolvimento importa `admin@aurafit.local` sem senha versionada nem ação obrigatória de troca. Use `configurar-keycloak.ps1` ou defina a senha pela console como não temporária; mantenha **Update Password** desativada para permitir o password grant do backend.

## Rotas e permissões

| Recurso | Acesso |
| --- | --- |
| `GET /`, `/vitrine/*` (produtos, detalhe, filtros e `POST /vitrine/carrinho/validar`), `GET /produtos/{id}/imagem` | Público |
| Leitura e busca de `/categorias` e `/marcas` (exceto `/opcoes`) | Público |
| `GET /pedidos/opcoes-entrega` | Público (frete e prazo) |
| `GET /clientes/cep/{cep}`, `GET /fornecedores/cep/{cep}` | Público (consulta de CEP) |
| `POST /auth/login`, `POST /auth/registro`, `POST /auth/refresh`, `POST /auth/recuperar-senha`, `POST /auth/redefinir-senha` | Público, com limite de tentativas no Nginx |
| `POST /auth/logout`, `GET /auth/me` | ADMIN ou CLIENTE autenticado |
| `GET` e `PUT /auth/me/cliente`, `POST /auth/me/senha` | CLIENTE |
| `POST /pedidos`, `GET /pedidos/meus` | CLIENTE |
| `GET /pedidos/{id}` | ADMIN ou CLIENTE proprietário; pedido de outro cliente responde 404 |
| `GET /pedidos`, `PATCH /pedidos/{id}/enviar` | ADMIN |
| Leitura de `/produtos` (lista, busca por nome, detalhe; filtro `situacao=ativos\|inativos\|todos`) | ADMIN |
| `GET /categorias/opcoes`, `GET /marcas/opcoes` (lista completa, inclusive inativos) | ADMIN |
| `POST`, `PUT`, `PATCH`, `DELETE /produtos`, `/categorias`, `/marcas`, `/fornecedores`, `/clientes`, `/usuarios` | ADMIN |
| `GET /fornecedores`, `GET /clientes`, `GET /usuarios` e respectivas consultas administrativas | ADMIN |
| `POST` e `DELETE /produtos/{id}/imagem` | ADMIN |

401, 403, 404, 409/422 e 429 relevantes usam `application/problem+json`; respostas não incluem token, secret ou stack trace. A loja usa só a API pública `/vitrine`, que não expõe estoque exato nem fornecedores; o cadastro completo de produtos exige ADMIN.

## Proteção contra força bruta

- **Keycloak (por conta):** o realm `aurafit` tem `bruteForceProtected` ativo: depois de 5 falhas, a conta fica bloqueada por 60 s, com espera crescente até 15 min (`permanentLockout` desligado). As falhas são esquecidas após 12 h. O import aplica isso em realm novo; na VPS, o `keycloak-init` aplica também em realm já existente.
- **Nginx (por IP):** `POST /api/auth/login` e `/api/auth/registro` aceitam 5 tentativas por minuto, com folga de 5; o excedente recebe `429` em problem+json ("Muitas tentativas. Aguarde um minuto e tente novamente.") e `Retry-After: 60`. A troca de senha (`/api/auth/me/senha`), a recuperação (`/api/auth/recuperar-senha`) e a redefinição (`/api/auth/redefinir-senha`) usam o mesmo limite, compartilhado. `POST /api/auth/refresh` tem limite próprio, mais folgado (20 por minuto, folga de 20), porque cada aba renova a sessão sozinha. Na VPS local, todos os acessos podem chegar ao Nginx com o mesmo IP do Docker, então o limite é compartilhado.
- **Realm de desenvolvimento antigo** (criado antes desta mudança): aplique pela console (Realm settings → Security defenses → Brute force detection) ou, no contêiner do Keycloak de dev, com `kcadm.sh update realms/aurafit -s bruteForceProtected=true -s failureFactor=5 -s waitIncrementSeconds=60 -s maxFailureWaitSeconds=900 -s minimumQuickLoginWaitSeconds=60 -s quickLoginCheckMilliSeconds=1000 -s maxDeltaTimeSeconds=43200 -s permanentLockout=false`, depois de `kcadm.sh config credentials` com o administrador do Keycloak.
- Para destravar uma conta antes do prazo: console → Users → usuário → desbloquear, ou `kcadm.sh delete attack-detection/brute-force/users/<id> -r aurafit`.

## Pedidos, entrega e pagamento

- O frete é fixo nesta atividade e definido só em `TipoEntrega` (exposto em `GET /pedidos/opcoes-entrega`): normal custa R$ 14,90 e prevê 7 dias úteis; rápida custa R$ 29,90 e prevê 2 dias úteis. Sábados e domingos não contam; feriados não são descontados.
- Só produto à venda pode ser comprado: produto ativo, categoria ativa e marca ativa (ou sem marca). A mensagem de estoque insuficiente não revela a quantidade disponível.
- O pedido guarda endereço, nome, preço, nome de produto e SKU como snapshots. Estoque é validado e baixado na mesma transação, com lock pessimista por produto. Estoque insuficiente ou mais de 10 unidades do mesmo produto retornam 422.
- O status inicia como `PENDENTE`; marcar como enviado muda para `ENVIADO` e grava a data de envio; repetir a ação responde 409 sem alterar o pedido.
- Pagamento: ainda não implementado; a interface informa que nenhuma cobrança foi feita. Na Fase 2.6 entra o Mercado Pago em modo teste (sandbox), pelo Checkout Transparente/API Orders. Dados de cartão nunca passam pelo back-end nem são armazenados: só o token do Mercado Pago, a bandeira e os 4 últimos dígitos. Credenciais só no `.env`. O valor cobrado é sempre calculado pelo back-end, e nenhum status de pagamento aparece sem vir do gateway configurado. O gateway simulado (`PAGAMENTO_GATEWAY` no `.env`) serve para demonstração e testes; com ele ativo, a interface mostra o selo "modo demonstração". As rotas de pagamento seguirão as mesmas regras de role desta página (pedido só do próprio CLIENTE).

## Testes

Os testes usam `KeycloakClientFake` e não precisam de um Keycloak ativo. Os testes de integração existentes continuam usando PostgreSQL e S3 conforme `TRABALHO-05-S3.md`.

```powershell
cd back
./mvnw.cmd test '-Dquarkus.http.test-port=8082'
cd ../front
npm test -- --watch=false
npm run build
```

Na inicialização, o backend remove `senhahash` da tabela local antiga. Os perfis locais existentes continuam como projeção; contas sem `keycloakId` são associadas a uma conta temporária do Keycloak ao serem editadas, e exigem redefinição de senha pelo administrador do realm.

## Referências oficiais

- [Quarkus OIDC Bearer Token Authentication](https://quarkus.io/guides/security-oidc-bearer-token-authentication)
- [Keycloak Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/)
- [Keycloak Server Administration Guide](https://www.keycloak.org/docs/latest/server_admin/)
