package com.inventory.backend.chapa;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Known test vectors generated independently (Node crypto, HMAC-SHA256 hex)
 * to pin the exact documented Chapa webhook algorithm. No real secrets.
 */
class ChapaWebhookSignatureVerifierTest {

    private static final String SECRET = "test-webhook-secret";

    // Independently generated known vectors (Node: crypto.createHmac('sha256',secret).update(m).digest('hex'))
    private static final String EXPECTED_CHAPA_SIG = "ac536b9343f0dd1dc02e60d19da402b9a9f941bbae17fa3b014bc26b8d1479e2";
    private static final String PAYLOAD =
            "{\"event\":\"charge.success\",\"tx_ref\":\"SF-abc123\",\"reference\":\"AP123\",\"status\":\"success\",\"amount\":\"100.00\",\"currency\":\"ETB\"}";
    private static final String EXPECTED_X_CHAPA_SIG = "d83aa91f1640d8f68d3fe54c7a88ecb0375043f42737966b80cc9b95c4b0c6e9";

    private ChapaWebhookSignatureVerifier verifier(String webhookSecret, String chapaSecret) {
        ChapaProperties p = new ChapaProperties();
        p.setWebhookSecret(webhookSecret);
        p.setSecretKey(chapaSecret);
        return new ChapaWebhookSignatureVerifier(p, new ObjectMapper());
    }

    @Test
    void hmacSha256HexMatchesKnownVector() {
        assertEquals(EXPECTED_CHAPA_SIG, ChapaWebhookSignatureVerifier.hmacSha256Hex(SECRET, SECRET));
        assertEquals(EXPECTED_X_CHAPA_SIG, ChapaWebhookSignatureVerifier.hmacSha256Hex(SECRET, PAYLOAD));
    }

    @Test
    void chapaSignatureHeader_validSecretSignedWithSecret_accepted() {
        var v = verifier(SECRET, null);
        assertDoesNotThrow(() -> v.verify("anything", EXPECTED_CHAPA_SIG, null));
    }

    @Test
    void xChapaSignatureHeader_rawBodyPayload_accepted() {
        var v = verifier(SECRET, null);
        assertDoesNotThrow(() -> v.verify(PAYLOAD, null, EXPECTED_X_CHAPA_SIG));
    }

    @Test
    void xChapaSignatureHeader_jsonStringifyPayload_accepted() {
        // Chapa documents HMAC over JSON.stringify(body); whitespace differences in raw body tolerated
        var v = verifier(SECRET, null);
        String spaced = "{ \"event\": \"charge.success\", \"tx_ref\": \"SF-abc123\", \"reference\": \"AP123\","
                + " \"status\": \"success\", \"amount\": \"100.00\", \"currency\": \"ETB\" }";
        // raw signature over the compact form must match compact re-serialization
        String compactSig = ChapaWebhookSignatureVerifier.hmacSha256Hex(SECRET, PAYLOAD);
        assertDoesNotThrow(() -> v.verify(spaced, null, compactSig));
    }

    @Test
    void eitherHeaderValid_sufficient() {
        var v = verifier(SECRET, null);
        // chapa-signature valid, x-chapa-signature garbage -> still accepted
        assertDoesNotThrow(() -> v.verify(PAYLOAD, EXPECTED_CHAPA_SIG, "deadbeef"));
        // x-chapa-signature valid, chapa-signature garbage -> still accepted
        assertDoesNotThrow(() -> v.verify(PAYLOAD, "deadbeef", EXPECTED_X_CHAPA_SIG));
    }

    @Test
    void invalidSignature_rejected() {
        var v = verifier(SECRET, null);
        assertThrows(ChapaWebhookSecurityException.class, () -> v.verify(PAYLOAD, "deadbeef", "deadbeef"));
        assertThrows(ChapaWebhookSecurityException.class, () -> v.verify(PAYLOAD.replace("100.00", "200.00"), null, EXPECTED_X_CHAPA_SIG));
    }

    @Test
    void missingSignatures_rejected() {
        var v = verifier(SECRET, null);
        assertThrows(ChapaWebhookSecurityException.class, () -> v.verify(PAYLOAD, null, null));
        assertThrows(ChapaWebhookSecurityException.class, () -> v.verify(PAYLOAD, "", ""));
    }

    @Test
    void noSecretConfigured_rejected_failSafe() {
        var v = verifier("", "");
        assertThrows(ChapaWebhookSecurityException.class, () -> v.verify(PAYLOAD, EXPECTED_CHAPA_SIG, null));
    }

    @Test
    void chapaSecretKeyFallback_signsWebhook() {
        // Chapa's documented example signs with the Chapa secret key
        var v = verifier("", SECRET);
        assertDoesNotThrow(() -> v.verify("anything", EXPECTED_CHAPA_SIG, null));
    }

    @Test
    void constantTimeCompare() {
        assertTrue(ChapaWebhookSignatureVerifier.constantTimeEquals("abc", "ABC"));
        assertFalse(ChapaWebhookSignatureVerifier.constantTimeEquals("abc", "abd"));
        assertFalse(ChapaWebhookSignatureVerifier.constantTimeEquals(null, "abc"));
        assertFalse(ChapaWebhookSignatureVerifier.constantTimeEquals("abc", null));
    }
}
