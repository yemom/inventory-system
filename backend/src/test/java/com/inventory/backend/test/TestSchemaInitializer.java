package com.inventory.backend.test;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.Profiles;
import org.springframework.util.PlaceholderResolutionException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Gives every cached Spring test context its own PostgreSQL schema.
 *
 * <p>The suite has several distinct contexts (different Mockito bean sets).
 * With a single shared schema, a context that starts later runs Hibernate's
 * {@code create-drop} and removes tables the earlier cached contexts still
 * need — the full suite then failed with "relation ... does not exist" even
 * though each class passed in isolation. A per-context schema keeps schema
 * ownership and seed data isolated without changing production configuration.
 */
public class TestSchemaInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final AtomicInteger CONTEXT_COUNTER = new AtomicInteger();

    @Override
    public void initialize(ConfigurableApplicationContext applicationContext) {
        ConfigurableEnvironment environment = applicationContext.getEnvironment();
        String url;
        try {
            url = environment.getProperty("spring.datasource.url");
        } catch (PlaceholderResolutionException ex) {
            throw missingTestDatabaseException(ex);
        }

        if ((url == null || url.isBlank()) && environment.acceptsProfiles(Profiles.of("test"))) {
            throw missingTestDatabaseException(null);
        }
        if (url == null || url.isBlank()) {
            return;
        }

        String schema = "sf_test_ctx_" + CONTEXT_COUNTER.incrementAndGet();
        String username = environment.getProperty("spring.datasource.username");
        String password = environment.getProperty("spring.datasource.password");
        if (environment.acceptsProfiles(Profiles.of("test"))
                && username != null && !username.isBlank()
                && password != null && !password.isBlank()) {
            createSchemaIfNeeded(url, username, password, schema);
        }
        String separator = url.contains("?") ? "&" : "?";
        String isolatedUrl = url + separator + "options=-csearch_path%3D" + schema;

        environment.getPropertySources().addFirst(new MapPropertySource("stockflowTestSchema",
                Map.of(
                        "spring.datasource.url", isolatedUrl,
                        "spring.jpa.properties.hibernate.default_schema", schema,
                        "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces", "true"
                )));
    }

    private static void createSchemaIfNeeded(String url, String username, String password, String schema) {
        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS " + schema);
        } catch (Exception ex) {
            throw new IllegalStateException(
                    "Could not create isolated test schema " + schema + ". "
                            + "Verify TEST_DATABASE_URL and credentials point at a disposable PostgreSQL database.",
                    ex);
        }
    }

    private static IllegalStateException missingTestDatabaseException(Throwable cause) {
        return new IllegalStateException(
                "TEST_DATABASE_URL (along with TEST_DATABASE_USERNAME and TEST_DATABASE_PASSWORD) is required "
                        + "when running Spring profile 'test'. No fallback is configured so integration tests never touch "
                        + "dev, staging, or production databases. Run ./scripts/test-backend.ps1 from the repo root "
                        + "or export TEST_DATABASE_* first (see docs/testing.md).",
                cause);
    }
}
