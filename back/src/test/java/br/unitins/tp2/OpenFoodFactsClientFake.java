package br.unitins.tp2;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.unitins.tp2.exception.ServicoExternoException;
import br.unitins.tp2.service.OpenFoodFactsClient;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

/** Substitui o Open Food Facts nos testes: produtos ficticios por GTIN e contagem de chamadas reais. */
@Alternative @Priority(1) @ApplicationScoped
public class OpenFoodFactsClientFake extends OpenFoodFactsClient {
    /** GTIN que simula o servico fora do ar. */
    public static final String FORA_DO_AR = "2000000000015";

    private static final ObjectMapper JSON = new ObjectMapper();
    private final Map<String, JsonNode> produtos = new ConcurrentHashMap<>();
    public final AtomicInteger chamadas = new AtomicInteger();

    public void cadastrar(String gtin, String json) {
        try { produtos.put(gtin, JSON.readTree(json)); } catch (Exception e) { throw new IllegalArgumentException(e); }
    }

    @Override
    public Optional<JsonNode> buscar(String gtin) {
        chamadas.incrementAndGet();
        if (FORA_DO_AR.equals(gtin)) throw ServicoExternoException.indisponivel("O Open Food Facts não respondeu agora. Tente de novo em alguns minutos ou preencha a tabela manualmente.");
        return Optional.ofNullable(produtos.get(gtin));
    }
}
