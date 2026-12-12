package br.unitins.tp2.service;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.ExecutionException;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import br.unitins.tp2.model.EmailOutbox;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

/**
 * Publica o outbox de e-mails (V8) no RabbitMQ. Cada linha so e marcada como enviada depois da confirmacao
 * do broker (publisher confirms); falhas ficam para uma nova tentativa com espera crescente. Com o RabbitMQ
 * fora do ar nada se perde: os eventos esperam no banco.
 */
@ApplicationScoped
public class EmailOutboxPublicador {
    private static final Logger LOG = Logger.getLogger(EmailOutboxPublicador.class);
    static final Duration ESPERA_MAXIMA = Duration.ofMinutes(15);

    @Inject EntityManager entityManager;

    @Inject EmailBroker broker;

    @ConfigProperty(name = "aurafit.emails.lote", defaultValue = "20")
    int lote;

    @ConfigProperty(name = "aurafit.emails.manter-enviados-dias", defaultValue = "7")
    int manterEnviadosDias;

    @Scheduled(every = "${aurafit.emails.publicar-a-cada:5s}", delayed = "${aurafit.emails.atraso-inicial:10s}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void publicarAgendado() {
        publicarPendentes();
    }

    @Scheduled(every = "1h", delayed = "1m", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void limparAgendado() {
        limparEnviados();
    }

    /**
     * Publica um lote de pendentes. {@code SKIP LOCKED} deixa duas instancias da API trabalharem sem enviar o
     * mesmo evento. Na primeira falha o lote para: se o broker caiu, as demais tentariam e esperariam a toa.
     *
     * @return quantos eventos foram confirmados pelo broker
     */
    @Transactional
    public int publicarPendentes() {
        @SuppressWarnings("unchecked")
        List<EmailOutbox> pendentes = entityManager.createNativeQuery("""
                select * from email_outbox
                where enviado_em is null and descartado_em is null and proxima_tentativa <= ?1
                order by id
                limit ?2
                for update skip locked""", EmailOutbox.class)
                .setParameter(1, OffsetDateTime.now())
                .setParameter(2, lote)
                .getResultList();
        int enviados = 0;
        for (EmailOutbox evento : pendentes) {
            try {
                broker.publicar(evento);
                evento.enviadoEm = OffsetDateTime.now();
                evento.ultimoErro = null;
                enviados++;
            } catch (Exception e) {
                registrarFalha(evento, e);
                break;
            }
        }
        return enviados;
    }

    private void registrarFalha(EmailOutbox evento, Exception e) {
        if (e instanceof InterruptedException) Thread.currentThread().interrupt();
        Throwable causa = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
        evento.tentativas++;
        evento.proximaTentativa = OffsetDateTime.now().plus(espera(evento.tentativas));
        // Sem payload no log nem no banco: so o tipo do erro e a mensagem curta.
        String motivo = causa.getClass().getSimpleName() + (causa.getMessage() == null ? "" : ": " + causa.getMessage());
        evento.ultimoErro = motivo.length() > 200 ? motivo.substring(0, 200) : motivo;
        LOG.warnf("E-mail %s (%s) nao publicado, tentativa %d: %s", evento.eventoId, evento.tipo, evento.tentativas,
                causa.getClass().getSimpleName());
    }

    /** 5 s, 10 s, 20 s... ate 15 min. */
    static Duration espera(int tentativas) {
        long segundos = 5L << Math.min(Math.max(tentativas - 1, 0), 10);
        Duration espera = Duration.ofSeconds(segundos);
        return espera.compareTo(ESPERA_MAXIMA) > 0 ? ESPERA_MAXIMA : espera;
    }

    /** Apaga eventos ja publicados ha mais de {@code manterEnviadosDias} (eles guardam e-mail e nome). */
    @Transactional
    public int limparEnviados() {
        return entityManager.createQuery("delete from EmailOutbox where enviadoEm < :limite")
                .setParameter("limite", OffsetDateTime.now().minusDays(manterEnviadosDias))
                .executeUpdate();
    }
}
