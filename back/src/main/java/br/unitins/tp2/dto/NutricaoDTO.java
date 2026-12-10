package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.validator.constraints.Length;

import br.unitins.tp2.model.FonteNutricao;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/**
 * Tabela nutricional por porcao, enviada dentro do produto. Gramas com ate duas casas; sodio em miligramas.
 * {@code importadoEm} e obrigatorio para OPEN_FOOD_FACTS e ignorado (gravado nulo) para MANUAL.
 */
public record NutricaoDTO(
        @NotNull(message = "Informe a porção, em gramas.")
        @DecimalMin(value = "0.01", message = "A porção deve ser maior que zero.")
        @DecimalMax(value = "500", message = "A porção deve ter no máximo 500 g.")
        @Digits(integer = 3, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal porcaoG,

        @Length(max = 60, message = "A medida caseira deve ter no máximo 60 caracteres.") String medidaCaseira,

        @NotNull(message = "Informe o valor energético, em kcal.")
        @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
        @DecimalMax(value = "5000", message = "O valor energético deve ter no máximo 5000 kcal.")
        @Digits(integer = 4, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal valorEnergeticoKcal,

        @NotNull(message = "Informe os carboidratos, em gramas.")
        @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
        @DecimalMax(value = "500", message = "O valor deve ter no máximo 500 g.")
        @Digits(integer = 3, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal carboidratosG,

        @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
        @DecimalMax(value = "500", message = "O valor deve ter no máximo 500 g.")
        @Digits(integer = 3, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal acucaresTotaisG,

        @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
        @DecimalMax(value = "500", message = "O valor deve ter no máximo 500 g.")
        @Digits(integer = 3, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal acucaresAdicionadosG,

        @NotNull(message = "Informe as proteínas, em gramas.")
        @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
        @DecimalMax(value = "500", message = "O valor deve ter no máximo 500 g.")
        @Digits(integer = 3, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal proteinasG,

        @NotNull(message = "Informe as gorduras totais, em gramas.")
        @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
        @DecimalMax(value = "500", message = "O valor deve ter no máximo 500 g.")
        @Digits(integer = 3, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal gordurasTotaisG,

        @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
        @DecimalMax(value = "500", message = "O valor deve ter no máximo 500 g.")
        @Digits(integer = 3, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal gordurasSaturadasG,

        @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
        @DecimalMax(value = "500", message = "O valor deve ter no máximo 500 g.")
        @Digits(integer = 3, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal gordurasTransG,

        @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
        @DecimalMax(value = "500", message = "O valor deve ter no máximo 500 g.")
        @Digits(integer = 3, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal fibraAlimentarG,

        @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
        @DecimalMax(value = "100000", message = "O sódio deve ter no máximo 100000 mg.")
        @Digits(integer = 6, fraction = 2, message = "Use no máximo duas casas decimais.") BigDecimal sodioMg,

        @NotNull(message = "Informe a fonte dos dados.") FonteNutricao fonte,

        LocalDateTime importadoEm) {
}
