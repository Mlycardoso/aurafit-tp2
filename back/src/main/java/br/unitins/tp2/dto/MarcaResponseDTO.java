package br.unitins.tp2.dto;

import java.util.Comparator;
import java.util.List;

import br.unitins.tp2.model.Marca;

public record MarcaResponseDTO(Long id, String nome, String descricao, Boolean ativo, List<CategoriaResponseDTO> categorias) {

    public static MarcaResponseDTO valueOf(Marca marca) {
        List<CategoriaResponseDTO> categorias = marca.getCategorias().stream()
                .sorted(Comparator.comparing(c -> c.getNome().toLowerCase(java.util.Locale.ROOT)))
                .map(CategoriaResponseDTO::valueOf).toList();
        return new MarcaResponseDTO(marca.getId(), marca.getNome(), marca.getDescricao(), marca.getAtivo(), categorias);
    }
}
