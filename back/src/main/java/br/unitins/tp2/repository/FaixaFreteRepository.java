package br.unitins.tp2.repository;

import java.util.List;

import br.unitins.tp2.model.FaixaFrete;
import br.unitins.tp2.model.TipoEntrega;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class FaixaFreteRepository implements PanacheRepository<FaixaFrete> {
    /** Nacionais primeiro, depois por UF, tipo e peso inicial. */
    public List<FaixaFrete> todas() {
        return list("order by uf nulls first, tipoEntrega, pesoMinG, id");
    }

    /** Faixas ativas da UF e as nacionais que podem atender o peso. */
    public List<FaixaFrete> candidatas(String uf, int pesoGramas) {
        return list("ativo = true and (uf is null or uf = ?1) and pesoMinG <= ?2 and pesoMaxG >= ?2", uf, pesoGramas);
    }

    /** Faixas ativas da mesma UF (ou nacionais) e do mesmo tipo, para checar sobreposicao. */
    public List<FaixaFrete> mesmoGrupo(String uf, TipoEntrega tipo) {
        return uf == null
                ? list("ativo = true and uf is null and tipoEntrega = ?1", tipo)
                : list("ativo = true and uf = ?1 and tipoEntrega = ?2", uf, tipo);
    }
}
