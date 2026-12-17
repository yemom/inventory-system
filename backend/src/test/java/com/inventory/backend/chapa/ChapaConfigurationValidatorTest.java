package com.inventory.backend.chapa;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChapaConfigurationValidatorTest {

    private ChapaProperties sandboxProps() {
        ChapaProperties p = new ChapaProperties();
        p.setEnabled(true);
        p.setMode(ChapaProperties.MODE_SANDBOX);
        p.setSecretKey(ChapaProperties.TEST_SECRET_KEY_PREFIX + "fake-test-key");
        p.setBaseUrl(ChapaProperties.OFFICIAL_BASE_URL);
        p.setCallbackUrl("http://localhost:8081/api/v1/payments/chapa/callback");
        p.setReturnUrl("http://localhost:3000/payments/chapa/return");
        p.setWebhookSecret("test-webhook-secret");
        return p;
    }

    private ChapaConfigurationValidator validator(ChapaProperties p, String... profiles) {
        Environment env = new MockEnvironment().withProperty("x", "y");
        MockEnvironment mock = new MockEnvironment();
        for (String profile : profiles) mock.addActiveProfile(profile);
        return new ChapaConfigurationValidator(p, mock);
    }

    @Test
    void disabled_chapa_skipsAllChecks() {
        ChapaProperties p = new ChapaProperties();
        p.setEnabled(false);
        assertTrue(validator(p, "test").validate().isEmpty());
    }

    @Test
    void validSandboxConfiguration_passes() {
        assertTrue(validator(sandboxProps(), "test").validate().isEmpty());
    }

    @Test
    void dashboardPrivateTestKey_isAcceptedInSandbox() {
        ChapaProperties p = sandboxProps();
        p.setSecretKey(ChapaProperties.TEST_PRIVATE_KEY_PREFIX + "test-key");
        assertTrue(validator(p, "test").validate().isEmpty());
    }

    @Test
    void missingSecretKey_fails() {
        ChapaProperties p = sandboxProps();
        p.setSecretKey("");
        List<String> problems = validator(p, "test").validate();
        assertTrue(problems.stream().anyMatch(s -> s.contains("CHAPA_SECRET_KEY")));
    }

    @Test
    void missingCallbackUrl_fails() {
        ChapaProperties p = sandboxProps();
        p.setCallbackUrl("");
        assertTrue(validator(p, "test").validate().stream().anyMatch(s -> s.contains("CHAPA_CALLBACK_URL")));
    }

    @Test
    void missingReturnUrl_fails() {
        ChapaProperties p = sandboxProps();
        p.setReturnUrl("");
        assertTrue(validator(p, "test").validate().stream().anyMatch(s -> s.contains("CHAPA_RETURN_URL")));
    }

    @Test
    void missingWebhookSecret_fails() {
        ChapaProperties p = sandboxProps();
        p.setWebhookSecret("");
        assertTrue(validator(p, "test").validate().stream().anyMatch(s -> s.contains("CHAPA_WEBHOOK_SECRET")));
    }

    @Test
    void invalidMode_fails() {
        ChapaProperties p = sandboxProps();
        p.setMode("production-ish");
        assertTrue(validator(p, "test").validate().stream().anyMatch(s -> s.contains("CHAPA_MODE")));
    }

    @Test
    void liveMode_blockedInDevAndTestProfiles() {
        ChapaProperties p = sandboxProps();
        p.setMode(ChapaProperties.MODE_LIVE);
        p.setSecretKey("CHASECK-fakelivekey");
        // test profile -> blocked
        assertTrue(validator(p, "test").validate().stream()
                .anyMatch(s -> s.contains("live") || s.contains("LIVE")));
        // dev profile -> blocked
        assertTrue(validator(p, "dev").validate().stream()
                .anyMatch(s -> s.contains("live") || s.contains("LIVE")));
        // no profile -> blocked
        assertTrue(validator(p).validate().stream().anyMatch(s -> s.contains("live") || s.contains("LIVE")));
    }

    @Test
    void liveMode_allowedOnlyInProductionProfile() {
        ChapaProperties p = sandboxProps();
        p.setMode(ChapaProperties.MODE_LIVE);
        p.setSecretKey("CHASECK-fakelivekey");
        assertTrue(validator(p, "prod").validate().isEmpty());
        assertTrue(validator(p, "chapa-live").validate().isEmpty());
    }

    @Test
    void liveMode_rejectsDashboardTestPrivateKey() {
        ChapaProperties p = sandboxProps();
        p.setMode(ChapaProperties.MODE_LIVE);
        p.setSecretKey(ChapaProperties.TEST_PRIVATE_KEY_PREFIX + "test-key");
        assertTrue(validator(p, "prod").validate().stream()
                .anyMatch(s -> s.contains("not a test key")));
    }

    @Test
    void sandboxMode_rejectsLiveSecretKey_accidentalLiveActivation() {
        ChapaProperties p = sandboxProps();
        p.setMode(ChapaProperties.MODE_SANDBOX);
        p.setSecretKey("CHASECK-fakelivekey-not-test");
        assertTrue(validator(p, "test").validate().stream()
                .anyMatch(s -> s.toLowerCase().contains("test secret key")
                        || s.toLowerCase().contains("live-mode")
                        || s.contains("CHASECK_TEST")));
    }

    @Test
    void baseUrlMustBeHttps() {
        ChapaProperties p = sandboxProps();
        p.setBaseUrl("http://api.chapa.co/v1");
        assertTrue(validator(p, "test").validate().stream().anyMatch(s -> s.contains("https")));
    }

    @Test
    void noUnboundedRetries() {
        ChapaProperties p = sandboxProps();
        p.setVerifyMaxAttempts(100);
        assertTrue(validator(p, "test").validate().stream().anyMatch(s -> s.contains("verify-max-attempts")));
    }

    @Test
    void startupValidation_throwsOnProblems() {
        ChapaProperties p = sandboxProps();
        p.setSecretKey("");
        ChapaConfigurationValidator v = validator(p, "test");
        assertThrows(ChapaConfigurationException.class, v::validateOnStartup);
    }

    @Test
    void safeSummary_neverPrintsSecrets() {
        ChapaProperties p = sandboxProps();
        p.setSecretKey(ChapaProperties.TEST_SECRET_KEY_PREFIX + "SUPERSECRETVALUE");
        p.setWebhookSecret("webhook-super-secret");
        String summary = p.safeSummary();
        assertFalse(summary.contains("SUPERSECRETVALUE"));
        assertFalse(summary.contains("webhook-super-secret"));
        assertTrue(summary.contains("secretKeySet=true"));
    }

    @Test
    void sandboxIsDefaultMode() {
        ChapaProperties p = new ChapaProperties();
        assertTrue(p.isSandbox());
        assertEquals(ChapaProperties.MODE_SANDBOX, p.getMode());
        assertEquals(ChapaProperties.OFFICIAL_BASE_URL, p.getBaseUrl());
    }
}
