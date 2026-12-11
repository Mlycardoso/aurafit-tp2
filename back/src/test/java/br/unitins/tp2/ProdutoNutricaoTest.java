package br.unitins.tp2;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;

/** GTIN e tabela nutricional: validacao, preservacao, remocao e exposicao publica (sem dados internos). */
@QuarkusTest
@TestSecurity(user = "admin", roles = {"ADMIN"})
class ProdutoNutricaoTest {

    private int categoria;
    private Integer produto, outro;

    @BeforeEach
    void preparar() {
        categoria = given().contentType("application/json").body(Map.of("nome", "Nutri " + UUID.randomUUID(), "ativo", true))
            .post("/categorias").then().statusCode(201).extract().path("id");
    }

    @AfterEach
    void limpar() {
        if (produto != null) ProdutoTestCleanup.remover(produto);
        if (outro != null) ProdutoTestCleanup.remover(outro);
        given().delete("/categorias/" + categoria).then().statusCode(204);
    }

    @Test
    void cadastraPreservaRemoveEExpoeNaVitrine() {
        String gtin = gtinFicticio();
        var dto = produto(gtin);
        var nutricao = nutricao();
        nutricao.put("importadoEm", "2026-01-01T10:00:00"); // ignorado para MANUAL
        dto.put("nutricao", nutricao);
        produto = given().contentType("application/json").body(dto).post("/produtos").then().statusCode(201)
            .body("gtin", is(gtin))
            .body("nutricao.porcaoG", num("30"))
            .body("nutricao.proteinasG", num("24"))
            .body("nutricao.fonte", is("MANUAL"))
            .body("nutricao.importadoEm", nullValue())
            .body("nutricao.atualizadoEm", notNullValue())
            .extract().path("id");

        // Vitrine: tabela e calculos, sem datas internas; nas listas a tabela nao vem.
        given().get("/vitrine/produtos/" + produto).then().statusCode(200)
            .body("gtin", is(gtin))
            .body("nutricao.proteinaPorDoseG", num("24"))
            .body("nutricao.percentualProteina", is(80))
            .body("nutricao.dosesPorEmbalagem", is(30))
            .body("nutricao.sodioMg", num("50"))
            .body("nutricao.fonte", is("MANUAL"))
            .body("nutricao", not(hasKey("importadoEm")))
            .body("nutricao", not(hasKey("atualizadoEm")))
            .body("$", not(hasKey("estoque")));
        given().queryParam("ids", produto).get("/vitrine/produtos").then().statusCode(200)
            .body("items[0].nutricao", nullValue());

        // PUT sem nutricao preserva a tabela; gtin vazio remove o codigo.
        dto.put("gtin", "");
        dto.put("estoque", 8);
        given().contentType("application/json").body(dto).put("/produtos/" + produto).then().statusCode(200)
            .body("gtin", nullValue()).body("nutricao.proteinasG", num("24"));

        // Importacao do Open Food Facts exige a data; ela e devolvida ao admin.
        var off = nutricao();
        off.put("fonte", "OPEN_FOOD_FACTS");
        off.put("importadoEm", "2026-12-01T09:30:00");
        dto.put("nutricao", off);
        given().contentType("application/json").body(dto).put("/produtos/" + produto).then().statusCode(200)
            .body("nutricao.fonte", is("OPEN_FOOD_FACTS")).body("nutricao.importadoEm", startsWith("2026-12-01T09:30"));
        given().get("/vitrine/produtos/" + produto).then().statusCode(200).body("nutricao.fonte", is("OPEN_FOOD_FACTS"));

        given().delete("/produtos/" + produto + "/nutricao").then().statusCode(204);
        given().get("/produtos/" + produto).then().statusCode(200).body("nutricao", nullValue());
        given().delete("/produtos/" + produto + "/nutricao").then().statusCode(204);
        given().get("/vitrine/produtos/" + produto).then().statusCode(200).body("nutricao", nullValue());
        given().delete("/produtos/99999999/nutricao").then().statusCode(404);
    }

    @Test
    void recusaGtinENutricaoInvalidos() {
        String gtin = gtinFicticio();
        produto = given().contentType("application/json").body(produto(gtin)).post("/produtos").then().statusCode(201)
            .extract().path("id");

        var dto = produto(gtinFicticio());
        dto.put("gtin", gtin.substring(0, 12) + ((gtin.charAt(12) - '0' + 1) % 10)); // verificador trocado
        erro(dto, "gtin", "verificador");
        dto.put("gtin", "12345");
        erro(dto, "gtin", "dígitos");
        dto.put("gtin", gtin);
        erro(dto, "gtin", "Já existe");
        dto.put("gtin", null);

        erroNutricao(dto, "porcaoG", "0", "porcaoG");
        erroNutricao(dto, "proteinasG", "31", "proteinasG");
        erroNutricao(dto, "sodioMg", "-1", "sodioMg");
        erroNutricao(dto, "carboidratosG", null, "carboidratosG");
        erroNutricao(dto, "proteinasG", "24.123", "proteinasG");

        var off = nutricao();
        off.put("fonte", "OPEN_FOOD_FACTS");
        dto.put("nutricao", off);
        erro(dto, "importadoEm", "data");
        off.put("importadoEm", LocalDateTime.now().plusDays(1).withNano(0).toString());
        erro(dto, "importadoEm", "futuro");

        // Nada foi criado pelas tentativas recusadas.
        dto.put("nutricao", null);
        outro = given().contentType("application/json").body(dto).post("/produtos").then().statusCode(201)
            .body("nutricao", nullValue()).body("gtin", nullValue()).extract().path("id");
    }

    private void erroNutricao(HashMap<String, Object> dto, String campo, String valor, String esperado) {
        var n = nutricao();
        n.put(campo, valor == null ? null : new BigDecimal(valor));
        dto.put("nutricao", n);
        erro(dto, esperado, null);
        dto.put("nutricao", null);
    }

    private void erro(HashMap<String, Object> dto, String campo, String trecho) {
        var r = given().contentType("application/json").body(dto).post("/produtos").then().statusCode(400)
            .body("errors.field", hasItem(campo));
        if (trecho != null) r.body("errors.message", hasItem(containsString(trecho)));
    }

    private HashMap<String, Object> produto(String gtin) {
        var dto = new HashMap<String, Object>(Map.of("nome", "Whey nutri " + UUID.randomUUID(), "preco", 120,
            "estoque", 10, "ativo", true, "idCategoria", categoria, "pesoGramas", 900));
        dto.put("gtin", gtin);
        return dto;
    }

    private static HashMap<String, Object> nutricao() {
        var n = new HashMap<String, Object>();
        n.put("porcaoG", new BigDecimal("30"));
        n.put("medidaCaseira", "1 dosador");
        n.put("valorEnergeticoKcal", new BigDecimal("120"));
        n.put("carboidratosG", new BigDecimal("3"));
        n.put("proteinasG", new BigDecimal("24"));
        n.put("gordurasTotaisG", new BigDecimal("1.5"));
        n.put("sodioMg", new BigDecimal("50"));
        n.put("fonte", "MANUAL");
        return n;
    }

    /** Compara numeros JSON pelo valor (24, 24.0 e 24.00 sao iguais), qualquer que seja o tipo devolvido. */
    private static org.hamcrest.Matcher<Object> num(String esperado) {
        return new org.hamcrest.TypeSafeMatcher<>() {
            @Override protected boolean matchesSafely(Object valor) {
                return valor instanceof Number && new BigDecimal(valor.toString()).compareTo(new BigDecimal(esperado)) == 0;
            }
            @Override public void describeTo(org.hamcrest.Description d) { d.appendText("número igual a " + esperado); }
        };
    }

    /** EAN-13 ficticio com prefixo 200 (circulacao restrita) e digito verificador correto. */
    static String gtinFicticio() {
        StringBuilder base = new StringBuilder("200");
        for (int i = 0; i < 9; i++) base.append(ThreadLocalRandom.current().nextInt(10));
        int soma = 0;
        for (int i = 11, peso = 3; i >= 0; i--, peso = 4 - peso) soma += (base.charAt(i) - '0') * peso;
        return base.append((10 - soma % 10) % 10).toString();
    }
}
