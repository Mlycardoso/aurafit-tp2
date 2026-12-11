package br.unitins.tp2.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import br.unitins.tp2.dto.RelatorioDTOs;
import br.unitins.tp2.mapper.RelatorioMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class RelatorioService {
    static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final String FROM = " from pedido p left join lateral (select pg.aprovado_em, pg.forma from pagamento pg "
            + "where pg.pedido_id = p.id order by pg.id desc limit 1) pg on true "
            + "where p.status in ('PAGO','ENVIADO') and coalesce(pg.aprovado_em,p.datahora) >= :inicio "
            + "and coalesce(pg.aprovado_em,p.datahora) < :fim";
    @Inject EntityManager em;

    @Transactional
    public RelatorioDTOs.Vendas vendas(LocalDate de, LocalDate ate) {
        OffsetDateTime inicio = de.atStartOfDay(ZONA).toOffsetDateTime();
        OffsetDateTime fim = ate.plusDays(1).atStartOfDay(ZONA).toOffsetDateTime();
        Object[] total = (Object[]) em.createNativeQuery("select coalesce(sum(p.total),0), count(*), coalesce(avg(p.total),0), "
                + "coalesce(sum(p.desconto),0), coalesce(sum(p.frete),0)" + FROM)
                .setParameter("inicio", inicio).setParameter("fim", fim).getSingleResult();

        List<RelatorioDTOs.SerieDiaria> dias = em.createNativeQuery("select d.dia::date, coalesce(v.valor,0) from "
                + "generate_series(cast(:de as date),cast(:ate as date),interval '1 day') d(dia) left join ("
                + "select (coalesce(pg.aprovado_em,p.datahora) at time zone 'America/Sao_Paulo')::date dia, sum(p.total) valor "
                + FROM + " group by (coalesce(pg.aprovado_em,p.datahora) at time zone 'America/Sao_Paulo')::date"
                + ") v on v.dia=d.dia::date order by d.dia")
                .setParameter("de", de).setParameter("ate", ate).setParameter("inicio", inicio).setParameter("fim", fim).getResultList().stream().map(r -> {
                    Object[] row = (Object[]) r;
                    return new RelatorioDTOs.SerieDiaria(RelatorioMapper.data(row[0]), RelatorioMapper.decimal(row[1]));
                }).toList();

        List<RelatorioDTOs.Ranking> produtos = em.createNativeQuery("select coalesce(ip.nomeproduto,'Produto'), ip.sku, "
                + "sum(ip.quantidade), sum(ip.quantidade * ip.precounitario) from itempedido ip join pedido p on p.id=ip.pedido_id "
                + "left join lateral (select pg.aprovado_em from pagamento pg where pg.pedido_id=p.id order by pg.id desc limit 1) pg on true "
                + "where p.status in ('PAGO','ENVIADO') and coalesce(pg.aprovado_em,p.datahora) >= :inicio "
                + "and coalesce(pg.aprovado_em,p.datahora) < :fim group by ip.nomeproduto,ip.sku order by sum(ip.quantidade) desc, ip.nomeproduto")
                .setParameter("inicio", inicio).setParameter("fim", fim).getResultList().stream()
                .map(r -> RelatorioMapper.ranking((Object[]) r)).toList();
        // A marca e a associacao atual do produto; o pedido guarda snapshot do nome/SKU, mas nao da marca.
        List<RelatorioDTOs.Ranking> marcas = em.createNativeQuery("select coalesce(m.nome,'Sem marca'), null, "
                + "sum(ip.quantidade), sum(ip.quantidade * ip.precounitario) from itempedido ip join pedido p on p.id=ip.pedido_id "
                + "left join produto pr on pr.id=ip.produto_id left join marca m on m.id=pr.id_marca "
                + "left join lateral (select pg.aprovado_em from pagamento pg where pg.pedido_id=p.id order by pg.id desc limit 1) pg on true "
                + "where p.status in ('PAGO','ENVIADO') and coalesce(pg.aprovado_em,p.datahora) >= :inicio "
                + "and coalesce(pg.aprovado_em,p.datahora) < :fim group by m.nome order by sum(ip.quantidade) desc, m.nome")
                .setParameter("inicio", inicio).setParameter("fim", fim).getResultList().stream()
                .map(r -> RelatorioMapper.ranking((Object[]) r)).toList();
        List<RelatorioDTOs.Forma> formas = em.createNativeQuery("select pg.forma, count(*), sum(p.total)" + FROM
                + " group by pg.forma order by pg.forma")
                .setParameter("inicio", inicio).setParameter("fim", fim).getResultList().stream()
                .map(r -> RelatorioMapper.forma((Object[]) r)).toList();
        List<RelatorioDTOs.Entrega> entregas = em.createNativeQuery("select p.tipoentrega, count(*), sum(p.frete)" + FROM
                + " group by p.tipoentrega order by p.tipoentrega")
                .setParameter("inicio", inicio).setParameter("fim", fim).getResultList().stream()
                .map(r -> RelatorioMapper.entrega((Object[]) r)).toList();
        List<RelatorioDTOs.CupomUsado> cupons = em.createNativeQuery("select p.cupom_codigo, count(*), sum(cu.desconto) "
                + "from cupom_uso cu join pedido p on p.id=cu.pedido_id left join lateral (select pg.aprovado_em from pagamento pg "
                + "where pg.pedido_id=p.id order by pg.id desc limit 1) pg on true where cu.status='CONFIRMADO' "
                + "and p.status in ('PAGO','ENVIADO') and coalesce(pg.aprovado_em,p.datahora) >= :inicio "
                + "and coalesce(pg.aprovado_em,p.datahora) < :fim group by p.cupom_codigo order by count(*) desc,p.cupom_codigo")
                .setParameter("inicio", inicio).setParameter("fim", fim).getResultList().stream()
                .map(r -> RelatorioMapper.cupom((Object[]) r)).toList();
        return new RelatorioDTOs.Vendas(de, ate, RelatorioMapper.decimal(total[0]), RelatorioMapper.inteiro(total[1]),
                RelatorioMapper.decimal(total[2]), RelatorioMapper.decimal(total[3]), RelatorioMapper.decimal(total[4]),
                dias, produtos, marcas, formas, entregas, cupons);
    }
}
