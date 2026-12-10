package br.unitins.tp2.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Pre-visualizacao da importacao do Open Food Facts. Nada e gravado: o admin revisa no formulario e salva
 * pelo cadastro do produto. Selos so vem {@code true} (rotulo declarado) ou null (sem informacao), nunca false.
 */
public record ImportacaoOpenFoodFactsDTO(
        String gtin,
        /** Nome e marca no Open Food Facts, so como referencia para conferir se e o produto certo. */
        String nomeProduto,
        String marca,
        /** null quando o Open Food Facts nao informa a porcao em gramas. fonte = OPEN_FOOD_FACTS. */
        NutricaoDTO nutricao,
        /**
         * Valores por 100 g, quando o Open Food Facts os tem (null se nenhum). Sem a porcao, o admin informa a
         * porcao do rotulo e a tela calcula a tabela por porcao a partir destes valores.
         */
        Por100g por100g,
        String ingredientes,
        List<AlergenoDTO> alergenos,
        /** Tags de alergenos fora da lista controlada (ex.: en:mustard), para o admin avaliar. */
        List<String> alergenosNaoMapeados,
        Boolean zeroLactose,
        Boolean vegano,
        Boolean semAcucar,
        /** Regras de sanidade e campos ausentes: so avisos, para a revisao. */
        List<String> avisos,
        LocalDateTime importadoEm,
        String atribuicao) {

    /** Valores por 100 g do produto (sodio em mg); campos sem informacao ficam null. */
    public record Por100g(java.math.BigDecimal valorEnergeticoKcal, java.math.BigDecimal carboidratosG,
            java.math.BigDecimal acucaresTotaisG, java.math.BigDecimal acucaresAdicionadosG, java.math.BigDecimal proteinasG,
            java.math.BigDecimal gordurasTotaisG, java.math.BigDecimal gordurasSaturadasG, java.math.BigDecimal gordurasTransG,
            java.math.BigDecimal fibraAlimentarG, java.math.BigDecimal sodioMg) {
    }
}
