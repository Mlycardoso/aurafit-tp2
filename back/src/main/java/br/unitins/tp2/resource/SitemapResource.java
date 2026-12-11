package br.unitins.tp2.resource;

import java.util.stream.Stream;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import br.unitins.tp2.model.Produto;
import br.unitins.tp2.repository.ProdutoRepository;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("sitemap.xml")
@PermitAll
public class SitemapResource {
    private static final String[] PAGINAS = { "/loja", "/loja/termos", "/loja/privacidade", "/loja/trocas",
            "/loja/faq", "/loja/calculadora", "/loja/comparar", "/loja/contato" };
    @Inject ProdutoRepository produtos;
    @Inject EntityManager em;
    @ConfigProperty(name = "aurafit.public-url") String publicUrl;

    @GET
    @Produces(MediaType.APPLICATION_XML)
    @Transactional
    public Response obter() {
        String base = publicUrl.replaceAll("/+$", "");
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        Stream.of(PAGINAS).forEach(p -> entrada(xml, base + p));
        em.createQuery("select p " + ProdutoRepository.ORIGEM_A_VENDA + " where "
                + ProdutoRepository.CONDICAO_A_VENDA + " order by p.id", Produto.class)
                .getResultList().forEach(p -> entrada(xml, base + "/loja/produto/" + p.getId()));
        xml.append("</urlset>\n");
        return Response.ok(xml.toString(), MediaType.APPLICATION_XML_TYPE)
                .header("Cache-Control", "public, max-age=300").build();
    }

    private static void entrada(StringBuilder xml, String url) {
        xml.append("  <url><loc>").append(escapar(url)).append("</loc></url>\n");
    }

    private static String escapar(String valor) {
        return valor.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
