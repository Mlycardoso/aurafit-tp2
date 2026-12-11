package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

/** Selos (null = nao informado), ingredientes e alergenos: semantica de edicao e exposicao na vitrine. */
@QuarkusTest
@TestSecurity(user = "admin", roles = {"ADMIN"})
class ProdutoComposicaoTest {

    private int categoria;
    private Integer produto;

    @BeforeEach
    void preparar() {
        categoria = given().contentType("application/json").body(Map.of("nome", "Composicao " + UUID.randomUUID(), "ativo", true))
            .post("/categorias").then().statusCode(201).extract().path("id");
    }

    @AfterEach
    void limpar() {
        if (produto != null) ProdutoTestCleanup.remover(produto);
        given().delete("/categorias/" + categoria).then().statusCode(204);
    }

    @Test
    void gravaPreservaRemoveEExpoe() {
        var dto = produto();
        dto.put("zeroLactose", true);
        dto.put("vegano", false);
        dto.put("ingredientes", "  Proteína concentrada do soro do leite, aromatizante.  ");
        dto.put("alergenos", List.of(Map.of("alergeno", "SOJA", "tipo", "PODE_CONTER"), Map.of("alergeno", "LEITE", "tipo", "CONTEM")));
        produto = given().contentType("application/json").body(dto).post("/produtos").then().statusCode(201)
            .body("zeroLactose", is(true)).body("vegano", is(false)).body("semAcucar", nullValue())
            .body("ingredientes", is("Proteína concentrada do soro do leite, aromatizante."))
            .body("alergenos.alergeno", contains("LEITE", "SOJA"))
            .body("alergenos.tipo", contains("CONTEM", "PODE_CONTER"))
            .extract().path("id");

        // Vitrine: selos tambem na lista; ingredientes e alergenos so no detalhe.
        given().get("/vitrine/produtos/" + produto).then().statusCode(200)
            .body("zeroLactose", is(true)).body("vegano", is(false)).body("semAcucar", nullValue())
            .body("ingredientes", startsWith("Proteína concentrada"))
            .body("alergenos.alergeno", contains("LEITE", "SOJA"));
        given().queryParam("ids", produto).get("/vitrine/produtos").then().statusCode(200)
            .body("items[0].zeroLactose", is(true)).body("items[0].alergenos", nullValue()).body("items[0].ingredientes", nullValue());
        given().get("/produtos").then().statusCode(200)
            .body("items", not(empty())).body("items.alergenos", everyItem(nullValue()));

        // alergenos omitido preserva; selo null volta a "nao informado".
        dto.remove("alergenos");
        dto.put("zeroLactose", null);
        given().contentType("application/json").body(dto).put("/produtos/" + produto).then().statusCode(200)
            .body("zeroLactose", nullValue()).body("alergenos.alergeno", contains("LEITE", "SOJA"));

        // [] remove todos; ingredientes vazio remove o texto.
        dto.put("alergenos", List.of());
        dto.put("ingredientes", " ");
        given().contentType("application/json").body(dto).put("/produtos/" + produto).then().statusCode(200)
            .body("alergenos", empty()).body("ingredientes", nullValue());
    }

    @Test
    void recusaAlergenoRepetidoForaDaListaOuSemTipo() {
        var dto = produto();
        dto.put("alergenos", List.of(Map.of("alergeno", "LEITE", "tipo", "CONTEM"), Map.of("alergeno", "LEITE", "tipo", "PODE_CONTER")));
        given().contentType("application/json").body(dto).post("/produtos").then().statusCode(400)
            .body("errors.field", hasItem("alergenos"));

        dto.put("alergenos", List.of(Map.of("alergeno", "LEITE")));
        given().contentType("application/json").body(dto).post("/produtos").then().statusCode(400)
            .body("errors.field", hasItem("tipo"));

        dto.put("alergenos", List.of(Map.of("alergeno", "MOSTARDA", "tipo", "CONTEM")));
        given().contentType("application/json").body(dto).post("/produtos").then().statusCode(400);

        dto.put("alergenos", null);
        dto.put("ingredientes", "x".repeat(4001));
        given().contentType("application/json").body(dto).post("/produtos").then().statusCode(400)
            .body("errors.field", hasItem("ingredientes"));
    }

    private HashMap<String, Object> produto() {
        return new HashMap<>(Map.of("nome", "Whey composicao " + UUID.randomUUID(), "preco", 120,
            "estoque", 10, "ativo", true, "idCategoria", categoria, "pesoGramas", 900));
    }
}
