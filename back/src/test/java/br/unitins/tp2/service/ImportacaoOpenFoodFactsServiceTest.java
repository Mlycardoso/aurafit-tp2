package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.unitins.tp2.OpenFoodFactsClientFake;
import br.unitins.tp2.dto.AlergenoDTO;
import br.unitins.tp2.exception.ServicoExternoException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Alergeno;
import br.unitins.tp2.model.FonteNutricao;
import br.unitins.tp2.model.TipoAlergeno;

/** Mapeamento, cache e limite da importacao do Open Food Facts, sem rede (dados ficticios). */
public class ImportacaoOpenFoodFactsServiceTest {

    public static final String COMPLETO = """
        {"code":"x","product_name":"Whey Teste","product_name_pt":"Whey Teste Baunilha","brands":"Marca Ficticia",
         "serving_size":"30 g (1 dosador)","serving_quantity":30,
         "nutriments":{"energy-kcal_serving":118,"carbohydrates_serving":3.1,"sugars_serving":2,"proteins_serving":24,
           "fat_serving":1.4,"saturated-fat_serving":0.8,"sodium_serving":0.055,"fiber_100g":1},
         "allergens_tags":["en:milk","en:mustard"],"traces_tags":["en:soybeans","en:milk"],
         "labels_tags":["en:no-added-sugar","en:vegan"],
         "ingredients_text":"Whey protein","ingredients_text_pt":"Proteína concentrada do soro do leite (fictício)."}""";

    private ImportacaoOpenFoodFactsService service;
    private OpenFoodFactsClientFake fake;
    private Relogio relogio;

    @BeforeEach
    void preparar() {
        fake = new OpenFoodFactsClientFake();
        relogio = new Relogio(Instant.parse("2026-12-10T15:00:00Z"));
        service = new ImportacaoOpenFoodFactsService();
        service.client = fake;
        service.limitePorMinuto = 3;
        service.cacheMinutos = 60;
        service.relogio = relogio;
    }

    @Test
    void mapeiaPorcaoNutrientesAlergenicosSelosEIngredientes() {
        String gtin = gtin("200000000002");
        fake.cadastrar(gtin, COMPLETO);
        var r = service.preVisualizar(gtin);
        var n = r.nutricao();
        assertEquals("Whey Teste Baunilha", r.nomeProduto());
        assertEquals("Marca Ficticia", r.marca());
        assertEquals(0, n.porcaoG().compareTo(new BigDecimal("30")));
        assertEquals("30 g (1 dosador)", n.medidaCaseira());
        assertEquals(0, n.valorEnergeticoKcal().compareTo(new BigDecimal("118")));
        assertEquals(0, n.proteinasG().compareTo(new BigDecimal("24")));
        assertEquals(0, n.sodioMg().compareTo(new BigDecimal("55")), "sódio em g → mg, sem arredondar antes");
        assertEquals(0, n.fibraAlimentarG().compareTo(new BigDecimal("0.30")), "fibra calculada a partir de 100 g");
        assertNull(n.acucaresAdicionadosG());
        assertEquals(FonteNutricao.OPEN_FOOD_FACTS, n.fonte());
        assertEquals(LocalDateTime.of(2026, 12, 10, 15, 0), n.importadoEm());
        // Em "contém" e "pode conter", vale "contém"; mostarda fica fora da lista controlada.
        assertEquals(List.of(new AlergenoDTO(Alergeno.LEITE, TipoAlergeno.CONTEM), new AlergenoDTO(Alergeno.SOJA, TipoAlergeno.PODE_CONTER)), r.alergenos());
        assertEquals(List.of("en:mustard"), r.alergenosNaoMapeados());
        assertEquals(Boolean.TRUE, r.vegano());
        assertNull(r.zeroLactose(), "sem selo = não informado, nunca false");
        assertNull(r.semAcucar(), "sem adição de açúcar não vira sem açúcar");
        assertEquals("Proteína concentrada do soro do leite (fictício).", r.ingredientes());
        String avisos = String.join(" | ", r.avisos());
        assertTrue(avisos.contains("a partir dos dados por 100 g"), avisos);
        assertTrue(avisos.contains("sem adição de açúcar"), avisos);
        assertTrue(avisos.contains("en:mustard"), avisos);
        assertFalse(avisos.contains("difere mais de 15%"), avisos);
        assertTrue(r.atribuicao().contains("ODbL"));
    }

    @Test
    void semPorcaoEmGramasNaoMontaTabelaEAvisaInconsistencias() {
        String semPorcao = gtin("200000000003"), ml = gtin("200000000004"), inconsistente = gtin("200000000005");
        fake.cadastrar(semPorcao, "{\"nutriments\":{\"proteins_100g\":80},\"ingredients_text\":\"Soro de leite\"}");
        fake.cadastrar(ml, "{\"product_name\":\"Bebida teste\",\"serving_quantity\":30,\"serving_quantity_unit\":\"ml\"}");
        fake.cadastrar(inconsistente, "{\"serving_quantity\":30,\"nutriments\":{\"proteins_serving\":40,\"energy-kcal_serving\":160,"
            + "\"carbohydrates_serving\":0,\"fat_serving\":0}}");
        var r = service.preVisualizar(semPorcao);
        assertNull(r.nutricao());
        assertEquals("Soro de leite", r.ingredientes());
        assertTrue(r.avisos().get(0).contains("Informe a porção do rótulo"), r.avisos().get(0));
        // Sem a porcao, os valores por 100 g vao para a tela calcular a tabela com a porcao informada pelo admin.
        assertEquals(0, new java.math.BigDecimal("80").compareTo(r.por100g().proteinasG()));
        assertNull(r.por100g().carboidratosG());
        var semNada = service.preVisualizar(ml);
        assertNull(semNada.nutricao());
        assertNull(semNada.por100g());
        assertTrue(semNada.avisos().get(0).contains("preencha a tabela nutricional pelo rótulo"));
        assertTrue(String.join(" ", service.preVisualizar(inconsistente).avisos()).contains("Proteína maior que a porção"));
    }

    @Test
    void por100gUsaKjESalQuandoFaltamEIgnoraNegativos() {
        String g = gtin("200000000006");
        fake.cadastrar(g, "{\"product_name\":\"Whey teste\",\"nutriments\":{\"energy-kj_100g\":1673.6,\"salt_100g\":0.25,"
            + "\"proteins_100g\":80,\"fat_100g\":-1}}");
        var p = service.preVisualizar(g).por100g();
        assertEquals(0, new BigDecimal("400").compareTo(p.valorEnergeticoKcal()));
        assertEquals(0, new BigDecimal("100").compareTo(p.sodioMg()), "sal / 2,5 = sódio; g → mg");
        assertNull(p.gordurasTotaisG());
    }

    @Test
    void camposObrigatoriosAusentesViramAviso() {
        String g = gtin("200000000006");
        fake.cadastrar(g, "{\"serving_quantity\":25,\"nutriments\":{\"proteins_serving\":20}}");
        var r = service.preVisualizar(g);
        assertEquals(0, r.nutricao().proteinasG().compareTo(new BigDecimal("20")));
        assertTrue(String.join(" ", r.avisos()).contains("valor energético, carboidratos, gorduras totais"));
    }

    @Test
    void cacheEvitaNovaChamadaAteExpirar() {
        String g = gtin("200000000002");
        fake.cadastrar(g, COMPLETO);
        service.preVisualizar(g);
        service.preVisualizar(g);
        assertEquals(1, fake.chamadas.get());
        relogio.avancar(61 * 60);
        service.preVisualizar(g);
        assertEquals(2, fake.chamadas.get());
    }

    @Test
    void naoEncontradoTambemEntraNoCacheEDa404() {
        String g = gtin("200000000007");
        var e = assertThrows(ServicoExternoException.class, () -> service.preVisualizar(g));
        assertEquals(404, e.getStatus());
        assertTrue(e.getMessage().contains("preencha a tabela manualmente"));
        assertThrows(ServicoExternoException.class, () -> service.preVisualizar(g));
        assertEquals(1, fake.chamadas.get());
        // O OFF real responde "product found" para alguns codigos sem nenhum dado: tambem vira 404.
        String vazio = gtin("200000000008");
        fake.cadastrar(vazio, "{\"code\":\"" + vazio + "\",\"nutriments\":{},\"allergens_tags\":[]}");
        assertEquals(404, assertThrows(ServicoExternoException.class, () -> service.preVisualizar(vazio)).getStatus());
    }

    @Test
    void limitePorMinutoSoContaChamadasReais() {
        for (String base : List.of("200000000010", "200000000011", "200000000012")) {
            String g = gtin(base);
            fake.cadastrar(g, COMPLETO);
            service.preVisualizar(g);
            service.preVisualizar(g); // cache: nao conta
        }
        var e = assertThrows(ServicoExternoException.class, () -> service.preVisualizar(gtin("200000000013")));
        assertEquals(429, e.getStatus());
        relogio.avancar(61);
        assertThrows(ServicoExternoException.class, () -> service.preVisualizar(gtin("200000000013")), "404: ja liberado pelo limite");
        assertEquals(4, fake.chamadas.get());
    }

    @Test
    void gtinInvalidoNemConsultaEIndisponivelVira503() {
        assertThrows(ValidationException.class, () -> service.preVisualizar("2000000000009"));
        assertThrows(ValidationException.class, () -> service.preVisualizar("abc"));
        assertEquals(0, fake.chamadas.get());
        var e = assertThrows(ServicoExternoException.class, () -> service.preVisualizar(OpenFoodFactsClientFake.FORA_DO_AR));
        assertEquals(503, e.getStatus());
    }

    @Test
    void userAgentIdentificadoComContatoValido() {
        var c = new OpenFoodFactsClient();
        c.timeoutSegundos = 5;
        c.contato = Optional.of("contato@example.test");
        c.iniciar();
        assertEquals("AuraFit-TP/1.0 (projeto academico; contato@example.test)", c.userAgent());
        c.contato = Optional.of("texto (sem) e-mail");
        c.iniciar();
        assertEquals("AuraFit-TP/1.0 (projeto academico)", c.userAgent());
        c.contato = Optional.empty();
        c.iniciar();
        assertEquals("AuraFit-TP/1.0 (projeto academico)", c.userAgent());
    }

    /** EAN-13 ficticio (prefixo 200, circulacao restrita) com o digito verificador. */
    static String gtin(String base12) {
        int soma = 0;
        for (int i = 11, peso = 3; i >= 0; i--, peso = 4 - peso) soma += (base12.charAt(i) - '0') * peso;
        return base12 + (10 - soma % 10) % 10;
    }

    static final class Relogio extends Clock {
        private Instant agora;
        Relogio(Instant agora) { this.agora = agora; }
        void avancar(long segundos) { agora = agora.plusSeconds(segundos); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return agora; }
    }
}
