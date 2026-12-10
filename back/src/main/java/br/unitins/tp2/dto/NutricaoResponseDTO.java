package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import br.unitins.tp2.model.FonteNutricao;
import br.unitins.tp2.model.ProdutoNutricao;

/** Tabela nutricional na resposta administrativa (inclui as datas de importacao e de atualizacao). */
public record NutricaoResponseDTO(
        BigDecimal porcaoG,
        String medidaCaseira,
        BigDecimal valorEnergeticoKcal,
        BigDecimal carboidratosG,
        BigDecimal acucaresTotaisG,
        BigDecimal acucaresAdicionadosG,
        BigDecimal proteinasG,
        BigDecimal gordurasTotaisG,
        BigDecimal gordurasSaturadasG,
        BigDecimal gordurasTransG,
        BigDecimal fibraAlimentarG,
        BigDecimal sodioMg,
        FonteNutricao fonte,
        LocalDateTime importadoEm,
        LocalDateTime atualizadoEm) {

    public static NutricaoResponseDTO valueOf(ProdutoNutricao n) {
        if (n == null) return null;
        return new NutricaoResponseDTO(n.getPorcaoG(), n.getMedidaCaseira(), n.getValorEnergeticoKcal(),
                n.getCarboidratosG(), n.getAcucaresTotaisG(), n.getAcucaresAdicionadosG(), n.getProteinasG(),
                n.getGordurasTotaisG(), n.getGordurasSaturadasG(), n.getGordurasTransG(), n.getFibraAlimentarG(),
                n.getSodioMg(), n.getFonte(), n.getImportadoEm(), n.getAtualizadoEm());
    }
}
