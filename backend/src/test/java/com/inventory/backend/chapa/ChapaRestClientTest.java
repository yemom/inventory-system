package com.inventory.backend.chapa;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/**
 * Deterministic tests of the real Chapa HTTP contract using Spring's
 * {@link MockRestServiceServer}. No test calls real Chapa. No real secrets.
 */
class ChapaRestClientTest {

    private static final String TEST_KEY = ChapaProperties.TEST_SECRET_KEY_PREFIX + "fake-test-key";

    private ChapaProperties props() {
        ChapaProperties p = new ChapaProperties();
        p.setEnabled(true);
        p.setMode(ChapaProperties.MODE_SANDBOX);
        p.setSecretKey(TEST_KEY);
        p.setBaseUrl(ChapaProperties.OFFICIAL_BASE_URL);
        p.setCallbackUrl("http://localhost:8081/api/v1/payments/chapa/callback");
        p.setReturnUrl("http://localhost:3000/payments/chapa/return");
        return p;
    }

    private ChapaInitializeRequest req() {
        return new ChapaInitializeRequest("100.00", "ETB", "customer@example.com",
                "Test", "Customer", "0912345678", "SF-abc123",
                "http://localhost:8081/api/v1/payments/chapa/callback",
                "http://localhost:3000/payments/chapa/return?tx_ref=SF-abc123",
                new ChapaInitializeRequest.Customization("title", "desc"));
    }

    // ---- request construction ----

    @Test
    void initialize_constructsOfficialChapaRequest_withBearerAuth() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());

        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/initialize"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + TEST_KEY))
                .andExpect(header("Content-Type", MediaType.APPLICATION_JSON_VALUE))
                // official documented field names + amount as string
                .andExpect(jsonPath("$.amount").value("100.00"))
                .andExpect(jsonPath("$.currency").value("ETB"))
                .andExpect(jsonPath("$.email").value("customer@example.com"))
                .andExpect(jsonPath("$.first_name").value("Test"))
                .andExpect(jsonPath("$.last_name").value("Customer"))
                .andExpect(jsonPath("$.phone_number").value("0912345678"))
                .andExpect(jsonPath("$.tx_ref").value("SF-abc123"))
                .andExpect(jsonPath("$.callback_url").value("http://localhost:8081/api/v1/payments/chapa/callback"))
                .andExpect(jsonPath("$.return_url").value("http://localhost:3000/payments/chapa/return?tx_ref=SF-abc123"))
                .andRespond(withSuccess(
                        "{\"message\":\"Transaction initialized successfully\",\"status\":\"success\","
                                + "\"data\":{\"checkout_url\":\"https://checkout.chapa.co/checkout/payment/abc123\"}}",
                        MediaType.APPLICATION_JSON));

        ChapaInitializeResponse res = client.initializeTransaction(req());
        assertTrue(res.isSuccessfulInitialization());
        assertEquals("https://checkout.chapa.co/checkout/payment/abc123", res.checkoutUrl());
        server.verify();
    }

    @Test
    void initialize_doesNotSendNullPhoneNumber() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/initialize"))
                .andExpect(jsonPath("$.phone_number").doesNotExist())
                .andRespond(withSuccess(
                        "{\"status\":\"success\",\"data\":{\"checkout_url\":\"https://checkout.chapa.co/checkout/payment/x\"}}",
                        MediaType.APPLICATION_JSON));
        ChapaInitializeRequest r = req();
        ChapaInitializeRequest noPhone = new ChapaInitializeRequest(r.amount(), r.currency(), r.email(),
                r.firstName(), r.lastName(), null, r.txRef(), r.callbackUrl(), r.returnUrl(), r.customization());
        client.initializeTransaction(noPhone);
        server.verify();
    }

    // ---- configuration fail-safe ----

    @Test
    void initialize_missingSecretKey_failsSafe_noCall() {
        ChapaProperties p = props();
        p.setSecretKey("");
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(p, builder.build());
        assertThrows(ChapaConfigurationException.class, () -> client.initializeTransaction(req()));
        server.verify(); // no request was made
    }

    @Test
    void initialize_chapaDisabled_failsSafe() {
        ChapaProperties p = props();
        p.setEnabled(false);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(p, builder.build());
        assertThrows(ChapaConfigurationException.class, () -> client.initializeTransaction(req()));
        server.verify();
    }

    // ---- successful initialization ----

    @Test
    void initialize_unknownFieldsIgnored() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/initialize"))
                .andRespond(withSuccess(
                        "{\"status\":\"success\",\"message\":\"ok\",\"data\":{\"checkout_url\":\"https://checkout.chapa.co/checkout/payment/x\",\"future\":1},\"x\":2}",
                        MediaType.APPLICATION_JSON));
        assertTrue(client.initializeTransaction(req()).isSuccessfulInitialization());
        server.verify();
    }

    // ---- Chapa rejection / invalid response ----

    @Test
    void initialize_chapaRejection400_throwsApiExceptionWithSanitizedMessage() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/initialize"))
                .andRespond(withBadRequest().body("{\"status\":\"failed\",\"message\":\"invalid key Bearer CHASECK_TEST-secret123\"}"));
        ChapaApiException e = assertThrows(ChapaApiException.class, () -> client.initializeTransaction(req()));
        assertEquals(400, e.getHttpStatus());
        assertTrue(e.getMessage().contains("invalid key"));
        assertFalse(e.getMessage().contains("secret123"));
        server.verify();
    }

    @Test
    void initialize_chapaServerError500_throws_notRetried() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        // exactly ONE expectation; a retry would make the test fail
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/initialize"))
                .andRespond(withServerError());
        // 5xx ambiguous; not retried
        ChapaInitializationException e5 = assertThrows(ChapaInitializationException.class, () -> client.initializeTransaction(req()));
        assertTrue(e5.isAmbiguous());
        server.verify();
    }

    @Test
    void initialize_invalidResponse_throws() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/initialize"))
                .andRespond(withSuccess("{\"status\":\"failed\",\"message\":\"nope\"}", MediaType.APPLICATION_JSON));
        assertThrows(ChapaInitializationException.class, () -> client.initializeTransaction(req()));
        server.verify();
    }

    @Test
    void initialize_missingCheckoutUrl_throws() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/initialize"))
                .andRespond(withSuccess("{\"status\":\"success\",\"data\":{}}", MediaType.APPLICATION_JSON));
        assertThrows(ChapaInitializationException.class, () -> client.initializeTransaction(req()));
        server.verify();
    }

    @Test
    void initialize_unsafeCheckoutUrl_rejected() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/initialize"))
                .andRespond(withSuccess(
                        "{\"status\":\"success\",\"data\":{\"checkout_url\":\"http://evil.example/x\"}}",
                        MediaType.APPLICATION_JSON));
        assertThrows(ChapaInitializationException.class, () -> client.initializeTransaction(req()));
        server.verify();
    }

    @Test
    void initialize_networkFailure_throws_notRetried_notCompleted() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/initialize"))
                .andRespond(request -> { throw new IOException("connect timeout"); });
        assertThrows(ChapaInitializationException.class, () -> client.initializeTransaction(req()));
        server.verify();
    }

    // ---- verification ----

    @Test
    void verify_success_parsesDocumentedResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/verify/SF-abc123"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer " + TEST_KEY))
                .andRespond(withSuccess("""
                        {"message":"Payment details","status":"success","data":{
                          "first_name":"Test","last_name":"Customer","email":"customer@example.com",
                          "currency":"ETB","amount":"100.00","charge":"3.50","mode":"test","method":"telebirr",
                          "type":"API","status":"success","reference":"AP123","tx_ref":"SF-abc123",
                          "customization":{},"meta":null,
                          "created_at":"2024-01-01T00:00:00.000000Z","updated_at":"2024-01-01T00:00:01.000000Z"}}
                        """, MediaType.APPLICATION_JSON));
        ChapaVerifyResponse res = client.verifyTransaction("SF-abc123");
        assertTrue(res.apiSucceeded());
        assertEquals("success", res.data().status());
        assertEquals("SF-abc123", res.data().txRef());
        assertEquals("100.00", res.data().amount());
        assertEquals("ETB", res.data().currency());
        assertEquals("AP123", res.data().reference());
        assertEquals("test", res.data().mode());
        server.verify();
    }

    @Test
    void verify_rejectedTxRef_4xx_unavailable_notRetried() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/verify/nope"))
                .andRespond(withBadRequest());
        assertThrows(ChapaVerificationUnavailableException.class, () -> client.verifyTransaction("nope"));
        server.verify(); // exactly one attempt; 4xx never retried
    }

    @Test
    void verify_serverError_retried_bounded_thenUnavailable() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaProperties p = props();
        p.setVerifyMaxAttempts(2);
        ChapaRestClient client = new ChapaRestClient(p, builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/verify/SF-x")).andRespond(withServerError());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/verify/SF-x")).andRespond(withServerError());
        assertThrows(ChapaVerificationUnavailableException.class, () -> client.verifyTransaction("SF-x"));
        server.verify(); // exactly verifyMaxAttempts attempts
    }

    @Test
    void verify_transientThenSuccess_retrySafe() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaProperties p = props();
        p.setVerifyMaxAttempts(2);
        ChapaRestClient client = new ChapaRestClient(p, builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/verify/SF-x")).andRespond(withServerError());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/verify/SF-x"))
                .andRespond(withSuccess(
                        "{\"status\":\"success\",\"data\":{\"status\":\"success\",\"tx_ref\":\"SF-x\",\"amount\":\"1.00\",\"currency\":\"ETB\"}}",
                        MediaType.APPLICATION_JSON));
        ChapaVerifyResponse res = client.verifyTransaction("SF-x");
        assertTrue(res.apiSucceeded());
        server.verify();
    }

    @Test
    void verify_emptyResponse_unavailable() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/verify/SF-x"))
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        // empty body -> null -> unavailable (retried bounded, then throw)
        assertThrows(ChapaVerificationUnavailableException.class, () -> client.verifyTransaction("SF-x"));
    }

    @Test
    void verify_unknownStatus_isReturned_notTrusted() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ChapaRestClient client = new ChapaRestClient(props(), builder.build());
        server.expect(requestTo(ChapaProperties.OFFICIAL_BASE_URL + "/transaction/verify/SF-x"))
                .andRespond(withSuccess(
                        "{\"status\":\"success\",\"data\":{\"status\":\"SOMETHING_NEW\",\"tx_ref\":\"SF-x\",\"amount\":\"1.00\",\"currency\":\"ETB\"}}",
                        MediaType.APPLICATION_JSON));
        ChapaVerifyResponse res = client.verifyTransaction("SF-x");
        assertTrue(res.apiSucceeded());
        assertEquals("SOMETHING_NEW", res.data().status());
        assertEquals(ChapaTransaction.Status.UNKNOWN, ChapaStatusMapper.toInternal(res.data().status()));
        server.verify();
    }
}

