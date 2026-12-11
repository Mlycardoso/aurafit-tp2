package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import br.unitins.tp2.model.FormaPagamento;
import br.unitins.tp2.model.TipoEntrega;

public final class RelatorioDTOs {
    private RelatorioDTOs() {}
    public record Vendas(LocalDate de, LocalDate ate, BigDecimal faturamento, long pedidosPagos,
            BigDecimal ticketMedio, BigDecimal descontosCupons, BigDecimal freteCobrado,
            List<SerieDiaria> serieDiaria, List<Ranking> produtos, List<Ranking> marcas,
            List<Forma> formasPagamento, List<Entrega> tiposEntrega, List<CupomUsado> cupons) {}
    public record SerieDiaria(LocalDate dia, BigDecimal faturamento) {}
    public record Ranking(String nome, String sku, long quantidade, BigDecimal valor) {}
    public record Forma(FormaPagamento forma, long quantidade, BigDecimal valor) {}
    public record Entrega(TipoEntrega tipo, long quantidade, BigDecimal valorFrete) {}
    public record CupomUsado(String codigo, long usos, BigDecimal desconto) {}
}
