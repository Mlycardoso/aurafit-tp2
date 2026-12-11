package br.unitins.tp2.repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.unitins.tp2.model.CupomUso;
import br.unitins.tp2.model.StatusCupomUso;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class CupomUsoRepository implements PanacheRepository<CupomUso> {
    /** Usos que ocupam vaga (RESERVADO + CONFIRMADO). */
    public long ocupados(long cupomId) {
        return count("cupom.id = ?1 and status in ?2", cupomId, StatusCupomUso.OCUPAM_VAGA);
    }

    public long ocupadosPeloCliente(long cupomId, long clienteId) {
        return count("cupom.id = ?1 and cliente.id = ?2 and status in ?3", cupomId, clienteId, StatusCupomUso.OCUPAM_VAGA);
    }

    /** Uso do cupom pelo pedido (no maximo um). */
    public java.util.Optional<CupomUso> doPedido(long pedidoId) {
        return find("pedido.id", pedidoId).firstResultOptional();
    }

    public boolean temUso(long cupomId) {
        return count("cupom.id", cupomId) > 0;
    }

    /** Contagem por cupom e status para a lista do admin, numa consulta so. */
    public Map<Long, Map<StatusCupomUso, Long>> contagens() {
        Map<Long, Map<StatusCupomUso, Long>> resultado = new HashMap<>();
        List<Object[]> linhas = getEntityManager().createQuery(
                "select u.cupom.id, u.status, count(u) from CupomUso u group by u.cupom.id, u.status", Object[].class)
                .getResultList();
        for (Object[] l : linhas)
            resultado.computeIfAbsent((Long) l[0], k -> new HashMap<>()).put((StatusCupomUso) l[1], (Long) l[2]);
        return resultado;
    }
}
