package br.unitins.tp2.service;

/** GTIN (EAN-8, UPC-A, EAN-13, GTIN-14): formato e digito verificador (modulo 10, pesos 3 e 1). */
public final class Gtin {
    private Gtin() {}

    public static final String FORMATO = "\\d{8}|\\d{12,14}";

    public static boolean valido(String gtin) {
        if (gtin == null || !gtin.matches(FORMATO)) return false;
        int n = gtin.length();
        int soma = 0;
        // Da direita para a esquerda, sem o verificador: pesos 3, 1, 3, 1...
        for (int i = n - 2, peso = 3; i >= 0; i--, peso = 4 - peso) {
            soma += (gtin.charAt(i) - '0') * peso;
        }
        return (10 - soma % 10) % 10 == gtin.charAt(n - 1) - '0';
    }
}
