package br.unitins.tp2.dto;

import java.math.BigDecimal;

import br.unitins.tp2.model.Produto;
import br.unitins.tp2.model.ProdutoNutricao;

/** {@code nutricao} so vem preenchida no detalhe, na criacao e na edicao; nas listas fica null. */
public record ProdutoResponseDTO(
        Long id,
        String nome,
        String descricao,
        BigDecimal preco,
        Integer estoque,
        Boolean ativo,
        CategoriaResponseDTO categoria,
        MarcaResponseDTO marca,
        java.util.List<FornecedorResumo> fornecedores, String sku, String sabor, Integer pesoGramas, String imagemUrl,
        String gtin,
        NutricaoResponseDTO nutricao) {

    public record FornecedorResumo(Long id, String nome, boolean ativo) {}

    public static ProdutoResponseDTO valueOf(Produto produto) {
        return valueOf(produto, null);
    }

    public static ProdutoResponseDTO valueOf(Produto produto, ProdutoNutricao nutricao) {
        return new ProdutoResponseDTO(
                produto.getId(),
                produto.getNome(),
                produto.getDescricao(),
                produto.getPreco(),
                produto.getEstoque(),
                produto.getAtivo(),
                CategoriaResponseDTO.valueOf(produto.getCategoria()),
                produto.getMarca() == null ? null : MarcaResponseDTO.valueOf(produto.getMarca()),
                produto.getFornecedores().stream()
                        .map(f -> new FornecedorResumo(f.getId(), f.nome, f.ativo)).toList(), produto.getSku(), produto.getSabor(), produto.getPesoGramas(),
                produto.getImagemChave() == null ? null : "/produtos/" + produto.getId() + "/imagem?v=" + produto.getImagemChave().substring(produto.getImagemChave().lastIndexOf('/') + 1),
                produto.getGtin(),
                NutricaoResponseDTO.valueOf(nutricao));
    }
}
