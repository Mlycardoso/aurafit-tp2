package br.unitins.tp2.exception;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/** 409 em problem+json; mapper proprio para nao cair no mapper generico do perfil prod. */
@Provider
@ApplicationScoped
public class ConflitoExceptionMapper implements ExceptionMapper<ConflitoException> {
    @ConfigProperty(name = "problem.base-url") String baseUrl;
    @Context UriInfo uri;

    @Override
    public Response toResponse(ConflitoException e) {
        return SecurityProblemResponse.create(409, "Conflito", e.getMessage(), baseUrl, uri);
    }
}
