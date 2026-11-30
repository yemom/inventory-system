package com.inventory.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Smoke test - verifies that the Spring application context starts successfully.
 *
 * <p>Uses the same mandatory {@code TEST_DATABASE_*} configuration as all
 * {@code BaseIntegrationTest} subclasses so Spring's context cache can reuse
 * a single context and a single HikariCP pool across the test suite. No
 * Docker/Testcontainers startup is involved.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
