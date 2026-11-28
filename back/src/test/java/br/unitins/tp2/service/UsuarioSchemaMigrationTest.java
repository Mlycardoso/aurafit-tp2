package br.unitins.tp2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Connection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
class UsuarioSchemaMigrationTest {
    @Inject DataSource dataSource;
    @Inject UsuarioSchemaMigration migration;

    @Test
    void convertePerfisAntigosEPermiteReexecucao() throws Exception {
        long userId;
        try (Connection connection = dataSource.getConnection();
                var statement = connection.prepareStatement(
                        "INSERT INTO usuario (ativo, nome, email, datacadastro) VALUES (true, ?, ?, now()) RETURNING id")) {
            statement.setString(1, "Migracao de teste");
            statement.setString(2, UUID.randomUUID() + "@example.com");
            try (var result = statement.executeQuery()) {
                result.next();
                userId = result.getLong(1);
            }
        }

        try {
            try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
                statement.execute("ALTER TABLE usuario_perfis DROP CONSTRAINT IF EXISTS usuario_perfis_perfil_check");
                statement.execute("UPDATE usuario_perfis SET perfil = 'ADMINISTRADOR' WHERE perfil = 'ADMIN'");
                statement.execute("ALTER TABLE usuario_perfis ADD CONSTRAINT usuario_perfis_perfil_check "
                        + "CHECK (perfil IN ('ADMINISTRADOR', 'ATENDENTE', 'CLIENTE'))");
                statement.execute("INSERT INTO usuario_perfis (usuario_id, perfil) VALUES (" + userId
                        + ", 'ADMINISTRADOR'), (" + userId + ", 'ATENDENTE'), (" + userId + ", 'CLIENTE')");
            }

            migration.migrateLegacyProfiles();
            migration.migrateLegacyProfiles();

            assertEquals(Set.of("ADMIN", "CLIENTE"), profilesFor(userId));
            try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
                statement.execute("DELETE FROM usuario_perfis WHERE usuario_id = " + userId + " AND perfil = 'ADMIN'");
                statement.execute("INSERT INTO usuario_perfis (usuario_id, perfil) VALUES (" + userId + ", 'ADMIN')");
            }
        } finally {
            restoreTestState(userId);
        }
    }

    private Set<String> profilesFor(long userId) throws Exception {
        try (Connection connection = dataSource.getConnection();
                var statement = connection.prepareStatement("SELECT perfil FROM usuario_perfis WHERE usuario_id = ?")) {
            statement.setLong(1, userId);
            try (var result = statement.executeQuery()) {
                var profiles = new HashSet<String>();
                while (result.next()) profiles.add(result.getString(1));
                return profiles;
            }
        }
    }

    private void restoreTestState(long userId) throws Exception {
        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("DELETE FROM usuario_perfis WHERE usuario_id = " + userId);
            statement.execute("ALTER TABLE usuario_perfis DROP CONSTRAINT IF EXISTS usuario_perfis_perfil_check");
            statement.execute("ALTER TABLE usuario_perfis ADD CONSTRAINT usuario_perfis_perfil_check "
                    + "CHECK (perfil IN ('ADMIN', 'CLIENTE'))");
            statement.execute("DELETE FROM usuario WHERE id = " + userId);
        }
    }
}
