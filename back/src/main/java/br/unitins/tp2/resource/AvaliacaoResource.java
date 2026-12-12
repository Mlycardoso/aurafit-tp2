package br.unitins.tp2.resource;

import br.unitins.tp2.dto.AvaliacaoDTOs;
import br.unitins.tp2.dto.PageResponse;
import br.unitins.tp2.service.AvaliacaoService;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.SecurityContext;

@Path("/vitrine/produtos/{produtoId}/avaliacoes")
@Produces("application/json") @Consumes("application/json")
public class AvaliacaoResource {
    @Inject AvaliacaoService service;
    @GET @PermitAll public PageResponse<AvaliacaoDTOs.Publica> publicas(@PathParam("produtoId") @Positive long produtoId,
            @QueryParam("page") @DefaultValue("0") @Min(0) int page,@QueryParam("pageSize") @DefaultValue("10") @Min(1) @Max(100) int size) { return service.publicas(produtoId,page,size); }
    @GET @Path("/elegibilidade") @RolesAllowed("CLIENTE") public AvaliacaoDTOs.Elegibilidade elegibilidade(@Context SecurityContext c,@PathParam("produtoId") @Positive long id){return service.elegibilidade(c,id);}
    @POST @RolesAllowed("CLIENTE") public AvaliacaoDTOs.Publica criar(@Context SecurityContext c,@PathParam("produtoId") @Positive long id,@NotNull @Valid AvaliacaoDTOs.Criar dto){return service.criar(c,id,dto);}

}
