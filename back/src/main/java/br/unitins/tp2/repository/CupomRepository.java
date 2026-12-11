package br.unitins.tp2.repository;

import java.util.List;
import java.util.Optional;

import br.unitins.tp2.model.Cupom;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class CupomRepository implements PanacheRepository<Cupom> {
    public Optional<Cupom> porCodigo(String codigo) {
        return find("codigo", codigo).firstResultOptional();
    }

    /** Ativos primeiro, depois os mais recentes. */
    public List<Cupom> todos() {
        return list("order by ativo desc, criadoEm desc, id desc");
    }
}
