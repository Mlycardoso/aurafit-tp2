package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.unitins.tp2.model.EmailOutbox;
import br.unitins.tp2.model.TipoEmail;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

@QuarkusTest
class ContatoResourceTest {
    @Inject EntityManager em;
    @Inject ObjectMapper mapper;

    private final String marca = "Contato " + UUID.randomUUID();

    @AfterEach
    void limpar() {
        QuarkusTransaction.requiringNew().run(() -> eventosNaTransacao().forEach(em::remove));
    }

    private List<EmailOutbox> eventosNaTransacao() {
        return em.createQuery("from EmailOutbox where tipo = :t", EmailOutbox.class).setParameter("t", TipoEmail.CONTATO)
                .getResultList().stream().filter((e) -> e.payload.contains(marca)).toList();
    }

    private List<EmailOutbox> eventos() {
        return QuarkusTransaction.requiringNew().call(this::eventosNaTransacao);
    }

    @Test
    void mensagemValidaVaiParaOOutboxDoAdmin() throws Exception {
        given().contentType("application/json")
                .body(Map.of("nome", "Ana Teste", "email", "Ana.Teste@Example.com", "assunto", marca + "\r\nBcc: x@example.com",
                        "mensagem", "Qual o prazo de entrega para Palmas?"))
                .post("/contato").then().statusCode(202);
        List<EmailOutbox> lista = eventos();
        assertEquals(1, lista.size());
        assertEquals("admin@aurafit.local", lista.get(0).destinatario);
        JsonNode dados = mapper.readTree(lista.get(0).payload).path("dados");
        assertEquals("ana.teste@example.com", dados.path("email").asText());
        assertFalse(dados.path("assunto").asText().contains("\n"), "assunto em uma linha so");
    }

    @Test
    void validaOsCampos() {
        given().contentType("application/json")
                .body(Map.of("nome", "A", "email", "nao-e-email", "assunto", marca, "mensagem", "curta"))
                .post("/contato").then().statusCode(400);
        given().contentType("application/json").body("{}").post("/contato").then().statusCode(400);
        assertTrue(eventos().isEmpty());
    }
}
