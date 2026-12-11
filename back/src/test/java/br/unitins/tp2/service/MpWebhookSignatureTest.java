package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

class MpWebhookSignatureTest {
    private static final String SECRET = "segredo-ficticio-para-teste";
    private final MpWebhookSignature validator = new MpWebhookSignature();

    private String assinatura(String id, String request, long ts) throws Exception {
        String manifesto = "id:" + id + ";request-id:" + request + ";ts:" + ts + ";";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "ts=" + ts + ",v1=" + HexFormat.of().formatHex(mac.doFinal(manifesto.getBytes(StandardCharsets.UTF_8)));
    }

    @Test void validaAssinaturaEIdAlfanumericoEmMinusculas() throws Exception {
        long agora = 1_800_000_000_000L;
        assertTrue(validator.valida(assinatura("orderabc", "req-1", agora), "req-1", "OrderABC", SECRET, agora));
    }

    @Test void rejeitaAssinaturaAusenteInvalidaEAntiga() throws Exception {
        long agora = 1_800_000_000_000L;
        assertFalse(validator.valida(null, "req-1", "123", SECRET, agora));
        assertFalse(validator.valida("ts=" + agora + ",v1=" + "0".repeat(64), "req-1", "123", SECRET, agora));
        assertFalse(validator.valida(assinatura("123", "req-1", agora - 300_001), "req-1", "123", SECRET, agora));
    }
}
