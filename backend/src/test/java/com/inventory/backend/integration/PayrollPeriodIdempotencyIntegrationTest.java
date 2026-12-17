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

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** PostgreSQL-backed proof that concurrent retries create one payroll period and never duplicate finalize/pay. */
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
            assertThat(responseOne.getStatusCode().is2xxSuccessful())
                    .as("first create response: %s %s", responseOne.getStatusCode(), responseOne.getBody())
                    .isTrue();
            assertThat(responseTwo.getStatusCode().is2xxSuccessful())
                    .as("second create response: %s %s", responseTwo.getStatusCode(), responseTwo.getBody())
                    .isTrue();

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

    @Test
    void concurrentFinalizeAndPayDoNotDuplicateItemsOrJournals() throws Exception {
        String token = loginAsSuperAdmin();
        int year = 3100 + (int) (Math.floorMod(System.nanoTime(), 5000));
        int month = 1 + (int) (Math.floorMod(System.nanoTime() / 13, 12));

        Long anyUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE tenant_id = 'default' AND is_deleted = false ORDER BY id LIMIT 1", Long.class);
        assertThat(anyUserId).isNotNull();

        HttpHeaders initHeaders = new HttpHeaders();
        initHeaders.setBearerAuth(token);
        initHeaders.setContentType(MediaType.APPLICATION_JSON);

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.execute(status -> jdbcTemplate.update(
                "UPDATE tax_rules SET verification_status = 'VERIFIED' WHERE tenant_id = 'default'"));

        ResponseEntity<String> profRes = restTemplate.exchange("/api/v1/payroll/profiles", HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "userId", anyUserId,
                        "basicSalary", new BigDecimal("12000.00"),
                        "effectiveFrom", "2020-01-01",
                        "pensionEligible", true), initHeaders),
                String.class);
        assertThat(profRes.getStatusCode().is2xxSuccessful()).isTrue();

        ResponseEntity<String> createRes = restTemplate.exchange("/api/v1/payroll/periods", HttpMethod.POST,
                new HttpEntity<>(Map.of("year", year, "month", month), initHeaders), String.class);
        assertThat(createRes.getStatusCode().is2xxSuccessful())
                .as("create response: %s %s", createRes.getStatusCode(), createRes.getBody())
                .isTrue();
        long periodId = objectMapper.readTree(createRes.getBody()).path("data").path("id").asLong();

        long itemsBefore = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payroll_items WHERE payroll_period_id = ?", Long.class, periodId);
        assertThat(itemsBefore).isGreaterThanOrEqualTo(1L);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch finReady = new CountDownLatch(2);
            CountDownLatch finStart = new CountDownLatch(1);
            var finCall = (java.util.concurrent.Callable<ResponseEntity<String>>) () -> {
                finReady.countDown();
                finStart.await(10, TimeUnit.SECONDS);
                HttpHeaders h = new HttpHeaders();
                h.setBearerAuth(token);
                return restTemplate.exchange("/api/v1/payroll/periods/" + periodId + "/finalize",
                        HttpMethod.POST, new HttpEntity<>(h), String.class);
            };
            var f1 = executor.submit(finCall);
            var f2 = executor.submit(finCall);
            assertThat(finReady.await(10, TimeUnit.SECONDS)).isTrue();
            finStart.countDown();
            ResponseEntity<String> fin1 = f1.get(30, TimeUnit.SECONDS);
            ResponseEntity<String> fin2 = f2.get(30, TimeUnit.SECONDS);
            int finSuccessCount = (fin1.getStatusCode().is2xxSuccessful() ? 1 : 0)
                    + (fin2.getStatusCode().is2xxSuccessful() ? 1 : 0);
            assertThat(finSuccessCount).isEqualTo(1);

            CountDownLatch payReady = new CountDownLatch(2);
            CountDownLatch payStart = new CountDownLatch(1);
            var payCall = (java.util.concurrent.Callable<ResponseEntity<String>>) () -> {
                payReady.countDown();
                payStart.await(10, TimeUnit.SECONDS);
                HttpHeaders h = new HttpHeaders();
                h.setBearerAuth(token);
                return restTemplate.exchange("/api/v1/payroll/periods/" + periodId + "/pay",
                        HttpMethod.POST, new HttpEntity<>(h), String.class);
            };
            var p1 = executor.submit(payCall);
            var p2 = executor.submit(payCall);
            assertThat(payReady.await(10, TimeUnit.SECONDS)).isTrue();
            payStart.countDown();
            ResponseEntity<String> pay1 = p1.get(30, TimeUnit.SECONDS);
            ResponseEntity<String> pay2 = p2.get(30, TimeUnit.SECONDS);
            int paySuccessCount = (pay1.getStatusCode().is2xxSuccessful() ? 1 : 0)
                    + (pay2.getStatusCode().is2xxSuccessful() ? 1 : 0);
            assertThat(paySuccessCount).isEqualTo(1);

            long itemsAfter = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM payroll_items WHERE payroll_period_id = ?", Long.class, periodId);
            assertThat(itemsAfter).isEqualTo(itemsBefore);
            long journalCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM journal_entries WHERE tenant_id = 'default' AND source_type = 'PAYROLL' AND source_id = ?",
                    Long.class, String.valueOf(periodId));
            assertThat(journalCount).isLessThanOrEqualTo(1L);
            long paymentCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM payments WHERE tenant_id = 'default' AND party_type = 'PAYROLL' AND order_reference = ?",
                    Long.class, "PAYROLL-" + year + "-" + String.format("%02d", month));
            assertThat(paymentCount).isEqualTo(1L);
        } finally {
            executor.shutdownNow();
            TransactionTemplate cleanup = new TransactionTemplate(transactionManager);
            cleanup.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            cleanup.execute(status -> {
                jdbcTemplate.update("DELETE FROM payments WHERE tenant_id = 'default' AND order_reference = ?",
                        "PAYROLL-" + year + "-" + String.format("%02d", month));
                jdbcTemplate.update("DELETE FROM payroll_items WHERE payroll_period_id = ?", periodId);
                jdbcTemplate.update("DELETE FROM payroll_periods WHERE id = ?", periodId);
                return null;
            });
        }
    }
}
