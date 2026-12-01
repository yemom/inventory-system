package com.inventory.backend.chapa;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.output.ValidateResult;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Confirms the full Flyway chain succeeds on a genuinely FRESH
 * database and validates, using the same mandatory TEST_DATABASE_* service
 * configuration as the rest of the integration suite. A unique temporary
 * database is created and dropped per test - no Docker/Testcontainers startup.
 */
class ChapaFlywayMigrationTest {

    private static String testUrl() {
        String url = System.getenv("TEST_DATABASE_URL");
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("TEST_DATABASE_URL is required for ChapaFlywayMigrationTest");
        }
        return url;
    }

    private static String testUser() {
        String user = System.getenv("TEST_DATABASE_USERNAME");
        if (user == null || user.isBlank()) {
            throw new IllegalStateException("TEST_DATABASE_USERNAME is required for ChapaFlywayMigrationTest");
        }
        return user;
    }

    private static String testPassword() {
        String password = System.getenv("TEST_DATABASE_PASSWORD");
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("TEST_DATABASE_PASSWORD is required for ChapaFlywayMigrationTest");
        }
        return password;
    }

    /** Admin URL points at the default `postgres` database so CREATE DATABASE works. */
    private static String adminUrl() {
        int slash = testUrl().lastIndexOf('/');
        if (slash < 0) throw new IllegalStateException("Invalid TEST_DATABASE_URL");
        return testUrl().substring(0, slash + 1) + "postgres";
    }

    private static String databaseUrl(String database) {
        int slash = testUrl().lastIndexOf('/');
        return testUrl().substring(0, slash + 1) + database;
    }

    private void withFreshDatabase(Consumer<DataSource> body) {
        String db = "flyway_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection admin = java.sql.DriverManager.getConnection(adminUrl(), testUser(), testPassword());
             Statement stmt = admin.createStatement()) {
            stmt.execute("CREATE DATABASE " + db);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not create temporary test database: " + e.getMessage(), e);
        }
        try {
            org.postgresql.ds.PGSimpleDataSource ds = new org.postgresql.ds.PGSimpleDataSource();
            ds.setUrl(databaseUrl(db));
            ds.setUser(testUser());
            ds.setPassword(testPassword());
            body.accept(ds);
        } finally {
            try (Connection admin = java.sql.DriverManager.getConnection(adminUrl(), testUser(), testPassword());
                 Statement stmt = admin.createStatement()) {
                stmt.execute("DROP DATABASE IF EXISTS " + db);
            } catch (SQLException ignored) {
                // best-effort cleanup; the runner destroys the service anyway
            }
        }
    }

    private Flyway flyway(DataSource ds) {
        return Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .load();
    }

    private Flyway flyway(DataSource ds, String target) {
        return Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .target(MigrationVersion.fromVersion(target))
                .load();
    }

    @Test
    void freshDatabase_fullChainSucceeds_andValidates() {
        withFreshDatabase(ds -> {
            Flyway flyway = flyway(ds);
            var result = flyway.migrate();
            assertTrue(result.success);
            assertTrue(result.migrationsExecuted >= 11,
                    () -> "expected the complete migration chain, but Flyway executed "
                            + result.migrationsExecuted + " migration(s)");

            ValidateResult validation = flyway.validateWithResult();
            assertTrue(validation.validationSuccessful, () -> "flyway validate failed: " + validation.errorDetails);

            try (Connection c = ds.getConnection()) {
                assertTrue(tableExists(c, "chapa_transactions"));
                assertTrue(tableExists(c, "chapa_webhook_events"));
                assertTrue(tableExists(c, "chapa_refunds"));
                assertTrue(tableExists(c, "organizations"));
                assertTrue(tableExists(c, "branches"));
                assertTrue(columnExists(c, "products", "tenant_id"));
                assertTrue(columnExists(c, "warehouses", "branch_id"));
                assertTrue(constraintExists(c, "uk_products_tenant_sku"));
                assertTrue(constraintExists(c, "uk_sale_orders_tenant_number"));
                assertTrue(constraintExists(c, "uk_accounts_tenant_code"));
                assertTrue(columnExists(c, "chapa_transactions", "tx_ref"));
                assertTrue(columnExists(c, "chapa_transactions", "payment_id"));
                assertTrue(columnExists(c, "chapa_transactions", "tenant_id"));
                assertTrue(columnExists(c, "chapa_transactions", "idempotency_key"));
                assertTrue(columnExists(c, "chapa_transactions", "webhook_event_id"));
                assertTrue(constraintExists(c, "uq_chapa_tx_ref"));
                assertTrue(constraintExists(c, "uq_chapa_tx_payment"));
                assertTrue(constraintExists(c, "uq_chapa_tx_idempotency_active"));
                assertTrue(constraintExists(c, "uq_chapa_webhook_event_key"));
                assertTrue(constraintExists(c, "uq_chapa_refund_idempotency"));
                assertTrue(constraintExists(c, "uq_chapa_refund_completed_payment"));
                assertTrue(constraintExists(c, "chk_chapa_tx_status"));
                assertTrue(constraintExists(c, "chk_chapa_tx_amount_positive"));
                assertTrue(constraintExists(c, "fk_chapa_tx_payment"));
            } catch (SQLException e) {
                throw new AssertionError(e);
            }
        });
    }

    @Test
    void tenantUpgradeBackfillsExistingOperationalRows() {
        withFreshDatabase(ds -> {
            assertTrue(flyway(ds, "11").migrate().success);
            try (Connection connection = ds.getConnection(); Statement statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO products (sku, name) VALUES ('LEGACY-TENANT-1', 'Legacy product')");
            } catch (SQLException e) {
                throw new AssertionError(e);
            }

            assertTrue(flyway(ds).migrate().success);
            try (Connection connection = ds.getConnection(); Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT name, tenant_id FROM products WHERE sku = 'LEGACY-TENANT-1'")) {
                assertTrue(rs.next());
                assertEquals("Legacy product", rs.getString("name"));
                assertEquals("default", rs.getString("tenant_id"));
                assertFalse(rs.next());
            } catch (SQLException e) {
                throw new AssertionError(e);
            }
        });
    }

    @Test
    void migrationIsIdempotent_andAppliesOnExistingSchema() {
        withFreshDatabase(ds -> {
            Flyway flyway = flyway(ds);
            assertTrue(flyway.migrate().success);
            var second = flyway.migrate();
            assertTrue(second.success);
            assertEquals(0, second.migrationsExecuted);
            assertTrue(flyway.validateWithResult().validationSuccessful);
        });
    }

    @Test
    void noSecretColumnsInChapaTables() {
        withFreshDatabase(ds -> {
            flyway(ds).migrate();
            try (Connection c = ds.getConnection()) {
                assertFalse(columnExists(c, "chapa_transactions", "secret_key"));
                assertFalse(columnExists(c, "chapa_transactions", "card_number"));
                assertFalse(columnExists(c, "chapa_transactions", "cvv"));
                assertFalse(columnExists(c, "chapa_webhook_events", "secret"));
            } catch (SQLException e) {
                throw new AssertionError(e);
            }
        });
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
