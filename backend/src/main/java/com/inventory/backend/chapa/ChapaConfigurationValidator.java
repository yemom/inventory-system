package com.inventory.backend.chapa;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Startup validation for the Chapa integration.
 *
 * <p>When Chapa is enabled, required configuration must be present; missing
 * secrets fail fast rather than silently disabling checks. Sandbox is the
 * default; live mode is never entered implicitly and is blocked in development
 * and automated-test profiles. Nothing secret is logged.
 */
@Component
public class ChapaConfigurationValidator {

    private static final Logger log = LoggerFactory.getLogger(ChapaConfigurationValidator.class);

    /** Profiles where live (real-money) mode is refused outright. */
    private static final List<String> NON_LIVE_PROFILES = List.of("dev", "test", "local", "sandbox", "chapa-sandbox");

    private final ChapaProperties properties;
    private final Environment environment;

    public ChapaConfigurationValidator(ChapaProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @PostConstruct
    public void validateOnStartup() {
        List<String> problems = validate();
        if (!problems.isEmpty()) {
            throw new ChapaConfigurationException(
                    "Chapa configuration invalid; refusing to start:" + System.lineSeparator()
                            + "  * " + String.join(System.lineSeparator() + "  * ", problems));
        }
    }

    /** Pure validation, exposed for tests. */
    public List<String> validate() {
        List<String> problems = new ArrayList<>();
        if (!properties.isEnabled()) {
            // Chapa off: manual payment methods are unaffected. Nothing to check.
            return problems;
        }

        String mode = properties.getMode();
        if (!properties.isSandbox() && !properties.isLive()) {
            problems.add("CHAPA_MODE must be 'sandbox' or 'live' (got: "
                    + (mode == null ? "null" : mode.trim()) + ")");
        }

        // Prevent accidental live-mode activation in development and tests.
        if (properties.isLive()) {
            List<String> active = Arrays.asList(environment.getActiveProfiles());
            boolean nonLiveProfile = active.isEmpty()
                    || active.stream().anyMatch(p -> NON_LIVE_PROFILES.contains(p.toLowerCase()));
            boolean noLiveProfile = active.stream().noneMatch(p ->
                    p.equalsIgnoreCase("prod") || p.equalsIgnoreCase("production")
                            || p.equalsIgnoreCase("chapa-live"));
            if (nonLiveProfile || noLiveProfile) {
                problems.add("CHAPA_MODE=live is only allowed in a production profile "
                        + "(prod/production/chapa-live); refusing accidental live activation "
                        + "in development or automated tests. Active profiles: " + active);
            }
            // Live mode must reject sandbox/test credentials.
            if (properties.hasTestSecretKey()) {
                problems.add("CHAPA_MODE=live requires a Chapa LIVE secret key, not a test key "
                        + "(test credential detected)");
            }
        }

        if (!properties.hasSecretKey()) {
            problems.add("CHAPA_SECRET_KEY or CHAPA_PRIVATE_KEY is required when CHAPA_ENABLED=true");
        } else if (properties.isSandbox()) {
            String key = properties.getSecretKey().trim();
            if (key.startsWith(ChapaProperties.LIVE_SECRET_KEY_PREFIX)
                    && !key.startsWith(ChapaProperties.TEST_SECRET_KEY_PREFIX)) {
                // Sandbox must use a test key; a live key would hit real money.
                problems.add("CHAPA_MODE=sandbox requires a Chapa TEST secret key "
                        + "(prefix " + ChapaProperties.TEST_SECRET_KEY_PREFIX + "); "
                        + "refusing accidental live-mode credentials");
            }
        }

        if (isBlank(properties.getBaseUrl())) {
            problems.add("CHAPA_BASE_URL is required (default https://api.chapa.co/v1)");
        } else if (!properties.getBaseUrl().trim().startsWith("https://")) {
            problems.add("CHAPA_BASE_URL must be an https URL");
        }

        if (isBlank(properties.getCallbackUrl())) {
            problems.add("CHAPA_CALLBACK_URL is required when CHAPA_ENABLED=true");
        } else if (!properties.getCallbackUrl().trim().startsWith("http")) {
            problems.add("CHAPA_CALLBACK_URL must be an absolute http(s) URL");
        }

        if (isBlank(properties.getReturnUrl())) {
            problems.add("CHAPA_RETURN_URL is required when CHAPA_ENABLED=true");
        } else if (!properties.getReturnUrl().trim().startsWith("http")) {
            problems.add("CHAPA_RETURN_URL must be an absolute http(s) URL");
        }

        if (isBlank(properties.getWebhookSecret())) {
            problems.add("CHAPA_WEBHOOK_SECRET is required when CHAPA_ENABLED=true "
                    + "(used for webhook HMAC-SHA256 signature verification; set the same secret "
                    + "hash in the Chapa dashboard webhook settings)");
        }

        if (properties.getVerifyMaxAttempts() < 1 || properties.getVerifyMaxAttempts() > 5) {
            problems.add("chapa.verify-max-attempts must be between 1 and 5 (no unbounded retries)");
        }

        if (properties.getStockReservationMinutes() < 1 || properties.getStockReservationMinutes() > 1440) {
            problems.add("CHAPA_STOCK_RESERVATION_MINUTES must be between 1 and 1440 minutes");
        }

        return problems;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
