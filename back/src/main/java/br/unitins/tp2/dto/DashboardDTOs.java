package br.unitins.tp2.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import br.unitins.tp2.model.StatusPedido;

public final class DashboardDTOs {
    private DashboardDTOs() {}

    public record Indicadores(long pedidosHoje, BigDecimal vendasHoje, long pedidosMes, BigDecimal vendasMes,
            BigDecimal ticketMedioMes, long aEnviar, long aguardandoPagamento, long canceladosOuExpiradosMes,
            List<ProdutoEstoque> estoqueBaixo, List<ProdutoEstoque> semPeso, List<PedidoRecente> ultimosPedidos) {}
    public record ProdutoEstoque(long id, String nome, String sku, int estoque) {}
    public record PedidoRecente(long id, OffsetDateTime dataHora, String nomeCliente, StatusPedido status, BigDecimal total) {}
}
