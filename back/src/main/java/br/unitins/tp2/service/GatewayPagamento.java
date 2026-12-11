package br.unitins.tp2.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

import br.unitins.tp2.model.FormaPagamento;
import br.unitins.tp2.model.StatusPagamento;
import br.unitins.tp2.model.TipoGateway;

/**
 * Gateway de pagamento configurado em {@code PAGAMENTO_GATEWAY}: {@link GatewaySimulado} (demonstracao e testes)
 * ou o Mercado Pago (API Orders). Todo status de pagamento mostrado ao cliente vem daqui.
 * O valor e sempre calculado pela API; o gateway so recebe o total pronto.
 */
public interface GatewayPagamento {
    TipoGateway tipo();

    /** Cria a cobranca. Repetir com a mesma {@code chave} (X-Idempotency-Key) nao duplica a cobranca. */
    Resultado criar(NovaCobranca cobranca);

    Resultado consultar(String gatewayOrderId);

    /** Cancela uma cobranca ainda nao paga (Pix ou boleto pendente). */
    Resultado cancelar(String gatewayOrderId, UUID chave);

    /** Reembolso total de uma cobranca aprovada. */
    Resultado reembolsar(String gatewayOrderId, UUID chave);

    /**
     * @param referencia external_reference ({@code aurafit-<pedido>-<pagamento>}).
     * @param validade prazo do Pix ou do boleto; ignorado no cartao.
     */
    record NovaCobranca(UUID chave, String referencia, BigDecimal valor, FormaPagamento forma, Duration validade,
            Pagador pagador, Cartao cartao) {}

    /** cpf e endereco so no boleto (enviados ao gateway, nunca gravados nem registrados em log). */
    record Pagador(String email, String primeiroNome, String sobrenome, String cpf, Endereco endereco) {
        @Override public String toString() { return "Pagador[dados omitidos]"; }
    }

    record Endereco(String cep, String logradouro, String numero, String bairro, String cidade, String uf) {}

    /**
     * Cartao ja tokenizado no navegador. Nunca carrega numero nem CVV. {@code titular} so e usado pelo
     * simulado (o nome decide o resultado, como no sandbox do Mercado Pago).
     */
    record Cartao(String token, String bandeira, String ultimos4, int parcelas, String titular) {
        @Override public String toString() { return "Cartao[" + bandeira + " final " + ultimos4 + ", " + parcelas + "x]"; }
    }

    record Resultado(String gatewayOrderId, String gatewayPaymentId, StatusPagamento status, String detalhe,
            String motivo, String pixCopiaECola, String pixQrBase64, String boletoUrl, String boletoLinha,
            OffsetDateTime expiraEm) {}
}
