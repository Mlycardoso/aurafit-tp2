package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;

/** Endpoint de pre-visualizacao: so ADMIN, nada gravado, erros em problem+json com mensagem amigavel. */
@QuarkusTest
class ImportacaoNutricionalResourceTest {

    @Inject OpenFoodFactsClientFake fake;

    @Test
    @TestSecurity(user = "admin", roles = {"ADMIN"})
    void preVisualizaSemGravarEErrosAmigaveis() {
        String gtin = "2000000000213";
        fake.cadastrar(gtin, br.unitins.tp2.service.ImportacaoOpenFoodFactsServiceTest.COMPLETO);
        given().get("/nutricao/importar/" + gtin).then().statusCode(200)
            .body("gtin", is(gtin))
            .body("nutricao.fonte", is("OPEN_FOOD_FACTS"))
            .body("nutricao.importadoEm", notNullValue())
            .body("alergenos.alergeno", contains("LEITE", "SOJA"))
            .body("vegano", is(true)).body("zeroLactose", nullValue())
            .body("atribuicao", containsString("ODbL"));
        // Nenhum produto foi criado pela pre-visualizacao.
        given().get("/produtos/nome/" + "Whey Teste Baunilha").then().statusCode(200).body("items", empty());

        given().get("/nutricao/importar/2000000000009").then().statusCode(400)
            .contentType(containsString("problem+json")).body("errors.field", hasItem("gtin"));
        given().get("/nutricao/importar/2000000000220").then().statusCode(404)
            .contentType(containsString("problem+json")).body("detail", containsString("preencha a tabela manualmente"));
        given().get("/nutricao/importar/" + OpenFoodFactsClientFake.FORA_DO_AR).then().statusCode(503)
            .contentType(containsString("problem+json")).body("detail", containsString("Tente de novo"));
    }

    @Test
    @TestSecurity(user = "cliente", roles = {"CLIENTE"})
    void clienteNaoImporta() {
        given().get("/nutricao/importar/2000000000213").then().statusCode(403);
    }

    @Test
    void semLoginNaoImporta() {
        given().get("/nutricao/importar/2000000000213").then().statusCode(401);
    }
}
