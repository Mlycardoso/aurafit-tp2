package br.unitins.tp2.service;

import java.util.List;

import br.unitins.tp2.dto.ProdutoDTO;
import br.unitins.tp2.model.Produto;
import jakarta.validation.Valid;

public interface ProdutoService {

    Produto create(@Valid ProdutoDTO dto);
    Produto update(long id, @Valid ProdutoDTO dto);
    void delete(long id);
    Produto findById(long id);
    /** Tabela nutricional do produto, ou null. */
    br.unitins.tp2.model.ProdutoNutricao nutricao(long produtoId);
    /** Remove a tabela nutricional; sem efeito se nao houver. 404 se o produto nao existir. */
    void removerNutricao(long produtoId);
    /** {@code nome} null lista todos; {@code ativo} null traz ativos e inativos. */
    List<Produto> findAll(String nome, Boolean ativo, int page, int pageSize);
    long count(String nome, Boolean ativo);
}
