package br.unitins.tp2.resource;

import java.util.List;

import br.unitins.tp2.dto.PagamentoDTOs;
import br.unitins.tp2.model.TipoGateway;
import br.unitins.tp2.service.GatewayPagamento;
import br.unitins.tp2.service.GatewaySimulado;
import br.unitins.tp2.service.PagamentoConfig;
import br.unitins.tp2.service.PagamentoService;
import br.unitins.tp2.service.MpWebhookSignature;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@Path("/pagamentos")
@Produces(MediaType.APPLICATION_JSON)
public class PagamentoResource {
    @Inject GatewayPagamento gateway;
    @Inject PagamentoConfig config;
    @org.eclipse.microprofile.config.inject.ConfigProperty(name = "MP_PUBLIC_KEY") java.util.Optional<String> publicKey;
    @Inject PagamentoService pagamentos;
    @Inject MpWebhookSignature assinatura;
    @ConfigProperty(name = "MP_WEBHOOK_SECRET") java.util.Optional<String> webhookSecret;

    /** Publico: o checkout precisa saber o gateway ativo (selo "modo demonstracao") antes do login. */
    @GET @Path("/config") @PermitAll
    public PagamentoDTOs.Config config() {
        boolean demonstracao = gateway.tipo() == TipoGateway.SIMULADO;
        return new PagamentoDTOs.Config(gateway.tipo(), demonstracao, demonstracao ? null : publicKey.map(String::strip).filter(k -> !k.isEmpty()).orElse(null), config.maxParcelas(),
                (int) config.reserva().toMinutes(), (int) config.validadeBoleto().toDays(),
                demonstracao ? GatewaySimulado.CARTOES_TESTE : List.of(),
                demonstracao ? GatewaySimulado.TITULARES_TESTE : List.of());
    }

    /** Evento público: autentica os headers e sempre busca o estado autoritativo pela API do gateway. */
    @POST @Path("/webhook") @PermitAll @Consumes(MediaType.APPLICATION_JSON)
    public Response webhook(@HeaderParam("x-signature") String signature,
            @HeaderParam("x-request-id") String requestId, @QueryParam("data.id") String dataId,
            String corpoIgnorado) {
        boolean valida = assinatura.valida(signature, requestId, dataId,
                webhookSecret.orElse(null), System.currentTimeMillis());
        if (!valida) return Response.status(Response.Status.UNAUTHORIZED).build();
        pagamentos.processarWebhook(dataId);
        return Response.noContent().build();
    }
}
