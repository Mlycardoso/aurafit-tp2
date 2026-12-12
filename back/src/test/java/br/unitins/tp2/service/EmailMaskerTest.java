package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class EmailMaskerTest {
    @Test void mascaraIdentificadorSemAlterarDominio() {
        assertEquals("m***@exemplo.com", EmailMasker.mascarar("maria@exemplo.com"));
        assertEquals("[inválido]", EmailMasker.mascarar("sem-email"));
        assertEquals("[ausente]", EmailMasker.mascarar(null));
    }
}
