package br.unitins.tp2.dto;

import java.math.BigDecimal;

import org.hibernate.validator.constraints.Length;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ProdutoDTO(
        @NotBlank(message = "O nome deve ser informado.")
        @Length(min = 2, max = 80, message = "O nome deve conter entre 2 e 80 caracteres.")
        String nome,

        @Length(max = 255, message = "A descricao deve conter no maximo 255 caracteres.")
        String descricao,

        @NotNull(message = "O preco deve ser informado.")
        @DecimalMin(value = "0.01", message = "O preco deve ser maior que zero.")
        @Digits(integer = 8, fraction = 2, message = "O preco deve possuir no maximo duas casas decimais.")
        BigDecimal preco,

        @NotNull(message = "O estoque deve ser informado.")
        @Min(value = 0, message = "O estoque nao pode ser negativo.")
        Integer estoque,

        @NotNull(message = "A situacao deve ser informada.")
        Boolean ativo,

        @NotNull(message = "A categoria deve ser informada.")
        Long idCategoria,

        @Min(value = 1, message = "A marca deve ser valida.")
        Long idMarca,

        java.util.List<@NotNull @Min(1) Long> idsFornecedores,
        @jakarta.validation.constraints.Pattern(regexp = "[A-Za-z0-9_-]{1,40}", message = "O codigo deve ter ate 40 letras, numeros, hifens ou sublinhados.") String sku,
        @Length(max = 60) String sabor,
        @Min(value = 1, message = "O peso deve ser maior que zero, em gramas.") Integer pesoGramas,

        /** Codigo de barras; null ou vazio remove. O digito verificador e conferido no service. */
        @jakarta.validation.constraints.Pattern(regexp = "|" + br.unitins.tp2.service.Gtin.FORMATO,
                message = "O GTIN deve ter 8, 12, 13 ou 14 dígitos, sem espaços ou pontuação.") String gtin,

        /** Tabela nutricional; null ou omitida preserva a atual (para remover, DELETE /produtos/{id}/nutricao). */
        @jakarta.validation.Valid NutricaoDTO nutricao,

        /** Selos (V6): null = nao informado; e gravado como veio (inclusive null). */
        Boolean zeroLactose,
        Boolean vegano,
        Boolean semAcucar,

        @Length(max = 4000, message = "Os ingredientes devem ter no máximo 4000 caracteres.") String ingredientes,

        /** null ou omitida preserva; [] remove todos; lista preenchida substitui (sem repetir alergeno). */
        @jakarta.validation.constraints.Size(max = 20, message = "Informe no máximo 20 alergênicos.")
        java.util.List<@NotNull(message = "Alergênico inválido.") @jakarta.validation.Valid AlergenoDTO> alergenos) {
}
