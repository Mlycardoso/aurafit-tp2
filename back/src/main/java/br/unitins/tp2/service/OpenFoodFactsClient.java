package br.unitins.tp2.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.unitins.tp2.exception.ServicoExternoException;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Consulta de produto na API v2 do Open Food Facts. Substituido nos testes por {@code OpenFoodFactsClientFake}.
 * Sem redirecionamentos, com tempo limite curto e resposta limitada; o e-mail de contato vai so no User-Agent
 * (recomendacao do Open Food Facts) e nunca e registrado em log.
 */
@ApplicationScoped
public class OpenFoodFactsClient {

    private static final Logger LOG = Logger.getLogger(OpenFoodFactsClient.class);
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    /** So os campos usados na importacao. */
    static final String CAMPOS = "code,product_name,product_name_pt,brands,serving_size,serving_quantity,serving_quantity_unit,nutriments,"
            + "allergens_tags,traces_tags,labels_tags,ingredients_text,ingredients_text_pt";
    static final String INDISPONIVEL = "O Open Food Facts não respondeu agora. Tente de novo em alguns minutos ou preencha a tabela manualmente.";

    @ConfigProperty(name = "aurafit.openfoodfacts.url", defaultValue = "https://world.openfoodfacts.org")
    String baseUrl;

    @ConfigProperty(name = "aurafit.openfoodfacts.contato")
    Optional<String> contato;

    @ConfigProperty(name = "aurafit.openfoodfacts.timeout-segundos", defaultValue = "5")
    int timeoutSegundos;

    @Inject ObjectMapper mapper;

    private HttpClient client;
    private String userAgent;

    @PostConstruct
    void iniciar() {
        client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.min(timeoutSegundos, 3)))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        userAgent = "AuraFit-TP/1.0 (projeto academico" + contato.filter(c -> c.matches("[^\\s()<>]+@[^\\s()<>]+"))
                .map(c -> "; " + c).orElse("") + ")";
    }

    /** Produto do Open Food Facts ou vazio quando nao existe. {@code gtin} ja validado (so digitos). */
    public Optional<JsonNode> buscar(String gtin) {
        var request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/v2/product/" + gtin + "?fields=" + CAMPOS))
                .timeout(Duration.ofSeconds(timeoutSegundos))
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .GET().build();
        try {
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream corpo = response.body()) {
                if (response.statusCode() == 404) return Optional.empty();
                if (response.statusCode() != 200) {
                    LOG.warnf("Open Food Facts respondeu HTTP %d", response.statusCode());
                    throw ServicoExternoException.indisponivel(INDISPONIVEL);
                }
                byte[] bytes = corpo.readNBytes(MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) throw ServicoExternoException.indisponivel(INDISPONIVEL);
                JsonNode json = mapper.readTree(bytes);
                if (json.path("status").asInt(0) != 1 || !json.path("product").isObject()) return Optional.empty();
                return Optional.of(json.path("product"));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ServicoExternoException.indisponivel(INDISPONIVEL);
        } catch (IOException e) {
            // Tempo esgotado, conexao recusada ou JSON invalido: sem detalhes tecnicos para o usuario.
            LOG.warnf("Falha ao consultar o Open Food Facts: %s", e.getClass().getSimpleName());
            throw ServicoExternoException.indisponivel(INDISPONIVEL);
        }
    }

    String userAgent() { return userAgent; }
}
