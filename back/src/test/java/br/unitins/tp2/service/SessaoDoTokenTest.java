package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.security.Principal;
import java.util.Map;
import java.util.Set;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;

import jakarta.json.Json;
import jakarta.ws.rs.core.SecurityContext;

/** Troca de senha na "Minha conta": a sessao atual (claim sid) e a que fica aberta. */
class SessaoDoTokenTest {

    private static SecurityContext contexto(Principal principal) {
        return new SecurityContext() {
            @Override public Principal getUserPrincipal() { return principal; }
            @Override public boolean isUserInRole(String role) { return true; }
            @Override public boolean isSecure() { return false; }
            @Override public String getAuthenticationScheme() { return "Bearer"; }
        };
    }

    private static JsonWebToken token(Map<String, Object> claims) {
        return new JsonWebToken() {
            @Override public String getName() { return "cliente"; }
            @Override public Set<String> getClaimNames() { return claims.keySet(); }
            @SuppressWarnings("unchecked")
            @Override public <T> T getClaim(String nome) { return (T) claims.get(nome); }
        };
    }

    @Test
    void leOSidDoTokenComoTexto() {
        assertEquals("sessao-123", AuthService.sessaoDoToken(contexto(token(Map.of("sid", "sessao-123")))));
    }

    @Test
    void aceitaOSidComoJsonString() {
        assertEquals("sessao-456", AuthService.sessaoDoToken(contexto(token(Map.of("sid", Json.createValue("sessao-456"))))));
    }

    @Test
    void semSidOuSemJwtDevolveNull() {
        assertNull(AuthService.sessaoDoToken(contexto(token(Map.of()))));
        assertNull(AuthService.sessaoDoToken(contexto(() -> "nao-e-jwt")));
        assertNull(AuthService.sessaoDoToken(contexto(null)));
    }
}
