package br.unitins.tp2.service;

import java.time.format.DateTimeFormatter;

import br.unitins.tp2.dto.RelatorioDTOs;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class RelatorioCsvExporter {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ISO_LOCAL_DATE;

    public byte[] exportar(RelatorioDTOs.Vendas r) {
        StringBuilder csv = new StringBuilder("\uFEFF");
        linha(csv, texto("Seção"), texto("Item"), texto("Quantidade"), texto("Valor"));
        linha(csv, texto("Totais"), texto("Faturamento"), numero(r.pedidosPagos()), numero(r.faturamento()));
        linha(csv, texto("Totais"), texto("Ticket médio"), numero(r.pedidosPagos()), numero(r.ticketMedio()));
        linha(csv, texto("Totais"), texto("Descontos de cupom"), numero("—"), numero(r.descontosCupons()));
        linha(csv, texto("Totais"), texto("Frete cobrado"), numero("—"), numero(r.freteCobrado()));
        for (var d : r.serieDiaria()) linha(csv, texto("Vendas diárias"), texto(DATA.format(d.dia())), numero("—"), numero(d.faturamento()));
        for (var p : r.produtos()) linha(csv, texto("Produtos"), texto(p.nome() + (p.sku() == null ? "" : " (" + p.sku() + ")")), numero(p.quantidade()), numero(p.valor()));
        for (var m : r.marcas()) linha(csv, texto("Marcas"), texto(m.nome()), numero(m.quantidade()), numero(m.valor()));
        for (var f : r.formasPagamento()) linha(csv, texto("Pagamento"), texto(f.forma().name()), numero(f.quantidade()), numero(f.valor()));
        for (var e : r.tiposEntrega()) linha(csv, texto("Entrega"), texto(e.tipo().name()), numero(e.quantidade()), numero(e.valorFrete()));
        for (var c : r.cupons()) linha(csv, texto("Cupons"), texto(c.codigo()), numero(c.usos()), numero(c.desconto()));
        return csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Prefixa texto perigoso antes de aplicar escaping CSV; valores numéricos são formatados à parte. */
    static String texto(String valor) {
        String seguro = valor == null ? "" : valor;
        if (!seguro.isEmpty() && "=+-@\t\r".indexOf(seguro.charAt(0)) >= 0) seguro = "'" + seguro;
        return '"' + seguro.replace("\"", "\"\"") + '"';
    }
    static String numero(Object valor) {
        return valor == null ? "" : valor instanceof java.math.BigDecimal n ? n.toPlainString() : valor.toString();
    }
    private static void linha(StringBuilder csv, String... celulas) { csv.append(String.join(";", celulas)).append("\r\n"); }
}
