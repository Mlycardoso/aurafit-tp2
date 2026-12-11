package br.unitins.tp2.service;

import java.util.List;

import br.unitins.tp2.dto.CategoriaDTO;
import br.unitins.tp2.model.Categoria;
import jakarta.validation.Valid;

public interface CategoriaService {

    Categoria create(@Valid CategoriaDTO dto);
    Categoria update(long id, @Valid CategoriaDTO dto);
    void delete(long id);
    Categoria findById(long id);
    List<Categoria> findAll(int page, int pageSize);
    /** Lista completa ordenada pelo nome, inclusive inativos (selects do cadastro de produto). */
    List<Categoria> opcoes();
    List<Categoria> findByNome(String nome, int page, int pageSize);
    long count();
    long count(String nome);
    /** Quantos produtos a venda deixariam a loja se a categoria fosse inativada. */
    long produtosAVenda(long id);
}
