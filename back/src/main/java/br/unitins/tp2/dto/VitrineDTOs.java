package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Contratos publicos da loja ({@code /vitrine}). Nao expoem estoque exato, fornecedores nem dados administrativos.
 */
public final class VitrineDTOs {
    private VitrineDTOs() {}

    public enum Disponibilidade { DISPONIVEL, ULTIMAS_UNIDADES, ESGOTADO, INDISPONIVEL }

    public record Referencia(Long id, String nome) {}

    public record ProdutoVitrine(
            Long id,
            String nome,
            String descricao,
            BigDecimal preco,
            String sku,
            String sabor,
            Integer pesoGramas,
            String imagemUrl,
            Referencia categoria,
            Referencia marca,
            Disponibilidade disponibilidade,
            boolean vendavel,
            int limiteCompra,
            String gtin,
            /** So no detalhe ({@code /vitrine/produtos/{id}}); nas listas e no carrinho fica null. */
            NutricaoVitrine nutricao,
            /** Selos (null = nao informado); colunas do produto, presentes tambem nas listas. */
            Boolean zeroLactose,
            Boolean vegano,
            Boolean semAcucar,
            /** So no detalhe; nas listas e no carrinho ficam null. */
            String ingredientes,
            List<AlergenoDTO> alergenos,
            double mediaAvaliacoes,
            long quantidadeAvaliacoes) {}

    /**
     * Tabela nutricional publica, por porcao, com os calculos para a loja. Sem datas de importacao ou atualizacao.
     * {@code fonte} permite a atribuicao exigida quando os dados vem do Open Food Facts (ODbL).
     */
    public record NutricaoVitrine(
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
            br.unitins.tp2.model.FonteNutricao fonte,
            /** Proteina em uma dose (a porcao do rotulo). */
            BigDecimal proteinaPorDoseG,
            /** Proteina em relacao ao peso da porcao, arredondada para inteiro. */
            Integer percentualProteina,
            /** Doses inteiras na embalagem (peso / porcao, arredondado para baixo); null sem o peso do produto. */
            Integer dosesPorEmbalagem) {}

    public record Filtros(
            List<Referencia> categorias,
            List<Referencia> marcas,
            List<String> sabores,
            List<Integer> pesos,
            BigDecimal precoMin,
            BigDecimal precoMax) {}

    public record ItemCarrinho(
            @NotNull(message = "Informe o produto.") @Positive(message = "Produto inválido.") Long produtoId,
            @NotNull(message = "Informe a quantidade.")
            @Min(value = 1, message = "A quantidade mínima é 1.")
            @Max(value = 99, message = "A quantidade máxima é 99.") Integer quantidade) {}

    public record CarrinhoRequest(
            @NotEmpty(message = "O carrinho está vazio.")
            @Size(max = 50, message = "O carrinho aceita no máximo 50 produtos diferentes.")
            List<@NotNull(message = "Item inválido.") @Valid ItemCarrinho> itens) {}

    public record ItemValidado(Long produtoId, int quantidade, ProdutoVitrine produto, boolean atende, String mensagem) {}

    public record CarrinhoValidado(List<ItemValidado> itens, boolean valido, BigDecimal subtotal) {}
}
