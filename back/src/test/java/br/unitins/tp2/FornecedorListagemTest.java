package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import java.util.*;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

/** GET /fornecedores com filtros, ordenacao da lista branca e quantidade de produtos; reativacao. */
@QuarkusTest
@TestSecurity(user = "admin", roles = {"ADMIN"})
class FornecedorListagemTest {

    private static int criar(String nome, String cnpj) {
        var dto = Map.of("nome", nome, "cnpj", cnpj, "email", "fornecedor@example.com", "telefone", "63999999999",
                "cep", "01001000", "logradouro", "Praca da Se", "bairro", "Se", "numero", "10", "ativo", true);
        return given().contentType("application/json").body(dto).post("/fornecedores").then().statusCode(200).extract().path("id");
    }

    @Test
    void filtraOrdenaContaProdutosEReativa() {
        String marca = UUID.randomUUID().toString().substring(0, 8);
        int alfa = criar("Forn " + marca + " Alfa", "12345678000195");
        int beta = criar("Forn " + marca + " Beta", "12ABC34501DE35");
        int categoria = given().contentType("application/json").body(Map.of("nome", "Tipo " + marca, "ativo", true))
                .post("/categorias").then().statusCode(201).extract().path("id");
        Integer produto = null;
        try {
            produto = given().contentType("application/json").body(Map.of("nome", "Whey " + marca, "preco", 10, "estoque", 1,
                    "ativo", true, "idCategoria", categoria, "idsFornecedores", List.of(beta)))
                    .post("/produtos").then().statusCode(201).extract().path("id");

            given().queryParam("q", marca).get("/fornecedores").then().statusCode(200)
                    .body("totalItems", is(2)).body("items.nome", contains("Forn " + marca + " Alfa", "Forn " + marca + " Beta"))
                    .body("items.quantidadeProdutos", contains(0, 1));
            // CNPJ parcial, com pontuacao.
            given().queryParam("q", "12.ABC.345").get("/fornecedores").then().statusCode(200)
                    .body("items.id", contains(beta));
            given().queryParam("q", marca).queryParam("uf", "sp").queryParam("municipio", "paulo").get("/fornecedores")
                    .then().statusCode(200).body("totalItems", is(2));
            given().queryParam("q", marca).queryParam("uf", "TO").get("/fornecedores").then().statusCode(200).body("totalItems", is(0));
            // Ordenacao pela quantidade de produtos, decrescente; nome decrescente.
            given().queryParam("q", marca).queryParam("sort", "produtos").queryParam("dir", "desc").get("/fornecedores")
                    .then().statusCode(200).body("items.id", contains(beta, alfa));
            given().queryParam("q", marca).queryParam("sort", "nome").queryParam("dir", "desc").get("/fornecedores")
                    .then().statusCode(200).body("items.id", contains(beta, alfa));

            given().patch("/fornecedores/" + alfa + "/inativar").then().statusCode(204);
            given().queryParam("q", marca).queryParam("situacao", "inativos").get("/fornecedores")
                    .then().statusCode(200).body("items.id", contains(alfa));
            given().queryParam("q", marca).queryParam("situacao", "ativos").get("/fornecedores")
                    .then().statusCode(200).body("items.id", contains(beta));
            given().patch("/fornecedores/" + alfa + "/reativar").then().statusCode(204);
            given().get("/fornecedores/" + alfa).then().statusCode(200).body("ativo", is(true));
            given().patch("/fornecedores/99999999/reativar").then().statusCode(404);

            // Lista branca: valor fora dela e recusado (nunca vai para o JPQL).
            given().queryParam("sort", "nome; drop table fornecedor").get("/fornecedores").then().statusCode(400)
                    .body("errors[0].field", is("sort"));
            given().queryParam("dir", "cima").get("/fornecedores").then().statusCode(400);
            given().queryParam("situacao", "talvez").get("/fornecedores").then().statusCode(400);
            given().queryParam("uf", "SPX").get("/fornecedores").then().statusCode(400);
        } finally {
            if (produto != null) ProdutoTestCleanup.remover(produto);
            given().delete("/categorias/" + categoria).then().statusCode(204);
            FornecedorTestCleanup.remover(alfa);
            FornecedorTestCleanup.remover(beta);
        }
    }

    @Test
    @TestSecurity(user = "cliente", roles = {"CLIENTE"})
    void clienteNaoListaNemReativaFornecedores() {
        given().get("/fornecedores").then().statusCode(403);
        given().patch("/fornecedores/1/reativar").then().statusCode(403);
    }
}
