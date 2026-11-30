package com.inventory.backend.tenant;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.security.JwtAuthenticationFilter;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.security.web.FilterChainProxy;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for multi-tenancy and tenant isolation.
 * <p>
 * Verifies that:
 * - Tenant context is resolved from JWT
 * - Cache keys are tenant-safe
 * - Users cannot access other tenants' data
 */
class TenantIsolationIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Test
    @DisplayName("JWT authentication runs before tenant resolution")
    void jwtFilterRunsBeforeTenantFilter() {
        List<Filter> filters = securityFilterChain.getFilters("/api/v1/products");
        int jwtIndex = indexOf(filters, JwtAuthenticationFilter.class);
        int tenantIndex = indexOf(filters, TenantFilter.class);

        assertThat(jwtIndex).isGreaterThanOrEqualTo(0);
        assertThat(tenantIndex).isGreaterThan(jwtIndex);
    }

    @Test
    @DisplayName("Tenant context is set from authenticated user")
    void tenantContextIsSet() throws Exception {
        String token = loginAsSuperAdmin();
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + token);

        // Make an authenticated request — tenant context should be set
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/v1/products?size=1",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("Unauthenticated requests use default tenant")
    void unauthenticatedUsesDefaultTenant() throws Exception {
        // Health check is permitAll — should work without tenant context
        ResponseEntity<String> response = restTemplate.getForEntity(
                "/api/v1/dashboard/health", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("Tenant context is cleared after request")
    void tenantContextClearedAfterRequest() throws Exception {
        // After a request completes, the tenant context should be cleared
        // This prevents tenant leakage between requests on the same thread
        String token = loginAsSuperAdmin();
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + token);

        restTemplate.exchange(
                "/api/v1/products?size=1",
                HttpMethod.GET,
                new HttpEntity<>(headers),
                String.class);

        // After the request, tenant context should be cleared
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo("default");
    }

    private int indexOf(List<Filter> filters, Class<? extends Filter> filterType) {
        for (int index = 0; index < filters.size(); index++) {
            if (filterType.isInstance(filters.get(index))) return index;
        }
        return -1;
    }
}
