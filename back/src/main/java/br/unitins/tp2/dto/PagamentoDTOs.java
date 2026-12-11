package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import br.unitins.tp2.model.FormaPagamento;
import br.unitins.tp2.model.StatusPagamento;
import br.unitins.tp2.model.StatusPedido;
import br.unitins.tp2.model.TipoGateway;
import br.unitins.tp2.service.GatewaySimulado;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class PagamentoDTOs {
    private PagamentoDTOs() {}

    /**
     * Configuracao publica do checkout. publicKey nao e segredo (identifica a conta no MercadoPago.js).
     * cartoesTeste e titularesTeste so no modo demonstracao (numeros publicos de teste do Mercado Pago).
     */
    public record Config(TipoGateway gateway, boolean demonstracao, String publicKey, int maxParcelas,
            int reservaMinutos, int boletoDias, List<GatewaySimulado.CartaoTeste> cartoesTeste,
            List<GatewaySimulado.TitularTeste> titularesTeste) {}

    /**
     * Cartao ja tokenizado no navegador: numero, validade e CVV nunca chegam a API. O token nao e gravado.
     * {@code titular} so decide o resultado no modo demonstracao (APRO, CONT, OTHE...).
     */
    public record CartaoRequest(
            @NotBlank(message = "O cartão não foi validado. Confira os dados e tente de novo.")
            @Size(max = 256, message = "O cartão não foi validado. Confira os dados e tente de novo.") String token,
            @NotBlank(message = "Bandeira do cartão inválida.")
            @Pattern(regexp = "[a-z_]{2,30}", message = "Bandeira do cartão inválida.") String bandeira,
            @NotBlank(message = "Informe os 4 últimos dígitos do cartão.")
            @Pattern(regexp = "[0-9]{4}", message = "Informe os 4 últimos dígitos do cartão.") String ultimos4,
            @Min(value = 1, message = "Escolha o número de parcelas.")
            @Max(value = 36, message = "Escolha o número de parcelas.") int parcelas,
            @Size(max = 60, message = "O nome do titular deve ter no máximo 60 caracteres.") String titular) {
        @Override public String toString() { return "CartaoRequest[" + bandeira + " final " + ultimos4 + ", " + parcelas + "x]"; }
    }

    /** POST /pedidos/{id}/pagamentos. O valor nunca vem do navegador: e o total gravado no pedido. */
    public record PagarRequest(
            @NotNull(message = "Escolha a forma de pagamento.") FormaPagamento forma,
            /** So no boleto; sem ele, usa o CPF do cadastro. Enviado ao gateway, nunca gravado nem registrado em log. */
            @Pattern(regexp = "[0-9]{11}", message = "Informe um CPF válido, só com os 11 dígitos.") String cpf,
            @Valid CartaoRequest cartao) {
        @Override public String toString() { return "PagarRequest[" + forma + "]"; }
    }

    /** Uma tentativa de pagamento, so com o que o cliente pode ver. */
    public record Pagamento(long id, TipoGateway gateway, FormaPagamento forma, StatusPagamento status, BigDecimal valor,
            Integer parcelas, String bandeira, String ultimos4, String pixCopiaECola, String pixQrBase64,
            String boletoUrl, String boletoLinha, OffsetDateTime expiraEm, String motivo, OffsetDateTime criadoEm,
            OffsetDateTime aprovadoEm, OffsetDateTime reembolsadoEm, String reembolsadoPor) {}

    /**
     * Situacao do pagamento de um pedido: status do pedido, prazo da reserva, tentativas restantes e a ultima
     * tentativa (null se ainda nao houve). {@code demonstracao}: gateway simulado (selo "modo demonstracao").
     */
    public record Situacao(long pedidoId, StatusPedido statusPedido, BigDecimal total, OffsetDateTime reservaExpiraEm,
            int tentativasRestantes, boolean demonstracao, Pagamento pagamento) {}
}
