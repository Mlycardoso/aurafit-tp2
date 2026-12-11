package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.unitins.tp2.model.EmailOutbox;
import br.unitins.tp2.model.Perfil;
import br.unitins.tp2.model.RecuperacaoSenha;
import br.unitins.tp2.model.TipoEmail;
import br.unitins.tp2.model.Usuario;
import br.unitins.tp2.repository.ClienteRepository;
import br.unitins.tp2.repository.UsuarioRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

/** Recuperacao de senha (Fase 2.5): link de uso unico por e-mail, so para contas de CLIENTE. */
@QuarkusTest
class RecuperacaoSenhaResourceTest {
    private static final String SENHA = "Senha inicial 2026";
    private static final String NOVA = "Senha nova da recuperacao 2026";

    @Inject UsuarioRepository usuarios;
    @Inject ClienteRepository clientes;
    @Inject EntityManager em;
    @Inject KeycloakClientFake keycloak;
    @Inject ObjectMapper mapper;

    private String email;
    private String keycloakId;

    @BeforeEach
    void criarConta() {
        email = "recuperar-" + UUID.randomUUID() + "@example.com";
        keycloakId = UUID.randomUUID().toString();
        KeycloakClientFake.proximoId = keycloakId;
        given().contentType("application/json").body(Map.of("senha", SENHA, "cliente", Map.of(
                "nome", "Cliente Recuperacao", "email", email, "telefone", "63999999999", "cep", "01001000",
                "logradouro", "Praça da Sé", "bairro", "Sé", "numero", "10", "telefones", List.of("63999999999"))))
                .post("/auth/registro").then().statusCode(201);
    }

    @AfterEach
    void limpar() {
        QuarkusTransaction.requiringNew().run(() -> {
            em.createQuery("delete from EmailOutbox where destinatario = :d").setParameter("d", email).executeUpdate();
            Usuario u = usuarios.find("email", email).firstResult();
            if (u == null) return;
            em.createQuery("delete from RecuperacaoSenha where usuario = :u").setParameter("u", u).executeUpdate();
            var cliente = u.cliente;
            usuarios.delete(u);
            if (cliente != null) clientes.delete(cliente);
        });
    }

    private void pedir(String endereco) {
        given().contentType("application/json").body(Map.of("email", endereco))
                .post("/auth/recuperar-senha").then().statusCode(202).body(emptyString());
    }

    private List<EmailOutbox> emails(TipoEmail tipo) {
        return QuarkusTransaction.requiringNew().call(() -> em.createQuery(
                "from EmailOutbox where destinatario = :d and tipo = :t order by id", EmailOutbox.class)
                .setParameter("d", email).setParameter("t", tipo).getResultList());
    }

    /** Token do link do ultimo e-mail de recuperacao (o unico lugar onde ele existe). */
    private String ultimoToken() throws Exception {
        var lista = emails(TipoEmail.RECUPERAR_SENHA);
        String link = mapper.readTree(lista.get(lista.size() - 1).payload).path("dados").path("link").asText();
        assertTrue(link.contains("/redefinir-senha#token="), link);
        return link.substring(link.indexOf("#token=") + 7);
    }

    private io.restassured.response.ValidatableResponse redefinir(String token, String senha) {
        return given().contentType("application/json").body(Map.of("token", token, "senha", senha))
                .post("/auth/redefinir-senha").then();
    }

    @Test
    void fluxoCompletoTrocaASenhaEncerraSessoesEAvisa() throws Exception {
        pedir(email.toUpperCase());
        String token = ultimoToken();
        assertEquals(43, token.length());
        List<RecuperacaoSenha> salvos = QuarkusTransaction.requiringNew().call(() -> em.createQuery(
                "from RecuperacaoSenha r where r.usuario.email = :e", RecuperacaoSenha.class).setParameter("e", email).getResultList());
        assertEquals(1, salvos.size());
        assertNotEquals(token, salvos.get(0).tokenHash, "o banco guarda so o hash");
        assertTrue(salvos.get(0).expiraEm.isBefore(OffsetDateTime.now().plusMinutes(31)));

        // Keycloak recusa a troca: o link continua valido e nenhum aviso e gravado (rollback).
        keycloak.falharProximoSetPassword();
        redefinir(token, NOVA).statusCode(503);
        assertNotEquals(NOVA, keycloak.senha(keycloakId));
        assertEquals(0, emails(TipoEmail.SENHA_ALTERADA).size(), "falha no Keycloak desfaz o aviso");
        assertFalse(keycloak.sessoesEncerradas(keycloakId));

        redefinir(token, NOVA).statusCode(204);
        assertEquals(NOVA, keycloak.senha(keycloakId));
        assertTrue(keycloak.sessoesEncerradas(keycloakId));
        given().contentType("application/json").body(Map.of("email", email, "senha", SENHA)).post("/auth/login").then().statusCode(401);
        given().contentType("application/json").body(Map.of("email", email, "senha", NOVA)).post("/auth/login").then().statusCode(200);

        var avisos = emails(TipoEmail.SENHA_ALTERADA);
        assertEquals(1, avisos.size());
        assertFalse(avisos.get(0).payload.contains(NOVA), "a senha nunca vai para o e-mail");
        assertFalse(avisos.get(0).payload.contains(token));

        redefinir(token, "Outra senha qualquer 2026").statusCode(400).body("errors.field", hasItem("token"));
        assertEquals(NOVA, keycloak.senha(keycloakId), "link de uso unico");
    }

    @Test
    void emailSemContaRespondeIgualSemEnviarNada() {
        String outro = "ninguem-" + UUID.randomUUID() + "@example.com";
        given().contentType("application/json").body(Map.of("email", outro))
                .post("/auth/recuperar-senha").then().statusCode(202).body(emptyString());
        long total = QuarkusTransaction.requiringNew().call(() -> em.createQuery(
                "select count(e) from EmailOutbox e where e.destinatario = :d", Long.class).setParameter("d", outro).getSingleResult());
        assertEquals(0, total);
    }

    @Test
    void contaComPerfilAdminNaoRecebeLink() {
        QuarkusTransaction.requiringNew().run(() -> usuarios.find("email", email).firstResult().perfis.add(Perfil.ADMIN));
        pedir(email);
        assertTrue(emails(TipoEmail.RECUPERAR_SENHA).isEmpty());
    }

    @Test
    void contaInativaNaoRecebeLink() {
        QuarkusTransaction.requiringNew().run(() -> usuarios.find("email", email).firstResult().ativo = false);
        pedir(email);
        assertTrue(emails(TipoEmail.RECUPERAR_SENHA).isEmpty());
    }

    @Test
    void linkExpiradoNaoTrocaASenha() throws Exception {
        pedir(email);
        String token = ultimoToken();
        QuarkusTransaction.requiringNew().run(() -> em.createQuery(
                "update RecuperacaoSenha r set r.criadoEm = :c, r.expiraEm = :e where r.usuario.email = :m")
                .setParameter("c", OffsetDateTime.now().minusHours(1)).setParameter("e", OffsetDateTime.now().minusMinutes(1))
                .setParameter("m", email).executeUpdate());
        redefinir(token, NOVA).statusCode(400).body("errors.message", hasItem(containsString("expirou")));
        assertEquals(SENHA, keycloak.senha(keycloakId));
    }

    @Test
    void pedidoNovoInvalidaOLinkAnterior() throws Exception {
        pedir(email);
        String antigo = ultimoToken();
        pedir(email);
        String novo = ultimoToken();
        assertNotEquals(antigo, novo);
        redefinir(antigo, NOVA).statusCode(400);
        redefinir(novo, NOVA).statusCode(204);
    }

    @Test
    void limiteDeTresPedidosPorHoraPorConta() {
        for (int i = 0; i < 5; i++) pedir(email);
        assertEquals(3, emails(TipoEmail.RECUPERAR_SENHA).size());
    }

    @Test
    void validaEntradas() {
        given().contentType("application/json").body(Map.of("email", "nao-e-email"))
                .post("/auth/recuperar-senha").then().statusCode(400).body("errors.field", hasItem("email"));
        redefinir("curto", NOVA).statusCode(400).body("errors.message", hasItem("Link de redefinição inválido."));
        redefinir("a".repeat(43), "curta").statusCode(400).body("errors.field", hasItem("senha"));
        redefinir("a".repeat(43), NOVA).statusCode(400).body("errors.field", hasItem("token"));
    }
}
