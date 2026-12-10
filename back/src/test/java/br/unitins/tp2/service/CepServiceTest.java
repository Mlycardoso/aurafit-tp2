package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import br.unitins.tp2.exception.ServicoExternoException;
import br.unitins.tp2.exception.ValidationException;

/** CepService real contra um servidor HTTP local (sem rede externa; respostas ficticias). */
class CepServiceTest {
    private HttpServer servidor;
    private CepService service;

    @BeforeEach
    void preparar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/ws/", troca -> {
            String cep = troca.getRequestURI().getPath().split("/")[2];
            String corpo;
            int status = 200;
            switch (cep) {
                case "01001000" -> corpo = "{\"logradouro\":\"Praca da Se\",\"bairro\":\"Se\",\"localidade\":\"Sao Paulo\",\"uf\":\"SP\",\"estado\":\"Sao Paulo\",\"ibge\":\"3550308\"}";
                case "00000001" -> corpo = "{\"erro\":\"true\"}";
                case "00000002" -> { status = 500; corpo = "erro"; }
                case "00000003" -> corpo = "{\"localidade\":\"\"}";
                case "00000004" -> {
                    try { Thread.sleep(2500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    corpo = "{}";
                }
                default -> corpo = "nao e json";
            }
            byte[] bytes = corpo.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(status, bytes.length);
            troca.getResponseBody().write(bytes);
            troca.close();
        });
        servidor.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        servidor.start();
        service = novo("http://127.0.0.1:" + servidor.getAddress().getPort(), 1);
    }

    @AfterEach
    void encerrar() { try { servidor.stop(0); } catch (RuntimeException jaParado) { /* o teste do cache para antes */ } }

    private static CepService novo(String url, int timeout) {
        CepService s = new CepService();
        s.mapper = new ObjectMapper();
        s.url = url;
        s.timeoutSegundos = timeout;
        s.cacheHoras = 24;
        return s;
    }

    @Test
    void consultaComSucessoECepInexistente() {
        assertEquals("3550308", service.consultar("01001000").codigoIbge());
        var erro = assertThrows(ValidationException.class, () -> service.consultar("00000001"));
        assertEquals("cep", erro.getFieldErrors().getFirst().field);
    }

    @Test
    void falhaRespostaIncompletaEJsonInvalidoViram503ComMensagemEmPortugues() {
        for (String cep : new String[] { "00000002", "00000003", "00000005" }) {
            var erro = assertThrows(ServicoExternoException.class, () -> service.consultar(cep), cep);
            assertEquals(503, erro.getStatus());
            assertEquals("Não foi possível confirmar o CEP agora. Seus dados foram mantidos; tente salvar novamente em alguns minutos.", erro.getMessage());
        }
    }

    @Test
    void tempoEsgotadoVira503SemEsperarARespostaInteira() {
        long inicio = System.nanoTime();
        var erro = assertThrows(ServicoExternoException.class, () -> service.consultar("00000004"));
        assertEquals(503, erro.getStatus());
        assertTrue((System.nanoTime() - inicio) / 1_000_000 < 2300, "deveria desistir no tempo limite de 1 s");
    }

    @Test
    void cepJaConfirmadoContinuaValendoComOViaCepForaDoArAteExpirarOCache() {
        java.time.Instant agora = java.time.Instant.parse("2026-12-10T12:00:00Z");
        service.relogio = java.time.Clock.fixed(agora, java.time.ZoneOffset.UTC);
        assertEquals("3550308", service.consultar("01001000").codigoIbge());
        servidor.stop(0);
        assertEquals("3550308", service.consultar("01001000").codigoIbge(), "do cache, sem chamar o ViaCEP");
        // Falha nao entra no cache; CEP nunca confirmado responde 503.
        assertThrows(ServicoExternoException.class, () -> service.consultar("01310100"));
        service.relogio = java.time.Clock.fixed(agora.plus(java.time.Duration.ofHours(25)), java.time.ZoneOffset.UTC);
        assertEquals(503, assertThrows(ServicoExternoException.class, () -> service.consultar("01001000")).getStatus());
    }

    @Test
    void servicoForaDoArVira503() {
        // Porta fechada: conexao recusada.
        CepService semServidor = novo("http://127.0.0.1:1", 1);
        assertEquals(503, assertThrows(ServicoExternoException.class, () -> semServidor.consultar("01001000")).getStatus());
    }
}
