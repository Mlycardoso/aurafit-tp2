package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.model.FormaPagamento;
import br.unitins.tp2.model.StatusPagamento;

/** API Orders do Mercado Pago simulada por um servidor HTTP local: contrato de envio e leitura dos status. */
class MercadoPagoGatewayTest {
    private HttpServer servidor;
    private MercadoPagoGateway gateway;
    private final List<String> recebidos = new ArrayList<>();
    private volatile int status = 201;
    private volatile String resposta = "{}";

    @BeforeEach
    void subir() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", t -> {
            String corpo = new String(t.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            recebidos.add(t.getRequestMethod() + " " + t.getRequestURI() + " key=" + t.getRequestHeaders().getFirst("X-Idempotency-Key")
                    + " auth=" + t.getRequestHeaders().getFirst("Authorization") + " " + corpo);
            byte[] b = resposta.getBytes(StandardCharsets.UTF_8);
            t.sendResponseHeaders(status, b.length);
            t.getResponseBody().write(b);
            t.close();
        });
        servidor.start();
        gateway = new MercadoPagoGateway();
        gateway.accessToken = "TEST-token-ficticio";
        gateway.url = "http://127.0.0.1:" + servidor.getAddress().getPort();
        gateway.timeoutSegundos = 5;
        gateway.mapper = new ObjectMapper();
    }

    @AfterEach
    void parar() { servidor.stop(0); }

    private GatewayPagamento.NovaCobranca cobranca(FormaPagamento forma, GatewayPagamento.Cartao cartao) {
        var pagador = new GatewayPagamento.Pagador("cliente@example.com", "Ana", "Teste", forma == FormaPagamento.BOLETO ? "52998224725" : null,
                new GatewayPagamento.Endereco("01001000", "Praça da Sé", "10", "Sé", "São Paulo", "SP"));
        return new GatewayPagamento.NovaCobranca(UUID.randomUUID(), "aurafit-1-1", new BigDecimal("114.8"), forma,
                forma == FormaPagamento.BOLETO ? Duration.ofDays(3) : Duration.ofMinutes(30), pagador, cartao);
    }

    @Test
    void pixPendenteComQrEChaveDeIdempotencia() {
        resposta = """
                {"id":"ORD01","status":"action_required","status_detail":"waiting_transfer","transactions":{"payments":[
                 {"id":"PAY01","status":"action_required","payment_method":{"id":"pix","type":"bank_transfer",
                  "qr_code":"00020126pix","qr_code_base64":"iVBOR"},"date_of_expiration":"2026-12-11T12:30:00.000-03:00"}]}}""";
        var c = cobranca(FormaPagamento.PIX, null);
        var r = gateway.criar(c);
        assertEquals(StatusPagamento.PENDENTE, r.status());
        assertEquals("ORD01", r.gatewayOrderId());
        assertEquals("00020126pix", r.pixCopiaECola());
        assertEquals("iVBOR", r.pixQrBase64());
        assertNotNull(r.expiraEm());
        String req = recebidos.get(0);
        assertTrue(req.startsWith("POST /v1/orders key=" + c.chave()));
        assertTrue(req.contains("auth=Bearer TEST-token-ficticio"));
        assertTrue(req.contains("\"total_amount\":\"114.80\""));
        assertTrue(req.contains("\"expiration_time\":\"PT30M\""));
        assertFalse(req.contains("identification"), "CPF so no boleto");
    }

    @Test
    void boletoLevaCpfEEnderecoEDevolveLinkELinha() {
        resposta = """
                {"id":"ORD02","status":"action_required","transactions":{"payments":[{"id":"PAY02","status":"action_required",
                 "payment_method":{"id":"boleto","type":"ticket","ticket_url":"https://www.mercadopago.com.br/boleto","digitable_line":"23790"}}]}}""";
        var r = gateway.criar(cobranca(FormaPagamento.BOLETO, null));
        assertEquals("https://www.mercadopago.com.br/boleto", r.boletoUrl());
        assertEquals("23790", r.boletoLinha());
        assertTrue(recebidos.get(0).contains("\"number\":\"52998224725\"") && recebidos.get(0).contains("\"expiration_time\":\"P3D\""));
    }

    @Test
    void cartaoAprovadoERecusadoComMotivoAmigavel() {
        resposta = """
                {"id":"ORD03","status":"processed","status_detail":"accredited","transactions":{"payments":[{"id":"PAY03","status":"processed"}]}}""";
        var cartao = new GatewayPagamento.Cartao("tok", "master", "3311", 2, null);
        assertEquals(StatusPagamento.APROVADO, gateway.criar(cobranca(FormaPagamento.CARTAO, cartao)).status());
        assertTrue(recebidos.get(0).contains("\"token\":\"tok\"") && recebidos.get(0).contains("\"installments\":2"));

        status = 402;
        resposta = """
                {"id":"ORD04","status":"failed","status_detail":"insufficient_amount","transactions":{"payments":[{"id":"PAY04","status":"failed"}]}}""";
        var r = gateway.criar(cobranca(FormaPagamento.CARTAO, cartao));
        assertEquals(StatusPagamento.RECUSADO, r.status());
        assertEquals("Saldo insuficiente no cartão.", r.motivo());

        status = 400;
        resposta = "{\"errors\":[{\"code\":\"invalid_token\"}]}";
        r = gateway.criar(cobranca(FormaPagamento.CARTAO, cartao));
        assertEquals(StatusPagamento.RECUSADO, r.status());
        assertNull(r.gatewayOrderId());
    }

    @Test
    void erroDoServidorViraExcecaoParaOJobRepetir() {
        status = 503;
        assertThrows(IllegalStateException.class, () -> gateway.criar(cobranca(FormaPagamento.PIX, null)));
        servidor.stop(0);
        assertThrows(IllegalStateException.class, () -> gateway.consultar("ORD01"));
    }

    @Test
    void consultaCancelamentoEIdInvalido() {
        status = 200;
        resposta = "{\"id\":\"ORD05\",\"status\":\"canceled\",\"transactions\":{\"payments\":[{}]}}";
        assertEquals(StatusPagamento.CANCELADO, gateway.cancelar("ORD05", UUID.randomUUID()).status());
        assertTrue(recebidos.get(0).startsWith("POST /v1/orders/ORD05/cancel"));
        status = 409;
        resposta = "{\"id\":\"ORD05\",\"status\":\"processed\",\"transactions\":{\"payments\":[{}]}}";
        // 409 no cancelamento: consulta; aprovada -> conflito (vale a aprovacao).
        servidor.removeContext("/");
        servidor.createContext("/", t -> {
            byte[] b = resposta.getBytes(StandardCharsets.UTF_8);
            t.sendResponseHeaders(t.getRequestURI().getPath().endsWith("/cancel") ? 409 : 200, b.length);
            t.getResponseBody().write(b);
            t.close();
        });
        assertThrows(ConflitoException.class, () -> gateway.cancelar("ORD05", UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> gateway.consultar("../admin"));
    }

    @Test
    void reembolsaOrderComChaveDeIdempotencia() {
        status = 200;
        resposta = "{\"id\":\"ORD06\",\"status\":\"refunded\",\"transactions\":{\"payments\":[{}]}}";
        UUID chave = UUID.randomUUID();
        var resultado = gateway.reembolsar("ORD06", chave);
        assertEquals(StatusPagamento.REEMBOLSADO, resultado.status());
        assertTrue(recebidos.get(0).startsWith("POST /v1/orders/ORD06/refund key=" + chave));
    }
}
