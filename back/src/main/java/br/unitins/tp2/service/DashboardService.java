package br.unitins.tp2.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import br.unitins.tp2.dto.DashboardDTOs;
import br.unitins.tp2.mapper.DashboardMapper;
import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.StatusPedido;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class DashboardService {
    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final String VENDAS = "select count(*), coalesce(sum(p.total), 0), coalesce(avg(p.total), 0) "
            + "from pedido p left join lateral (select pg.aprovado_em from pagamento pg "
            + "where pg.pedido_id = p.id order by pg.id desc limit 1) pg on true "
            + "where p.status in ('PAGO','ENVIADO') and coalesce(pg.aprovado_em, p.datahora) >= :inicio "
            + "and coalesce(pg.aprovado_em, p.datahora) < :fim";

    @Inject EntityManager em;

    @Transactional
    public DashboardDTOs.Indicadores obter() {
        LocalDate hoje = LocalDate.now(ZONA);
        OffsetDateTime inicioHoje = inicio(hoje);
        OffsetDateTime inicioAmanha = inicio(hoje.plusDays(1));
        OffsetDateTime inicioMes = inicio(hoje.withDayOfMonth(1));
        OffsetDateTime inicioProximoMes = inicio(hoje.withDayOfMonth(1).plusMonths(1));
        Object[] vendasHoje = (Object[]) em.createNativeQuery(VENDAS.replace(", coalesce(avg(p.total), 0)", ""))
                .setParameter("inicio", inicioHoje).setParameter("fim", inicioAmanha).getSingleResult();
        Object[] vendasMes = (Object[]) em.createNativeQuery(VENDAS)
                .setParameter("inicio", inicioMes).setParameter("fim", inicioProximoMes).getSingleResult();
        long aEnviar = em.createQuery("select count(p) from Pedido p where p.status in :status", Long.class)
                .setParameter("status", StatusPedido.A_ENVIAR).getSingleResult();
        long aguardando = em.createQuery("select count(p) from Pedido p where p.status = :status", Long.class)
                .setParameter("status", StatusPedido.AGUARDANDO_PAGAMENTO).getSingleResult();
        // Sem data de encerramento no modelo: usa a data de criacao como criterio do mes do cancelamento/expiracao.
        long encerrados = em.createQuery("select count(p) from Pedido p where p.status in :status and p.dataHora >= :inicio and p.dataHora < :fim", Long.class)
                .setParameter("status", List.of(StatusPedido.CANCELADO, StatusPedido.EXPIRADO))
                .setParameter("inicio", inicioMes).setParameter("fim", inicioProximoMes).getSingleResult();
        var baixo = em.createQuery("from Produto p where p.ativo = true and p.estoque <= 5 order by p.estoque, p.nome", Produto.class)
                .getResultList().stream().map(DashboardMapper::produto).toList();
        var semPeso = em.createQuery("from Produto p where p.ativo = true and (p.pesoGramas is null or p.pesoGramas <= 0) order by p.nome", Produto.class)
                .getResultList().stream().map(DashboardMapper::produto).toList();
        var recentes = em.createNativeQuery("select id, datahora, nomecliente, status, total from pedido order by datahora desc, id desc")
                .setMaxResults(5).getResultList().stream().map(r -> DashboardMapper.pedido((Object[]) r)).toList();
        Object[] mesComTicket = new Object[] { vendasMes[0], vendasMes[1], zero(vendasMes[2]) };
        return DashboardMapper.indicadores(vendasHoje, mesComTicket, aEnviar, aguardando, encerrados, baixo, semPeso, recentes);
    }

    private static BigDecimal zero(Object valor) { return valor == null ? BigDecimal.ZERO : (BigDecimal) valor; }
    private static OffsetDateTime inicio(LocalDate dia) { return dia.atStartOfDay(ZONA).toOffsetDateTime(); }
}
