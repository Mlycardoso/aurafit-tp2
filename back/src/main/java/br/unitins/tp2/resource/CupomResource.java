package br.unitins.tp2.resource;

import java.util.List;

import br.unitins.tp2.dto.CupomDTOs;
import br.unitins.tp2.service.CupomService;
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

/** Cupons de desconto (somente ADMIN). A validacao na loja fica em POST /vitrine/cupons/validar. */
@Path("cupons")
@RolesAllowed("ADMIN")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class CupomResource {

    @Inject
    CupomService service;

    @GET
    public List<CupomDTOs.Response> listar() {
        return service.listar();
    }

    @POST
    public Response criar(@NotNull(message = "Informe o cupom.") @Valid CupomDTOs.Request request) {
        return Response.status(Response.Status.CREATED).entity(service.criar(request)).build();
    }

    @PUT
    @Path("/{id}")
    public CupomDTOs.Response alterar(@PathParam("id") long id, @NotNull(message = "Informe o cupom.") @Valid CupomDTOs.Request request) {
        return service.alterar(id, request);
    }

    @DELETE
    @Path("/{id}")
    public Response excluir(@PathParam("id") long id) {
        service.excluir(id);
        return Response.noContent().build();
    }
}
