package br.unitins.tp2.resource;

import br.unitins.tp2.dto.DashboardDTOs;
import br.unitins.tp2.service.DashboardService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("admin/dashboard")
@RolesAllowed("ADMIN")
@Produces(MediaType.APPLICATION_JSON)
public class DashboardResource {
    @Inject DashboardService service;

    @GET
    public DashboardDTOs.Indicadores obter() { return service.obter(); }
}
