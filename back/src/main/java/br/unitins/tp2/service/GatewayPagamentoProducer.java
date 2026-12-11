package br.unitins.tp2.service;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Escolhe o gateway por PAGAMENTO_GATEWAY (padrao: simulado). Valor invalido ou indisponivel impede a API de
 * subir, com mensagem clara: melhor nao vender do que mostrar status de pagamento de um gateway errado.
 */
@ApplicationScoped
public class GatewayPagamentoProducer {
    @Inject PagamentoConfig config;
    @Inject GatewaySimulado simulado;
    @Inject MercadoPagoGateway mercadoPago;

    @Produces @ApplicationScoped
    GatewayPagamento gateway() {
        return switch (config.gateway()) {
            case "simulado" -> simulado;
            case "mercadopago" -> {
                if (!mercadoPago.configurado()) throw new IllegalStateException(
                        "PAGAMENTO_GATEWAY=mercadopago exige MP_ACCESS_TOKEN e MP_PUBLIC_KEY no .env.");
                yield mercadoPago;
            }
            default -> throw new IllegalStateException(
                    "PAGAMENTO_GATEWAY inválido: use simulado ou mercadopago.");
        };
    }

    void validarNaSubida(@Observes StartupEvent evento, GatewayPagamento gateway) {
        io.quarkus.logging.Log.infof("Gateway de pagamento: %s", gateway.tipo());
    }
}
