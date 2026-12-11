package br.unitins.tp2.service;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.model.FormaPagamento;
import br.unitins.tp2.model.StatusPagamento;
import br.unitins.tp2.model.TipoGateway;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;

/**
 * Gateway de demonstracao (PAGAMENTO_GATEWAY=simulado), com os mesmos status do Mercado Pago. Nao cobra nada
 * e a interface mostra o selo "modo demonstracao".
 * <ul>
 * <li>Cartao: so os cartoes de teste publicados pelo Mercado Pago (o numero fica no navegador; aqui chegam so
 * bandeira e 4 ultimos digitos). O nome do titular decide o resultado, como no sandbox: APRO aprova, CONT fica
 * em analise e aprova em seguida, OTHE/FUND/SECU recusam.</li>
 * <li>Pix: aprova sozinho alguns segundos depois ({@code aurafit.pagamento.simulado.pix-aprova-segundos}).</li>
 * <li>Boleto: fica pendente ate o ADMIN aprovar ({@link #aprovarBoleto}).</li>
 * </ul>
 * Sem estado obrigatorio: o id da order guarda forma, criacao, validade e resultado; so cancelamentos,
 * reembolsos e aprovacoes manuais ficam em memoria (somem num restart, como tudo que e demonstracao).
 */
@ApplicationScoped
@Typed(GatewaySimulado.class)
public class GatewaySimulado implements GatewayPagamento {
    public static final String CARTAO_FORA_DO_TESTE = "No modo demonstração, use um cartão de teste.";

    /** Cartoes de credito de teste publicados pelo Mercado Pago (Checkout Transparente, Brasil). */
    public record CartaoTeste(String bandeira, String nome, String numero, String cvv, String validade) {
        public String ultimos4() { String d = numero.replace(" ", ""); return d.substring(d.length() - 4); }
    }

    public static final List<CartaoTeste> CARTOES_TESTE = List.of(
            new CartaoTeste("master", "Mastercard", "5480 8328 0103 3311", "123", "11/30"),
            new CartaoTeste("visa", "Visa", "4235 6477 2802 5682", "123", "11/30"),
            new CartaoTeste("amex", "American Express", "3753 651535 56885", "1234", "11/30"));

    public record TitularTeste(String nome, String resultado) {}

    public static final List<TitularTeste> TITULARES_TESTE = List.of(
            new TitularTeste("APRO", "aprovado"),
            new TitularTeste("CONT", "em análise, aprovado em seguida"),
            new TitularTeste("OTHE", "recusado"),
            new TitularTeste("FUND", "recusado: saldo insuficiente"),
            new TitularTeste("SECU", "recusado: código de segurança inválido"));

    @Inject PagamentoConfig config;
    Clock relogio = Clock.systemUTC();
    private final Map<String, StatusPagamento> alterados = new ConcurrentHashMap<>();
    private final Map<UUID, Resultado> porChave = new ConcurrentHashMap<>();

    @Override public TipoGateway tipo() { return TipoGateway.SIMULADO; }

    @Override
    public Resultado criar(NovaCobranca c) {
        return porChave.computeIfAbsent(c.chave(), k -> novo(c));
    }

    private Resultado novo(NovaCobranca c) {
        Instant agora = relogio.instant();
        Instant expira = c.forma() == FormaPagamento.CARTAO ? agora : agora.plus(c.validade());
        String base = "SIM-" + c.forma() + "-" + agora.toEpochMilli() + "-" + expira.toEpochMilli() + "-"
                + UUID.randomUUID().toString().substring(0, 8);
        return switch (c.forma()) {
            case PIX -> resultado(base + "-P", StatusPagamento.PENDENTE, "waiting_transfer", null,
                    "DEMONSTRACAO-AURAFIT-PIX-" + base.substring(base.length() - 8).toUpperCase(Locale.ROOT) + "-NAO-PAGAVEL",
                    null, null, expira);
            case BOLETO -> resultado(base + "-P", StatusPagamento.PENDENTE, "waiting_payment", null, null, null,
                    "00000.00000 00000.000000 00000.000000 0 00000000000000 (DEMONSTRAÇÃO, NÃO PAGÁVEL)", expira);
            case CARTAO -> cartao(c, base);
        };
    }

    private Resultado cartao(NovaCobranca c, String base) {
        Cartao cartao = c.cartao();
        boolean deTeste = cartao != null && CARTOES_TESTE.stream()
                .anyMatch(t -> t.bandeira().equals(cartao.bandeira()) && t.ultimos4().equals(cartao.ultimos4()));
        if (!deTeste) return resultado(base + "-R", StatusPagamento.RECUSADO, "rejected_by_demo", CARTAO_FORA_DO_TESTE, null, null, null, null);
        String titular = cartao.titular() == null ? "" : cartao.titular().strip().toUpperCase(Locale.ROOT);
        String primeiro = titular.split("\\s+")[0];
        return switch (primeiro) {
            case "APRO" -> resultado(base + "-A", StatusPagamento.APROVADO, "accredited", null, null, null, null, null);
            case "CONT" -> resultado(base + "-C", StatusPagamento.PENDENTE, "in_process", "Pagamento em análise.", null, null, null, null);
            case "OTHE" -> recusado(base, "cc_rejected_other_reason", "O pagamento foi recusado pelo emissor do cartão.");
            case "FUND" -> recusado(base, "cc_rejected_insufficient_amount", "Saldo insuficiente no cartão.");
            case "SECU" -> recusado(base, "cc_rejected_bad_filled_security_code", "Código de segurança inválido.");
            default -> recusado(base, "rejected_by_demo",
                    "No modo demonstração, use APRO, CONT ou OTHE como nome do titular.");
        };
    }

    private Resultado recusado(String base, String detalhe, String motivo) {
        return resultado(base + "-R", StatusPagamento.RECUSADO, detalhe, motivo, null, null, null, null);
    }

    private static Resultado resultado(String id, StatusPagamento status, String detalhe, String motivo, String pix,
            String boletoUrl, String boletoLinha, Instant expira) {
        return new Resultado(id, id, status, detalhe, motivo, pix, null, boletoUrl, boletoLinha,
                expira == null ? null : OffsetDateTime.ofInstant(expira, ZoneOffset.UTC));
    }

    @Override
    public Resultado consultar(String id) {
        Partes p = Partes.de(id);
        StatusPagamento alterado = alterados.get(id);
        Instant agora = relogio.instant();
        StatusPagamento status;
        String detalhe;
        if (alterado != null) {
            status = alterado;
            detalhe = alterado.name().toLowerCase(Locale.ROOT);
        } else if (p.resultado == 'A') {
            status = StatusPagamento.APROVADO; detalhe = "accredited";
        } else if (p.resultado == 'R') {
            status = StatusPagamento.RECUSADO; detalhe = "rejected";
        } else if (p.forma != FormaPagamento.BOLETO && !agora.isBefore(p.criado.plus(config.pixAprovaSimulado()))) {
            // Pix e cartao em analise (CONT) aprovam sozinhos depois de alguns segundos.
            status = StatusPagamento.APROVADO; detalhe = "accredited";
        } else if (p.forma != FormaPagamento.CARTAO && agora.isAfter(p.expira)) {
            status = StatusPagamento.EXPIRADO; detalhe = "expired";
        } else {
            status = StatusPagamento.PENDENTE;
            detalhe = switch (p.forma) { case PIX -> "waiting_transfer"; case BOLETO -> "waiting_payment"; case CARTAO -> "in_process"; };
        }
        return new Resultado(id, id, status, detalhe, null, null, null, null, null,
                p.forma == FormaPagamento.CARTAO ? null : OffsetDateTime.ofInstant(p.expira, ZoneOffset.UTC));
    }

    @Override
    public Resultado cancelar(String id, UUID chave) {
        StatusPagamento atual = consultar(id).status();
        if (atual == StatusPagamento.APROVADO || atual == StatusPagamento.REEMBOLSADO)
            throw new ConflitoException("Pagamento aprovado não pode ser cancelado; faça o reembolso.");
        if (atual != StatusPagamento.CANCELADO) alterados.put(id, StatusPagamento.CANCELADO);
        return consultar(id);
    }

    @Override
    public Resultado reembolsar(String id, UUID chave) {
        StatusPagamento atual = consultar(id).status();
        if (atual == StatusPagamento.REEMBOLSADO) return consultar(id);
        if (atual != StatusPagamento.APROVADO) throw new ConflitoException("Só pagamentos aprovados podem ser reembolsados.");
        alterados.put(id, StatusPagamento.REEMBOLSADO);
        return consultar(id);
    }

    /** So no simulado: o ADMIN aprova um boleto pendente (no Mercado Pago, quem paga e o cliente). */
    public Resultado aprovarBoleto(String id) {
        Partes p = Partes.de(id);
        if (p.forma != FormaPagamento.BOLETO) throw new ConflitoException("Só boletos são aprovados manualmente.");
        if (consultar(id).status() != StatusPagamento.PENDENTE) throw new ConflitoException("Este boleto não está aguardando pagamento.");
        alterados.put(id, StatusPagamento.APROVADO);
        return consultar(id);
    }

    /** SIM-FORMA-criadoMillis-expiraMillis-aleatorio-RESULTADO */
    private record Partes(FormaPagamento forma, Instant criado, Instant expira, char resultado) {
        static Partes de(String id) {
            String[] p = id == null ? new String[0] : id.split("-");
            if (p.length != 6 || !"SIM".equals(p[0])) throw new IllegalArgumentException("Order do simulado inválida.");
            return new Partes(FormaPagamento.valueOf(p[1]), Instant.ofEpochMilli(Long.parseLong(p[2])),
                    Instant.ofEpochMilli(Long.parseLong(p[3])), p[5].charAt(0));
        }
    }
}
