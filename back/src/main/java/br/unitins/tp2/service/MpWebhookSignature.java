package br.unitins.tp2.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class MpWebhookSignature {
    private static final Pattern TS = Pattern.compile("(?:^|,)\\s*ts=(\\d+)(?:,|$)");
    private static final Pattern V1 = Pattern.compile("(?:^|,)\\s*v1=([0-9a-fA-F]{64})(?:,|$)");

    public boolean valida(String signature, String requestId, String dataId, String secret, long nowMillis) {
        if (signature == null || requestId == null || dataId == null || secret == null || secret.isBlank()) return false;
        Matcher tsMatch = TS.matcher(signature), hashMatch = V1.matcher(signature);
        if (!tsMatch.find() || !hashMatch.find()) return false;
        long timestamp;
        try { timestamp = Long.parseLong(tsMatch.group(1)); } catch (NumberFormatException e) { return false; }
        // Janela de replay: cinco minutos em torno do recebimento.
        if (Math.abs(nowMillis - timestamp) > 5 * 60_000L) return false;
        String id = dataId.matches("[A-Za-z0-9]+") ? dataId.toLowerCase(java.util.Locale.ROOT) : dataId;
        String manifesto = "id:" + id + ";request-id:" + requestId + ";ts:" + tsMatch.group(1) + ";";
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] esperado = mac.doFinal(manifesto.getBytes(StandardCharsets.UTF_8));
            byte[] recebido = HexFormat.of().parseHex(hashMatch.group(1));
            return MessageDigest.isEqual(esperado, recebido);
        } catch (Exception e) { return false; }
    }
}
