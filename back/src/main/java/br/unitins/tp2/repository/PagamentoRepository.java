package br.unitins.tp2.repository;

import java.util.List;
import java.util.Optional;

import br.unitins.tp2.model.Pagamento;
import br.unitins.tp2.model.StatusPagamento;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class PagamentoRepository implements PanacheRepository<Pagamento> {
    private static final List<StatusPagamento> ATIVOS =
            List.of(StatusPagamento.PROCESSANDO, StatusPagamento.PENDENTE, StatusPagamento.APROVADO);

    /** Tentativas do pedido, da mais recente para a mais antiga. */
    public List<Pagamento> doPedido(long pedidoId) {
        return list("pedido.id = ?1 order by criadoEm desc, id desc", pedidoId);
    }

    public Optional<Pagamento> ultimo(long pedidoId) {
        return find("pedido.id = ?1 order by criadoEm desc, id desc", pedidoId).firstResultOptional();
    }

    /** Tentativa em aberto ou aprovada (no maximo uma por pedido: uk_pagamento_um_ativo). */
    public Optional<Pagamento> ativo(long pedidoId) {
        return find("pedido.id = ?1 and status in ?2", pedidoId, ATIVOS).firstResultOptional();
    }

    /** Tentativas em aberto, as atualizadas ha mais tempo primeiro (o job percorre todas aos poucos). */
    public List<Pagamento> emAberto(int limite) {
        return find("status in ?1 order by atualizadoEm, id", StatusPagamento.EM_ABERTO).page(0, limite).list();
    }
}
