package br.unitins.tp2.dto;

import java.util.List;

import br.unitins.tp2.model.TipoGateway;
import br.unitins.tp2.service.GatewaySimulado;

public final class PagamentoDTOs {
    private PagamentoDTOs() {}

    /**
     * Configuracao publica do checkout. publicKey nao e segredo (identifica a conta no MercadoPago.js).
     * cartoesTeste e titularesTeste so no modo demonstracao (numeros publicos de teste do Mercado Pago).
     */
    public record Config(TipoGateway gateway, boolean demonstracao, String publicKey, int maxParcelas,
            int reservaMinutos, int boletoDias, List<GatewaySimulado.CartaoTeste> cartoesTeste,
            List<GatewaySimulado.TitularTeste> titularesTeste) {}
}
