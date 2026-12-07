package com.inventory.backend.integration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.ValidateResult;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies on a fresh PostgreSQL database that all Flyway migrations run cleanly
 * AND Hibernate schema validation (ddl-auto=validate) passes with zero mismatches.
 */
class FlywaySchemaAndHibernateValidationTest {

    private static String env(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(key + " is required for FlywaySchemaAndHibernateValidationTest");
        }
        return value;
    }

    @Test
    void freshFlywayMigrationMatchesHibernateSchemaValidation() throws SQLException {
        String testUrl = env("TEST_DATABASE_URL");
        String user = env("TEST_DATABASE_USERNAME");
        String password = env("TEST_DATABASE_PASSWORD");
        int slash = testUrl.lastIndexOf('/');
        String prefix = testUrl.substring(0, slash + 1);
        String adminUrl = prefix + "postgres";
        String db = "hib_validate_" + UUID.randomUUID().toString().replace("-", "");

        try (Connection admin = DriverManager.getConnection(adminUrl, user, password);
             Statement stmt = admin.createStatement()) {
            stmt.execute("CREATE DATABASE " + db);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not create temp database: " + e.getMessage(), e);
        }

        try {
            PGSimpleDataSource ds = new PGSimpleDataSource();
            ds.setUrl(prefix + db);
            ds.setUser(user);
            ds.setPassword(password);

            Flyway throughV20 = Flyway.configure()
                    .dataSource(ds)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(true)
                    .baselineVersion("1")
                    .target(org.flywaydb.core.api.MigrationVersion.fromVersion("20"))
                    .load();
            throughV20.migrate();
            long singleWarehouseId = seedLateWarehouses(ds);

            Flyway flyway = Flyway.configure()
                    .dataSource(ds)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(true)
                    .baselineVersion("1")
                    .load();
            flyway.migrate();
            ValidateResult validateResult = flyway.validateWithResult();
            assertThat(validateResult.validationSuccessful)
                    .as(validateResult.getAllErrorMessages())
                    .isTrue();
            assertLateWarehouseBackfill(ds, singleWarehouseId);

            LocalContainerEntityManagerFactoryBean emf = new LocalContainerEntityManagerFactoryBean();
            emf.setDataSource((DataSource) ds);
            emf.setPackagesToScan("com.inventory.backend.model", "com.inventory.backend.chapa.model");
            emf.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            Properties jpaProps = new Properties();
            jpaProps.setProperty("hibernate.hbm2ddl.auto", "validate");
            jpaProps.setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
            jpaProps.setProperty("hibernate.physical_naming_strategy",
                    "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy");
            emf.setJpaProperties(jpaProps);
            emf.afterPropertiesSet();
            try {
                assertThat(emf.getObject()).isNotNull();
            } finally {
                emf.destroy();
            }
        } finally {
            try (Connection admin = DriverManager.getConnection(adminUrl, user, password);
                 Statement stmt = admin.createStatement()) {
                stmt.execute("DROP DATABASE IF EXISTS " + db);
            } catch (SQLException ignored) {
                // Cleanup best effort
            }
        }
    }

    private long seedLateWarehouses(DataSource ds) throws SQLException {
        try (Connection connection = ds.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO organizations (tenant_id, name, slug, currency, timezone, active, created_at)
                    VALUES ('late-seed', 'Late Seed Org', 'late-seed', 'ETB', 'UTC', TRUE, now())
                    """);
        }

        try (Connection connection = ds.getConnection();
             PreparedStatement branch = connection.prepareStatement("""
                     INSERT INTO branches (id, tenant_id, organization_tenant_id, code, name, active, selling_enabled)
                     VALUES (?, 'late-seed', 'late-seed', ?, ?, TRUE, TRUE)
                     """)) {
            branch.setString(1, "late-seed:single");
            branch.setString(2, "SINGLE");
            branch.setString(3, "Single Warehouse Branch");
            branch.executeUpdate();
            branch.setString(1, "late-seed:multiple");
            branch.setString(2, "MULTIPLE");
            branch.setString(3, "Multiple Warehouse Branch");
            branch.executeUpdate();
        }

        long singleWarehouseId = insertWarehouse(ds, "late-seed:single", "Single Branch Warehouse");
        insertWarehouse(ds, "late-seed:multiple", "Multiple Branch Warehouse One");
        insertWarehouse(ds, "late-seed:multiple", "Multiple Branch Warehouse Two");
        return singleWarehouseId;
    }

    private long insertWarehouse(DataSource ds, String branchId, String name) throws SQLException {
        try (Connection connection = ds.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO warehouses (name, active, selling_enabled, is_deleted, branch_id, tenant_id,
                                             created_at, updated_at)
                     VALUES (?, TRUE, TRUE, FALSE, ?, 'late-seed', now(), now())
                     RETURNING id
                     """)) {
            statement.setString(1, name);
            statement.setString(2, branchId);
            try (ResultSet result = statement.executeQuery()) {
                assertThat(result.next()).isTrue();
                return result.getLong(1);
            }
        }
    }

    private void assertLateWarehouseBackfill(DataSource ds, long singleWarehouseId) throws SQLException {
        try (Connection connection = ds.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT default_selling_warehouse_id FROM branches WHERE id = ?")) {
            statement.setString(1, "late-seed:single");
            try (ResultSet result = statement.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getLong(1)).isEqualTo(singleWarehouseId);
            }
            statement.setString(1, "late-seed:multiple");
            try (ResultSet result = statement.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getObject(1)).isNull();
            }
        }
    }
}
