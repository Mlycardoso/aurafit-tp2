package br.unitins.tp2.resource;

import br.unitins.tp2.dto.FreteDTOs;
import br.unitins.tp2.service.FreteService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/** Tabela de frete e frete gratis (somente ADMIN). A cotacao publica fica em /vitrine/frete. */
@Path("fretes")
@RolesAllowed("ADMIN")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class FreteResource {

    @Inject
    FreteService service;

    @GET
    public FreteDTOs.Tabela tabela() {
        return service.tabela();
    }

    @POST
    public Response criar(@NotNull(message = "Informe a faixa.") @Valid FreteDTOs.FaixaRequest request) {
        return Response.status(Response.Status.CREATED).entity(service.criar(request)).build();
    }

    @PUT
    @Path("/{id}")
    public FreteDTOs.FaixaResponse alterar(@PathParam("id") long id,
            @NotNull(message = "Informe a faixa.") @Valid FreteDTOs.FaixaRequest request) {
        return service.alterar(id, request);
    }

    @DELETE
    @Path("/{id}")
    public Response excluir(@PathParam("id") long id) {
        service.excluir(id);
        return Response.noContent().build();
    }

    @GET
    @Path("/config")
    public FreteDTOs.ConfigResponse configuracao() {
        return service.configuracao();
    }

    @PUT
    @Path("/config")
    public FreteDTOs.ConfigResponse alterarConfiguracao(
            @NotNull(message = "Informe a configuração.") @Valid FreteDTOs.ConfigRequest request) {
        return service.alterarConfiguracao(request);
    }
}
