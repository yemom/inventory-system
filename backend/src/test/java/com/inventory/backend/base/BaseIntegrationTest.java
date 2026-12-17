package com.inventory.backend.base;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.backend.dto.AuthRequest;
import com.inventory.backend.dto.AuthResponse;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Base class for all Spring Boot integration tests.
 *
 * <p>Uses the dedicated test database configured by the mandatory
 * {@code TEST_DATABASE_*} environment variables (see
 * {@code application-test.properties}). There is no Docker/Testcontainers
 * startup here: the CI job provisions a PostgreSQL service container and
 * local runs must point at a disposable database. All subclasses share one
 * Spring context and one HikariCP pool via Spring's context cache.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class BaseIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    /**
     * Some tests intentionally run outside the Spring test transaction
     * (e.g. Chapa concurrency tests) and commit sales/payments. Remove those
     * committed rows in their own transaction before every transactional test
     * so global financial summaries are deterministic regardless of test order.
     * Seed data (roles, users, warehouses, products) is preserved.
     */
    @BeforeEach
    void clearCommittedFinancialRows() {
        TransactionTemplate cleanup = new TransactionTemplate(transactionManager);
        // BaseIntegrationTest is @Transactional, so its test transaction has
        // already begun before this JUnit @BeforeEach hook runs. REQUIRED
        // would join that transaction and roll the TRUNCATE back after the
        // test, leaving rows committed by concurrency tests behind.
        cleanup.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        cleanup.execute(status -> {
            jdbcTemplate.execute("TRUNCATE TABLE chapa_refunds, chapa_webhook_events, chapa_transactions, "
                    + "stock_reservations, payments, journal_lines, journal_entries, purchase_order_items, purchase_orders, "
                    + "expenses, return_order_items, return_orders, sale_order_items, sale_orders, "
                    + "stock_movements CASCADE");
            return null;
        });
    }

    protected String login(String identifier, String password) throws Exception {
        AuthRequest req = new AuthRequest(identifier, password);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();

        AuthResponse resp = objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class);
        return resp.getToken();
    }

    protected String loginAsSuperAdmin() throws Exception {
        return login("superadmin", "TestsOnly-7f3a91c4-SuperAdmin");
    }

    protected HttpHeaders authHeader(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }
}
