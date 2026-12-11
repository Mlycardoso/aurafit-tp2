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
 * Somente no modo dev ({@code quarkus dev}): o schema vem do Hibernate ({@code generation=update}), que cria
 * {@code marca_categoria} vazia, sem a carga inicial da migration V3. Este observer repete aquela carga a cada
 * subida, de forma idempotente ({@code ON CONFLICT DO NOTHING}), para os produtos ja existentes no banco local
 * nao ficarem com marca sem vinculo. Em prod a V3 (Flyway) faz isso; no test o banco e recriado a cada execucao.
 */
@ApplicationScoped
@IfBuildProfile("dev")
public class MarcaCategoriaDevSeed {

    private static final Logger LOG = Logger.getLogger(MarcaCategoriaDevSeed.class);

    /** Mesma carga da V3__marca_categoria.sql. */
    static final String VINCULOS_DOS_PRODUTOS = """
            INSERT INTO marca_categoria (marca_id, categoria_id)
            SELECT DISTINCT id_marca, id_categoria
              FROM produto
             WHERE id_marca IS NOT NULL
            ON CONFLICT DO NOTHING""";

    @Inject
    DataSource dataSource;

    void vincularMarcasDosProdutos(@Observes StartupEvent event) {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            int criados = statement.executeUpdate(VINCULOS_DOS_PRODUTOS);
            if (criados > 0) LOG.infof("Modo dev: %d vínculo(s) marca/categoria criados a partir dos produtos.", criados);
        } catch (SQLException exception) {
            // Nao derruba o modo dev: sem os vinculos, so a edicao de produtos com marca e afetada.
            LOG.warn("Modo dev: não foi possível criar os vínculos marca/categoria a partir dos produtos.", exception);
        }
    }
}
