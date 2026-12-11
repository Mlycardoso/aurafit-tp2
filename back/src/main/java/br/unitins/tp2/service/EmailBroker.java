package br.unitins.tp2.service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.Metadata;

import br.unitins.tp2.model.EmailOutbox;
import io.smallrye.reactive.messaging.rabbitmq.OutgoingRabbitMQMetadata;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Envia um evento do outbox ao exchange {@code aurafit.emails} e espera a confirmacao do broker.
 *
 * <p>O envio roda numa thread propria, sem contexto do Vert.x: o job agendado roda num contexto do Vert.x
 * e o conector do RabbitMQ agenda a publicacao nesse mesmo contexto. Se a thread do job enviasse e ficasse
 * esperando a confirmacao, a publicacao so aconteceria depois do tempo limite (visto na VPS: mensagens
 * chegando a fila, mas sempre com TimeoutException e reenvio).
 */
@ApplicationScoped
public class EmailBroker {
    private final ExecutorService envio = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "aurafit-email-broker");
        thread.setDaemon(true);
        return thread;
    });

    @Inject @Channel("emails")
    Emitter<String> emitter;

    @ConfigProperty(name = "aurafit.emails.confirmacao-segundos", defaultValue = "10")
    int confirmacaoSegundos;

    /** Retorna so depois do ack do broker; nack, erro ou tempo esgotado viram excecao. */
    public void publicar(EmailOutbox evento) throws Exception {
        CompletableFuture<Void> confirmacao = new CompletableFuture<>();
        var metadata = OutgoingRabbitMQMetadata.builder()
                .withMessageId(evento.eventoId.toString())
                .withType(evento.tipo.name())
                .withContentType("application/json")
                .withDeliveryMode(2) // persistente: sobrevive a um restart do broker
                .build();
        var mensagem = Message.of(evento.payload, Metadata.of(metadata),
                () -> { confirmacao.complete(null); return CompletableFuture.completedFuture(null); },
                erro -> { confirmacao.completeExceptionally(erro); return CompletableFuture.completedFuture(null); });
        envio.execute(() -> {
            try {
                emitter.send(mensagem);
            } catch (RuntimeException e) {
                confirmacao.completeExceptionally(e);
            }
        });
        confirmacao.get(confirmacaoSegundos, TimeUnit.SECONDS);
    }

    @PreDestroy
    void encerrar() {
        envio.shutdownNow();
    }
}
