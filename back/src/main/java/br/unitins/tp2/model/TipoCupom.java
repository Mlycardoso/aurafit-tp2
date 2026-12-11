package br.unitins.tp2.model;

public enum TipoCupom {
    /** Percentual sobre os produtos (maior que 0 e menor que 100). */
    PERCENTUAL,
    /** Valor fixo em reais sobre os produtos; exige um valor minimo de compra maior que o desconto. */
    VALOR_FIXO
}
