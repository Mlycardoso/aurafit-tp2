package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

/** Paginacao validada em todos os recursos, com o campo e a mensagem em portugues no problem+json. */
@QuarkusTest
class PaginacaoResourceTest {

    private static final List<String> LISTAS = List.of("/produtos", "/produtos/nome/whey", "/marcas", "/marcas/nome/a",
            "/categorias", "/categorias/nome/a", "/clientes", "/clientes/nome/a", "/fornecedores", "/fornecedores/nome/a",
            "/usuarios", "/usuarios/nome/a", "/pedidos", "/vitrine/produtos");

    @Test
    @TestSecurity(user = "admin", roles = {"ADMIN"})
    void recusaPaginaETamanhoInvalidosEmTodasAsListas() {
        for (String lista : LISTAS) {
            given().queryParam("pageSize", 0).get(lista).then().statusCode(400)
                    .contentType("application/problem+json")
                    .body("errors.field", hasItem("pageSize"))
                    .body("errors.message", hasItem("O tamanho da página deve ser de 1 a 100."));
            given().queryParam("pageSize", 101).get(lista).then().statusCode(400)
                    .body("errors.field", hasItem("pageSize"));
            given().queryParam("page", -1).get(lista).then().statusCode(400)
                    .body("errors.field", hasItem("page"))
                    .body("errors.message", hasItem("A página deve ser 0 ou maior."));
            given().queryParams(Map.of("page", 0, "pageSize", 100)).get(lista).then().statusCode(200);
        }
    }

    @Test
    void opcoesExigemLogin() {
        given().get("/categorias/opcoes").then().statusCode(401);
        given().get("/marcas/opcoes").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "cliente", roles = {"CLIENTE"})
    void opcoesSaoSoDoAdmin() {
        given().get("/categorias/opcoes").then().statusCode(403);
        given().get("/marcas/opcoes").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "admin", roles = {"ADMIN"})
    void opcoesTrazemTodasAsMarcasECategoriasInclusiveInativas() {
        String nome = "Opcao inativa " + UUID.randomUUID();
        int categoria = given().contentType("application/json").body(Map.of("nome", nome, "ativo", false))
                .post("/categorias").then().statusCode(201).extract().path("id");
        int marca = given().contentType("application/json").body(Map.of("nome", nome, "ativo", false))
                .post("/marcas").then().statusCode(201).extract().path("id");
        try {
            given().get("/categorias/opcoes").then().statusCode(200)
                    .body("size()", greaterThan(4)).body("nome", hasItem(nome));
            given().get("/marcas/opcoes").then().statusCode(200)
                    .body("size()", greaterThan(4)).body("nome", hasItem(nome));
        } finally {
            given().delete("/categorias/" + categoria).then().statusCode(204);
            given().delete("/marcas/" + marca).then().statusCode(anyOf(is(200), is(204)));
        }
    }
}
