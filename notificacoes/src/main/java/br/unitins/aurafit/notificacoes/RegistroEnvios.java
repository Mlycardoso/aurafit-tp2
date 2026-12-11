package br.unitins.aurafit.notificacoes;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import javax.sql.DataSource;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.faulttolerance.Retry;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Eventos ja enviados (tabela email_enviado, banco notificacoes). E o que torna o consumo idempotente:
 * a entrega da fila e "pelo menos uma vez", entao o mesmo eventoId pode chegar de novo.
 * Guarda so o id, o tipo e a hora: nenhum e-mail ou nome.
 */
@ApplicationScoped
public class RegistroEnvios {

    @Inject
    DataSource dataSource;

    @ConfigProperty(name = "aurafit.emails.manter-registro-dias", defaultValue = "30")
    int manterDias;

    @Retry(maxRetries = 3, delay = 1, delayUnit = ChronoUnit.SECONDS)
    public boolean jaEnviado(UUID eventoId) {
        try (Connection c = dataSource.getConnection();
                PreparedStatement ps = c.prepareStatement("select 1 from email_enviado where evento_id = ?")) {
            ps.setObject(1, eventoId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Falha ao consultar email_enviado", e);
        }
    }

    @Retry(maxRetries = 3, delay = 1, delayUnit = ChronoUnit.SECONDS)
    public void marcar(UUID eventoId, TipoEmail tipo) {
        try (Connection c = dataSource.getConnection();
                PreparedStatement ps = c.prepareStatement(
                        "insert into email_enviado (evento_id, tipo, enviado_em) values (?, ?, ?) on conflict (evento_id) do nothing")) {
            ps.setObject(1, eventoId);
            ps.setString(2, tipo.name());
            ps.setObject(3, OffsetDateTime.now());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Falha ao gravar email_enviado", e);
        }
    }

    /** Duplicatas chegam em minutos; a DLQ guarda mensagens por 14 dias. 30 dias cobre os dois casos. */
    @Scheduled(every = "1h", delayed = "1m", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void limparAntigos() {
        try (Connection c = dataSource.getConnection();
                PreparedStatement ps = c.prepareStatement("delete from email_enviado where enviado_em < ?")) {
            ps.setObject(1, OffsetDateTime.now().minusDays(manterDias));
            int apagados = ps.executeUpdate();
            if (apagados > 0) Log.infof("Registros de e-mails antigos apagados: %d", apagados);
        } catch (SQLException e) {
            Log.warnf("Falha ao limpar email_enviado: %s", e.getMessage());
        }
    }
}
