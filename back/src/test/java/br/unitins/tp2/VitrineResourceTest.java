package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.unitins.tp2.model.Categoria;
import br.unitins.tp2.model.Marca;
import br.unitins.tp2.model.Produto;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.persistence.EntityManager;

/** API publica da loja: regra de venda, DTO sem estoque, busca, filtros, paginacao e carrinho. */
@QuarkusTest
class VitrineResourceTest {

    private String tag;
    private long catAtiva, catInativa, marcaAtiva, marcaInativa;
    private long semMarca, ultimas, esgotado, inativo, deCatInativa, deMarcaInativa;

    @BeforeEach
    void criarCatalogo() {
        tag = "vt" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        QuarkusTransaction.requiringNew().run(() -> {
            EntityManager em = CDI.current().select(EntityManager.class).get();
            Categoria ca = categoria(em, "Categoria " + tag, true);
            Categoria ci = categoria(em, "Categoria off " + tag, false);
            Marca ma = marca(em, "Marca " + tag, true);
            Marca mi = marca(em, "Marca off " + tag, false);
            catAtiva = ca.getId(); catInativa = ci.getId(); marcaAtiva = ma.getId(); marcaInativa = mi.getId();
            semMarca = produto(em, "Whey Açaí " + tag, ca, null, "100.00", 20, true, "Açaí", 900).getId();
            ultimas = produto(em, "Isolado " + tag, ca, ma, "150.00", 3, true, "Chocolate", 900).getId();
            esgotado = produto(em, "Concentrado " + tag, ca, ma, "50.00", 0, true, "Baunilha", 450).getId();
            inativo = produto(em, "Inativo " + tag, ca, null, "80.00", 10, false, null, null).getId();
            deCatInativa = produto(em, "Na categoria off " + tag, ci, null, "80.00", 10, true, null, null).getId();
            deMarcaInativa = produto(em, "Na marca off " + tag, ca, mi, "80.00", 10, true, null, null).getId();
        });
    }

    @AfterEach
    void removerCatalogo() {
        QuarkusTransaction.requiringNew().run(() -> {
            EntityManager em = CDI.current().select(EntityManager.class).get();
            for (long id : List.of(semMarca, ultimas, esgotado, inativo, deCatInativa, deMarcaInativa))
                em.remove(em.find(Produto.class, id));
            em.flush();
            for (long id : List.of(catAtiva, catInativa)) em.remove(em.find(Categoria.class, id));
            for (long id : List.of(marcaAtiva, marcaInativa)) em.remove(em.find(Marca.class, id));
        });
    }

    @Test
    void listaSoProdutosAVendaSemEstoqueNemFornecedoresEsgotadosNoFim() {
        given().queryParam("q", tag).get("/vitrine/produtos").then().statusCode(200)
                .body("totalItems", is(3)).body("pageSize", is(12))
                .body("items.nome", contains("Isolado " + tag, "Whey Açaí " + tag, "Concentrado " + tag))
                .body("items[0]", not(hasKey("estoque")))
                .body("items[0]", not(hasKey("fornecedores")))
                .body("items[0]", not(hasKey("ativo")))
                .body("items[0].disponibilidade", is("ULTIMAS_UNIDADES"))
                .body("items[0].limiteCompra", is(10))
                .body("items[0].marca.nome", is("Marca " + tag))
                .body("items[1].disponibilidade", is("DISPONIVEL"))
                .body("items[1].marca", nullValue())
                .body("items[2].disponibilidade", is("ESGOTADO"))
                .body("items[2].limiteCompra", is(0))
                .body("items.vendavel", everyItem(is(true)));
    }

    @Test
    void buscaIgnoraAcentoECaixaEProcuraCategoriaEMarca() {
        given().queryParam("q", "AÇAI " + tag).get("/vitrine/produtos").then().statusCode(200)
                .body("items.nome", contains("Whey Açaí " + tag));
        given().queryParam("q", "acai " + tag.toUpperCase()).get("/vitrine/produtos").then().statusCode(200)
                .body("totalItems", is(1));
        given().queryParam("q", "marca " + tag).get("/vitrine/produtos").then().statusCode(200)
                .body("items.nome", containsInAnyOrder("Isolado " + tag, "Concentrado " + tag));
        given().queryParam("q", "categoria " + tag).get("/vitrine/produtos").then().statusCode(200)
                .body("totalItems", is(3));
        given().queryParam("q", "%").queryParam("categoria", catAtiva).get("/vitrine/produtos").then().statusCode(200)
                .body("totalItems", is(0));
    }

    @Test
    void filtraEOrdena() {
        given().queryParams(Map.of("q", tag, "ordenar", "menor-preco")).get("/vitrine/produtos").then()
                .body("items.nome", contains("Whey Açaí " + tag, "Isolado " + tag, "Concentrado " + tag));
        given().queryParams(Map.of("q", tag, "ordenar", "maior-preco")).get("/vitrine/produtos").then()
                .body("items.nome", contains("Isolado " + tag, "Whey Açaí " + tag, "Concentrado " + tag));
        given().queryParam("marca", marcaAtiva).get("/vitrine/produtos").then()
                .body("items.id.collect { it as long }", containsInAnyOrder(ultimas, esgotado));
        given().queryParam("categoria", catInativa).get("/vitrine/produtos").then().body("totalItems", is(0));
        given().queryParams(Map.of("q", tag, "sabor", "chocolate")).get("/vitrine/produtos").then()
                .body("items.nome", contains("Isolado " + tag));
        given().queryParams(Map.of("q", tag, "peso", 450)).get("/vitrine/produtos").then()
                .body("items.nome", contains("Concentrado " + tag));
        given().queryParams(Map.of("q", tag, "precoMax", "120")).get("/vitrine/produtos").then()
                .body("items.nome", contains("Whey Açaí " + tag, "Concentrado " + tag));
    }

    @Test
    void sitemapListaSomenteProdutosAVendaErobotsProtegeAreasPrivadas() {
        String sitemap = given().get("/sitemap.xml").then().statusCode(200)
                .header("Cache-Control", containsString("max-age=300")).extract().asString();
        assertEquals(true, sitemap.contains("/loja/produto/" + semMarca));
        assertEquals(true, sitemap.contains("/loja/produto/" + esgotado));
        assertEquals(false, sitemap.contains("/loja/produto/" + inativo));
        assertEquals(false, sitemap.contains("/loja/produto/" + deCatInativa));
        String robots = given().get("/robots.txt").then().statusCode(200).extract().asString();
        org.junit.jupiter.api.Assertions.assertTrue(robots.contains("Sitemap: http://localhost:4200/sitemap.xml"));
        org.junit.jupiter.api.Assertions.assertTrue(robots.contains("Disallow: /api/"));
        org.junit.jupiter.api.Assertions.assertTrue(robots.contains("Disallow: /loja/checkout"));
    }

    @Test
    void paginaNoServidor() {
        given().queryParams(Map.of("q", tag, "page", 1, "pageSize", 1)).get("/vitrine/produtos").then().statusCode(200)
                .body("items.nome", contains("Whey Açaí " + tag))
                .body("page", is(1)).body("totalPages", is(3)).body("totalItems", is(3));
    }

    @Test
    void recusaParametrosInvalidos() {
        for (Map<String, Object> params : List.<Map<String, Object>>of(Map.of("pageSize", 0), Map.of("pageSize", 101),
                Map.of("page", -1), Map.of("ordenar", "preco"), Map.of("ids", "1,abc"), Map.of("ids", "-3"),
                Map.of("categoria", 0), Map.of("precoMax", "-1"))) {
            given().queryParams(params).get("/vitrine/produtos").then().statusCode(400)
                    .contentType("application/problem+json");
        }
        String muitos = String.join(",", java.util.stream.LongStream.rangeClosed(1, 101).mapToObj(String::valueOf).toList());
        given().queryParam("ids", muitos).get("/vitrine/produtos").then().statusCode(400);
    }

    @Test
    void idsDevolvemFavoritosMesmoForaDeVenda() {
        given().queryParam("ids", inativo + "," + semMarca + "," + inativo).get("/vitrine/produtos").then().statusCode(200)
                .body("totalItems", is(2))
                .body("items.find { it.nome == 'Inativo " + tag + "' }.vendavel", is(false))
                .body("items.find { it.nome == 'Inativo " + tag + "' }.disponibilidade", is("INDISPONIVEL"));
    }

    @Test
    void detalheMostraForaDeVendaComo200EInexistenteComo404() {
        for (long id : List.of(inativo, deCatInativa, deMarcaInativa)) {
            given().get("/vitrine/produtos/" + id).then().statusCode(200)
                    .body("vendavel", is(false)).body("disponibilidade", is("INDISPONIVEL"))
                    .body("limiteCompra", is(0)).body("$", not(hasKey("estoque")));
        }
        given().get("/vitrine/produtos/" + ultimas).then().statusCode(200)
                .body("vendavel", is(true)).body("disponibilidade", is("ULTIMAS_UNIDADES"));
        given().get("/vitrine/produtos/999999999").then().statusCode(404).contentType("application/problem+json");
    }

    @Test
    void filtrosSoConsideramProdutosAVenda() {
        given().get("/vitrine/filtros").then().statusCode(200)
                .body("categorias.nome", hasItem("Categoria " + tag))
                .body("categorias.nome", not(hasItem("Categoria off " + tag)))
                .body("marcas.nome", hasItem("Marca " + tag))
                .body("marcas.nome", not(hasItem("Marca off " + tag)))
                .body("sabores", hasItems("Açaí", "Chocolate"))
                .body("pesos", hasItems(450, 900))
                .body("precoMin", notNullValue()).body("precoMax", notNullValue());
    }

    @Test
    void validaCarrinhoSemRevelarEstoque() {
        var itens = List.of(item(semMarca, 2), item(inativo, 1), item(ultimas, 5), item(esgotado, 1),
                item(999999999L, 1), item(deMarcaInativa, 1));
        var resposta = given().contentType("application/json").body(Map.of("itens", itens))
                .post("/vitrine/carrinho/validar").then().statusCode(200)
                .body("valido", is(false))
                .body("itens.atende", contains(true, false, false, false, false, false))
                .body("itens[1].mensagem", is("Produto indisponível no momento."))
                .body("itens[2].mensagem", not(containsString("3")))
                .body("itens[3].mensagem", is("Produto esgotado."))
                .body("itens[4].produto", nullValue())
                .body("itens[0].produto", not(hasKey("estoque")))
                .extract().jsonPath();
        assertEquals(0, new BigDecimal("200.00").compareTo(new BigDecimal(resposta.getString("subtotal"))));

        given().contentType("application/json").body(Map.of("itens", List.of(item(semMarca, 11))))
                .post("/vitrine/carrinho/validar").then().statusCode(200)
                .body("valido", is(false)).body("itens[0].mensagem", is("Limite de 10 unidades por produto."));
        given().contentType("application/json").body(Map.of("itens", List.of(item(semMarca, 2), item(ultimas, 3))))
                .post("/vitrine/carrinho/validar").then().statusCode(200).body("valido", is(true));
    }

    @Test
    void recusaCarrinhoInvalido() {
        List<Object> bodies = new ArrayList<>();
        bodies.add(Map.of("itens", List.of()));
        bodies.add(Map.of("itens", List.of(item(semMarca, 0))));
        bodies.add(Map.of("itens", List.of(item(semMarca, 100))));
        bodies.add(Map.of("itens", List.of(item(semMarca, 1), item(semMarca, 2))));
        bodies.add(Map.of("itens", java.util.stream.LongStream.rangeClosed(1, 51).mapToObj(i -> item(i, 1)).toList()));
        for (Object body : bodies)
            given().contentType("application/json").body(body).post("/vitrine/carrinho/validar").then().statusCode(400)
                    .contentType("application/problem+json");
    }

    private static Map<String, Object> item(long produtoId, int quantidade) {
        return Map.of("produtoId", produtoId, "quantidade", quantidade);
    }

    private static Categoria categoria(EntityManager em, String nome, boolean ativo) {
        Categoria c = new Categoria(); c.setNome(nome); c.setAtivo(ativo); em.persist(c); return c;
    }

    private static Marca marca(EntityManager em, String nome, boolean ativo) {
        Marca m = new Marca(); m.setNome(nome); m.setAtivo(ativo); em.persist(m); return m;
    }

    private static Produto produto(EntityManager em, String nome, Categoria c, Marca m, String preco, int estoque,
            boolean ativo, String sabor, Integer peso) {
        Produto p = new Produto();
        p.setNome(nome); p.setCategoria(c); p.setMarca(m); p.setPreco(new BigDecimal(preco)); p.setEstoque(estoque);
        p.setAtivo(ativo); p.setSabor(sabor); p.setPesoGramas(peso);
        p.setSku("VT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
        em.persist(p);
        return p;
    }
}
