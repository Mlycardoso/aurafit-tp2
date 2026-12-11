package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import br.unitins.tp2.model.TipoEmail;

/**
 * Contrato das mensagens da fila {@code aurafit.emails} (versao 1), consumidas pelo servico notificacoes.
 * Ao mudar um campo, mude tambem o servico notificacoes e docs/EMAILS.md. Nunca inclua senha, CPF,
 * telefone ou token de sessao; o unico segredo aceito e o link de recuperacao de senha (uso unico, 30 min).
 */
public final class EmailEventos {
    private EmailEventos() {}

    public static final int VERSAO = 1;

    public record Envelope(int versao, UUID eventoId, TipoEmail tipo, OffsetDateTime criadoEm,
            Destinatario destinatario, Object dados) {}

    public record Destinatario(String email, String nome) {}

    public record BoasVindas(String urlLoja) {}

    public record Item(String nome, String sku, int quantidade, BigDecimal precoUnitario, BigDecimal subtotal) {}

    /**
     * Resumo do pedido usado por todos os e-mails de pedido e pagamento. Endereco so com cidade e UF.
     * {@code desconto} e {@code cupom} sao opcionais (null sem cupom); acrescentados na Fase 2.6.
     */
    public record Pedido(long numero, OffsetDateTime dataHora, String tipoEntrega, BigDecimal subtotal, BigDecimal frete,
            BigDecimal total, LocalDate prazoEntrega, String cidade, String uf, OffsetDateTime dataEnvio,
            List<Item> itens, String urlPedido, BigDecimal desconto, String cupom) {}

    public record PedidoConfirmado(Pedido pedido) {}

    public record PedidoEnviado(Pedido pedido) {}

    public record RecuperarSenha(String link, OffsetDateTime expiraEm) {}

    public record SenhaAlterada(OffsetDateTime alteradaEm, String urlRecuperar) {}

    /** Mensagem do formulario de contato. O e-mail do cliente vai so para o admin responder. */
    public record Contato(String nome, String email, String assunto, String mensagem, OffsetDateTime enviadoEm) {}

    // ---- Pagamento (disparados a partir da Fase 2.6) ----

    /** forma: PIX, BOLETO ou CARTAO. Pix copia-e-cola e link do boleto nao sao segredos. */
    public record AguardandoPagamento(Pedido pedido, String forma, String pixCopiaECola, String boletoUrl,
            OffsetDateTime expiraEm) {}

    public record PagamentoAprovado(Pedido pedido, String forma) {}

    /** motivo: texto curto e amigavel (nunca o retorno bruto do gateway). */
    public record PagamentoRecusado(Pedido pedido, String forma, String motivo) {}

    /** motivo: EXPIRADO ou CANCELADO. */
    public record PedidoCancelado(Pedido pedido, String motivo) {}
}
