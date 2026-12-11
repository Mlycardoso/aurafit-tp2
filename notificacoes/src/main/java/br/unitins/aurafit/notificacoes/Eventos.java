package br.unitins.aurafit.notificacoes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Contrato das mensagens da fila {@code aurafit.emails}, versao 1. Espelha {@code EmailEventos} da API
 * (back/src/main/java/br/unitins/tp2/dto/EmailEventos.java) e esta descrito em docs/EMAILS.md.
 * Campos desconhecidos sao ignorados, para a API poder acrescentar campos sem quebrar este servico.
 */
public final class Eventos {
    private Eventos() {}

    public static final int VERSAO = 1;

    public record Envelope(int versao, UUID eventoId, TipoEmail tipo, OffsetDateTime criadoEm,
            Destinatario destinatario, JsonNode dados) {}

    public record Destinatario(String email, String nome) {}

    public record BoasVindas(String urlLoja) {}

    public record Item(String nome, String sku, int quantidade, BigDecimal precoUnitario, BigDecimal subtotal) {}

    public record Pedido(long numero, OffsetDateTime dataHora, String tipoEntrega, BigDecimal subtotal, BigDecimal frete,
            BigDecimal total, LocalDate prazoEntrega, String cidade, String uf, OffsetDateTime dataEnvio,
            List<Item> itens, String urlPedido, BigDecimal desconto, String cupom) {}

    /** Dados dos e-mails que trazem um pedido. */
    public interface ComPedido {
        Pedido pedido();
    }

    public record PedidoConfirmado(Pedido pedido) implements ComPedido {}

    public record PedidoEnviado(Pedido pedido) implements ComPedido {}

    public record RecuperarSenha(String link, OffsetDateTime expiraEm) {}

    public record SenhaAlterada(OffsetDateTime alteradaEm, String urlRecuperar) {}

    /** Mensagem do formulario de contato. O e-mail do cliente vai so para o admin responder. */
    public record Contato(String nome, String email, String assunto, String mensagem, OffsetDateTime enviadoEm) {}

    public record AguardandoPagamento(Pedido pedido, String forma, String pixCopiaECola, String boletoUrl,
            OffsetDateTime expiraEm) implements ComPedido {}

    public record PagamentoAprovado(Pedido pedido, String forma) implements ComPedido {}

    public record PagamentoRecusado(Pedido pedido, String forma, String motivo) implements ComPedido {}

    public record PedidoCancelado(Pedido pedido, String motivo) implements ComPedido {}

    /** Classe dos dados de cada tipo. */
    public static Class<?> classeDos(TipoEmail tipo) {
        return switch (tipo) {
            case BOAS_VINDAS -> BoasVindas.class;
            case PEDIDO_CONFIRMADO -> PedidoConfirmado.class;
            case PEDIDO_ENVIADO -> PedidoEnviado.class;
            case RECUPERAR_SENHA -> RecuperarSenha.class;
            case SENHA_ALTERADA -> SenhaAlterada.class;
            case PEDIDO_AGUARDANDO_PAGAMENTO -> AguardandoPagamento.class;
            case PAGAMENTO_APROVADO -> PagamentoAprovado.class;
            case PAGAMENTO_RECUSADO -> PagamentoRecusado.class;
            case PEDIDO_CANCELADO -> PedidoCancelado.class;
            case CONTATO -> Contato.class;
        };
    }
}
