package com.inventory.backend.test;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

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
        String url = environment.getProperty("spring.datasource.url");
        if (url == null) {
            return;
        }

        String schema = "sf_test_ctx_" + CONTEXT_COUNTER.incrementAndGet();
        String separator = url.contains("?") ? "&" : "?";
        String isolatedUrl = url + separator + "options=-csearch_path%3D" + schema;

        environment.getPropertySources().addFirst(new MapPropertySource("stockflowTestSchema",
                Map.of(
                        "spring.datasource.url", isolatedUrl,
                        "spring.jpa.properties.hibernate.default_schema", schema,
                        "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces", "true"
                )));
    }
}
