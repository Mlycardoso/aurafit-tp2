package br.unitins.tp2.resource;

import br.unitins.tp2.dto.AvaliacaoDTOs;
import br.unitins.tp2.dto.PageResponse;
import br.unitins.tp2.model.StatusAvaliacao;
import br.unitins.tp2.service.AvaliacaoService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.ws.rs.*;

@Path("/admin/avaliacoes") @Produces("application/json") @RolesAllowed("ADMIN")
public class AdminAvaliacaoResource {
    @Inject AvaliacaoService service;
    @GET public PageResponse<AvaliacaoDTOs.Admin> listar(@QueryParam("status") StatusAvaliacao status,
            @QueryParam("page") @DefaultValue("0") @Min(0) int page,
            @QueryParam("pageSize") @DefaultValue("20") @Min(1) @Max(100) int size) { return service.admin(status,page,size); }
    @PATCH @Path("/{id}/aprovar") public AvaliacaoDTOs.Admin aprovar(@PathParam("id") long id){return service.moderar(id,StatusAvaliacao.APROVADA);}
    @PATCH @Path("/{id}/ocultar") public AvaliacaoDTOs.Admin ocultar(@PathParam("id") long id){return service.moderar(id,StatusAvaliacao.OCULTA);}
}
