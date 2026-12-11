package br.unitins.aurafit.notificacoes;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import io.quarkus.qute.TemplateExtension;

/** Formatos brasileiros usados nos templates: {valor.reais}, {data.data}, {momento.dataHora}... */
@TemplateExtension
public class Formatos {

    private static final Locale PT_BR = Locale.of("pt", "BR");
    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    static String reais(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(PT_BR).format(valor).replace('\u00a0', ' ');
    }

    static String data(LocalDate data) {
        return DATA.format(data);
    }

    static String data(OffsetDateTime momento) {
        return DATA.format(momento.atZoneSameInstant(BRASILIA));
    }

    /** Horario de Brasilia, por exemplo "10/12/2026 às 14:05". */
    static String dataHora(OffsetDateTime momento) {
        return DATA_HORA.format(momento.atZoneSameInstant(BRASILIA));
    }

    static String primeiroNome(String nome) {
        if (nome == null || nome.isBlank()) return "";
        return nome.strip().split("\\s+")[0];
    }

    static String entrega(String tipo) {
        return switch (tipo) {
            case "NORMAL" -> "Normal";
            case "RAPIDA" -> "Rápida";
            default -> tipo;
        };
    }

    static String formaPagamento(String forma) {
        return switch (forma) {
            case "PIX" -> "Pix";
            case "BOLETO" -> "Boleto";
            case "CARTAO" -> "Cartão";
            default -> forma;
        };
    }
}
