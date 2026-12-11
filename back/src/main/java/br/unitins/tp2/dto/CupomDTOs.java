package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import br.unitins.tp2.dto.VitrineDTOs.ItemCarrinho;
import br.unitins.tp2.model.TipoCupom;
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

public final class CupomDTOs {
    private CupomDTOs() {}

    /** Situacao calculada para a lista do admin. */
    public enum Situacao { VALENDO, AGENDADO, EXPIRADO, ESGOTADO, INATIVO }

    // ---- Administracao (/cupons, ADMIN) ----

    /** {@code validoDe}/{@code validoAte}: dias inclusivos no fuso America/Sao_Paulo; nulos = sem limite. */
    public record Request(
            @NotBlank(message = "Informe o código do cupom.") @Size(max = 40, message = "O código aceita no máximo 40 caracteres.") String codigo,
            @Size(max = 120, message = "A descrição aceita no máximo 120 caracteres.") String descricao,
            @NotNull(message = "Escolha o tipo de desconto.") TipoCupom tipo,
            @NotNull(message = "Informe o valor do desconto.") @DecimalMin(value = "0.01", message = "O desconto deve ser maior que zero.")
            @DecimalMax(value = "99999.99", message = "Desconto muito alto.")
            @Digits(integer = 5, fraction = 2, message = "Use no máximo 2 casas decimais.") BigDecimal valor,
            @DecimalMin(value = "0.01", message = "O valor mínimo da compra deve ser maior que zero.")
            @DecimalMax(value = "999999.99", message = "Valor mínimo muito alto.")
            @Digits(integer = 6, fraction = 2, message = "Use no máximo 2 casas decimais.") BigDecimal valorMinimo,
            LocalDate validoDe,
            LocalDate validoAte,
            @Min(value = 1, message = "O limite total deve ser de pelo menos 1 uso.")
            @Max(value = 1_000_000, message = "Limite total muito alto.") Integer limiteTotal,
            @Min(value = 1, message = "O limite por cliente deve ser de pelo menos 1 uso.")
            @Max(value = 1000, message = "Limite por cliente muito alto.") Integer limitePorCliente,
            @NotNull(message = "Informe se o cupom está ativo.") Boolean ativo) {}

    public record Response(Long id, String codigo, String descricao, TipoCupom tipo, BigDecimal valor, BigDecimal valorMinimo,
            LocalDate validoDe, LocalDate validoAte, Integer limiteTotal, Integer limitePorCliente, boolean ativo,
            long usosReservados, long usosConfirmados, Situacao situacao) {}

    // ---- Validacao na loja (CLIENTE) ----

    public record ValidarRequest(
            @NotBlank(message = "Informe o cupom.") @Size(max = 40, message = "Cupom inválido.") String codigo,
            @NotEmpty(message = "O carrinho está vazio.")
            @Size(max = 50, message = "O carrinho aceita no máximo 50 produtos diferentes.")
            List<@NotNull(message = "Item inválido.") @Valid ItemCarrinho> itens) {}

    /** Desconto calculado pelo back-end; o pedido recalcula tudo de novo ao ser criado. */
    public record Validado(String codigo, String descricao, TipoCupom tipo, BigDecimal valor, BigDecimal subtotal,
            BigDecimal desconto, BigDecimal subtotalComDesconto) {}
}
