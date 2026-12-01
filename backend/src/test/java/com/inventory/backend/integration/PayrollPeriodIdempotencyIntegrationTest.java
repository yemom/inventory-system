package com.inventory.backend.integration;

import com.inventory.backend.base.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** PostgreSQL-backed proof that concurrent retries create one payroll period. */
class PayrollPeriodIdempotencyIntegrationTest extends BaseIntegrationTest {

    @Autowired private TestRestTemplate restTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    void concurrentCreateRequestsReturnTheSamePeriodAndPersistOnlyOne() throws Exception {
        String token = loginAsSuperAdmin();
        int year = 3000 + (int) (Math.floorMod(System.nanoTime(), 6000));
        int month = 1 + (int) (Math.floorMod(System.nanoTime() / 17, 12));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var request = (java.util.concurrent.Callable<ResponseEntity<String>>) () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent payroll requests did not start together.");
                }
                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth(token);
                headers.setContentType(MediaType.APPLICATION_JSON);
                return restTemplate.exchange("/api/v1/payroll/periods", HttpMethod.POST,
                        new HttpEntity<>(Map.of("year", year, "month", month), headers), String.class);
            };

            var first = executor.submit(request);
            var second = executor.submit(request);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            ResponseEntity<String> responseOne = first.get(30, TimeUnit.SECONDS);
            ResponseEntity<String> responseTwo = second.get(30, TimeUnit.SECONDS);
            assertThat(responseOne.getStatusCode().is2xxSuccessful()).isTrue();
            assertThat(responseTwo.getStatusCode().is2xxSuccessful()).isTrue();

            long periodIdOne = objectMapper.readTree(responseOne.getBody()).path("data").path("id").asLong();
            long periodIdTwo = objectMapper.readTree(responseTwo.getBody()).path("data").path("id").asLong();
            assertThat(periodIdOne).isPositive().isEqualTo(periodIdTwo);
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM payroll_periods WHERE tenant_id = 'default' AND period_year = ? AND period_month = ?",
                    Long.class, year, month)).isEqualTo(1L);
        } finally {
            start.countDown();
            executor.shutdownNow();
            TransactionTemplate cleanup = new TransactionTemplate(transactionManager);
            cleanup.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            cleanup.execute(status -> jdbcTemplate.update(
                    "DELETE FROM payroll_periods WHERE tenant_id = 'default' AND period_year = ? AND period_month = ?",
                    year, month));
        }
    }
}
