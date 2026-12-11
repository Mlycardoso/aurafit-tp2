package br.unitins.tp2.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;

import br.unitins.tp2.dto.RelatorioDTOs;
import br.unitins.tp2.model.FormaPagamento;
import br.unitins.tp2.model.TipoEntrega;

public final class RelatorioMapper {
    private RelatorioMapper() {}
    public static LocalDate data(Object valor) {
        return valor instanceof LocalDate d ? d : ((java.sql.Date) valor).toLocalDate();
    }
    public static BigDecimal decimal(Object valor) { return valor == null ? BigDecimal.ZERO : (BigDecimal) valor; }
    public static long inteiro(Object valor) { return ((Number) valor).longValue(); }
    public static RelatorioDTOs.Ranking ranking(Object[] r) {
        return new RelatorioDTOs.Ranking((String) r[0], (String) r[1], inteiro(r[2]), decimal(r[3]));
    }
    public static RelatorioDTOs.Forma forma(Object[] r) {
        return new RelatorioDTOs.Forma(FormaPagamento.valueOf((String) r[0]), inteiro(r[1]), decimal(r[2]));
    }
    public static RelatorioDTOs.Entrega entrega(Object[] r) {
        return new RelatorioDTOs.Entrega(TipoEntrega.valueOf((String) r[0]), inteiro(r[1]), decimal(r[2]));
    }
    public static RelatorioDTOs.CupomUsado cupom(Object[] r) {
        return new RelatorioDTOs.CupomUsado((String) r[0], inteiro(r[1]), decimal(r[2]));
    }
}
