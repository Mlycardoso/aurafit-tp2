package br.unitins.tp2.resource;

import br.unitins.tp2.dto.ContatoDTO;
import br.unitins.tp2.service.ContatoService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/** Formulario de contato da loja. Publico; o Nginx limita as tentativas por IP. */
@Path("contato")
@PermitAll
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ContatoResource {
    @Inject ContatoService service;

    @POST
    public Response enviar(@NotNull(message = "Envie os dados do formulário.") @Valid ContatoDTO dto) {
        service.enviar(dto);
        return Response.accepted().build();
    }
}
