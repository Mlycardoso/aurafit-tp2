package br.unitins.aurafit.notificacoes;

import java.time.temporal.ChronoUnit;

import org.eclipse.microprofile.faulttolerance.Retry;

import io.smallrye.faulttolerance.api.ExponentialBackoff;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Envio com novas tentativas: 2 s, 4 s, 8 s, 16 s (com variacao de ate 0,5 s). Se o SMTP continuar fora,
 * a excecao sobe, a mensagem recebe nack e o RabbitMQ a move para a DLQ (aurafit.emails.dlq).
 * Valores ajustaveis por configuracao (veja application.properties).
 */
@ApplicationScoped
public class EnvioEmail {

    @Inject
    Carteiro carteiro;

    @Retry(maxRetries = 4, delay = 2, delayUnit = ChronoUnit.SECONDS, jitter = 500, maxDuration = 2,
            durationUnit = ChronoUnit.MINUTES, abortOn = EventoInvalido.class)
    @ExponentialBackoff(factor = 2, maxDelay = 30, maxDelayUnit = ChronoUnit.SECONDS)
    public void enviar(EmailPronto email) {
        carteiro.entregar(email);
    }
}
