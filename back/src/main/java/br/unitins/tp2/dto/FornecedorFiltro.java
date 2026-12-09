package br.unitins.tp2.dto;

/**
 * Filtros da listagem administrativa de fornecedores (GET /fornecedores).
 *
 * @param q         parte do nome ou do CNPJ (pontuação ignorada)
 * @param uf        sigla do estado
 * @param municipio parte do nome do município
 * @param situacao  {@code ativos}, {@code inativos} ou {@code todos}
 * @param sort      coluna da lista branca: nome, cnpj, municipio, uf, situacao, produtos
 * @param dir       {@code asc} ou {@code desc}
 */
public record FornecedorFiltro(String q, String uf, String municipio, String situacao, String sort, String dir) {

    public static final String SITUACOES = "todos|ativos|inativos";
    public static final String ORDENS = "nome|cnpj|municipio|uf|situacao|produtos";
    public static final String DIRECOES = "asc|desc";
}
