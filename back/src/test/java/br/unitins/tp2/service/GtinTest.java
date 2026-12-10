package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GtinTest {

    @Test
    void aceitaTamanhosValidosComDigitoCorreto() {
        assertTrue(Gtin.valido("2000000000008"));   // EAN-13 de circulacao restrita (ficticio)
        assertTrue(Gtin.valido("96385074"));        // EAN-8
        assertTrue(Gtin.valido("036000291452"));    // UPC-A
        assertTrue(Gtin.valido("12000000000005"));  // GTIN-14 (ficticio)
    }

    @Test
    void recusaDigitoErradoTamanhoOuCaracteres() {
        assertFalse(Gtin.valido("2000000000009"));
        assertFalse(Gtin.valido("12345"));
        assertFalse(Gtin.valido("12345678901"));    // 11 digitos
        assertFalse(Gtin.valido("123456789012345")); // 15 digitos
        assertFalse(Gtin.valido("20000000000O8"));
        assertFalse(Gtin.valido(" 2000000000008"));
        assertFalse(Gtin.valido(null));
    }
}
