package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

/** Configuracao publica do checkout: gateway ativo e, so no modo demonstracao, os cartoes de teste. */
@QuarkusTest
class PagamentoConfigResourceTest {
    @Test
    void publicaGatewaySimuladoComCartoesDeTeste() {
        given().get("/pagamentos/config").then().statusCode(200)
                .body("gateway", is("SIMULADO"))
                .body("demonstracao", is(true))
                .body("publicKey", nullValue())
                .body("maxParcelas", is(6))
                .body("reservaMinutos", is(30))
                .body("boletoDias", is(3))
                .body("cartoesTeste.numero", hasItem("5480 8328 0103 3311"))
                .body("titularesTeste.nome", hasItems("APRO", "OTHE"));
    }
}
