package br.unitins.tp2.resource;

/** Mensagens das validacoes de paginacao (page a partir de 0; pageSize de 1 a 100). */
final class Paginacao {
    private Paginacao() {}

    static final String PAGINA = "A página deve ser 0 ou maior.";
    static final String TAMANHO = "O tamanho da página deve ser de 1 a 100.";
}
