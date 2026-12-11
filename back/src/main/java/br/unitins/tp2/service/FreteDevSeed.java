package br.unitins.tp2.service;

import java.sql.SQLException;

import javax.sql.DataSource;

import org.jboss.logging.Logger;

import io.quarkus.arc.profile.IfBuildProfile;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

/**
 * Somente no modo dev ({@code quarkus dev}): o schema vem do Hibernate, que cria {@code faixa_frete} vazia, sem as
 * faixas nacionais da migration V11. Sem elas nenhum pedido fecha no dev. Insere as mesmas faixas so quando a tabela
 * esta vazia. Em prod a V11 (Flyway) faz isso; no test o {@code import.sql} carrega as faixas.
 */
@ApplicationScoped
@IfBuildProfile("dev")
public class FreteDevSeed {

    private static final Logger LOG = Logger.getLogger(FreteDevSeed.class);

    /** Mesma carga da V11__frete.sql. */
    static final String FAIXAS_NACIONAIS = """
            INSERT INTO faixa_frete (uf, peso_min_g, peso_max_g, tipo_entrega, valor, dias_uteis, ativo, criado_em, atualizado_em)
            SELECT NULL, 0, 1000000, t.tipo, t.valor, t.dias, TRUE, now(), now()
              FROM (VALUES ('NORMAL', 14.90, 7), ('RAPIDA', 29.90, 2)) AS t(tipo, valor, dias)
             WHERE NOT EXISTS (SELECT 1 FROM faixa_frete)""";

    @Inject
    DataSource dataSource;

    void criarFaixasNacionais(@Observes StartupEvent event) {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            int criadas = statement.executeUpdate(FAIXAS_NACIONAIS);
            if (criadas > 0) LOG.infof("Modo dev: %d faixa(s) nacional(is) de frete criadas.", criadas);
        } catch (SQLException exception) {
            LOG.warn("Modo dev: não foi possível criar as faixas nacionais de frete.", exception);
        }
    }
}
