package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.unitins.tp2.exception.ConflitoException;
import br.unitins.tp2.model.FormaPagamento;
import br.unitins.tp2.model.StatusPagamento;
import br.unitins.tp2.service.GatewayPagamento.Cartao;
import br.unitins.tp2.service.GatewayPagamento.NovaCobranca;

/** Gateway de demonstracao: so cartoes de teste, resultado pelo titular, Pix aprova sozinho, boleto pelo admin. */
class GatewaySimuladoTest {
    private GatewaySimulado gateway;
    private Instant agora = Instant.parse("2026-12-10T15:00:00Z");

    @BeforeEach
    void preparar() {
        gateway = new GatewaySimulado();
        gateway.config = new PagamentoConfig() {
            @Override public Duration pixAprovaSimulado() { return Duration.ofSeconds(10); }
        };
        relogio(agora);
    }

    private void relogio(Instant instante) { gateway.relogio = Clock.fixed(instante, ZoneOffset.UTC); }

    private NovaCobranca cartao(String bandeira, String ultimos4, String titular) {
        return new NovaCobranca(UUID.randomUUID(), "aurafit-1-1", new BigDecimal("114.80"), FormaPagamento.CARTAO, null,
                null, new Cartao("token-de-teste", bandeira, ultimos4, 1, titular));
    }

    private NovaCobranca pix(Duration validade) {
        return new NovaCobranca(UUID.randomUUID(), "aurafit-1-1", new BigDecimal("114.80"), FormaPagamento.PIX, validade, null, null);
    }

    @Test
    void aceitaSoCartoesDeTestePublicados() {
        for (var teste : GatewaySimulado.CARTOES_TESTE)
            assertEquals(StatusPagamento.APROVADO, gateway.criar(cartao(teste.bandeira(), teste.ultimos4(), "APRO")).status(), teste.nome());
        var outro = gateway.criar(cartao("visa", "1234", "APRO"));
        assertEquals(StatusPagamento.RECUSADO, outro.status());
        assertEquals(GatewaySimulado.CARTAO_FORA_DO_TESTE, outro.motivo());
        var bandeiraTrocada = gateway.criar(cartao("master", "5682", "APRO"));
        assertEquals(StatusPagamento.RECUSADO, bandeiraTrocada.status(), "4 ultimos de outro cartao de teste");
    }

    @Test
    void titularDecideOResultado() {
        assertEquals(StatusPagamento.APROVADO, gateway.criar(cartao("master", "3311", "apro silva")).status());
        var recusado = gateway.criar(cartao("master", "3311", "OTHE"));
        assertEquals(StatusPagamento.RECUSADO, recusado.status());
        assertNotNull(recusado.motivo());
        assertEquals("Saldo insuficiente no cartão.", gateway.criar(cartao("visa", "5682", "FUND")).motivo());
        var desconhecido = gateway.criar(cartao("visa", "5682", "Maria"));
        assertEquals(StatusPagamento.RECUSADO, desconhecido.status());
        assertTrue(desconhecido.motivo().contains("APRO"));
        var analise = gateway.criar(cartao("amex", "6885", "CONT"));
        assertEquals(StatusPagamento.PENDENTE, analise.status());
        relogio(agora.plusSeconds(11));
        assertEquals(StatusPagamento.APROVADO, gateway.consultar(analise.gatewayOrderId()).status());
    }

    @Test
    void mesmaChaveNaoDuplicaCobranca() {
        var cobranca = pix(Duration.ofMinutes(30));
        assertEquals(gateway.criar(cobranca).gatewayOrderId(), gateway.criar(cobranca).gatewayOrderId());
    }

    @Test
    void pixPendenteAprovaSozinhoEExpira() {
        var criado = gateway.criar(pix(Duration.ofMinutes(30)));
        assertEquals(StatusPagamento.PENDENTE, criado.status());
        assertTrue(criado.pixCopiaECola().contains("NAO-PAGAVEL"), "codigo Pix de demonstracao nao e pagavel");
        assertEquals(agora.plus(Duration.ofMinutes(30)), criado.expiraEm().toInstant());
        relogio(agora.plusSeconds(5));
        assertEquals(StatusPagamento.PENDENTE, gateway.consultar(criado.gatewayOrderId()).status());
        relogio(agora.plusSeconds(10));
        assertEquals(StatusPagamento.APROVADO, gateway.consultar(criado.gatewayOrderId()).status());

        var cancelado = gateway.criar(pix(Duration.ofMinutes(30)));
        assertEquals(StatusPagamento.CANCELADO, gateway.cancelar(cancelado.gatewayOrderId(), UUID.randomUUID()).status());
        assertEquals(StatusPagamento.CANCELADO, gateway.consultar(cancelado.gatewayOrderId()).status());
    }

    @Test
    void boletoSoAprovaPeloAdminEReembolsa() {
        var boleto = gateway.criar(new NovaCobranca(UUID.randomUUID(), "aurafit-2-3", new BigDecimal("50.00"),
                FormaPagamento.BOLETO, Duration.ofDays(3), null, null));
        assertEquals(StatusPagamento.PENDENTE, boleto.status());
        assertNull(boleto.boletoUrl(), "sem link de boleto real");
        relogio(agora.plus(Duration.ofDays(1)));
        assertEquals(StatusPagamento.PENDENTE, gateway.consultar(boleto.gatewayOrderId()).status());
        assertThrows(ConflitoException.class, () -> gateway.reembolsar(boleto.gatewayOrderId(), UUID.randomUUID()));
        assertEquals(StatusPagamento.APROVADO, gateway.aprovarBoleto(boleto.gatewayOrderId()).status());
        assertThrows(ConflitoException.class, () -> gateway.cancelar(boleto.gatewayOrderId(), UUID.randomUUID()));
        assertEquals(StatusPagamento.REEMBOLSADO, gateway.reembolsar(boleto.gatewayOrderId(), UUID.randomUUID()).status());

        var vencido = gateway.criar(new NovaCobranca(UUID.randomUUID(), "aurafit-2-4", new BigDecimal("50.00"),
                FormaPagamento.BOLETO, Duration.ofDays(3), null, null));
        relogio(agora.plus(Duration.ofDays(5)));
        assertEquals(StatusPagamento.EXPIRADO, gateway.consultar(vencido.gatewayOrderId()).status());
    }

    @Test
    void toStringNaoExpoeDadosDoPagador() {
        var pagador = new GatewayPagamento.Pagador("cliente@example.com", "Ana", "Souza", "12345678909", null);
        assertFalse(pagador.toString().contains("12345678909"));
        assertFalse(pagador.toString().contains("example.com"));
        assertFalse(new Cartao("tok_123456", "visa", "5682", 2, "APRO").toString().contains("tok_"));
    }
}
