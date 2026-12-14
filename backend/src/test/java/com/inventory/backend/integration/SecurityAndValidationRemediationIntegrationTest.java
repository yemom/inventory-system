package com.inventory.backend.integration;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.chatbot.ChatbotRetentionService;
import com.inventory.backend.model.*;
import com.inventory.backend.ratelimit.RateLimitFilter;
import com.inventory.backend.repository.*;
import com.inventory.backend.security.JwtAuthenticationFilter;
import com.inventory.backend.tenant.TenantContext;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.backend.ratelimit.RateLimiterService;
import com.inventory.backend.security.CustomUserDetails;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityAndValidationRemediationIntegrationTest extends BaseIntegrationTest {

    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private ChatConversationRepository conversationRepository;
    @Autowired private ChatMessageRepository messageRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private FilterChainProxy securityFilterChain;
    @Autowired private ChatbotRetentionService retentionService;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("SEC-01: Deactivated or deleted user cannot reuse previously issued JWT")
    void disabledOrDeletedUserJwtIsRejected() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Role cashierRole = roleRepository.findByName("CASHIER").orElseThrow();
        String username = "sec_cashier_" + suffix;
        String email = username + "@stockflow.local";
        String rawPassword = "SecTest#2026";

        User user = userRepository.saveAndFlush(User.builder()
                .username(username)
                .firstName("Sec")
                .lastName("Cashier")
                .email(email)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(cashierRole)
                .status(UserStatus.ACTIVE)
                .isDeleted(false)
                .build());

        String token = login(email, rawPassword);

        mockMvc.perform(get("/api/v1/products?size=1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        user.setStatus(UserStatus.INACTIVE);
        userRepository.saveAndFlush(user);

        mockMvc.perform(get("/api/v1/products?size=1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());

        user.setStatus(UserStatus.ACTIVE);
        user.setIsDeleted(true);
        userRepository.saveAndFlush(user);

        mockMvc.perform(get("/api/v1/products?size=1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("SEC-03: RateLimitFilter runs after JwtAuthenticationFilter so per-user identity is resolved")
    void rateLimitFilterRunsAfterJwtFilter() throws Exception {
        List<Filter> filters = securityFilterChain.getFilters("/api/v1/products");
        int jwtIndex = -1;
        int rateLimitIndex = -1;
        for (int i = 0; i < filters.size(); i++) {
            if (filters.get(i) instanceof JwtAuthenticationFilter) {
                jwtIndex = i;
            }
            if (filters.get(i) instanceof RateLimitFilter) {
                rateLimitIndex = i;
            }
        }
        assertThat(jwtIndex).isGreaterThanOrEqualTo(0);
        assertThat(rateLimitIndex).isGreaterThan(jwtIndex);

        RateLimiterService limiter = org.mockito.Mockito.mock(RateLimiterService.class);
        org.mockito.Mockito.when(limiter.isAllowed(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new RateLimiterService.RateLimitResult(true, 10, 0));
        org.mockito.Mockito.when(limiter.getCapacity(org.mockito.ArgumentMatchers.any())).thenReturn(120L);

        RateLimitFilter filter = new RateLimitFilter(limiter, new ObjectMapper());
        ReflectionTestUtils.setField(filter, "rateLimitEnabled", true);
        ReflectionTestUtils.setField(filter, "trustProxyHeaders", false);

        User activeUser = User.builder()
                .id(42L)
                .username("rl_cashier")
                .email("rl@stockflow.local")
                .passwordHash("x")
                .status(UserStatus.ACTIVE)
                .role(roleRepository.findByName("CASHIER").orElseThrow())
                .build();
        CustomUserDetails principal = new CustomUserDetails(activeUser);
        var prevAuth = SecurityContextHolder.getContext().getAuthentication();
        try {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));

            MockHttpServletRequest apiReq = new MockHttpServletRequest("GET", "/api/v1/products");
            filter.doFilter(apiReq, new MockHttpServletResponse(), new MockFilterChain());
            org.mockito.Mockito.verify(limiter).isAllowed(
                    "rate:api:user:" + principal.getUsername(), RateLimiterService.RateLimitType.API);

            SecurityContextHolder.clearContext();
            MockHttpServletRequest loginReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            loginReq.setRemoteAddr("10.10.10.10");
            loginReq.addHeader("X-Forwarded-For", "198.51.100.99");
            filter.doFilter(loginReq, new MockHttpServletResponse(), new MockFilterChain());
            org.mockito.Mockito.verify(limiter).isAllowed(
                    "rate:login:ip:10.10.10.10", RateLimiterService.RateLimitType.LOGIN);
        } finally {
            SecurityContextHolder.getContext().setAuthentication(prevAuth);
        }
    }

    @Test
    @DisplayName("SEC-04: Unsupported file extension or MIME type is rejected on receipt upload")
    void receiptUploadRejectsDangerousExtensions() throws Exception {
        String token = loginAsSuperAdmin();
        MockMultipartFile htmlFile = new MockMultipartFile(
                "file", "payload.html", "text/html", "<script>alert(1)</script>".getBytes());

        mockMvc.perform(multipart("/api/v1/tax/receipts")
                        .file(htmlFile)
                        .param("amount", "100.00")
                        .param("treatment", "STANDARD")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("SEC-05 & SEC-08: Payment validation DTOs and invalid sort parameters return 400 cleanly")
    void paymentDtosAndInvalidSortReturn400() throws Exception {
        String token = loginAsSuperAdmin();

        mockMvc.perform(get("/api/v1/products?sort=nonExistentColumnXYZ,asc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY_PARAMETER"));

        mockMvc.perform(post("/api/v1/payments/sales/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/payments/refunds")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("amount", -5))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        Customer cust = customerRepository.saveAndFlush(Customer.builder()
                .customerNumber("CUST-VAL-" + UUID.randomUUID().toString().substring(0, 6))
                .name("Validation Customer")
                .status(CustomerStatus.ACTIVE)
                .build());

        mockMvc.perform(put("/api/v1/customers/" + cust.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"NOT_A_REAL_STATUS\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("REL-01: ChatbotRetentionService purges expired conversations across provisioned non-default tenants")
    void chatbotRetentionPurgeCleansProvisionedTenants() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String tenantId = "org_ret_" + suffix;
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        try {
            tx.executeWithoutResult(status -> {
                Organization org = new Organization();
                org.setTenantId(tenantId);
                org.setName("Retention Org " + suffix);
                org.setSlug("retention-org-" + suffix);
                org.setActive(true);
                organizationRepository.saveAndFlush(org);
            });

            final Long[] convIdHolder = new Long[1];
            TenantContext.runAs(tenantId, () -> tx.executeWithoutResult(status -> {
                ChatConversation conv = conversationRepository.saveAndFlush(ChatConversation.builder()
                        .actorType(ChatConversation.ActorType.STAFF)
                        .actorId(777777L)
                        .title("Expired Multi-Tenant")
                        .expiresAt(LocalDate.now().minusDays(2).atStartOfDay())
                        .build());
                messageRepository.saveAndFlush(ChatMessage.builder()
                        .conversation(conv)
                        .role(ChatMessage.Role.USER)
                        .content("tenant chat")
                        .build());
                convIdHolder[0] = conv.getId();
            }));
            Long convId = convIdHolder[0];

            retentionService.purgeExpired();

            final boolean[] stillPresentHolder = new boolean[1];
            TenantContext.runAs(tenantId, () -> tx.executeWithoutResult(status ->
                    stillPresentHolder[0] = conversationRepository.findById(convId).isPresent()));
            assertThat(stillPresentHolder[0]).isFalse();
        } finally {
            tx.executeWithoutResult(status -> {
                jdbcTemplate.update("DELETE FROM chat_messages WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM chat_conversations WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM audit_logs WHERE tenant_id = ?", tenantId);
                jdbcTemplate.update("DELETE FROM organizations WHERE tenant_id = ?", tenantId);
            });
        }
    }
}
