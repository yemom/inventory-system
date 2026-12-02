package com.inventory.backend.test;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TestSchemaInitializerTest {

    @Test
    void testProfileWithoutTestDatabaseUrlFailsLoudly() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("test");
        env.getPropertySources().addFirst(new MapPropertySource("unresolved",
                Map.of("spring.datasource.url", "${TEST_DATABASE_URL}")));
        env.setIgnoreUnresolvableNestedPlaceholders(false);

        GenericApplicationContext ctx = new GenericApplicationContext();
        ctx.setEnvironment(env);

        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> new TestSchemaInitializer().initialize(ctx));

        assertTrue(ex.getMessage().contains("TEST_DATABASE_URL"));
        assertTrue(ex.getMessage().contains("docs/testing.md"));
    }

    @Test
    void assignsDistinctIsolatedSchemasPerApplicationContext() {
        MockEnvironment env1 = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://127.0.0.1:5432/inventory_test_db");
        GenericApplicationContext ctx1 = new GenericApplicationContext();
        ctx1.setEnvironment(env1);

        MockEnvironment env2 = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://127.0.0.1:5432/inventory_test_db?sslmode=disable");
        GenericApplicationContext ctx2 = new GenericApplicationContext();
        ctx2.setEnvironment(env2);

        TestSchemaInitializer initializer = new TestSchemaInitializer();
        initializer.initialize(ctx1);
        initializer.initialize(ctx2);

        String schema1 = env1.getProperty("spring.jpa.properties.hibernate.default_schema");
        String schema2 = env2.getProperty("spring.jpa.properties.hibernate.default_schema");

        assertTrue(schema1 != null && schema1.startsWith("sf_test_ctx_"));
        assertTrue(schema2 != null && schema2.startsWith("sf_test_ctx_"));
        assertNotEquals(schema1, schema2);
        assertEquals("true", env1.getProperty("spring.jpa.properties.hibernate.hbm2ddl.create_namespaces"));
        assertTrue(env1.getProperty("spring.datasource.url").contains("?options=-csearch_path%3D" + schema1));
        assertTrue(env2.getProperty("spring.datasource.url").contains("&options=-csearch_path%3D" + schema2));
    }
}
