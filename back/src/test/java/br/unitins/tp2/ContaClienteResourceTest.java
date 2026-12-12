package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.ClienteRepository;
import br.unitins.tp2.repository.UsuarioRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;

/** "Minha conta": o cliente so ve e altera o proprio cadastro, identificado pelo token. */
@QuarkusTest
class ContaClienteResourceTest {
    private static final String PRINCIPAL = "conta-cliente-teste";
    private static final String SENHA = "Senha inicial 2026";

    @Inject UsuarioRepository usuarios;
    @Inject ClienteRepository clientes;
    @Inject KeycloakClientFake keycloakFake;
    private String email;
    private Long usuarioId;

    /** Cadastra pela API com a conta do Keycloak (fake) no id do principal do @TestSecurity. */
    private void criarConta() {
        email = UUID.randomUUID() + "@example.com";
        KeycloakClientFake.proximoId = PRINCIPAL;
        given().contentType("application/json").body(Map.of("senha", SENHA, "cliente", Map.of(
                "nome", "Cliente Conta", "email", email, "telefone", "63999999999", "cep", "01001000",
                "logradouro", "Praça da Sé", "bairro", "Sé", "numero", "10", "telefones", List.of("63999999999"))))
                .post("/auth/registro").then().statusCode(201);
        usuarioId = usuarios.find("email", email).firstResult().getId();
    }

    @AfterEach
    void limpar() {
        if (email == null) return;
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u = usuarioId == null ? null : usuarios.findById(usuarioId);
            if (u == null) u = usuarios.find("email", email).firstResult();
            if (u == null) return;
            var cliente = u.cliente;
            if (cliente != null) {
                em.createQuery("delete from RecuperacaoSenha r where r.usuario.id=:id").setParameter("id", u.getId()).executeUpdate();
                em.createQuery("delete from ItemPedido i where i.pedido.cliente=:c").setParameter("c", cliente).executeUpdate();
                em.createQuery("delete from Pedido p where p.cliente=:c").setParameter("c", cliente).executeUpdate();
            }
            usuarios.delete(u);
            if (cliente != null) clientes.delete(cliente);
        });
        email = null;
        usuarioId = null;
    }

    private Map<String, Object> dados() {
        return new HashMap<>(Map.of("nome", "Cliente Conta Editado", "telefone", "11988887777", "cep", "01001000",
                "logradouro", "Praça da Sé", "bairro", "Sé", "numero", "200", "complemento", "Apto 3"));
    }

    @Test
    void exigeLoginDeCliente() {
        given().get("/auth/me/cliente").then().statusCode(401);
        given().contentType("application/json").body(dados()).put("/auth/me/cliente").then().statusCode(401);
        given().contentType("application/json").body(Map.of("senhaAtual", "x", "novaSenha", "y"))
                .post("/auth/me/senha").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "admin", roles = {"ADMIN"})
    void adminNaoUsaMinhaContaDeCliente() {
        given().get("/auth/me/cliente").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "sem-cliente", roles = {"CLIENTE"})
    void contaSemClienteRecebe404() {
        given().get("/auth/me/cliente").then().statusCode(404);
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void veEEditaOsPropriosDadosSemMudarEmailNemCpf() {
        criarConta();
        given().get("/auth/me/cliente").then().statusCode(200)
                .body("email", is(email)).body("nome", is("Cliente Conta"));
        var dto = dados();
        dto.put("email", "outro@example.com");
        dto.put("cpf", "52998224725");
        dto.put("ativo", false);
        given().contentType("application/json").body(dto).put("/auth/me/cliente").then().statusCode(200)
                .body("nome", is("Cliente Conta Editado")).body("numero", is("200"))
                .body("complemento", is("Apto 3")).body("telefone", is("11988887777"))
                .body("email", is(email)).body("cpf", nullValue()).body("ativo", is(true));
        given().get("/auth/me").then().statusCode(200).body("nome", is("Cliente Conta Editado"));
    }

    @Inject br.unitins.tp2.service.KeycloakClient keycloak;
    @Inject jakarta.persistence.EntityManager em;
    private static final String MENSAGEM_CEP =
            "Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos.";

    @Test
    void cadastroComViaCepForaDoArResponde503SemCriarContaEPermiteTentarDeNovo() {
        email = UUID.randomUUID() + "@example.com";
        Map<String, Object> cliente = new HashMap<>(Map.of("nome", "Cliente Cep", "email", email, "telefone", "63999999999",
                "cep", CepServiceFake.FORA_DO_AR, "logradouro", "Rua Teste", "bairro", "Centro", "numero", "1",
                "telefones", List.of("63999999999")));
        given().contentType("application/json").body(Map.of("senha", SENHA, "cliente", cliente)).post("/auth/registro")
                .then().statusCode(503).contentType("application/problem+json").body("detail", is(MENSAGEM_CEP));
        // Nada criado: nem no banco, nem no Keycloak (o e-mail continua livre).
        assertNull(QuarkusTransaction.requiringNew().call(() -> usuarios.find("email", email).firstResult()));
        assertNull(keycloak.findUserByEmail(email));
        assertEquals(0, emailsPara(email).size(), "sem conta, sem e-mail de boas-vindas");
        cliente.put("cep", "01001000");
        given().contentType("application/json").body(Map.of("senha", SENHA, "cliente", cliente)).post("/auth/registro")
                .then().statusCode(201);
        var emails = emailsPara(email);
        assertEquals(1, emails.size());
        assertEquals(br.unitins.tp2.model.TipoEmail.BOAS_VINDAS, emails.get(0).tipo);
        assertTrue(emails.get(0).payload.contains("\"urlLoja\""), emails.get(0).payload);
        assertFalse(emails.get(0).payload.contains(SENHA), "a senha nunca vai para o e-mail");
    }

    private List<br.unitins.tp2.model.EmailOutbox> emailsPara(String destinatario) {
        return QuarkusTransaction.requiringNew().call(() -> em.createQuery(
                "from EmailOutbox where destinatario = :d order by id", br.unitins.tp2.model.EmailOutbox.class)
                .setParameter("d", destinatario.toLowerCase()).getResultList());
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void minhaContaComViaCepForaDoArResponde503ENaoAlteraNada() {
        criarConta();
        var dto = dados();
        dto.put("cep", CepServiceFake.FORA_DO_AR);
        given().contentType("application/json").body(dto).put("/auth/me/cliente").then().statusCode(503)
                .contentType("application/problem+json").body("detail", is(MENSAGEM_CEP));
        given().get("/auth/me/cliente").then().statusCode(200)
                .body("nome", is("Cliente Conta")).body("numero", is("10")).body("cep", is("01001000"));
    }

    @Test
    void consultaDeCepComViaCepForaDoArResponde503() {
        given().get("/clientes/cep/" + CepServiceFake.FORA_DO_AR).then().statusCode(503)
                .contentType("application/problem+json").body("detail", is(MENSAGEM_CEP));
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void validaOsCamposEmPortugues() {
        criarConta();
        var dto = dados();
        dto.put("cep", "123");
        dto.put("nome", "");
        given().contentType("application/json").body(dto).put("/auth/me/cliente").then().statusCode(400)
                .body("errors.field", hasItems("cep", "nome"))
                .body("errors.message", hasItem("Informe um CEP com 8 dígitos."));
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void exportaDadosSemIdentificadoresDoKeycloakOuSegredos() {
        criarConta();
        given().get("/auth/me/dados").then().statusCode(200).header("Content-Disposition", containsString("aurafit-dados-pessoais.json"))
                .body("cadastro.email", is(email)).body("cadastro.endereco.cidade", notNullValue())
                .body("$", not(hasKey("keycloakId"))).body("$", not(hasKey("senha"))).body("$", not(hasKey("token")));
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void excluiComSenhaAtualAnonimizaCadastroEOutboxEDesativaKeycloak() {
        criarConta();
        Long id=usuarioId;
        String anon="anonimizado-"+id+"@aurafit.invalid";
        QuarkusTransaction.requiringNew().run(() -> {
            var recovery=new br.unitins.tp2.model.RecuperacaoSenha(); recovery.usuario=usuarios.findById(id);
            recovery.tokenHash=UUID.randomUUID().toString().replace("-","").repeat(2); recovery.tokenHash=recovery.tokenHash.substring(0,64);
            recovery.criadoEm=java.time.OffsetDateTime.now(); recovery.expiraEm=recovery.criadoEm.plusMinutes(30); em.persist(recovery);
            var c=usuarios.findById(id).cliente;
            var p=new br.unitins.tp2.model.Pedido(); p.cliente=c; p.status=br.unitins.tp2.model.StatusPedido.ENVIADO;
            p.tipoEntrega=br.unitins.tp2.model.TipoEntrega.NORMAL; p.dataHora=java.time.OffsetDateTime.now(); p.frete=java.math.BigDecimal.ZERO;
            p.prazoEntrega=java.time.LocalDate.now(); p.nomeCliente=c.nome; p.cep=c.cep; p.logradouro=c.logradouro; p.numero=c.numero;
            p.bairro=c.bairro; p.municipio=c.municipio.nome; p.estado=c.municipio.estado.nome; p.subtotal=java.math.BigDecimal.TEN;
            p.total=java.math.BigDecimal.TEN; p.tentativasPagamento=0; em.persist(p); em.flush();
        });
        given().contentType("application/json").body(Map.of("senhaAtual", SENHA)).delete("/auth/me/cliente").then().statusCode(204);
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u=usuarios.findById(id); assertFalse(u.ativo); assertNotNull(u.keycloakId); assertNotNull(u.anonimizadoEm);
            assertEquals(anon,u.email); assertEquals("Cliente",u.cliente.nome); assertNull(u.cliente.cpf);
            assertEquals("00000000",u.cliente.cep); assertEquals("00000000000",u.cliente.telefone);
            assertFalse(u.cliente.ativo);
            var pedido=em.createQuery("from Pedido p where p.cliente=:c",br.unitins.tp2.model.Pedido.class).setParameter("c",u.cliente).getSingleResult();
            assertEquals("Cliente",pedido.nomeCliente); assertEquals("00000000",pedido.cep); assertEquals("Anonimizado",pedido.bairro);
            assertEquals(u.cliente.municipio.nome,pedido.municipio); assertEquals(u.cliente.municipio.estado.nome,pedido.estado);
            assertEquals(br.unitins.tp2.model.StatusPedido.ENVIADO,pedido.status); assertEquals(0,java.math.BigDecimal.TEN.compareTo(pedido.total));
            var pendentes=em.createQuery("from EmailOutbox e where e.destinatario=:d",br.unitins.tp2.model.EmailOutbox.class).setParameter("d",anon).getResultList();
            assertEquals(1,pendentes.size()); assertNull(pendentes.get(0).enviadoEm); assertNotNull(pendentes.get(0).descartadoEm); assertEquals("{}",pendentes.get(0).payload);
            var recovery=em.createQuery("from RecuperacaoSenha r where r.usuario=:u",br.unitins.tp2.model.RecuperacaoSenha.class).setParameter("u",u).getSingleResult();
            assertNotNull(recovery.encerradoEm);
        });
        assertFalse(keycloakFake.findUser(PRINCIPAL).enabled());
        assertTrue(keycloakFake.sessoesEncerradas(PRINCIPAL));
        given().contentType("application/json").body(Map.of("senhaAtual", "senha incorreta ignorada no retry idempotente"))
                .delete("/auth/me/cliente").then().statusCode(204);
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void falhaDoKeycloakDesfazAnonimizacaoDoBanco() {
        criarConta(); Long id=usuarioId; keycloakFake.falharProximoDisable();
        given().contentType("application/json").body(Map.of("senhaAtual", SENHA)).delete("/auth/me/cliente").then().statusCode(503);
        QuarkusTransaction.requiringNew().run(() -> {
            Usuario u=usuarios.findById(id); assertTrue(u.ativo); assertEquals(email,u.email); assertNull(u.anonimizadoEm);
            assertTrue(em.createQuery("select count(e) from EmailOutbox e where e.destinatario=:d and e.descartadoEm is null",Long.class).setParameter("d",email).getSingleResult()>0);
        });
        assertTrue(keycloakFake.findUser(PRINCIPAL).enabled());
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void senhaErradaNaoExcluiEPedidoPendenteBloqueiaExclusao() {
        criarConta();
        given().contentType("application/json").body(Map.of("senhaAtual", "wrong")).delete("/auth/me/cliente").then().statusCode(400)
                .body("errors.field", hasItem("senhaAtual"));
        QuarkusTransaction.requiringNew().run(() -> {
            var c=usuarios.findById(usuarioId).cliente;
            var pedido=new br.unitins.tp2.model.Pedido(); pedido.cliente=c; pedido.status=br.unitins.tp2.model.StatusPedido.AGUARDANDO_PAGAMENTO;
            pedido.tipoEntrega=br.unitins.tp2.model.TipoEntrega.NORMAL; pedido.dataHora=java.time.OffsetDateTime.now(); pedido.frete=java.math.BigDecimal.ZERO;
            pedido.prazoEntrega=java.time.LocalDate.now(); pedido.nomeCliente=c.nome; pedido.cep=c.cep; pedido.logradouro=c.logradouro; pedido.numero=c.numero;
            pedido.bairro=c.bairro; pedido.municipio=c.municipio.nome; pedido.estado=c.municipio.estado.nome; pedido.subtotal=java.math.BigDecimal.TEN;
            pedido.total=java.math.BigDecimal.TEN; pedido.tentativasPagamento=0; em.persist(pedido); em.flush();
        });
        given().contentType("application/json").body(Map.of("senhaAtual", SENHA)).delete("/auth/me/cliente").then().statusCode(409)
                .contentType("application/problem+json").body("detail", containsString("pedido aguardando pagamento"));
        assertTrue(usuarios.find("email",email).firstResult().ativo);
    }

    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void trocaSenhaConferindoASenhaAtual() {
        criarConta();
        given().contentType("application/json").body(Map.of("senhaAtual", "errada-123456", "novaSenha", "Nova senha 2026!"))
                .post("/auth/me/senha").then().statusCode(400)
                .body("errors.field", hasItem("senhaAtual")).body("errors.message", hasItem("Senha atual incorreta."));
        given().contentType("application/json").body(Map.of("senhaAtual", SENHA, "novaSenha", SENHA))
                .post("/auth/me/senha").then().statusCode(400).body("errors.field", hasItem("novaSenha"));
        given().contentType("application/json").body(Map.of("senhaAtual", SENHA, "novaSenha", "curta"))
                .post("/auth/me/senha").then().statusCode(400).body("errors.field", hasItem("novaSenha"));
        assertTrue(emailsPara(email).stream().noneMatch(e -> e.tipo == br.unitins.tp2.model.TipoEmail.SENHA_ALTERADA),
                "tentativa recusada nao avisa");
        assertNull(keycloakFake.sessaoMantida(PRINCIPAL), "tentativa recusada nao encerra sessoes");
        // Keycloak recusa a troca: nada de aviso (rollback do outbox) e a senha antiga continua valendo.
        keycloakFake.falharProximoSetPassword();
        given().contentType("application/json").body(Map.of("senhaAtual", SENHA, "novaSenha", "Nova senha 2026!"))
                .post("/auth/me/senha").then().statusCode(503);
        assertTrue(emailsPara(email).stream().noneMatch(e -> e.tipo == br.unitins.tp2.model.TipoEmail.SENHA_ALTERADA),
                "falha no Keycloak desfaz o aviso");
        assertNull(keycloakFake.sessaoMantida(PRINCIPAL), "falha no Keycloak nao encerra sessoes");
        given().contentType("application/json").body(Map.of("senhaAtual", SENHA, "novaSenha", "Nova senha 2026!"))
                .post("/auth/me/senha").then().statusCode(204).body(emptyString());
        var avisos = emailsPara(email).stream().filter(e -> e.tipo == br.unitins.tp2.model.TipoEmail.SENHA_ALTERADA).toList();
        assertEquals(1, avisos.size(), "aviso de senha alterada pelo outbox");
        assertFalse(avisos.get(0).payload.contains("Nova senha 2026!"), "a senha nunca vai para o e-mail");
        assertTrue(avisos.get(0).payload.contains("/recuperar-senha"), avisos.get(0).payload);
        // Sem token JWT nos testes (OIDC desligado) nao ha "sid": encerra todas as sessoes.
        assertEquals("", keycloakFake.sessaoMantida(PRINCIPAL));
        given().contentType("application/json").body(Map.of("email", email, "senha", SENHA))
                .post("/auth/login").then().statusCode(401);
        given().contentType("application/json").body(Map.of("email", email, "senha", "Nova senha 2026!"))
                .post("/auth/login").then().statusCode(200);
    }

    /**
     * Falha do banco ao gravar o aviso: o flush acontece antes do setPassword, entao a senha do Keycloak
     * nao muda e nenhuma sessao e encerrada. A falha e forcada por um gatilho so no schema de teste.
     */
    @Test
    @TestSecurity(user = PRINCIPAL, roles = {"CLIENTE"})
    void falhaDoBancoNoAvisoNaoTrocaASenha() {
        criarConta();
        assertEquals(SENHA, keycloakFake.senha(PRINCIPAL));
        QuarkusTransaction.requiringNew().run(() -> {
            em.createNativeQuery("""
                    create or replace function falha_teste_outbox() returns trigger language plpgsql as $$
                    begin
                      if new.tipo = 'SENHA_ALTERADA' then raise exception 'falha simulada do banco'; end if;
                      return new;
                    end $$""").executeUpdate();
            em.createNativeQuery("create trigger falha_teste_outbox before insert on email_outbox "
                    + "for each row execute function falha_teste_outbox()").executeUpdate();
        });
        try {
            int status = given().contentType("application/json")
                    .body(Map.of("senhaAtual", SENHA, "novaSenha", "Nova senha 2026!"))
                    .post("/auth/me/senha").then().extract().statusCode();
            assertTrue(status >= 500, "falha do banco responde erro do servidor: " + status);
        } finally {
            QuarkusTransaction.requiringNew().run(() -> {
                em.createNativeQuery("drop trigger if exists falha_teste_outbox on email_outbox").executeUpdate();
                em.createNativeQuery("drop function if exists falha_teste_outbox()").executeUpdate();
            });
        }
        assertEquals(SENHA, keycloakFake.senha(PRINCIPAL), "a senha do Keycloak nao mudou");
        assertNull(keycloakFake.sessaoMantida(PRINCIPAL), "nenhuma sessao encerrada");
        assertTrue(emailsPara(email).stream().noneMatch(e -> e.tipo == br.unitins.tp2.model.TipoEmail.SENHA_ALTERADA));
        given().contentType("application/json").body(Map.of("email", email, "senha", SENHA))
                .post("/auth/login").then().statusCode(200);
    }
}
