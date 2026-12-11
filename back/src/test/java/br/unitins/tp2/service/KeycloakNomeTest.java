package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

/** Divisao do nome completo em primeiro nome e sobrenome para o Keycloak (sem Quarkus). */
class KeycloakNomeTest {

    @Test
    void nomeDeUmaPalavraFicaSemSobrenome() {
        assertArrayEquals(new String[] { "Ana", null }, KeycloakClientImpl.dividirNome("Ana"));
    }

    @Test
    void nomeCompostoSeparaPrimeiroNomeDoResto() {
        assertArrayEquals(new String[] { "Maria", "da Silva Souza" }, KeycloakClientImpl.dividirNome("Maria da Silva Souza"));
        assertArrayEquals(new String[] { "Ana", "Paula" }, KeycloakClientImpl.dividirNome("Ana Paula"));
    }

    @Test
    void espacosExtrasSaoIgnorados() {
        assertArrayEquals(new String[] { "Pedro", "Souza Lima" }, KeycloakClientImpl.dividirNome("  Pedro \t  Souza   Lima  "));
        assertArrayEquals(new String[] { "Ana", null }, KeycloakClientImpl.dividirNome("   Ana   "));
    }

    @Test
    void acentosEApostrofosSaoMantidos() {
        assertArrayEquals(new String[] { "João", "D'Ávila Conceição" }, KeycloakClientImpl.dividirNome("João D'Ávila Conceição"));
        assertArrayEquals(new String[] { "Íris", null }, KeycloakClientImpl.dividirNome("Íris"));
    }
}
