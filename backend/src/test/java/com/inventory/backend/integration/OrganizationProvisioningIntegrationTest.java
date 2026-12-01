package com.inventory.backend.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.dto.BranchCreateRequest;
import com.inventory.backend.dto.OrganizationProvisionRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

class OrganizationProvisioningIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void provisionsOrganizationAdminAndTenantScopedBranches() throws Exception {
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        String email = "owner-" + suffix + "@example.test";
        String password = "Unique-Org-Password-" + suffix + "-9!";
        OrganizationProvisionRequest request = new OrganizationProvisionRequest(
                "Example Organization " + suffix, "example-" + suffix, "ETB", "Africa/Addis_Ababa",
                "owner_" + suffix, email, "Example", "Owner", password);

        ResponseEntity<String> provision = restTemplate.exchange("/api/v1/organizations", HttpMethod.POST,
                new HttpEntity<>(objectMapper.writeValueAsString(request), authorizedJsonHeaders(loginAsSuperAdmin())),
                String.class);
        assertThat(provision.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode provisioned = objectMapper.readTree(provision.getBody());
        String tenantId = provisioned.path("tenantId").asText();
        assertThat(tenantId).isNotBlank();
        assertThat(provision.getBody()).doesNotContain(password);

        String tenantAdminToken = login(email, password);

        ResponseEntity<String> posContext = restTemplate.exchange("/api/v1/sales/pos-context", HttpMethod.GET,
                new HttpEntity<>(authHeader(tenantAdminToken)), String.class);
        assertThat(posContext.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(posContext.getBody()).contains("Main Branch", "example-" + suffix + " Main Warehouse");

        ResponseEntity<String> currentOrganization = restTemplate.exchange("/api/v1/organizations/current",
                HttpMethod.GET, new HttpEntity<>(authHeader(tenantAdminToken)), String.class);
        assertThat(currentOrganization.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(objectMapper.readTree(currentOrganization.getBody()).path("tenantId").asText())
                .isEqualTo(tenantId);

        BranchCreateRequest branch = new BranchCreateRequest("NORTH", "North Branch", "North District", null);
        ResponseEntity<String> createdBranch = restTemplate.exchange("/api/v1/organizations/branches",
                HttpMethod.POST, new HttpEntity<>(objectMapper.writeValueAsString(branch), authorizedJsonHeaders(tenantAdminToken)),
                String.class);
        assertThat(createdBranch.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String northBranchId = objectMapper.readTree(createdBranch.getBody()).path("id").asText();

        org.springframework.http.HttpHeaders northHeaders = authorizedJsonHeaders(tenantAdminToken);
        northHeaders.set("X-Branch-Id", northBranchId);
        ResponseEntity<String> northWarehouse = restTemplate.exchange("/api/v1/warehouses", HttpMethod.POST,
                new HttpEntity<>(objectMapper.writeValueAsString(java.util.Map.of(
                        "name", "North Warehouse " + suffix, "location", "North District")), northHeaders),
                String.class);
        assertThat(northWarehouse.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> northWarehouses = restTemplate.exchange("/api/v1/warehouses", HttpMethod.GET,
                new HttpEntity<>(northHeaders), String.class);
        assertThat(northWarehouses.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(northWarehouses.getBody()).contains("North Warehouse " + suffix)
                .doesNotContain("example-" + suffix + " Main Warehouse");

        ResponseEntity<String> mainWarehouses = restTemplate.exchange("/api/v1/warehouses", HttpMethod.GET,
                new HttpEntity<>(authHeader(tenantAdminToken)), String.class);
        assertThat(mainWarehouses.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(mainWarehouses.getBody()).contains("example-" + suffix + " Main Warehouse")
                .doesNotContain("North Warehouse " + suffix);

        ResponseEntity<String> branches = restTemplate.exchange("/api/v1/organizations/branches",
                HttpMethod.GET, new HttpEntity<>(authHeader(tenantAdminToken)), String.class);
        assertThat(branches.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(branches.getBody()).contains("MAIN", "NORTH", tenantId);
    }

    private org.springframework.http.HttpHeaders authorizedJsonHeaders(String token) {
        org.springframework.http.HttpHeaders headers = authHeader(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
