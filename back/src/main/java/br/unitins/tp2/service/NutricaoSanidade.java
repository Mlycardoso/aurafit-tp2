package br.unitins.tp2.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import br.unitins.tp2.dto.NutricaoDTO;

/**
 * Regras de sanidade da tabela nutricional, iguais as de {@code front/src/app/produtos/nutricao.ts}.
 * Geram so avisos: rotulos reais arredondam, entao nao bloqueiam o cadastro.
 */
public final class NutricaoSanidade {
    private NutricaoSanidade() {}

    public static List<String> avisos(NutricaoDTO n) {
        List<String> avisos = new ArrayList<>();
        if (n == null) return avisos;
        BigDecimal porcao = n.porcaoG(), proteina = n.proteinasG();
        if (porcao != null && porcao.signum() > 0
                && (porcao.compareTo(BigDecimal.valueOf(15)) < 0 || porcao.compareTo(BigDecimal.valueOf(60)) > 0)) {
            avisos.add("Porção de " + fmt(porcao) + " g fora do comum para whey (15 a 60 g). Confira o rótulo.");
        }
        if (porcao != null && porcao.signum() > 0 && proteina != null) {
            if (proteina.compareTo(porcao) > 0) {
                avisos.add("Proteína maior que a porção: dados inconsistentes, corrija antes de salvar.");
            } else {
                int pct = proteina.multiply(BigDecimal.valueOf(100)).divide(porcao, 0, RoundingMode.HALF_UP).intValue();
                if (pct < 50 || pct > 95)
                    avisos.add("Proteína com " + pct + "% da porção; o esperado para whey é de 50% a 95%. Confira o rótulo.");
            }
        }
        if (n.valorEnergeticoKcal() != null && proteina != null && n.carboidratosG() != null && n.gordurasTotaisG() != null) {
            BigDecimal estimado = proteina.add(n.carboidratosG()).multiply(BigDecimal.valueOf(4))
                    .add(n.gordurasTotaisG().multiply(BigDecimal.valueOf(9)));
            if (estimado.signum() > 0) {
                BigDecimal desvio = n.valorEnergeticoKcal().subtract(estimado).abs().divide(estimado, 4, RoundingMode.HALF_UP);
                if (desvio.compareTo(new BigDecimal("0.15")) > 0)
                    avisos.add("Valor energético de " + fmt(n.valorEnergeticoKcal()) + " kcal difere mais de 15% do estimado"
                            + " pelos macronutrientes (4 × proteína + 4 × carboidratos + 9 × gorduras = " + fmt(estimado) + " kcal).");
            }
        }
        if (n.acucaresTotaisG() != null && n.carboidratosG() != null && n.acucaresTotaisG().compareTo(n.carboidratosG()) > 0)
            avisos.add("Açúcares totais maiores que os carboidratos.");
        if (n.gordurasTotaisG() != null) {
            BigDecimal parciais = zero(n.gordurasSaturadasG()).add(zero(n.gordurasTransG()));
            if (parciais.compareTo(n.gordurasTotaisG()) > 0) avisos.add("Gorduras saturadas e trans somam mais que as gorduras totais.");
        }
        return avisos;
    }

    private static BigDecimal zero(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }

    private static String fmt(BigDecimal v) {
        return v.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
