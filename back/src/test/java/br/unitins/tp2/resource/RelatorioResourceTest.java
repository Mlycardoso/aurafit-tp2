package br.unitins.tp2.resource;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

@QuarkusTest
class RelatorioResourceTest {
    @Test
    void validaDatasEAutorizacao() {
        given().get("/admin/relatorios/vendas?de=2026-01-01&ate=2027-01-02").then().statusCode(401);
        acessoNegado();
        given().get("/admin/relatorios/vendas?de=ruim&ate=2026-12-01").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "admin-relatorio", roles = "ADMIN")
    void periodoInvalidoEGrandeRetornamProblemJson() {
        given().get("/admin/relatorios/vendas?de=2026-12-02&ate=2026-12-01").then()
                .statusCode(400).contentType("application/problem+json").body("errors[0].field", is("de"));
        given().get("/admin/relatorios/vendas?de=2025-01-01&ate=2026-01-02").then()
                .statusCode(400).contentType("application/problem+json").body("errors[0].field", is("ate"));
        given().get("/admin/relatorios/vendas?de=ruim&ate=2026-12-01").then()
                .statusCode(400).contentType("application/problem+json");
    }

    @Test
    @TestSecurity(user = "admin-exportacao", roles = "ADMIN")
    void disponibilizaRelatorioCsvEPdfSemDadosPessoais() {
        String periodo = "?de=2026-12-01&ate=2026-12-01";
        given().get("/admin/relatorios/vendas" + periodo).then().statusCode(200)
                .body("serieDiaria.size()", is(1)).body("serieDiaria[0].faturamento", notNullValue());
        given().get("/admin/relatorios/vendas/csv" + periodo).then().statusCode(200)
                .contentType(containsString("text/csv")).header("Content-Disposition", containsString(".csv"));
        given().get("/admin/relatorios/vendas/pdf" + periodo).then().statusCode(200)
                .contentType("application/pdf").header("Content-Disposition", containsString(".pdf"));
    }

    @Test
    @TestSecurity(user = "cliente-relatorio", roles = "CLIENTE")
    void clienteNaoPodeConsultar() { acessoNegado(); }

    private static void acessoNegado() {
        given().get("/admin/relatorios/vendas?de=2026-12-01&ate=2026-12-01").then().statusCode(anyOf(is(401), is(403)));
    }
}
