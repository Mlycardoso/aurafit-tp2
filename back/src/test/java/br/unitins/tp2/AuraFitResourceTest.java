package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

@QuarkusTest
class AuraFitResourceTest {

    @Test
    void deveListarMarcas() {
        given()
                .when().get("/marcas")
                .then().statusCode(200)
                .body("$", hasSize(greaterThanOrEqualTo(3)));
    }

    @Test
    void deveListarCategorias() {
        given()
                .when().get("/categorias")
                .then().statusCode(200)
                .body("$", hasSize(greaterThanOrEqualTo(3)));
    }

    @Test
    @TestSecurity(user = "admin", roles = {"ADMIN"})
    void deveListarProdutosComCategoriaEPaginacao() {
        given()
                .queryParam("page", 0)
                .queryParam("pageSize", 5)
                .when().get("/produtos")
                .then().statusCode(200)
                .body("items", hasSize(5))
                .body("items[0].categoria.nome", is("Blend de whey"))
                .body("items[0]", hasKey("estoque"))
                .body("page", is(0))
                .body("pageSize", is(5))
                .body("totalItems", greaterThanOrEqualTo(7))
                .body("totalPages", is(2));
    }

    @Test
    @TestSecurity(user = "admin", roles = {"ADMIN"})
    void deveFiltrarProdutosPorNome() {
        given()
                .when().get("/produtos/nome/Concentrado")
                .then().statusCode(200)
                .body("items", hasSize(2))
                .body("totalItems", is(2));
    }

    @Test
    @TestSecurity(user = "admin", roles = {"ADMIN"})
    void deveFiltrarProdutosPorSituacao() {
        given().queryParam("situacao", "ativos").queryParam("pageSize", 100).get("/produtos").then().statusCode(200)
                .body("items.ativo", everyItem(is(true)));
        given().queryParam("situacao", "inativos").queryParam("pageSize", 100).get("/produtos").then().statusCode(200)
                .body("items.ativo", everyItem(is(false)));
        given().queryParam("situacao", "ATIVOS").get("/produtos/nome/Concentrado").then().statusCode(200);
        given().queryParam("situacao", "outro").get("/produtos").then().statusCode(400)
                .contentType("application/problem+json");
    }

    @Test
    void cadastroDeProdutosExigeLogin() {
        given().get("/produtos").then().statusCode(401).contentType("application/problem+json");
        given().get("/produtos/1").then().statusCode(401);
        given().get("/produtos/nome/Whey").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "cliente", roles = {"CLIENTE"})
    void clienteNaoLeCadastroCompletoDeProdutos() {
        given().get("/produtos").then().statusCode(403).contentType("application/problem+json");
        given().get("/produtos/1").then().statusCode(403);
        given().get("/vitrine/produtos").then().statusCode(200);
    }
}
