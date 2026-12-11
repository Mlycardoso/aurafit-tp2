package br.unitins.tp2.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import com.fasterxml.jackson.databind.JsonNode;

import br.unitins.tp2.dto.AlergenoDTO;
import br.unitins.tp2.dto.ImportacaoOpenFoodFactsDTO;
import br.unitins.tp2.dto.NutricaoDTO;
import br.unitins.tp2.exception.ServicoExternoException;
import br.unitins.tp2.exception.ValidationException;
import br.unitins.tp2.model.Alergeno;
import br.unitins.tp2.model.FonteNutricao;
import br.unitins.tp2.model.TipoAlergeno;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Importacao do Open Food Facts so em pre-visualizacao (nada e gravado). Cache em memoria por GTIN e limite
 * local de consultas por minuto (so chamadas reais contam; respostas do cache nao).
 */
@ApplicationScoped
public class ImportacaoOpenFoodFactsService {

    public static final String ATRIBUICAO = "Dados do Open Food Facts (openfoodfacts.org), licença ODbL. Confira com o rótulo antes de salvar.";
    static final int MAX_CACHE = 500;

    /** Tags de alergenos do Open Food Facts para a lista controlada (Látex não tem tag no OFF). */
    static final Map<String, Alergeno> ALERGENOS = Map.of(
            "en:milk", Alergeno.LEITE, "en:soybeans", Alergeno.SOJA, "en:gluten", Alergeno.GLUTEN,
            "en:eggs", Alergeno.OVO, "en:peanuts", Alergeno.AMENDOIM, "en:nuts", Alergeno.CASTANHAS,
            "en:fish", Alergeno.PEIXE, "en:crustaceans", Alergeno.CRUSTACEOS);

    @Inject OpenFoodFactsClient client;

    @ConfigProperty(name = "aurafit.openfoodfacts.limite-por-minuto", defaultValue = "10")
    int limitePorMinuto;

    @ConfigProperty(name = "aurafit.openfoodfacts.cache-minutos", defaultValue = "60")
    int cacheMinutos;

    Clock relogio = Clock.systemDefaultZone();

    private record Entrada(Optional<ImportacaoOpenFoodFactsDTO> valor, Instant expira) {}
    private final Map<String, Entrada> cache = new ConcurrentHashMap<>();
    private final Deque<Instant> chamadas = new ArrayDeque<>();

    public ImportacaoOpenFoodFactsDTO preVisualizar(String gtin) {
        String codigo = gtin == null ? "" : gtin.strip();
        if (!Gtin.valido(codigo))
            throw ValidationException.of("gtin", "Informe um GTIN válido (8, 12, 13 ou 14 dígitos, com o dígito verificador correto).");
        Instant agora = relogio.instant();
        Entrada entrada = cache.get(codigo);
        if (entrada == null || entrada.expira().isBefore(agora)) {
            reservarChamada(agora);
            // O OFF pode responder "product found" com um registro vazio: sem dados uteis conta como nao encontrado.
            Optional<ImportacaoOpenFoodFactsDTO> valor = client.buscar(codigo).filter(ImportacaoOpenFoodFactsService::temDados)
                    .map(p -> mapear(codigo, p));
            // "Nao encontrado" fica menos tempo, pois o produto pode ser cadastrado no OFF depois.
            int minutos = valor.isPresent() ? cacheMinutos : Math.min(cacheMinutos, 10);
            entrada = new Entrada(valor, agora.plusSeconds(minutos * 60L));
            guardar(codigo, entrada, agora);
        }
        return entrada.valor().orElseThrow(() -> ServicoExternoException.naoEncontrado(
                "Produto não encontrado no Open Food Facts. Confira o código ou preencha a tabela manualmente."));
    }

    private synchronized void reservarChamada(Instant agora) {
        while (!chamadas.isEmpty() && chamadas.peekFirst().isBefore(agora.minusSeconds(60))) chamadas.pollFirst();
        if (chamadas.size() >= limitePorMinuto)
            throw ServicoExternoException.limite("Muitas consultas ao Open Food Facts em pouco tempo. Aguarde um minuto e tente de novo.");
        chamadas.addLast(agora);
    }

    private void guardar(String codigo, Entrada entrada, Instant agora) {
        if (cache.size() >= MAX_CACHE) {
            cache.values().removeIf(e -> e.expira().isBefore(agora));
            if (cache.size() >= MAX_CACHE) cache.clear();
        }
        cache.put(codigo, entrada);
    }

    ImportacaoOpenFoodFactsDTO mapear(String gtin, JsonNode p) {
        List<String> avisos = new ArrayList<>();
        LocalDateTime importadoEm = LocalDateTime.now(relogio).withNano(0);

        BigDecimal porcao = porcao(p);
        NutricaoDTO nutricao = null;
        ImportacaoOpenFoodFactsDTO.Por100g por100g = por100g(p.path("nutriments"));
        if (porcao == null) {
            avisos.add(por100g == null
                    ? "O Open Food Facts não informa a porção em gramas: preencha a tabela nutricional pelo rótulo."
                    : "O Open Food Facts não informa a porção em gramas. Informe a porção do rótulo para calcular a tabela a partir dos valores por 100 g.");
        } else {
            JsonNode n = p.path("nutriments");
            Conversor c = new Conversor(n, porcao);
            BigDecimal kcal = c.valor("energy-kcal");
            if (kcal == null) {
                BigDecimal kj = c.bruto("energy-kj");
                kcal = kj == null ? null : kj.divide(new BigDecimal("4.184"), 2, RoundingMode.HALF_UP);
            }
            BigDecimal sodioG = c.bruto("sodium");
            if (sodioG == null) {
                BigDecimal sal = c.bruto("salt");
                sodioG = sal == null ? null : sal.divide(new BigDecimal("2.5"), 6, RoundingMode.HALF_UP);
            }
            nutricao = new NutricaoDTO(porcao, texto(p.path("serving_size").asText(null), 60), kcal,
                    c.valor("carbohydrates"), c.valor("sugars"), c.valor("added-sugars"), c.valor("proteins"),
                    c.valor("fat"), c.valor("saturated-fat"), c.valor("trans-fat"), c.valor("fiber"),
                    sodioG == null ? null : sodioG.multiply(BigDecimal.valueOf(1000)).setScale(2, RoundingMode.HALF_UP),
                    FonteNutricao.OPEN_FOOD_FACTS, importadoEm);
            if (c.usou100g) avisos.add("Alguns valores foram calculados a partir dos dados por 100 g. Confira com o rótulo.");
            List<String> ausentes = new ArrayList<>();
            if (nutricao.valorEnergeticoKcal() == null) ausentes.add("valor energético");
            if (nutricao.carboidratosG() == null) ausentes.add("carboidratos");
            if (nutricao.proteinasG() == null) ausentes.add("proteínas");
            if (nutricao.gordurasTotaisG() == null) ausentes.add("gorduras totais");
            if (!ausentes.isEmpty()) avisos.add("Campos obrigatórios sem valor no Open Food Facts: " + String.join(", ", ausentes) + ".");
            avisos.addAll(NutricaoSanidade.avisos(nutricao));
        }

        Map<Alergeno, TipoAlergeno> alergenos = new LinkedHashMap<>();
        List<String> naoMapeados = new ArrayList<>();
        // Tracos primeiro: um alergeno declarado nos dois vira CONTEM.
        for (String tag : tags(p, "traces_tags")) mapearAlergeno(tag, TipoAlergeno.PODE_CONTER, alergenos, naoMapeados);
        for (String tag : tags(p, "allergens_tags")) mapearAlergeno(tag, TipoAlergeno.CONTEM, alergenos, naoMapeados);
        List<AlergenoDTO> listaAlergenos = alergenos.entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).map(e -> new AlergenoDTO(e.getKey(), e.getValue())).toList();
        if (!naoMapeados.isEmpty())
            avisos.add("Alergênicos do Open Food Facts fora da lista da loja: " + String.join(", ", naoMapeados) + ". Avalie pelo rótulo.");

        List<String> selos = tags(p, "labels_tags");
        Boolean vegano = selos.contains("en:vegan") ? Boolean.TRUE : null;
        Boolean zeroLactose = selos.contains("en:lactose-free") || selos.contains("en:no-lactose") ? Boolean.TRUE : null;
        Boolean semAcucar = selos.contains("en:no-sugar") || selos.contains("en:sugar-free") ? Boolean.TRUE : null;
        if (semAcucar == null && selos.contains("en:no-added-sugar"))
            avisos.add("O Open Food Facts indica \"sem adição de açúcar\", que não é o mesmo que \"sem açúcar\". Confira o rótulo.");

        String ingredientes = p.path("ingredients_text_pt").asText("").isBlank()
                ? p.path("ingredients_text").asText(null) : p.path("ingredients_text_pt").asText();
        String ingredientesCortados = texto(ingredientes, 4000);
        if (ingredientes != null && ingredientesCortados != null && ingredientes.strip().length() > 4000)
            avisos.add("Os ingredientes foram cortados em 4000 caracteres.");

        String nome = p.path("product_name_pt").asText("").isBlank() ? p.path("product_name").asText(null) : p.path("product_name_pt").asText();
        return new ImportacaoOpenFoodFactsDTO(gtin, texto(nome, 200), texto(p.path("brands").asText(null), 200), nutricao, por100g,
                ingredientesCortados, listaAlergenos, naoMapeados, zeroLactose, vegano, semAcucar, avisos, importadoEm, ATRIBUICAO);
    }

    /** Valores por 100 g (kcal pelo kJ e sodio pelo sal quando faltarem); null se nao houver nenhum. */
    static ImportacaoOpenFoodFactsDTO.Por100g por100g(JsonNode n) {
        BigDecimal kcal = cem(n, "energy-kcal");
        if (kcal == null) {
            BigDecimal kj = cem(n, "energy-kj");
            kcal = kj == null ? null : kj.divide(new BigDecimal("4.184"), 6, RoundingMode.HALF_UP);
        }
        BigDecimal sodioG = cem(n, "sodium");
        if (sodioG == null) {
            BigDecimal sal = cem(n, "salt");
            sodioG = sal == null ? null : sal.divide(new BigDecimal("2.5"), 6, RoundingMode.HALF_UP);
        }
        BigDecimal sodioMg = sodioG == null ? null : sodioG.multiply(BigDecimal.valueOf(1000));
        List<BigDecimal> valores = java.util.Arrays.asList(kcal, cem(n, "carbohydrates"), cem(n, "sugars"), cem(n, "added-sugars"),
                cem(n, "proteins"), cem(n, "fat"), cem(n, "saturated-fat"), cem(n, "trans-fat"), cem(n, "fiber"), sodioMg);
        if (valores.stream().allMatch(java.util.Objects::isNull)) return null;
        List<BigDecimal> r = valores.stream().map(v -> v == null ? null : v.setScale(2, RoundingMode.HALF_UP)).toList();
        return new ImportacaoOpenFoodFactsDTO.Por100g(r.get(0), r.get(1), r.get(2), r.get(3), r.get(4), r.get(5), r.get(6),
                r.get(7), r.get(8), r.get(9));
    }

    /** {@code <campo>_100g}; negativo vira null. */
    private static BigDecimal cem(JsonNode n, String campo) {
        BigDecimal v = numero(n.path(campo + "_100g"));
        return v == null || v.signum() < 0 ? null : v;
    }

    static boolean temDados(JsonNode p) {
        boolean nutrientes = p.path("nutriments").properties().stream().anyMatch(e ->
                (e.getKey().endsWith("_serving") || e.getKey().endsWith("_100g")) && e.getValue().isNumber());
        return nutrientes || !p.path("product_name").asText("").isBlank() || !p.path("product_name_pt").asText("").isBlank()
                || !p.path("ingredients_text").asText("").isBlank() || !p.path("ingredients_text_pt").asText("").isBlank()
                || !p.path("allergens_tags").isEmpty() || !p.path("labels_tags").isEmpty();
    }

    private static void mapearAlergeno(String tag, TipoAlergeno tipo, Map<Alergeno, TipoAlergeno> destino, List<String> naoMapeados) {
        Alergeno a = ALERGENOS.get(tag);
        if (a != null) destino.put(a, tipo);
        else if (tag.matches("[a-z]{2}:[a-z0-9-]{1,40}") && !naoMapeados.contains(tag)) naoMapeados.add(tag);
    }

    private static List<String> tags(JsonNode p, String campo) {
        List<String> lista = new ArrayList<>();
        p.path(campo).forEach(t -> { if (t.isTextual()) lista.add(t.asText().toLowerCase(java.util.Locale.ROOT)); });
        return lista;
    }

    /** Porcao em gramas (serving_quantity), entre 0 e 500 g; outra unidade (ml) nao e aceita. */
    private static BigDecimal porcao(JsonNode p) {
        JsonNode q = p.path("serving_quantity");
        String unidade = p.path("serving_quantity_unit").asText("g");
        if (!unidade.equalsIgnoreCase("g")) return null;
        BigDecimal v = numero(q);
        if (v == null || v.signum() <= 0 || v.compareTo(BigDecimal.valueOf(500)) > 0) return null;
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal numero(JsonNode v) {
        if (v.isNumber()) return v.decimalValue();
        if (v.isTextual()) {
            try { return new BigDecimal(v.asText().strip().replace(',', '.')); } catch (NumberFormatException e) { return null; }
        }
        return null;
    }

    private static String texto(String v, int max) {
        if (v == null || v.isBlank()) return null;
        String s = v.strip();
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** Valor por porcao: usa {@code <campo>_serving}; sem ele, calcula de {@code <campo>_100g}. Negativos viram null. */
    private static final class Conversor {
        private final JsonNode n;
        private final BigDecimal porcao;
        boolean usou100g;

        Conversor(JsonNode n, BigDecimal porcao) { this.n = n; this.porcao = porcao; }

        BigDecimal valor(String campo) {
            BigDecimal v = bruto(campo);
            return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
        }

        /** Sem arredondar, para conversoes (sodio g → mg, kJ → kcal, sal → sodio). */
        BigDecimal bruto(String campo) {
            BigDecimal v = numero(n.path(campo + "_serving"));
            if (v == null) {
                BigDecimal v100 = numero(n.path(campo + "_100g"));
                if (v100 == null) return null;
                usou100g = true;
                v = v100.multiply(porcao).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
            }
            return v.signum() < 0 ? null : v;
        }
    }
}
