package br.unitins.tp2.model;

/**
 * Tipos de entrega. Valor e prazo vem da tabela de frete (V11, {@code FreteService}); nao ha cotacao de transportadora.
 */
public enum TipoEntrega {
    NORMAL("Normal"),
    RAPIDA("Rápida");

    private final String nome;

    TipoEntrega(String nome) {
        this.nome = nome;
    }

    public String getNome() { return nome; }
}
