package br.unitins.aurafit.notificacoes;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.quarkus.mailer.Mail;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.reactive.messaging.memory.InMemoryConnector;
import io.smallrye.reactive.messaging.memory.InMemorySource;
import jakarta.enterprise.inject.Any;
import jakarta.inject.Inject;

@QuarkusTest
class EmailConsumidorTest {

    @Inject
    @Any
    InMemoryConnector conector;

    @Inject
    MockMailbox caixa;

    @Inject
    DataSource dataSource;

    @BeforeEach
    void limpar() throws Exception {
        caixa.clear();
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.executeUpdate("delete from email_enviado");
        }
    }

    /** Publica na fila em memoria e devolve um future com true (ack) ou false (nack). */
    private CompletableFuture<Boolean> publicar(String json) {
        CompletableFuture<Boolean> resultado = new CompletableFuture<>();
        InMemorySource<Message<String>> fila = conector.source("emails");
        fila.send(Message.of(json,
                () -> { resultado.complete(true); return CompletableFuture.completedFuture(null); },
                erro -> { resultado.complete(false); return CompletableFuture.completedFuture(null); }));
        return resultado;
    }

    private boolean esperar(CompletableFuture<Boolean> resultado) throws Exception {
        return resultado.get(20, java.util.concurrent.TimeUnit.SECONDS);
    }

    private int registros(UUID id) throws Exception {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("select count(*) from email_enviado where evento_id = '" + id + "'")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Test
    void boasVindasEnviaHtmlETextoEConfirmaAMensagem() throws Exception {
        UUID id = UUID.randomUUID();
        assertTrue(esperar(publicar(Exemplos.envelope(id, "BOAS_VINDAS", "marina.teste@example.com",
                "Marina Teste", Exemplos.dados(TipoEmail.BOAS_VINDAS)))));

        List<Mail> mails = caixa.getMailsSentTo("marina.teste@example.com");
        assertEquals(1, mails.size());
        Mail mail = mails.get(0);
        assertEquals("Boas-vindas à AuraFit", mail.getSubject());
        assertTrue(mail.getHtml().contains("Boas-vindas, Marina!"));
        assertTrue(mail.getHtml().contains("href=\"http://localhost:4200\""));
        assertTrue(mail.getText().contains("Explorar a vitrine: http://localhost:4200"));
        assertEquals(1, registros(id));
    }

    @Test
    void mesmoEventoDuasVezesEnviaUmUnicoEmail() throws Exception {
        UUID id = UUID.randomUUID();
        String json = Exemplos.envelope(id, "PEDIDO_CONFIRMADO", "cliente.teste@example.com", "Cliente Teste",
                Exemplos.dados(TipoEmail.PEDIDO_CONFIRMADO));
        assertTrue(esperar(publicar(json)));
        assertTrue(esperar(publicar(json)), "duplicata tambem recebe ack (sai da fila)");

        List<Mail> mails = caixa.getMailsSentTo("cliente.teste@example.com");
        assertEquals(1, mails.size());
        assertEquals("Recebemos seu pedido #1042", mails.get(0).getSubject());
        assertTrue(mails.get(0).getText().contains("Total: R$ 204,70"), mails.get(0).getText());
        assertTrue(mails.get(0).getText().contains("Frete (Rápida): R$ 24,90"));
        assertEquals(1, registros(id));
    }

    @Test
    void todosOsTiposTemTemplateHtmlETexto() throws Exception {
        for (TipoEmail tipo : TipoEmail.values()) {
            String email = tipo.name().toLowerCase().replace('_', '.') + "@example.com";
            assertTrue(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), tipo.name(), email, "Ana Teste",
                    Exemplos.dados(tipo)))), "ack de " + tipo);
            List<Mail> mails = caixa.getMailsSentTo(email);
            assertEquals(1, mails.size(), tipo.name());
            Mail mail = mails.get(0);
            assertFalse(mail.getSubject().isBlank());
            assertTrue(mail.getHtml().startsWith("<!doctype html>"), tipo.name());
            assertFalse(mail.getHtml().contains("NOT_FOUND"), tipo.name());
            assertFalse(mail.getText().isBlank(), tipo.name());
            assertFalse(mail.getText().contains("<"), "texto puro sem HTML em " + tipo + ": " + mail.getText());
        }
        Mail recuperar = caixa.getMailsSentTo("recuperar.senha@example.com").get(0);
        assertTrue(recuperar.getText().contains("/redefinir-senha#token=tokenficticio123"));
        assertTrue(recuperar.getText().contains("10/12/2026 às 10:30"), "horario de Brasilia");
        Mail pix = caixa.getMailsSentTo("pedido.aguardando.pagamento@example.com").get(0);
        assertTrue(pix.getHtml().contains("00020126PIXFICTICIO"));
        assertFalse(pix.getHtml().contains("Abrir boleto"));
        assertEquals("Pedido #1042 expirado", caixa.getMailsSentTo("pedido.cancelado@example.com").get(0).getSubject());
    }

    @Test
    void descontoDoCupomApareceNoResumoSoQuandoExiste() throws Exception {
        String comCupom = Exemplos.pedido(",\"forma\":\"PIX\"")
                .replace("\"total\":204.70", "\"total\":186.72,\"desconto\":17.98,\"cupom\":\"TESTE10\"");
        assertTrue(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), "PAGAMENTO_APROVADO", "com.cupom@example.com",
                "Teste", comCupom))));
        Mail mail = caixa.getMailsSentTo("com.cupom@example.com").get(0);
        assertTrue(mail.getText().contains("Desconto (cupom TESTE10): -R$ 17,98"), mail.getText());
        assertTrue(mail.getText().contains("Total: R$ 186,72"));
        assertTrue(mail.getHtml().contains("Desconto (cupom TESTE10)"));

        assertTrue(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), "PAGAMENTO_APROVADO", "sem.cupom@example.com",
                "Teste", Exemplos.dados(TipoEmail.PAGAMENTO_APROVADO)))));
        assertFalse(caixa.getMailsSentTo("sem.cupom@example.com").get(0).getText().contains("Desconto"));

        String negativo = comCupom.replace("\"desconto\":17.98", "\"desconto\":-1");
        assertFalse(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), "PAGAMENTO_APROVADO", "negativo@example.com",
                "Teste", negativo))));
        assertTrue(caixa.getMailsSentTo("negativo@example.com").isEmpty());
    }

    @Test
    void nomeComHtmlEhEscapado() throws Exception {
        assertTrue(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), "BOAS_VINDAS", "xss.teste@example.com",
                "<script>alert(1)</script>", Exemplos.dados(TipoEmail.BOAS_VINDAS)))));
        String html = caixa.getMailsSentTo("xss.teste@example.com").get(0).getHtml();
        assertFalse(html.contains("<script>"));
        assertTrue(html.contains("&lt;script&gt;"));
    }

    @Test
    void eventoInvalidoVaiParaADlqSemEnviar() throws Exception {
        assertFalse(esperar(publicar("{nao e json")));
        assertFalse(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), "BOAS_VINDAS", "versao@example.com", "Teste",
                Exemplos.dados(TipoEmail.BOAS_VINDAS)).replace("\"versao\":1", "\"versao\":2"))));
        assertFalse(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), "TIPO_NOVO", "tipo@example.com", "Teste", "{}"))));
        assertFalse(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), "PEDIDO_CONFIRMADO", "semitens@example.com",
                "Teste", "{\"pedido\":null}"))));
        assertFalse(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), "BOAS_VINDAS", "a@b.com\\r\\nBcc: x@y.com",
                "Teste", Exemplos.dados(TipoEmail.BOAS_VINDAS)))), "cabecalho injetado no endereco");
        assertEquals(0, caixa.getTotalMessagesSent());
    }

    @Test
    void linkForaDaLojaEhRecusado() throws Exception {
        String dados = "{\"link\":\"https://site-falso.example/redefinir#token=x\",\"expiraEm\":\"2026-12-10T13:30:00Z\"}";
        assertFalse(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), "RECUPERAR_SENHA", "phishing@example.com",
                "Teste", dados))));
        String prefixoParecido = "{\"urlLoja\":\"http://localhost:4200.site-falso.example\"}";
        assertFalse(esperar(publicar(Exemplos.envelope(UUID.randomUUID(), "BOAS_VINDAS", "phishing@example.com",
                "Teste", prefixoParecido))));
        assertEquals(0, caixa.getTotalMessagesSent());
    }

    @Test
    void smtpForaTentaDeNovoEDepoisVaiParaADlqSemMarcarComoEnviado() throws Exception {
        AtomicInteger tentativas = new AtomicInteger();
        QuarkusMock.installMockForType(new Carteiro() {
            @Override
            public void entregar(EmailPronto email) {
                tentativas.incrementAndGet();
                throw new IllegalStateException("SMTP fora (simulado)");
            }
        }, Carteiro.class);

        UUID id = UUID.randomUUID();
        String json = Exemplos.envelope(id, "PEDIDO_ENVIADO", "smtp.fora@example.com", "Teste",
                Exemplos.dados(TipoEmail.PEDIDO_ENVIADO));
        assertFalse(esperar(publicar(json)), "nack depois das tentativas");
        assertEquals(3, tentativas.get(), "1 tentativa + 2 novas (configuracao de teste)");
        assertEquals(0, registros(id), "nao marcado: o reprocessamento da DLQ envia de novo");
    }
}
