package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.unitins.tp2.dto.EmailEventos;
import br.unitins.tp2.model.EmailOutbox;
import br.unitins.tp2.model.TipoEmail;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.reactive.messaging.memory.InMemoryConnector;
import io.smallrye.reactive.messaging.memory.InMemorySink;
import io.smallrye.reactive.messaging.rabbitmq.OutgoingRabbitMQMetadata;
import jakarta.enterprise.inject.Any;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

@QuarkusTest
class EmailOutboxPublicadorTest {
    @Inject EmailOutboxPublicador publicador;
    @Inject EmailOutboxService outbox;
    @Inject EntityManager em;
    @Inject @Any InMemoryConnector connector;
    @Inject com.fasterxml.jackson.databind.ObjectMapper mapper;

    private InMemorySink<String> fila;

    @BeforeEach
    void limparFila() {
        // Eventos que outros testes gravaram de verdade (cadastro pela API) nao atrapalham: so os daqui sao conferidos.
        publicador.publicarPendentes();
        fila = connector.sink("emails");
        fila.clear();
    }

    @AfterEach
    void apagarEventos() {
        QuarkusTransaction.requiringNew().run(() -> em.createQuery("delete from EmailOutbox where destinatario like '%@outbox.test'").executeUpdate());
    }

    @Test
    void publicaComConfirmacaoMarcaEnviadoENaoRepublica() throws Exception {
        UUID evento = registrar("publica@outbox.test");
        assertTrue(publicador.publicarPendentes() >= 1);
        Message<String> mensagem = mensagemDo(evento);
        // O payload volta do jsonb normalizado pelo PostgreSQL (espacos e ordem das chaves): compara campos.
        var json = mapper.readTree(mensagem.getPayload());
        assertEquals(1, json.get("versao").asInt());
        assertEquals(evento.toString(), json.get("eventoId").asText());
        assertEquals("BOAS_VINDAS", json.get("tipo").asText());
        assertEquals("publica@outbox.test", json.get("destinatario").get("email").asText());
        assertEquals("http://localhost/loja", json.get("dados").get("urlLoja").asText());
        var meta = mensagem.getMetadata(OutgoingRabbitMQMetadata.class).orElseThrow();
        assertEquals("BOAS_VINDAS", meta.getType());
        assertEquals(Integer.valueOf(2), meta.getDeliveryMode());
        EmailOutbox linha = linha(evento);
        assertNotNull(linha.enviadoEm);
        assertEquals(0, linha.tentativas);

        int antes = fila.received().size();
        assertEquals(0, publicador.publicarPendentes());
        assertEquals(antes, fila.received().size(), "evento ja confirmado nao e publicado de novo");
    }

    @Test
    void falhaDoBrokerGuardaOEventoParaDepoisEParaOLote() {
        UUID primeiro = registrar("falha1@outbox.test");
        UUID segundo = registrar("falha2@outbox.test");
        QuarkusMock.installMockForType(new EmailBroker() {
            @Override public void publicar(EmailOutbox evento) {
                throw new IllegalStateException("broker fora do ar");
            }
        }, EmailBroker.class);
        assertEquals(0, publicador.publicarPendentes());
        EmailOutbox falhou = linha(primeiro);
        assertNull(falhou.enviadoEm);
        assertEquals(1, falhou.tentativas);
        assertTrue(falhou.proximaTentativa.isAfter(OffsetDateTime.now()), "nova tentativa so depois da espera");
        assertEquals("IllegalStateException: broker fora do ar", falhou.ultimoErro);
        assertEquals(0, linha(segundo).tentativas, "o lote para na primeira falha");
    }

    @Test
    void esperaCresceAteQuinzeMinutos() {
        assertEquals(Duration.ofSeconds(5), EmailOutboxPublicador.espera(1));
        assertEquals(Duration.ofSeconds(10), EmailOutboxPublicador.espera(2));
        assertEquals(Duration.ofSeconds(40), EmailOutboxPublicador.espera(4));
        assertEquals(Duration.ofMinutes(15), EmailOutboxPublicador.espera(30));
    }

    @Test
    void limpezaApagaSoEnviadosAntigos() {
        UUID antigo = registrar("antigo@outbox.test");
        UUID recente = registrar("recente@outbox.test");
        UUID pendente = registrar("pendente@outbox.test");
        QuarkusTransaction.requiringNew().run(() -> {
            em.createQuery("update EmailOutbox set enviadoEm = :d where eventoId = :e")
                    .setParameter("d", OffsetDateTime.now().minusDays(8)).setParameter("e", antigo).executeUpdate();
            em.createQuery("update EmailOutbox set enviadoEm = :d where eventoId = :e")
                    .setParameter("d", OffsetDateTime.now().minusDays(1)).setParameter("e", recente).executeUpdate();
        });
        assertTrue(publicador.limparEnviados() >= 1);
        assertNull(buscar(antigo));
        assertNotNull(buscar(recente));
        assertNotNull(buscar(pendente));
    }

    @Test
    void descartaEventoAnonimizadoSemPublicarOuMarcarComoEnviado() {
        UUID evento=registrar("descartado@outbox.test");
        QuarkusTransaction.requiringNew().run(() -> {
            EmailOutbox e=em.createQuery("from EmailOutbox where eventoId=:id",EmailOutbox.class).setParameter("id",evento).getSingleResult();
            e.destinatario="anonimizado-1@aurafit.invalid"; e.payload="{}"; e.descartadoEm=OffsetDateTime.now();
        });
        int antes=fila.received().size();
        publicador.publicarPendentes();
        assertEquals(antes,fila.received().size());
        EmailOutbox descartado=linha(evento); assertNotNull(descartado.descartadoEm); assertNull(descartado.enviadoEm);
    }

    private UUID registrar(String email) {
        return QuarkusTransaction.requiringNew().call(() -> outbox.registrar(TipoEmail.BOAS_VINDAS, email, "Cliente Outbox",
                new EmailEventos.BoasVindas("http://localhost/loja")));
    }

    private Message<String> mensagemDo(UUID evento) {
        List<? extends Message<String>> recebidas = fila.received();
        return recebidas.stream()
                .filter(m -> m.getMetadata(OutgoingRabbitMQMetadata.class).map(x -> evento.toString().equals(x.getMessageId())).orElse(false))
                .findFirst().orElseThrow(() -> new AssertionError("evento nao publicado: " + evento));
    }

    private EmailOutbox linha(UUID evento) {
        EmailOutbox linha = buscar(evento);
        assertNotNull(linha);
        return linha;
    }

    private EmailOutbox buscar(UUID evento) {
        return QuarkusTransaction.requiringNew().call(() -> em.createQuery("from EmailOutbox where eventoId = :e", EmailOutbox.class)
                .setParameter("e", evento).getResultStream().findFirst().orElse(null));
    }
}
