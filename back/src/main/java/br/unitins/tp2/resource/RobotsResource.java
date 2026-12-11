package br.unitins.tp2.resource;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("robots.txt")
@PermitAll
public class RobotsResource {
    @ConfigProperty(name = "aurafit.public-url") String publicUrl;

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public Response obter() {
        String corpo = "User-agent: *\nAllow: /loja\nDisallow: /admin\nDisallow: /api/\nDisallow: /login\n"
                + "Disallow: /registro\nDisallow: /loja/carrinho\nDisallow: /loja/checkout\n"
                + "Disallow: /loja/conta\nDisallow: /loja/meus-pedidos\nSitemap: "
                + publicUrl.replaceAll("/+$", "") + "/sitemap.xml\n";
        return Response.ok(corpo, MediaType.TEXT_PLAIN_TYPE).header("Cache-Control", "public, max-age=300").build();
    }
}
