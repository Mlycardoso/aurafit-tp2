package br.unitins.tp2.resource;

import java.util.List;

import br.unitins.tp2.dto.PagamentoDTOs;
import br.unitins.tp2.model.TipoGateway;
import br.unitins.tp2.service.GatewayPagamento;
import br.unitins.tp2.service.GatewaySimulado;
import br.unitins.tp2.service.PagamentoConfig;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/pagamentos")
@Produces(MediaType.APPLICATION_JSON)
public class PagamentoResource {
    @Inject GatewayPagamento gateway;
    @Inject PagamentoConfig config;
    @org.eclipse.microprofile.config.inject.ConfigProperty(name = "MP_PUBLIC_KEY") java.util.Optional<String> publicKey;

    /** Publico: o checkout precisa saber o gateway ativo (selo "modo demonstracao") antes do login. */
    @GET @Path("/config") @PermitAll
    public PagamentoDTOs.Config config() {
        boolean demonstracao = gateway.tipo() == TipoGateway.SIMULADO;
        return new PagamentoDTOs.Config(gateway.tipo(), demonstracao, demonstracao ? null : publicKey.map(String::strip).filter(k -> !k.isEmpty()).orElse(null), config.maxParcelas(),
                (int) config.reserva().toMinutes(), (int) config.validadeBoleto().toDays(),
                demonstracao ? GatewaySimulado.CARTOES_TESTE : List.of(),
                demonstracao ? GatewaySimulado.TITULARES_TESTE : List.of());
    }
}
