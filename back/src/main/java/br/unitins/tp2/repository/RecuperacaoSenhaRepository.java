package br.unitins.tp2.repository;

import br.unitins.tp2.model.RecuperacaoSenha;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class RecuperacaoSenhaRepository implements PanacheRepository<RecuperacaoSenha> {}
