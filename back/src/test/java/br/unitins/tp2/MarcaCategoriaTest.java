package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import java.util.*;

import org.junit.jupiter.api.Test;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.persistence.EntityManager;

/** Vinculo N:N marca x categoria (V3): o produto so usa marca vinculada a sua categoria. */
@QuarkusTest
@TestSecurity(user = "admin", roles = {"ADMIN"})
class MarcaCategoriaTest {

    private static int criar(String recurso, Map<String, Object> dto) {
        return given().contentType("application/json").body(dto).post(recurso).then().statusCode(201).extract().path("id");
    }

    @Test
    void produtoSoUsaMarcaVinculadaECategoriaComProdutosNaoPerdeOVinculo() {
        String s = UUID.randomUUID().toString();
        int catA = criar("/categorias", Map.of("nome", "Tipo A " + s, "ativo", true));
        int catB = criar("/categorias", Map.of("nome", "Tipo B " + s, "ativo", true));
        var marcaDto = new HashMap<String, Object>(Map.of("nome", "Marca " + s, "ativo", true, "idsCategorias", List.of(catA)));
        int marca = criar("/marcas", marcaDto);
        Integer produto = null;
        try {
            given().get("/marcas/" + marca).then().statusCode(200).body("categorias.id", contains(catA));

            var p = new HashMap<String, Object>(Map.of("nome", "Whey " + s, "preco", 120, "estoque", 4, "ativo", true,
                    "idCategoria", catB, "idMarca", marca));
            given().contentType("application/json").body(p).post("/produtos").then().statusCode(400)
                    .body("errors[0].field", is("idMarca")).body("errors[0].message", containsString("não está vinculada"));
            p.put("idCategoria", catA);
            produto = given().contentType("application/json").body(p).post("/produtos").then().statusCode(201).extract().path("id");

            // Remover o vinculo usado por um produto: 400; repetir categoria: 400.
            marcaDto.put("idsCategorias", List.of(catB));
            given().contentType("application/json").body(marcaDto).put("/marcas/" + marca).then().statusCode(400)
                    .body("errors[0].field", is("idsCategorias")).body("errors[0].message", containsString("tem produtos desta marca"));
            marcaDto.put("idsCategorias", List.of(catA, catA));
            given().contentType("application/json").body(marcaDto).put("/marcas/" + marca).then().statusCode(400);
            // Sem idsCategorias: mantem os vinculos.
            marcaDto.remove("idsCategorias");
            given().contentType("application/json").body(marcaDto).put("/marcas/" + marca).then().statusCode(200)
                    .body("categorias.id", contains(catA));
            marcaDto.put("idsCategorias", List.of(catA, catB));
            given().contentType("application/json").body(marcaDto).put("/marcas/" + marca).then().statusCode(200)
                    .body("categorias.size()", is(2));

            // O filtro de marcas da vitrine depende do tipo.
            given().get("/vitrine/filtros?categoria=" + catA).then().statusCode(200).body("marcas.id", hasItem(marca));
            given().get("/vitrine/filtros?categoria=" + catB).then().statusCode(200).body("marcas.id", not(hasItem(marca)));

            // Produto antigo com par sem vinculo (dado legado): editar sem trocar marca/categoria continua aceito.
            QuarkusTransaction.requiringNew().run(() -> CDI.current().select(EntityManager.class).get()
                    .createNativeQuery("DELETE FROM marca_categoria WHERE marca_id = :m AND categoria_id = :c")
                    .setParameter("m", (long) marca).setParameter("c", (long) catA).executeUpdate());
            p.put("estoque", 9);
            given().contentType("application/json").body(p).put("/produtos/" + produto).then().statusCode(200).body("estoque", is(9));
            // ...mas mudar para outra combinacao sem vinculo e recusado.
            p.put("idMarca", null);
            given().contentType("application/json").body(p).put("/produtos/" + produto).then().statusCode(200);
            p.put("idMarca", marca);
            given().contentType("application/json").body(p).put("/produtos/" + produto).then().statusCode(400)
                    .body("errors[0].field", is("idMarca"));

            // Categoria sem produtos pode ser excluida mesmo vinculada a uma marca (o vinculo sai junto).
            given().delete("/categorias/" + catB).then().statusCode(204);
            given().get("/marcas/" + marca).then().statusCode(200).body("categorias.size()", is(0));
        } finally {
            if (produto != null) ProdutoTestCleanup.remover(produto);
            given().delete("/marcas/" + marca).then().statusCode(204);
            given().delete("/categorias/" + catA).then().statusCode(204);
            given().delete("/categorias/" + catB).then().statusCode(anyOf(is(204), is(404)));
        }
    }
}
