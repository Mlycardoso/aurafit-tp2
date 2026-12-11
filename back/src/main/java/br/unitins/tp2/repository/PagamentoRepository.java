package br.unitins.tp2.repository;

import java.util.List;

import br.unitins.tp2.model.Pagamento;
import br.unitins.tp2.model.StatusPagamento;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class PagamentoRepository implements PanacheRepository<Pagamento> {
    /** Tentativas do pedido, da mais recente para a mais antiga. */
    public List<Pagamento> doPedido(long pedidoId) {
        return list("pedido.id = ?1 order by criadoEm desc, id desc", pedidoId);
    }

    public List<Pagamento> emAberto(int limite) {
        return find("status in ?1 order by criadoEm", StatusPagamento.EM_ABERTO).page(0, limite).list();
    }
}
