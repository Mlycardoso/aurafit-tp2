package br.unitins.tp2.exception;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** problem+json com a mensagem da excecao (sempre texto fixo do codigo, nunca da fonte externa). */
@Provider
@ApplicationScoped
public class ServicoExternoExceptionMapper implements ExceptionMapper<ServicoExternoException> {
    @ConfigProperty(name = "problem.base-url") String baseUrl;
    @Context UriInfo uri;

    @Override
    public Response toResponse(ServicoExternoException e) {
        Response r = SecurityProblemResponse.create(e.getStatus(), e.getTitulo(), e.getMessage(), baseUrl, uri);
        if (e.getStatus() == 429) return Response.fromResponse(r).header("Retry-After", "60").build();
        return r;
    }
}
