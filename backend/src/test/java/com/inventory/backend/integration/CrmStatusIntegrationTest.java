package com.inventory.backend.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * CRM status-change contract for leads and quotations.
 *
 * <p>Covers the typed {@code CrmStatusRequest} boundary: a valid change, a
 * blank status (Bean Validation), an unknown status value (service rule), a
 * converted lead (illegal transition), unknown records, and the security
 * envelope (401 anonymous, 403 without the permission).
 */
class CrmStatusIntegrationTest extends BaseIntegrationTest {

    private static final String STAFF_PASSWORD = "CrmStatus#2026";
    private static final String STAFF_EMAIL = "inventory.crmtest@stockflow.local";

    @Autowired private ObjectMapper json;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private String adminToken;
    private Long leadId;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = loginAsSuperAdmin();
        MvcResult created = mockMvc.perform(post("/api/v1/crm/leads")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("contactName", "CRM Status Test"))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode data = json.readTree(created.getResponse().getContentAsString()).path("data");
        leadId = data.path("id").asLong();
    }

    private String leadStatusBody(String status) throws Exception {
        return json.writeValueAsString(Map.of("status", status));
    }

    @Test
    void validLeadStatusChangeIsPersisted() throws Exception {
        mockMvc.perform(patch("/api/v1/crm/leads/" + leadId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(leadStatusBody("QUALIFIED")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("QUALIFIED"));
    }

    @Test
    void blankStatusIsRejectedByValidation() throws Exception {
        mockMvc.perform(patch("/api/v1/crm/leads/" + leadId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(leadStatusBody("")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void missingBodyIsRejected() throws Exception {
        mockMvc.perform(patch("/api/v1/crm/leads/" + leadId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void unknownStatusValueIsRejected() throws Exception {
        mockMvc.perform(patch("/api/v1/crm/leads/" + leadId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(leadStatusBody("NOT_A_REAL_STATUS")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void convertedLeadCannotReturnToThePipeline() throws Exception {
        mockMvc.perform(post("/api/v1/crm/leads/" + leadId + "/convert")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", "Converted opportunity"))))
                .andExpect(status().isCreated());

        mockMvc.perform(patch("/api/v1/crm/leads/" + leadId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(leadStatusBody("NEW")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void unknownLeadIsRejected() throws Exception {
        mockMvc.perform(patch("/api/v1/crm/leads/999999/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(leadStatusBody("QUALIFIED")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void anonymousRequestIsUnauthorized() throws Exception {
        mockMvc.perform(patch("/api/v1/crm/leads/" + leadId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(leadStatusBody("QUALIFIED")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedStaffWithoutPermissionIsForbidden() throws Exception {
        String staffToken = loginAsInventoryStaffWithoutCrmUpdate();

        mockMvc.perform(patch("/api/v1/crm/leads/" + leadId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(leadStatusBody("QUALIFIED")))
                .andExpect(status().isForbidden());
    }

    @Test
    void quotationStatusInvalidValueIsRejected() throws Exception {
        mockMvc.perform(patch("/api/v1/crm/quotations/999999/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(leadStatusBody("SENT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    private String loginAsInventoryStaffWithoutCrmUpdate() throws Exception {
        Role role = roleRepository.findByName("INVENTORY_STAFF").orElseThrow();
        if (userRepository.findByEmail(STAFF_EMAIL).isEmpty()) {
            userRepository.save(User.builder()
                    .username("inventory_crmtest")
                    .firstName("Inventory")
                    .lastName("Tester")
                    .email(STAFF_EMAIL)
                    .passwordHash(passwordEncoder.encode(STAFF_PASSWORD))
                    .role(role)
                    .status(UserStatus.ACTIVE)
                    .isDeleted(false)
                    .build());
        }
        return login(STAFF_EMAIL, STAFF_PASSWORD);
    }
}
