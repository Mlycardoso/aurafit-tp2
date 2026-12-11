package br.unitins.tp2.service;
import br.unitins.tp2.dto.CepDTO;
import br.unitins.tp2.exception.ServicoExternoException;
import br.unitins.tp2.exception.ValidationException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

/**
 * Consulta de CEP no ViaCEP. Falha, resposta inesperada ou tempo esgotado viram 503 com mensagem pronta
 * ({@link ServicoExternoException}, que tem mapper proprio e nao cai no mapper generico do perfil prod).
 * CEPs confirmados ficam em cache na memoria: um CEP ja confirmado continua salvando com o ViaCEP fora do ar.
 * Cidade e UF vem sempre daqui, nunca do formulario.
 */
@ApplicationScoped
public class CepService {
    public static final String INDISPONIVEL =
            "Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos.";
    static final int MAXIMO_CACHE = 5000;
    private static final Logger LOG = Logger.getLogger(CepService.class);

    @Inject ObjectMapper mapper;
    @ConfigProperty(name = "aurafit.cep.url", defaultValue = "https://viacep.com.br") String url;
    @ConfigProperty(name = "aurafit.cep.timeout-segundos", defaultValue = "5") int timeoutSegundos;
    @ConfigProperty(name = "aurafit.cep.cache-horas", defaultValue = "24") int cacheHoras;
    /** Substituivel nos testes. */
    java.time.Clock relogio = java.time.Clock.systemUTC();
    private final java.util.concurrent.ConcurrentHashMap<String, Confirmado> cache = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile HttpClient client;

    private record Confirmado(CepDTO cep, java.time.Instant expira) {}

    public CepDTO consultar(String cep) {
        if (cep == null || !cep.matches("[0-9]{8}"))
            throw ValidationException.of("cep", "Informe um CEP com 8 digitos.");
        java.time.Instant agora = relogio.instant();
        Confirmado emCache = cache.get(cep);
        if (emCache != null && emCache.expira().isAfter(agora)) return emCache.cep();
        CepDTO confirmado = consultarViaCep(cep);
        guardar(cep, confirmado, agora);
        return confirmado;
    }

    private void guardar(String cep, CepDTO dto, java.time.Instant agora) {
        if (cache.size() >= MAXIMO_CACHE) {
            cache.values().removeIf(c -> !c.expira().isAfter(agora));
            if (cache.size() >= MAXIMO_CACHE) cache.clear();
        }
        cache.put(cep, new Confirmado(dto, agora.plus(java.time.Duration.ofHours(cacheHoras))));
    }

    private CepDTO consultarViaCep(String cep) {
        try {
            var request = HttpRequest.newBuilder(URI.create(url + "/ws/" + cep + "/json/"))
                    .timeout(Duration.ofSeconds(timeoutSegundos)).GET().build();
            var response = client().send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw indisponivel("HTTP " + response.statusCode());
            var json = mapper.readTree(response.body());
            if (json.path("erro").asBoolean(false))
                throw ValidationException.of("cep", "CEP nao encontrado.");
            if (!json.path("ibge").asText().matches("[0-9]{7}") || !json.path("uf").asText().matches("[A-Z]{2}")
                    || json.path("localidade").asText().isBlank())
                throw indisponivel("resposta incompleta");
            return new CepDTO(cep, json.path("logradouro").asText(), json.path("bairro").asText(),
                    json.path("localidade").asText(), json.path("uf").asText(),
                    json.path("estado").asText(json.path("uf").asText()), json.path("ibge").asText());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw indisponivel("interrompida");
        } catch (java.io.IOException e) {
            // Inclui tempo esgotado (HttpTimeoutException), conexao recusada e JSON invalido.
            throw indisponivel(e.getClass().getSimpleName());
        }
    }

    private static ServicoExternoException indisponivel(String motivo) {
        LOG.warnf("Consulta de CEP indisponivel: %s", motivo);
        return ServicoExternoException.indisponivel(INDISPONIVEL);
    }

    private HttpClient client() {
        if (client == null) {
            client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(Math.min(timeoutSegundos, 3)))
                    .followRedirects(HttpClient.Redirect.NEVER).build();
        }
        return client;
    }
}
