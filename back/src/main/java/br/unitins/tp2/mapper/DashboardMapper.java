package br.unitins.tp2.mapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.Instant;
import java.util.List;

import br.unitins.tp2.dto.DashboardDTOs;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.StatusPedido;

public final class DashboardMapper {
    private DashboardMapper() {}

    public static DashboardDTOs.ProdutoEstoque produto(Produto p) {
        return new DashboardDTOs.ProdutoEstoque(p.getId(), p.getNome(), p.getSku(), p.getEstoque());
    }

    public static DashboardDTOs.PedidoRecente pedido(Object[] row) {
        OffsetDateTime data = row[1] instanceof OffsetDateTime d ? d : ((Instant) row[1]).atOffset(java.time.ZoneOffset.UTC);
        return new DashboardDTOs.PedidoRecente(((Number) row[0]).longValue(), data,
                (String) row[2], StatusPedido.valueOf((String) row[3]), (BigDecimal) row[4]);
    }

    public static DashboardDTOs.Indicadores indicadores(Object[] hoje, Object[] mes, long aEnviar,
            long aguardando, long encerrados, List<DashboardDTOs.ProdutoEstoque> baixo,
            List<DashboardDTOs.ProdutoEstoque> semPeso, List<DashboardDTOs.PedidoRecente> recentes) {
        return new DashboardDTOs.Indicadores(((Number) hoje[0]).longValue(), (BigDecimal) hoje[1],
                ((Number) mes[0]).longValue(), (BigDecimal) mes[1], (BigDecimal) mes[2], aEnviar, aguardando,
                encerrados, baixo, semPeso, recentes);
    }
}
