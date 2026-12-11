package br.unitins.aurafit.notificacoes;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;

import io.quarkus.logging.Log;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Consome a fila aurafit.emails (declarada pelo RabbitMQ em deploy/rabbitmq/definitions.json).
 * Sucesso ou duplicata = ack. Evento invalido ou SMTP fora depois das novas tentativas = nack, e a
 * estrategia "reject" manda a mensagem para a DLQ (aurafit.emails.dlq), de onde pode ser reprocessada.
 *
 * O processamento roda numa thread propria, fora do contexto do Vert.x: com @Blocking, o Mailer
 * bloqueante esperava uma operacao que precisava do mesmo contexto e travava (mesmo problema do
 * EmailBroker da API). Uma thread so = um e-mail por vez, na ordem da fila.
 */
@ApplicationScoped
public class EmailConsumidor {

    private final ExecutorService envio = Executors.newSingleThreadExecutor(tarefa -> {
        Thread thread = new Thread(tarefa, "aurafit-email-envio");
        thread.setDaemon(true);
        return thread;
    });

    @Inject
    ProcessadorEmails processador;

    @Incoming("emails")
    public CompletionStage<Void> consumir(Message<?> mensagem) {
        return CompletableFuture.supplyAsync(() -> processar(mensagem.getPayload()), envio)
                .thenCompose(erro -> erro == null ? mensagem.ack() : mensagem.nack(erro));
    }

    /** Devolve null se deu certo (ou era duplicata) ou o erro que manda a mensagem para a DLQ. */
    private Throwable processar(Object payload) {
        try {
            processador.processar(texto(payload));
            return null;
        } catch (EventoInvalido e) {
            Log.errorf("Mensagem descartada para a DLQ (evento invalido): %s", e.getMessage());
            return e;
        } catch (RuntimeException e) {
            // So os nomes das excecoes: a mensagem do SMTP pode trazer o endereco do destinatario.
            Log.errorf("E-mail nao enviado, mensagem vai para a DLQ: %s", causas(e));
            return e;
        }
    }

    static String causas(Throwable erro) {
        StringBuilder nomes = new StringBuilder();
        for (Throwable atual = erro; atual != null && nomes.length() < 300; atual = atual.getCause()) {
            if (!nomes.isEmpty()) nomes.append(" <- ");
            nomes.append(atual.getClass().getSimpleName());
            if (atual.getCause() == atual) break;
        }
        return nomes.toString();
    }

    @PreDestroy
    void encerrar() {
        envio.shutdown();
    }

    /** O conector entrega application/json como JsonObject; outros tipos chegam como bytes ou texto. */
    static String texto(Object payload) {
        return switch (payload) {
            case String s -> s;
            case byte[] bytes -> new String(bytes, StandardCharsets.UTF_8);
            case JsonObject json -> json.encode();
            case JsonArray json -> json.encode();
            case Buffer buffer -> buffer.toString(StandardCharsets.UTF_8);
            case null -> throw new EventoInvalido("Mensagem sem conteudo");
            default -> throw new EventoInvalido("Formato de mensagem nao suportado");
        };
    }
}
