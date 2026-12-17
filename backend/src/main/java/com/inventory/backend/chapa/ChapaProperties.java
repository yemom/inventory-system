package com.inventory.backend.chapa;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Strongly typed Chapa payment-gateway configuration.
 *
 * <p>Bound from the {@code chapa.*} properties, which in turn read the
 * {@code CHAPA_*} environment variables. Sandbox is the default mode; live
 * mode is never entered implicitly. No secret value is ever logged or exposed
 * through any endpoint.
 *
 * <p>Required when {@link #isEnabled()} is true (checked by
 * {@link ChapaConfigurationValidator} at startup):
 * {@code secretKey}, {@code callbackUrl}, {@code returnUrl},
 * {@code webhookSecret}. {@link #baseUrl} has a documented default.
 */
@Validated
@ConfigurationProperties(prefix = "chapa")
public class ChapaProperties {

    /** Official Chapa API base URL. https://api.chapa.co/v1 */
    public static final String OFFICIAL_BASE_URL = "https://api.chapa.co/v1";

    /** Sandbox/test mode. The default in development and automated tests. */
    public static final String MODE_SANDBOX = "sandbox";

    /** Live mode. Real money. Never the default; blocked in dev/test profiles. */
    public static final String MODE_LIVE = "live";

    /** Chapa test-mode secret key prefix (documented by Chapa). */
    public static final String TEST_SECRET_KEY_PREFIX = "CHASECK_TEST-";

    /** Test-mode private key prefix used by the currently connected dashboard. */
    public static final String TEST_PRIVATE_KEY_PREFIX = "CHAPA_TEST_PRIV_";

    /** Chapa live-mode secret key prefix (documented by Chapa). */
    public static final String LIVE_SECRET_KEY_PREFIX = "CHASECK-";

    /** Currency required for the Ethiopian sandbox flow. */
    public static final String CURRENCY_ETB = "ETB";

    /** Master switch. When false, manual payment methods are unaffected. */
    private boolean enabled = false;

    /** sandbox (default) or live. */
    private String mode = MODE_SANDBOX;

    /** Chapa private/secret key. Server-side only; never exposed. Env: CHAPA_SECRET_KEY or CHAPA_PRIVATE_KEY. */
    private String secretKey = "";

    /** API base URL. Env: CHAPA_BASE_URL. Default https://api.chapa.co/v1. */
    private String baseUrl = OFFICIAL_BASE_URL;

    /**
     * Server-side callback URL Chapa calls after payment (GET with
     * trx_ref/ref_id/status). Env: CHAPA_CALLBACK_URL.
     */
    private String callbackUrl = "";

    /** Browser return URL the customer is sent back to. Env: CHAPA_RETURN_URL. */
    private String returnUrl = "";

    /**
     * Secret hash configured for webhooks in the Chapa dashboard, used for
     * HMAC-SHA256 signature verification. Env: CHAPA_WEBHOOK_SECRET.
     */
    private String webhookSecret = "";

    /** Connect timeout for calls to Chapa, milliseconds. */
    private int connectTimeoutMs = 5_000;

    /** Read timeout for calls to Chapa, milliseconds. */
    private int readTimeoutMs = 15_000;

    /** Extra explicitly trusted Chapa checkout hostnames (exact match, https only). */
    private java.util.List<String> checkoutTrustedHosts = new java.util.ArrayList<>();

    /**
     * Maximum attempts for VERIFICATION calls (never for initialization).
     * Verification is safe to retry; initialization must never be retried
     * automatically because a retry could create a second checkout.
     */
    private int verifyMaxAttempts = 2;

    /**
     * Authoritative temporary stock reservation duration (minutes) for pending
     * Chapa POS checkouts. Env: CHAPA_STOCK_RESERVATION_MINUTES.
     */
    private int stockReservationMinutes = 15;

    /**
     * Scheduler delay (ms) between automatic expired-reservation sweeps.
     * Env: CHAPA_RESERVATION_RECLAIM_DELAY_MS.
     */
    private long reservationReclaimDelayMs = 60_000L;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getCallbackUrl() {
        return callbackUrl;
    }

    public void setCallbackUrl(String callbackUrl) {
        this.callbackUrl = callbackUrl;
    }

    public String getReturnUrl() {
        return returnUrl;
    }

    public void setReturnUrl(String returnUrl) {
        this.returnUrl = returnUrl;
    }

    public String getWebhookSecret() {
        return webhookSecret;
    }

    public void setWebhookSecret(String webhookSecret) {
        this.webhookSecret = webhookSecret;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    public java.util.List<String> getCheckoutTrustedHosts() {
        return checkoutTrustedHosts;
    }

    public void setCheckoutTrustedHosts(java.util.List<String> checkoutTrustedHosts) {
        this.checkoutTrustedHosts = checkoutTrustedHosts;
    }

    public int getVerifyMaxAttempts() {
        return verifyMaxAttempts;
    }

    public void setVerifyMaxAttempts(int verifyMaxAttempts) {
        this.verifyMaxAttempts = verifyMaxAttempts;
    }

    public int getStockReservationMinutes() {
        return stockReservationMinutes;
    }

    public void setStockReservationMinutes(int stockReservationMinutes) {
        this.stockReservationMinutes = stockReservationMinutes;
    }

    public long getReservationReclaimDelayMs() {
        return reservationReclaimDelayMs;
    }

    public void setReservationReclaimDelayMs(long reservationReclaimDelayMs) {
        this.reservationReclaimDelayMs = reservationReclaimDelayMs;
    }

    /** True when configured for Chapa sandbox/test mode. */
    public boolean isSandbox() {
        return MODE_SANDBOX.equalsIgnoreCase(trimmed(mode));
    }

    /** True when configured for real-money live mode. */
    public boolean isLive() {
        return MODE_LIVE.equalsIgnoreCase(trimmed(mode));
    }

    /** Effective mode string, normalized. */
    public String effectiveMode() {
        return isLive() ? MODE_LIVE : MODE_SANDBOX;
    }

    /** Secret used to verify webhook signatures (CHAPA_WEBHOOK_SECRET); falls back to the API secret key. */
    public String webhookSigningSecret() {
        String secret = trimmed(webhookSecret);
        return secret.isEmpty() ? trimmed(secretKey) : secret;
    }

    public boolean hasSecretKey() {
        return !trimmed(secretKey).isEmpty();
    }

    /** True for test credentials issued under either supported dashboard/API naming scheme. */
    public boolean hasTestSecretKey() {
        String key = trimmed(secretKey);
        return key.startsWith(TEST_SECRET_KEY_PREFIX) || key.startsWith(TEST_PRIVATE_KEY_PREFIX);
    }

    /**
     * Safe configuration summary for startup logging. NEVER includes secrets:
     * only presence flags and non-sensitive values.
     */
    public String safeSummary() {
        return "ChapaProperties{enabled=" + enabled
                + ", mode=" + effectiveMode()
                + ", baseUrl=" + trimmed(baseUrl)
                + ", secretKeySet=" + hasSecretKey()
                + ", callbackUrlSet=" + !trimmed(callbackUrl).isEmpty()
                + ", returnUrlSet=" + !trimmed(returnUrl).isEmpty()
                + ", webhookSecretSet=" + !trimmed(webhookSecret).isEmpty()
                + ", connectTimeoutMs=" + connectTimeoutMs
                + ", readTimeoutMs=" + readTimeoutMs + "}";
    }

    private static String trimmed(String value) {
        return value == null ? "" : value.trim();
    }
}
