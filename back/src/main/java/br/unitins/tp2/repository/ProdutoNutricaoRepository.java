package br.unitins.tp2.repository;

import br.unitins.tp2.model.ProdutoNutricao;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

/** A chave e o id do produto. */
@ApplicationScoped
public class ProdutoNutricaoRepository implements PanacheRepositoryBase<ProdutoNutricao, Long> {
}
