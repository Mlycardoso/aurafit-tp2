package br.unitins.tp2.resource;

import br.unitins.tp2.dto.ImportacaoOpenFoodFactsDTO;
import br.unitins.tp2.service.ImportacaoOpenFoodFactsService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Pre-visualizacao da importacao do Open Food Facts (somente ADMIN). Nao grava nada: o admin revisa e salva
 * pelo PUT/POST de /produtos. 400 GTIN invalido, 404 nao encontrado, 429 limite local, 503 indisponivel.
 */
@Path("nutricao/importar")
@RolesAllowed("ADMIN")
@Produces(MediaType.APPLICATION_JSON)
public class ImportacaoNutricionalResource {

    @Inject ImportacaoOpenFoodFactsService service;

    @GET
    @Path("/{gtin}")
    public ImportacaoOpenFoodFactsDTO preVisualizar(@PathParam("gtin") String gtin) {
        return service.preVisualizar(gtin);
    }
}
