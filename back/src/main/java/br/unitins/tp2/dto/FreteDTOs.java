package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import br.unitins.tp2.dto.VitrineDTOs.ItemCarrinho;
import br.unitins.tp2.model.FaixaFrete;
import br.unitins.tp2.model.FreteConfig;
import br.unitins.tp2.model.TipoEntrega;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class FreteDTOs {
    private FreteDTOs() {}

    /** Limite de peso aceito na tabela (1 tonelada); evita faixas sem sentido. */
    public static final int PESO_MAXIMO_G = 1_000_000;

    // ---- Cotacao (vitrine, publica) ----

    public record CotacaoRequest(
            @NotBlank(message = "Informe o CEP.") @Size(max = 9, message = "CEP inválido.") String cep,
            @NotEmpty(message = "O carrinho está vazio.")
            @Size(max = 50, message = "O carrinho aceita no máximo 50 produtos diferentes.")
            List<@NotNull(message = "Item inválido.") @Valid ItemCarrinho> itens) {}

    /** {@code freteTabela}: valor da tabela antes do frete gratis (igual a {@code frete} quando nao e gratis). */
    public record Opcao(TipoEntrega tipo, String nome, BigDecimal frete, BigDecimal freteTabela, boolean gratis,
            int diasUteis, LocalDate prazoEstimado) {}

    /** Sem endereco completo: so a cidade e a UF do CEP consultado. */
    public record Cotacao(String cep, String municipio, String uf, int pesoTotalGramas, BigDecimal subtotal,
            BigDecimal gratisAPartirDe, TipoEntrega gratisTipoEntrega, List<Opcao> opcoes) {}

    // ---- Administracao (/fretes, ADMIN) ----

    public record FaixaRequest(
            /** Vazio ou nulo = todo o Brasil. */
            @Size(max = 2, message = "Use a sigla da UF, por exemplo SP.") String uf,
            @NotNull(message = "Informe o peso inicial.") @Min(value = 0, message = "O peso inicial não pode ser negativo.")
            @Max(value = PESO_MAXIMO_G, message = "O peso inicial passa do limite de 1.000.000 g.") Integer pesoMinG,
            @NotNull(message = "Informe o peso final.") @Min(value = 1, message = "O peso final deve ser maior que zero.")
            @Max(value = PESO_MAXIMO_G, message = "O peso final passa do limite de 1.000.000 g.") Integer pesoMaxG,
            @NotNull(message = "Escolha o tipo de entrega.") TipoEntrega tipoEntrega,
            @NotNull(message = "Informe o valor do frete.") @DecimalMin(value = "0", message = "O valor não pode ser negativo.")
            @DecimalMax(value = "9999.99", message = "O valor máximo é R$ 9.999,99.")
            @Digits(integer = 4, fraction = 2, message = "Use no máximo 2 casas decimais.") BigDecimal valor,
            @NotNull(message = "Informe o prazo.") @Min(value = 1, message = "O prazo mínimo é 1 dia útil.")
            @Max(value = 60, message = "O prazo máximo é 60 dias úteis.") Integer diasUteis,
            @NotNull(message = "Informe se a faixa está ativa.") Boolean ativo) {}

    public record FaixaResponse(Long id, String uf, int pesoMinG, int pesoMaxG, TipoEntrega tipoEntrega,
            BigDecimal valor, int diasUteis, boolean ativo) {
        public static FaixaResponse de(FaixaFrete f) {
            return new FaixaResponse(f.id, f.uf, f.pesoMinG, f.pesoMaxG, f.tipoEntrega, f.valor, f.diasUteis, f.ativo);
        }
    }

    /** Tabela completa para o admin, com avisos (tipo sem faixa nacional, produtos a venda sem peso). */
    public record Tabela(List<FaixaResponse> faixas, List<String> avisos, long produtosSemPeso) {}

    public record ConfigRequest(
            /** Nulo = frete gratis desligado. */
            @DecimalMin(value = "0.01", message = "O valor mínimo para frete grátis deve ser maior que zero.")
            @DecimalMax(value = "999999.99", message = "Valor mínimo para frete grátis muito alto.")
            @Digits(integer = 6, fraction = 2, message = "Use no máximo 2 casas decimais.") BigDecimal gratisAPartirDe,
            @NotNull(message = "Escolha a entrega que fica grátis.") TipoEntrega gratisTipoEntrega) {}

    public record ConfigResponse(BigDecimal gratisAPartirDe, TipoEntrega gratisTipoEntrega) {
        public static ConfigResponse de(FreteConfig c) {
            return new ConfigResponse(c.gratisAPartirDe, c.gratisTipoEntrega);
        }
    }
}
