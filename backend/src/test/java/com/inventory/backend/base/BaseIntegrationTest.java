package com.inventory.backend.base;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventory.backend.dto.AuthRequest;
import com.inventory.backend.dto.AuthResponse;
import org.springframework.beans.factory.annotation.Autowired;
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
