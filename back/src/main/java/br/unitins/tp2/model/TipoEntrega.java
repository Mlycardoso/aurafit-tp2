package br.unitins.tp2.model;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;

/** Fonte unica do frete e do prazo (regras fixas; nao ha cotacao de transportadora). */
public enum TipoEntrega {
    NORMAL("Normal", new BigDecimal("14.90"), 7),
    RAPIDA("Rápida", new BigDecimal("29.90"), 2);

    private final String nome;
    private final BigDecimal frete;
    private final int diasUteis;

    TipoEntrega(String nome, BigDecimal frete, int diasUteis) {
        this.nome = nome;
        this.frete = frete;
        this.diasUteis = diasUteis;
    }

    public String getNome() { return nome; }
    public BigDecimal getFrete() { return frete; }
    public int getDiasUteis() { return diasUteis; }

    /** Data de entrega contando so dias uteis (sabado e domingo nao contam; feriados nao sao considerados). */
    public LocalDate prazoAPartirDe(LocalDate inicio) {
        LocalDate data = inicio;
        int dias = 0;
        while (dias < diasUteis) {
            data = data.plusDays(1);
            if (data.getDayOfWeek() != DayOfWeek.SATURDAY && data.getDayOfWeek() != DayOfWeek.SUNDAY) dias++;
        }
        return data;
    }
}
