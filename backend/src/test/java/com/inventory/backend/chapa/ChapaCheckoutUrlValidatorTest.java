package com.inventory.backend.chapa;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Strict checkout-URL validation; no substring matching; trusted exact host. */
class ChapaCheckoutUrlValidatorTest {

    @Test
    void validChapaCheckoutUrl_accepted() {
        assertTrue(ChapaCheckoutUrlValidator.isSafeCheckoutUrl(
                "https://checkout.chapa.co/checkout/payment/abc123"));
        assertTrue(ChapaCheckoutUrlValidator.isSafeCheckoutUrl(
                "https://checkout.chapa.co/checkout/payment/abc123?x=1"));
        assertTrue(ChapaCheckoutUrlValidator.isSafeCheckoutUrl(
                "https://checkout.chapa.co:443/checkout/payment/abc"));
        assertTrue(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://chapa.co/checkout/x"));
    }

    @Test
    void http_rejected() {
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("http://checkout.chapa.co/checkout/payment/x"));
    }

    @Test
    void malformed_rejected() {
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("not a url"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout chapa.co/x"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("ht!tp://checkout.chapa.co"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout.chapa.co\\@evil.com/"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl(""));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl(null));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("javascript:alert(1)"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("//checkout.chapa.co/x")); // scheme-relative
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("data:text/html,x"));
    }

    @Test
    void invalidHosts_rejected() {
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://evil.example.com/checkout/payment/x"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout.chapa.co.evil.com/x")); // suffix
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://evil-checkout.chapa.co/x")); // not exact
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout.chapa.co.attacker.io/x"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://notcheckout.chapa.co/x"));
    }

    @Test
    void maliciousSubdomains_rejected() {
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://evil.checkout.chapa.co/x")); // subdomain
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout.chapa.co.evil.com/x"));
    }

    @Test
    void userInfo_rejected() {
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://evil.com@checkout.chapa.co/x"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout.chapa.co@evil.com/x"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://user:pass@checkout.chapa.co/x"));
    }

    @Test
    void unexpectedPorts_rejected() {
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout.chapa.co:8080/x"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout.chapa.co:80/x"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout.chapa.co:444/x"));
        assertTrue(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout.chapa.co:443/x"));
    }

    @Test
    void unsafeSchemes_rejected() {
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("ftp://checkout.chapa.co/x"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("file:///etc/passwd"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("javascript://checkout.chapa.co/x"));
    }

    @Test
    void noSubstringMatching_caseInsensitiveHost() {
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://xxcheckout.chapa.co/x"));
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://checkout.chapa.co.xx/x"));
        assertTrue(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://CHECKOUT.CHAPA.CO/x"));
    }

    @Test
    void explicitTrustedHost_allowed_whenConfigured() {
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://pay.example.com/x"));
        assertTrue(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://pay.example.com/x",
                ChapaCheckoutUrlValidator.trustedHosts(List.of("pay.example.com"))));
        // still exact, https, no userinfo/port
        assertFalse(ChapaCheckoutUrlValidator.isSafeCheckoutUrl("https://evil.pay.example.com/x",
                ChapaCheckoutUrlValidator.trustedHosts(List.of("pay.example.com"))));
    }
}
