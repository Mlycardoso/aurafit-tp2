package br.unitins.tp2.service;

import java.time.Duration;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;

/** Regras configuraveis do pagamento (Fase 2.6), lidas do .env. */
@ApplicationScoped
public class PagamentoConfig {
    /** simulado (padrao) ou mercadopago. */
    @ConfigProperty(name = "aurafit.pagamento.gateway", defaultValue = "simulado") String gateway;
    /** Reserva do estoque e validade do Pix. */
    @ConfigProperty(name = "aurafit.pagamento.reserva-minutos", defaultValue = "30") int reservaMinutos;
    @ConfigProperty(name = "aurafit.pagamento.boleto-dias", defaultValue = "3") int boletoDias;
    @ConfigProperty(name = "aurafit.pagamento.max-parcelas", defaultValue = "6") int maxParcelas;
    /** Tentativas de pagamento por pedido enquanto a reserva vale. */
    @ConfigProperty(name = "aurafit.pagamento.max-tentativas", defaultValue = "3") int maxTentativas;
    @ConfigProperty(name = "aurafit.pagamento.simulado.pix-aprova-segundos", defaultValue = "10") int pixAprovaSegundos;
    /** Folga depois do vencimento do boleto para a compensacao bancaria; so entao o pedido expira. */
    @ConfigProperty(name = "aurafit.pagamento.boleto-compensacao-dias", defaultValue = "3") int boletoCompensacaoDias;

    public String gateway() { return gateway == null ? "" : gateway.strip().toLowerCase(java.util.Locale.ROOT); }
    public Duration reserva() { return Duration.ofMinutes(reservaMinutos); }
    public Duration validadePix() { return reserva(); }
    public Duration validadeBoleto() { return Duration.ofDays(boletoDias); }
    public Duration compensacaoBoleto() { return Duration.ofDays(boletoCompensacaoDias); }
    public int maxParcelas() { return maxParcelas; }
    public int maxTentativas() { return maxTentativas; }
    public Duration pixAprovaSimulado() { return Duration.ofSeconds(pixAprovaSegundos); }
}
