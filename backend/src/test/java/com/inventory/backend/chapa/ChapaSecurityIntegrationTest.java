package com.inventory.backend.chapa;

import com.inventory.backend.base.BaseIntegrationTest;
import com.inventory.backend.model.Role;
import com.inventory.backend.model.User;
import com.inventory.backend.model.UserStatus;
import com.inventory.backend.repository.RoleRepository;
import com.inventory.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Security: authentication, PAYMENT_CREATE / PAYMENT_READ enforcement, webhook
 * signature rejection, minimal public exception for webhook+callback only.
 */
@SpringBootTest(properties = {
        "chapa.enabled=true",
        "chapa.mode=sandbox",
        "chapa.secret-key=CHASECK_TEST-fake-not-real",
        "chapa.callback-url=http://localhost:8081/api/v1/payments/chapa/callback",
        "chapa.return-url=http://localhost:3000/payments/chapa/return",
        "chapa.webhook-secret=test-webhook-secret"
})
class ChapaSecurityIntegrationTest extends BaseIntegrationTest {

    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;
    @Autowired PasswordEncoder passwordEncoder;

    private static final String INIT_BODY = """
            {"saleOrderId":1,"amount":10.00,"currency":"ETB"}""";

    // ---------- authentication ----------

    @Test
    void initialize_unauthenticated_401() throws Exception {
        mockMvc.perform(post("/api/v1/payments/chapa/initialize")
                        .contentType(MediaType.APPLICATION_JSON).content(INIT_BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void verify_unauthenticated_401() throws Exception {
        mockMvc.perform(get("/api/v1/payments/chapa/verify/SF-x")).andExpect(status().isUnauthorized());
    }

    @Test
    void status_unauthenticated_401() throws Exception {
        mockMvc.perform(get("/api/v1/payments/chapa/status")).andExpect(status().isUnauthorized());
    }

    // ---------- permission enforcement ----------

    @Test
    void initialize_withoutPaymentCreate_403() throws Exception {
        String token = loginAsUserWithout("PAYMENT_CREATE", "NO_PAY_USER_1");
        mockMvc.perform(post("/api/v1/payments/chapa/initialize")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(INIT_BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    void verify_withoutPaymentRead_403() throws Exception {
        String token = loginAsUserWithout("PAYMENT_READ", "NO_PAY_USER_2");
        mockMvc.perform(get("/api/v1/payments/chapa/verify/SF-x")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void paymentManagement_notMadePublic_byWebhookException() throws Exception {
        // webhook exception must NOT open payment management endpoints
        mockMvc.perform(post("/api/v1/payments/chapa/webhook-x")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/payments/sales/1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":1}"))
                .andExpect(status().isUnauthorized());
    }

    // ---------- webhook authenticity ----------

    @Test
    void webhook_publicButRejectsInvalidSignature_401() throws Exception {
        mockMvc.perform(post("/api/v1/payments/chapa/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"charge.success\",\"tx_ref\":\"SF-x\"}")
                        .header("x-chapa-signature", "deadbeef")
                        .header("chapa-signature", "deadbeef"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void webhook_missingSignature_401() throws Exception {
        mockMvc.perform(post("/api/v1/payments/chapa/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"charge.success\",\"tx_ref\":\"SF-x\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void callback_isPublicButDoesNotTrustQueryStatus() throws Exception {
        // public GET, but 'status=success' query is ignored; nothing credited; 200 always
        mockMvc.perform(get("/api/v1/payments/chapa/callback")
                        .param("trx_ref", "SF-nonexistent")
                        .param("status", "success"))
                .andExpect(status().isOk());
    }

    // ---------- valid webhook signature (documented algorithm) ----------

    @Test
    void webhook_validChapaSignature_accepted() throws Exception {
        String secret = "test-webhook-secret";
        String body = "{\"event\":\"charge.success\",\"tx_ref\":\"SF-unknown\",\"status\":\"success\"}";
        // documented: hex(HMAC_SHA256(secret, secret)) in chapa-signature header
        String sig = ChapaWebhookSignatureVerifier.hmacSha256Hex(secret, secret);
        // unknown tx_ref -> acknowledged 200, nothing credited, nothing leaked
        mockMvc.perform(post("/api/v1/payments/chapa/webhook")
                        .contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("chapa-signature", sig))
                .andExpect(status().isOk());
    }

    @Test
    void webhook_validXChapaSignature_accepted() throws Exception {
        String secret = "test-webhook-secret";
        String body = "{\"event\":\"charge.success\",\"tx_ref\":\"SF-unknown\",\"status\":\"success\"}";
        // documented: hex(HMAC_SHA256(secret, payload)) in x-chapa-signature header
        String sig = ChapaWebhookSignatureVerifier.hmacSha256Hex(secret, body);
        mockMvc.perform(post("/api/v1/payments/chapa/webhook")
                        .contentType(MediaType.APPLICATION_JSON).content(body)
                        .header("x-chapa-signature", sig))
                .andExpect(status().isOk());
    }

    // ---------- helpers ----------

    private String loginAsUserWithout(String missingPermission, String username) throws Exception {
        String roleName = "ROLE_" + username;
        // role with NO permissions (and not SUPER_ADMIN)
        Role role = roleRepository.findByName(roleName).orElseGet(() ->
                roleRepository.save(Role.builder().name(roleName).permissions(Set.of()).build()));
        String password = "TestPass123!";
        userRepository.save(User.builder()
                .username(username).firstName("No").lastName("Perm")
                .email(username.toLowerCase() + "@example.com")
                .passwordHash(passwordEncoder.encode(password)).role(role).status(UserStatus.ACTIVE).build());
        return login(username.toLowerCase() + "@example.com", password);
    }
}
