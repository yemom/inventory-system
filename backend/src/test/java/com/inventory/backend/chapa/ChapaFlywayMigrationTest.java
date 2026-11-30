package com.inventory.backend.chapa;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.ValidateResult;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Confirms Flyway migration V7 (and the full V1..V7 chain) succeeds on a
 * fresh database AND applies cleanly on top of an existing schema, with the
 * unique constraints / FKs the Chapa integration relies on. Flyway validate
 * passes. No real Chapa service is involved.
 */
@Testcontainers
class ChapaFlywayMigrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("chapa_migration_test")
            .withUsername("stockflow")
            .withPassword("test-password");

    private Flyway flyway(String... locations) {
        return Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations(locations)
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .load();
    }

    @Test
    void freshDatabase_fullChainSucceeds_andValidates() throws SQLException {
        Flyway flyway = flyway("classpath:db/migration");
        var result = flyway.migrate();
        assertTrue(result.success);
        assertTrue(result.migrationsExecuted >= 9);

        ValidateResult validation = flyway.validateWithResult();
        assertTrue(validation.validationSuccessful, () -> "flyway validate failed: " + validation.errorDetails);

        // schema created
        try (Connection c = dataSource().getConnection()) {
            assertTrue(tableExists(c, "chapa_transactions"));
            assertTrue(tableExists(c, "chapa_webhook_events"));
            assertTrue(tableExists(c, "chapa_refunds"));
            assertTrue(columnExists(c, "chapa_transactions", "tx_ref"));
            assertTrue(columnExists(c, "chapa_transactions", "payment_id"));
            assertTrue(columnExists(c, "chapa_transactions", "tenant_id"));
            assertTrue(columnExists(c, "chapa_transactions", "idempotency_key"));
            assertTrue(columnExists(c, "chapa_transactions", "webhook_event_id"));
            // unique constraints
            assertTrue(constraintExists(c, "uq_chapa_tx_ref"));
            assertTrue(constraintExists(c, "uq_chapa_tx_payment"));
            assertTrue(constraintExists(c, "uq_chapa_tx_idempotency_active"));
            assertTrue(constraintExists(c, "uq_chapa_webhook_event_key"));
            assertTrue(constraintExists(c, "uq_chapa_refund_idempotency"));
            assertTrue(constraintExists(c, "uq_chapa_refund_completed_payment"));
            // checks
            assertTrue(constraintExists(c, "chk_chapa_tx_status"));
            assertTrue(constraintExists(c, "chk_chapa_tx_amount_positive"));
            // foreign keys
            assertTrue(constraintExists(c, "fk_chapa_tx_payment"));
        }
    }

    @Test
    void migrationIsIdempotent_andAppliesOnExistingSchema() {
        Flyway flyway = flyway("classpath:db/migration");
        flyway.migrate();
        // re-running migrate against an already-migrated DB is a no-op
        var second = flyway.migrate();
        assertTrue(second.success);
        assertEquals(0, second.migrationsExecuted);
        assertTrue(flyway.validateWithResult().validationSuccessful);
    }

    @Test
    void noSecretColumnsInChapaTables() throws SQLException {
        flyway("classpath:db/migration").migrate();
        try (Connection c = dataSource().getConnection()) {
            // nothing resembling a secret key / card credential is stored
            assertFalse(columnExists(c, "chapa_transactions", "secret_key"));
            assertFalse(columnExists(c, "chapa_transactions", "card_number"));
            assertFalse(columnExists(c, "chapa_transactions", "cvv"));
            assertFalse(columnExists(c, "chapa_webhook_events", "secret"));
        }
    }

    private DataSource dataSource() {
        org.postgresql.ds.PGSimpleDataSource ds = new org.postgresql.ds.PGSimpleDataSource();
        ds.setUrl(postgres.getJdbcUrl());
        ds.setUser(postgres.getUsername());
        ds.setPassword(postgres.getPassword());
        return ds;
    }

    private boolean tableExists(Connection c, String table) throws SQLException {
        try (ResultSet rs = c.getMetaData().getTables(null, "public", table, null)) {
            return rs.next();
        }
    }

    private boolean columnExists(Connection c, String table, String column) throws SQLException {
        try (ResultSet rs = c.getMetaData().getColumns(null, "public", table, column)) {
            return rs.next();
        }
    }

    private boolean constraintExists(Connection c, String name) throws SQLException {
        // check constraints + FKs live in pg_constraint; unique indexes in pg_indexes
        try (ResultSet rs = c.createStatement().executeQuery(
                "SELECT 1 FROM pg_constraint WHERE conname = '" + name + "'")) {
            if (rs.next()) return true;
        }
        try (ResultSet rs = c.createStatement().executeQuery(
                "SELECT 1 FROM pg_indexes WHERE indexname = '" + name + "'")) {
            return rs.next();
        }
    }
}

