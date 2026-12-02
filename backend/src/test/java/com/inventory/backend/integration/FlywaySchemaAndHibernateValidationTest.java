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
    void freshFlywayMigrationMatchesHibernateSchemaValidation() {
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
}
