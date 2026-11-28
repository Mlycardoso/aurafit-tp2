package br.unitins.tp2.service;

import java.sql.SQLException;
import java.util.Locale;

import javax.sql.DataSource;

import org.jboss.logging.Logger;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

@ApplicationScoped
public class UsuarioSchemaMigration {
    private static final Logger LOG = Logger.getLogger(UsuarioSchemaMigration.class);
    private static final String PROFILE_CONSTRAINT = "usuario_perfis_perfil_check";
    @Inject DataSource dataSource;

    void removeLegacyPasswordColumn(@Observes StartupEvent event) {
        try (var connection = dataSource.getConnection()) {
            if (tableExists(connection, "usuario")) {
                try (var statement = connection.createStatement()) {
                    statement.execute("ALTER TABLE usuario DROP COLUMN IF EXISTS senhahash");
                }
            }
        } catch (SQLException exception) {
            LOG.error("Não foi possível remover a coluna antiga de senhaHash da tabela usuario.");
            throw new IllegalStateException("Migração de segurança da tabela de usuários falhou.", exception);
        }
        migrateLegacyProfiles();
    }

    public void migrateLegacyProfiles() {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (!tableExists(connection, "usuario_perfis")) {
                    connection.commit();
                    return;
                }

                boolean hasDesiredConstraint = hasDesiredProfileConstraint(connection);
                if (!hasDesiredConstraint) {
                    try (var statement = connection.createStatement()) {
                        statement.execute("ALTER TABLE usuario_perfis DROP CONSTRAINT IF EXISTS " + PROFILE_CONSTRAINT);
                    }
                }

                int converted;
                int removed;
                try (var statement = connection.createStatement()) {
                    converted = statement.executeUpdate("UPDATE usuario_perfis SET perfil = 'ADMIN' WHERE perfil = 'ADMINISTRADOR'");
                    removed = statement.executeUpdate("DELETE FROM usuario_perfis WHERE perfil NOT IN ('ADMIN', 'CLIENTE')");
                    if (!hasDesiredConstraint) {
                        statement.execute("ALTER TABLE usuario_perfis ADD CONSTRAINT " + PROFILE_CONSTRAINT
                                + " CHECK (perfil IN ('ADMIN', 'CLIENTE'))");
                    }
                }
                connection.commit();
                if (!hasDesiredConstraint || converted > 0 || removed > 0) {
                    LOG.info("Compatibilidade de perfis antigos aplicada em usuario_perfis.");
                }
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            }
        } catch (SQLException exception) {
            LOG.error("Nao foi possivel migrar perfis antigos em usuario_perfis.");
            throw new IllegalStateException("Migracao de perfis de usuario falhou.", exception);
        }
    }

    private boolean tableExists(java.sql.Connection connection, String table) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT to_regclass(?) IS NOT NULL")) {
            statement.setString(1, table);
            try (var result = statement.executeQuery()) {
                result.next();
                return result.getBoolean(1);
            }
        }
    }

    private boolean hasDesiredProfileConstraint(java.sql.Connection connection) throws SQLException {
        String definition = null;
        boolean validated = false;
        try (var statement = connection.prepareStatement(
                "SELECT pg_get_constraintdef(oid), convalidated FROM pg_constraint "
                        + "WHERE conrelid = to_regclass('usuario_perfis') AND conname = ?")) {
            statement.setString(1, PROFILE_CONSTRAINT);
            try (var result = statement.executeQuery()) {
                if (result.next()) {
                    definition = result.getString(1);
                    validated = result.getBoolean(2);
                }
            }
        }
        if (definition == null || !validated) return false;

        String normalized = definition.toUpperCase(Locale.ROOT)
                .replace("::CHARACTER VARYING", "")
                .replace("::TEXT[]", "")
                .replace("::TEXT", "")
                .replaceAll("[\\s()\\\"]", "");
        return normalized.equals("CHECKPERFIL=ANYARRAY['ADMIN','CLIENTE']")
                || normalized.equals("CHECKPERFILIN'ADMIN','CLIENTE'");
    }
}
