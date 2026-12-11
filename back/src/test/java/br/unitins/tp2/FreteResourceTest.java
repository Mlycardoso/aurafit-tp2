package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

@QuarkusTest
class FreteResourceTest {

    // ---------------------------------------------------------------- autorizacao

    @Test
    void tabelaExigeAdmin() {
        given().get("/fretes").then().statusCode(401).contentType("application/problem+json");
        given().get("/fretes/config").then().statusCode(401);
    }

    @Test @TestSecurity(user = "cliente", roles = {"CLIENTE"})
    void clienteNaoMexeNaTabela() {
        given().get("/fretes").then().statusCode(403);
        given().contentType("application/json").body(faixa("AC", 0, 100, "NORMAL", 1, true)).post("/fretes").then().statusCode(403);
        given().contentType("application/json").body(Map.of("gratisTipoEntrega", "NORMAL")).put("/fretes/config").then().statusCode(403);
        given().delete("/fretes/1").then().statusCode(403);
    }

    // ---------------------------------------------------------------- administracao

    @Test @TestSecurity(user = "admin", roles = {"ADMIN"})
    void adminCriaAlteraEExcluiFaixaSemSobreposicao() {
        given().get("/fretes").then().statusCode(200)
                .body("faixas.findAll { it.uf == null }.tipoEntrega", hasItems("NORMAL", "RAPIDA"))
                .body("avisos", not(hasItem(startsWith("Não há faixa nacional"))));
        int id = given().contentType("application/json").body(faixa("ac", 0, 1000, "NORMAL", 3, true))
                .post("/fretes").then().statusCode(201)
                .body("uf", is("AC")).body("valor", is(12.5f)).body("ativo", is(true)).extract().path("id");
        try {
            // Sobreposicao na mesma UF e tipo: 409. Outra UF, outro tipo ou faixa inativa: aceitas.
            given().contentType("application/json").body(faixa("AC", 1000, 2000, "NORMAL", 3, true))
                    .post("/fretes").then().statusCode(409).contentType("application/problem+json")
                    .body("detail", containsString("de 0 g a 1000 g"));
            given().contentType("application/json").body(faixa("AC", 1000, 2000, "NORMAL", 3, false))
                    .post("/fretes").then().statusCode(201).extract().path("id");
            given().contentType("application/json").body(faixa("AC", 1001, 2000, "NORMAL", 5, true))
                    .put("/fretes/" + id).then().statusCode(200); // a faixa de 1000 g a 2000 g esta inativa: nao colide
            given().contentType("application/json").body(faixa("AC", 0, 500, "NORMAL", 2, true))
                    .put("/fretes/" + id).then().statusCode(200).body("pesoMaxG", is(500)).body("diasUteis", is(2));
        } finally {
            given().get("/fretes").then().extract().<List<Integer>>path("faixas.findAll { it.uf == 'AC' }.id")
                    .forEach(f -> given().delete("/fretes/" + f).then().statusCode(204));
        }
        given().delete("/fretes/" + id).then().statusCode(404);
        given().contentType("application/json").body(faixa("AC", 0, 1, "NORMAL", 1, true)).put("/fretes/999999").then().statusCode(404);
    }

    @Test @TestSecurity(user = "admin", roles = {"ADMIN"})
    void faixaInvalidaRecebeMensagensEmPortugues() {
        given().contentType("application/json").body(faixa("XX", 0, 100, "NORMAL", 1, true)).post("/fretes").then()
                .statusCode(400).body("errors.field", hasItem("uf"));
        given().contentType("application/json").body(faixa("SP", 500, 100, "NORMAL", 1, true)).post("/fretes").then()
                .statusCode(400).body("errors.message", hasItem("O peso final deve ser maior ou igual ao peso inicial."));
        Map<String, Object> ruim = faixa("SP", -1, 2_000_000, "NORMAL", 0, true);
        ruim.put("valor", -1);
        given().contentType("application/json").body(ruim).post("/fretes").then().statusCode(400)
                .body("errors.message", hasItems("O peso inicial não pode ser negativo.", "O peso final passa do limite de 1.000.000 g.",
                        "O valor não pode ser negativo.", "O prazo mínimo é 1 dia útil."));
        given().contentType("application/json").body(Map.of()).post("/fretes").then().statusCode(400)
                .body("errors.message", hasItems("Informe o peso inicial.", "Escolha o tipo de entrega.", "Informe o valor do frete."));
    }

    // ---------------------------------------------------------------- cotacao publica

    @Test @TestSecurity(user = "admin", roles = {"ADMIN"})
    void cotacaoUsaAUfDoCepEOFreteGratis() {
        long produto = produtoDoImport();
        given().contentType("application/json").body(Map.of("cep", "01001-000", "itens", List.of(Map.of("produtoId", produto, "quantidade", 2))))
                .post("/vitrine/frete").then().statusCode(200)
                .body("uf", is("SP")).body("municipio", is("Sao Paulo")).body("pesoTotalGramas", is(1800))
                .body("opcoes.tipo", contains("NORMAL", "RAPIDA")).body("opcoes.frete", contains(14.9f, 29.9f))
                .body("opcoes.gratis", contains(false, false)).body("gratisAPartirDe", nullValue())
                .body("$", not(hasKey("logradouro")));
        given().queryParam("cep", "01001000").get("/vitrine/produtos/" + produto + "/frete").then().statusCode(200)
                .body("pesoTotalGramas", is(900));
        try {
            given().contentType("application/json").body(Map.of("gratisAPartirDe", 1, "gratisTipoEntrega", "RAPIDA"))
                    .put("/fretes/config").then().statusCode(200).body("gratisAPartirDe", is(1.0f));
            given().queryParam("cep", "01001000").get("/vitrine/produtos/" + produto + "/frete").then().statusCode(200)
                    .body("opcoes.gratis", contains(false, true)).body("opcoes.frete", contains(14.9f, 0f))
                    .body("opcoes.freteTabela", contains(14.9f, 29.9f));
        } finally {
            Map<String, Object> desligado = new HashMap<>();
            desligado.put("gratisAPartirDe", null);
            desligado.put("gratisTipoEntrega", "NORMAL");
            given().contentType("application/json").body(desligado).put("/fretes/config").then().statusCode(200)
                    .body("gratisAPartirDe", nullValue());
        }
    }

    @Test
    void cotacaoValidaCepEItens() {
        long produto = produtoDoImport();
        given().queryParam("cep", "123").get("/vitrine/produtos/" + produto + "/frete").then().statusCode(400)
                .body("errors.field", hasItem("cep"));
        given().queryParam("cep", "70000000").get("/vitrine/produtos/" + produto + "/frete").then().statusCode(400); // fake: nao existe
        given().queryParam("cep", CepServiceFake.FORA_DO_AR).get("/vitrine/produtos/" + produto + "/frete").then().statusCode(503);
        given().get("/vitrine/produtos/" + produto + "/frete").then().statusCode(400);
        given().queryParam("cep", "01001000").get("/vitrine/produtos/999999/frete").then().statusCode(404);
        given().contentType("application/json").body(Map.of("cep", "01001000", "itens", List.of())).post("/vitrine/frete").then()
                .statusCode(400).body("errors.message", hasItem("O carrinho está vazio."));
        given().contentType("application/json").body(Map.of("cep", "01001000", "itens", List.of(Map.of("produtoId", 999999, "quantidade", 1))))
                .post("/vitrine/frete").then().statusCode(422);
    }

    @Test @TestSecurity(user = "admin", roles = {"ADMIN"})
    void produtoSemPesoFicaForaDeVendaComAvisoNoAdmin() {
        int categoria = given().get("/vitrine/produtos/" + produtoDoImport()).then().extract().path("categoria.id");
        int id = given().contentType("application/json").body(Map.of("nome", "Whey sem peso " + java.util.UUID.randomUUID(),
                "preco", 100, "estoque", 5, "ativo", true, "idCategoria", categoria))
                .post("/produtos").then().statusCode(201).extract().path("id");
        try {
            given().get("/vitrine/produtos/" + id).then().statusCode(200)
                    .body("vendavel", is(false)).body("disponibilidade", is("INDISPONIVEL")).body("limiteCompra", is(0));
            given().contentType("application/json").body(Map.of("itens", List.of(Map.of("produtoId", id, "quantidade", 1))))
                    .post("/vitrine/carrinho/validar").then().statusCode(200).body("valido", is(false))
                    .body("itens[0].mensagem", is("Frete indisponível para este produto: peso não cadastrado."));
            given().queryParam("cep", "01001000").get("/vitrine/produtos/" + id + "/frete").then().statusCode(422);
            given().get("/fretes").then().statusCode(200).body("produtosSemPeso", greaterThanOrEqualTo(1))
                    .body("avisos", hasItem(containsString("sem peso")));
        } finally {
            ProdutoTestCleanup.remover(id);
        }
    }

    private static long produtoDoImport() {
        return ((Number) given().get("/vitrine/produtos?q=Whey Isolado 900g").then().statusCode(200)
                .extract().path("items[0].id")).longValue();
    }

    private static Map<String, Object> faixa(String uf, int min, int max, String tipo, int dias, boolean ativo) {
        Map<String, Object> m = new HashMap<>();
        m.put("uf", uf);
        m.put("pesoMinG", min);
        m.put("pesoMaxG", max);
        m.put("tipoEntrega", tipo);
        m.put("valor", 12.5);
        m.put("diasUteis", dias);
        m.put("ativo", ativo);
        return m;
    }
}
