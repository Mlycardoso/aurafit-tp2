package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

@QuarkusTest
class CupomResourceTest {

    @Test
    void cuponsExigemAdminEValidacaoExigeCliente() {
        given().get("/cupons").then().statusCode(401).contentType("application/problem+json");
        given().contentType("application/json").body(validar("X")).post("/vitrine/cupons/validar").then().statusCode(401);
    }

    @Test @TestSecurity(user = "admin", roles = {"ADMIN"})
    void adminNaoValidaCupomNaLoja() {
        given().contentType("application/json").body(validar("X")).post("/vitrine/cupons/validar").then().statusCode(403);
    }

    @Test @TestSecurity(user = "cliente", roles = {"CLIENTE"})
    void clienteNaoAdministraCupons() {
        given().get("/cupons").then().statusCode(403);
        given().contentType("application/json").body(cupom("TESTE10")).post("/cupons").then().statusCode(403);
        given().delete("/cupons/1").then().statusCode(403);
    }

    @Test @TestSecurity(user = "admin", roles = {"ADMIN"})
    void adminCriaAlteraEExcluiCupom() {
        String codigo = "T" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Map<String, Object> dto = cupom(" " + codigo.toLowerCase() + " ");
        int id = given().contentType("application/json").body(dto).post("/cupons").then().statusCode(201)
                .body("codigo", is(codigo)).body("tipo", is("PERCENTUAL")).body("valor", is(10.0f))
                .body("validoDe", is("2026-01-01")).body("validoAte", is("2999-12-31"))
                .body("situacao", is("VALENDO")).body("usosConfirmados", is(0)).extract().path("id");
        try {
            given().contentType("application/json").body(cupom(codigo)).post("/cupons").then().statusCode(409)
                    .body("detail", containsString("Já existe um cupom"));
            given().get("/cupons").then().statusCode(200).body("find { it.id == " + id + " }.codigo", is(codigo));
            dto.put("ativo", false);
            dto.put("descricao", "Campanha de teste");
            given().contentType("application/json").body(dto).put("/cupons/" + id).then().statusCode(200)
                    .body("situacao", is("INATIVO")).body("descricao", is("Campanha de teste"));
            dto.put("ativo", true);
            dto.put("validoAte", "2026-01-31");
            given().contentType("application/json").body(dto).put("/cupons/" + id).then().statusCode(200).body("situacao", is("EXPIRADO"));
        } finally {
            given().delete("/cupons/" + id).then().statusCode(204);
        }
        given().delete("/cupons/" + id).then().statusCode(404);
    }

    @Test @TestSecurity(user = "admin", roles = {"ADMIN"})
    void cupomInvalidoRecebeMensagensEmPortugues() {
        Map<String, Object> dto = cupom("ab");
        given().contentType("application/json").body(dto).post("/cupons").then().statusCode(400).body("errors.field", hasItem("codigo"));
        dto = cupom("PCT100");
        dto.put("valor", 100);
        given().contentType("application/json").body(dto).post("/cupons").then().statusCode(400)
                .body("errors.message", hasItem("O percentual deve ser menor que 100%."));
        dto = cupom("FIXO30");
        dto.put("tipo", "VALOR_FIXO");
        dto.put("valor", 30);
        dto.put("valorMinimo", 30);
        given().contentType("application/json").body(dto).post("/cupons").then().statusCode(400).body("errors.field", hasItem("valorMinimo"));
        dto = cupom("DATAS");
        dto.put("validoDe", "2026-02-01");
        dto.put("validoAte", "2026-01-01");
        given().contentType("application/json").body(dto).post("/cupons").then().statusCode(400).body("errors.field", hasItem("validoAte"));
        given().contentType("application/json").body(Map.of()).post("/cupons").then().statusCode(400)
                .body("errors.message", hasItems("Informe o código do cupom.", "Escolha o tipo de desconto.", "Informe o valor do desconto."));
    }

    private static Map<String, Object> cupom(String codigo) {
        Map<String, Object> m = new HashMap<>();
        m.put("codigo", codigo);
        m.put("tipo", "PERCENTUAL");
        m.put("valor", 10);
        m.put("validoDe", "2026-01-01");
        m.put("validoAte", "2999-12-31");
        m.put("limiteTotal", 100);
        m.put("limitePorCliente", 1);
        m.put("ativo", true);
        return m;
    }

    private static Map<String, Object> validar(String codigo) {
        return Map.of("codigo", codigo, "itens", List.of(Map.of("produtoId", 1, "quantidade", 1)));
    }
}
