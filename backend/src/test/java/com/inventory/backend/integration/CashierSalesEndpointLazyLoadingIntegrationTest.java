package com.inventory.backend.integration;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.repository.BranchRepository;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.SaleOrderRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.repository.WarehouseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression: {@code GET /api/v1/sales} as a Cashier must serialize without an
 * open Hibernate session.
 *
 * <p>The cashier-scoped query did not fetch {@code warehouse} or {@code branch},
 * but the DTO mapper reads their names. In production ({@code open-in-view=false})
 * that is a {@code LazyInitializationException} → HTTP 500, while every MockMvc
 * test passed because the test transaction kept the session open. This test
 * therefore goes through real HTTP on a random port: the request runs in its own
 * transaction and the session is closed before the response is written.
 */
class CashierSalesEndpointLazyLoadingIntegrationTest extends BaseIntegrationTest {

    private static final String PASSWORD = "CashierTest#2026";

    @Autowired private TestRestTemplate restTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private SaleOrderRepository saleOrderRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    void cashierSalesListSerializesOutsideTheSession() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "lazy.cashier." + suffix + "@stockflow.local";
        String orderNumber = "SO-LAZY-" + suffix;

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        // Committed outside the test transaction: the HTTP request runs in its
        // own thread/transaction and can only see committed rows.
        Long saleId = tx.execute(status -> {
            Branch branch = branchRepository.findById("default-main").orElseThrow();
            Warehouse warehouse = warehouseRepository
                    .findByBranch_IdAndActiveTrueOrderByIdAsc(branch.getId())
                    .stream().findFirst().orElseThrow();
            User cashier = userRepository.save(User.builder()
                    .username("lazy_cashier_" + suffix)
                    .firstName("Lazy")
                    .lastName("Cashier")
                    .email(email)
                    .passwordHash(passwordEncoder.encode(PASSWORD))
                    .role(roleRepository.findByName("CASHIER").orElseThrow())
                    .status(UserStatus.ACTIVE)
                    .isDeleted(false)
                    .branchEntity(branch)
                    .build());
            SaleOrder sale = SaleOrder.builder()
                    .orderNumber(orderNumber)
                    .customerName("Walk-in")
                    .warehouse(warehouse)
                    .branch(branch)
                    .createdBy(cashier)
                    .totalAmount(new BigDecimal("10.00"))
                    .finalAmount(new BigDecimal("10.00"))
                    .amountPaid(new BigDecimal("10.00"))
                    .paymentStatus("PAID")
                    .status("COMPLETED")
                    .items(new ArrayList<>())
                    .build();
            return saleOrderRepository.save(sale).getId();
        });

        try {
            HttpHeaders json = new HttpHeaders();
            json.setContentType(MediaType.APPLICATION_JSON);
            ResponseEntity<String> login = restTemplate.exchange("/api/v1/auth/login", HttpMethod.POST,
                    new HttpEntity<>(Map.of("identifier", email, "password", PASSWORD), json), String.class);
            assertThat(login.getStatusCode().is2xxSuccessful())
                    .as("login: %s %s", login.getStatusCode(), login.getBody())
                    .isTrue();
            String token = objectMapper.readTree(login.getBody()).path("token").asText();

            HttpHeaders auth = new HttpHeaders();
            auth.setBearerAuth(token);
            ResponseEntity<String> sales = restTemplate.exchange("/api/v1/sales?page=0&size=100",
                    HttpMethod.GET, new HttpEntity<>(auth), String.class);

            assertThat(sales.getStatusCode())
                    .as("cashier sales list must not 500: %s %s", sales.getStatusCode(), sales.getBody())
                    .isEqualTo(HttpStatus.OK);
            assertThat(sales.getBody()).contains(orderNumber);
        } finally {
            tx.execute(status -> {
                saleOrderRepository.deleteById(saleId);
                userRepository.findByEmail(email).ifPresent(userRepository::delete);
                return null;
            });
        }
    }
}
