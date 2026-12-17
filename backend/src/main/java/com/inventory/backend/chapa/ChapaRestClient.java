package com.inventory.backend.chapa;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@link ChapaClient} backed by Spring's {@link RestClient}.
 *
 * <ul>
 *   <li>Bearer authentication with the server-side secret key; the key never
 *       appears in logs or responses.</li>
 *   <li>Explicit connect/read timeouts; a hung Chapa never hangs StockFlow.</li>
 *   <li>Strict status handling: only 2xx is processed; 4xx maps to
 *       {@link ChapaApiException}; 5xx/timeouts map to provider-unavailable.</li>
 *   <li>Initialization is called exactly once - no automatic retry. Verification
 *       is retried only for transient failures, bounded by
 *       {@code chapa.verify-max-attempts}.</li>
 * </ul>
 */
public class ChapaRestClient implements ChapaClient {

    private static final Logger log = LoggerFactory.getLogger(ChapaRestClient.class);

    private final ChapaProperties properties;
    private final RestClient restClient;

    public ChapaRestClient(ChapaProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeoutMs());
        requestFactory.setReadTimeout(properties.getReadTimeoutMs());
        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(trimTrailingSlash(properties.getBaseUrl()))
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /** For tests: inject a pre-built RestClient (e.g. MockRestServiceServer). */
    public ChapaRestClient(ChapaProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    @Override
    public ChapaInitializeResponse initializeTransaction(ChapaInitializeRequest request) {
        requireEnabledAndConfigured();
        String txRef = request.txRef();
        long startedAt = System.nanoTime();
        try {
            // Exactly one attempt. A failed initialization is never auto-retried:
            // a retry could create a second checkout. Callers start fresh with a
            // NEW server-generated tx_ref if they choose to try again.
            ChapaInitializeResponse response = restClient.post()
                    .uri(apiUrl("/transaction/initialize"))
                    .header("Authorization", bearer())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                        String detail = readSanitizedErrorMessage(res);
                        log.warn("chapa.initialize provider_response requestId={} tx_ref={} mode={} phase=initialize status={} providerMessage={} durationMs={}",
                                org.slf4j.MDC.get(com.inventory.backend.filter.RequestIdFilter.MDC_REQUEST_ID_KEY),
                                safe(txRef), properties.effectiveMode(), res.getStatusCode().value(),
                                safe(detail), elapsedMillis(startedAt));
                        String message = detail == null
                                ? "Chapa rejected transaction initialization"
                                : "Chapa rejected transaction initialization: " + detail;
                        throw new ChapaApiException(
                                message,
                                res.getStatusCode().value(), "HTTP_" + res.getStatusCode().value());
                    })
                    .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                        log.warn("chapa.initialize provider_response requestId={} tx_ref={} mode={} phase=initialize status={} durationMs={} ambiguous=true",
                                org.slf4j.MDC.get(com.inventory.backend.filter.RequestIdFilter.MDC_REQUEST_ID_KEY),
                                safe(txRef), properties.effectiveMode(), res.getStatusCode().value(), elapsedMillis(startedAt));
                        throw new ChapaInitializationException("Chapa service error during initialization (ambiguous)", null, true);
                    })
                    .body(ChapaInitializeResponse.class);

            if (response == null || !response.isSuccessfulInitialization()) {
                throw new ChapaInitializationException(
                        "Chapa returned an invalid initialization response for tx_ref=" + safe(txRef));
            }
            if (!ChapaCheckoutUrlValidator.isSafeCheckoutUrl(response.checkoutUrl(), ChapaCheckoutUrlValidator.trustedHosts(properties.getCheckoutTrustedHosts()))) {
                throw new ChapaInitializationException(
                        "Chapa returned an unsafe checkout URL for tx_ref=" + safe(txRef));
            }
            log.info("chapa.initialize ok tx_ref={} mode={}", safe(txRef), properties.effectiveMode());
            return response;
        } catch (ChapaInitializationException | ChapaApiException e) {
            log.warn("chapa.initialize rejected tx_ref={} reason={}", safe(txRef), e.getMessage());
            throw e;
        } catch (ResourceAccessException e) {
            // Network failure / timeout. Not retried. Not a completed payment.
            log.warn("chapa.initialize unavailable requestId={} tx_ref={} mode={} phase=initialize category={} durationMs={} ambiguous=true",
                    org.slf4j.MDC.get(com.inventory.backend.filter.RequestIdFilter.MDC_REQUEST_ID_KEY),
                    safe(txRef), properties.effectiveMode(), e.getClass().getSimpleName(), elapsedMillis(startedAt));
            throw new ChapaInitializationException(
                    "Could not reach Chapa to initialize tx_ref=" + safe(txRef), e);
        } catch (RestClientException e) {
            log.warn("chapa.initialize error requestId={} tx_ref={} mode={} phase=initialize category={} durationMs={} ambiguous=true",
                    org.slf4j.MDC.get(com.inventory.backend.filter.RequestIdFilter.MDC_REQUEST_ID_KEY),
                    safe(txRef), properties.effectiveMode(), e.getClass().getSimpleName(), elapsedMillis(startedAt));
            throw new ChapaInitializationException(
                    "Chapa initialization failed for tx_ref=" + safe(txRef), e);
        }
    }

    private static long elapsedMillis(long startedAt) {
        return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    @Override
    public ChapaVerifyResponse verifyTransaction(String txRef) {
        requireEnabledAndConfigured();
        if (txRef == null || txRef.isBlank()) {
            throw new ChapaVerificationUnavailableException("Cannot verify a blank transaction reference");
        }
        int maxAttempts = Math.max(1, properties.getVerifyMaxAttempts());
        RestClientException lastTransient = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                ChapaVerifyResponse response = restClient.get()
                        .uri(apiUrl("/transaction/verify/"
                                + URLEncoder.encode(txRef, StandardCharsets.UTF_8).replace("+", "%20")))
                        .header("Authorization", bearer())
                        .retrieve()
                        .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                            // e.g. unknown tx_ref, bad key. Never retried.
                            throw new ChapaApiException(
                                    "Chapa rejected verification request",
                                    res.getStatusCode().value(), null);
                        })
                        .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                            throw new ChapaApiException(
                                    "Chapa service error during verification",
                                    res.getStatusCode().value(), null);
                        })
                        .body(ChapaVerifyResponse.class);

                if (response == null) {
                    throw new ChapaVerificationUnavailableException(
                            "Chapa returned an empty verification response for tx_ref=" + safe(txRef));
                }
                return response;
            } catch (ChapaApiException e) {
                if (e.getHttpStatus() >= 500) {
                    lastTransient = new RestClientException(e.getMessage(), e);
                    // retry transient server errors only
                } else {
                    // 4xx: do not retry, and do not treat as unavailable-success
                    throw new ChapaVerificationUnavailableException(
                            "Chapa verification rejected for tx_ref=" + safe(txRef), e);
                }
            } catch (ResourceAccessException e) {
                lastTransient = e; // timeout / network; retry within bound
            } catch (RestClientException e) {
                lastTransient = e;
            }
            log.warn("chapa.verify transient attempt={}/{} tx_ref={} cause={}",
                    attempt, maxAttempts, safe(txRef),
                    lastTransient == null ? "?" : lastTransient.getClass().getSimpleName());
        }
        throw new ChapaVerificationUnavailableException(
                "Chapa verification unavailable for tx_ref=" + safe(txRef)
                        + " after " + maxAttempts + " attempt(s)", lastTransient);
    }

    @Override
    public ChapaRefundResponse initiateRefund(ChapaRefundRequest request) {
        requireEnabledAndConfigured();
        if (request == null || request.chapaReference() == null || request.chapaReference().isBlank()) {
            throw new ChapaApiException("Original Chapa payment reference is required for a refund", -1, null);
        }
        // Documented API uses application/x-www-form-urlencoded.
        var form = new org.springframework.util.LinkedMultiValueMap<String, String>();
        form.add("reason", request.reason() == null ? "" : request.reason());
        form.add("amount", request.amount());
        form.add("reference", request.reference());
        form.add("meta[reference]", request.reference());

        try {
            ChapaRefundResponse response = restClient.post()
                    .uri(apiUrl("/refund/" + URLEncoder.encode(request.chapaReference(), StandardCharsets.UTF_8)))
                    .header("Authorization", bearer())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                        throw new ChapaApiException("Chapa rejected refund request", res.getStatusCode().value(), null);
                    })
                    .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                        throw new ChapaVerificationUnavailableException("Chapa refund service error");
                    })
                    .body(ChapaRefundResponse.class);
            if (response == null || !response.accepted()) {
                throw new ChapaApiException("Chapa returned an invalid refund response", -1, null);
            }
            log.info("chapa.refund initiated ref_id={}", response.refId());
            return response;
        } catch (ChapaApiException | ChapaVerificationUnavailableException e) {
            throw e;
        } catch (ResourceAccessException e) {
            // Network failure: provider MAY have created the refund -> ambiguous.
            throw new ChapaVerificationUnavailableException("Chapa refund initiation timed out", e);
        } catch (RestClientException e) {
            throw new ChapaApiException("Chapa refund initiation failed", -1, null);
        }
    }

    @Override
    public ChapaRefundVerificationResponse verifyRefund(String refId) {
        requireEnabledAndConfigured();
        if (refId == null || refId.isBlank()) {
            throw new ChapaVerificationUnavailableException("A refund id is required");
        }
        try {
            ChapaRefundVerificationResponse response = restClient.get()
                    .uri(apiUrl("/refund/" + URLEncoder.encode(refId, StandardCharsets.UTF_8) + "/verify"))
                    .header("Authorization", bearer())
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                        throw new ChapaApiException("Chapa rejected refund verification", res.getStatusCode().value(), null);
                    })
                    .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                        throw new ChapaVerificationUnavailableException("Chapa refund verification service error");
                    })
                    .body(ChapaRefundVerificationResponse.class);
            if (response == null) {
                throw new ChapaVerificationUnavailableException("Chapa returned an empty refund verification response");
            }
            return response;
        } catch (ChapaVerificationUnavailableException | ChapaApiException e) {
            throw e;
        } catch (ResourceAccessException e) {
            throw new ChapaVerificationUnavailableException("Chapa refund verification timed out", e);
        } catch (RestClientException e) {
            throw new ChapaVerificationUnavailableException("Chapa refund verification failed", e);
        }
    }

    /** Absolute URL: does not rely on builder baseUrl being set. */
    private String apiUrl(String path) {
        return trimTrailingSlash(properties.getBaseUrl()) + path;
    }

    private void requireEnabledAndConfigured() {
        if (!properties.isEnabled()) {
            throw new ChapaConfigurationException("Chapa is disabled");
        }
        if (!properties.hasSecretKey()) {
            // Fail safe: never call Chapa without credentials, never pretend success.
            throw new ChapaConfigurationException("CHAPA_SECRET_KEY is not configured");
        }
    }

    private String bearer() {
        return "Bearer " + properties.getSecretKey().trim();
    }

    /** Checkout URLs must be https; no open redirect to arbitrary schemes. */
    private static boolean isSafeCheckoutUrl(String url) {
        return url != null && url.startsWith("https://") && !url.contains(" ");
    }

    private static String trimTrailingSlash(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return ChapaProperties.OFFICIAL_BASE_URL;
        }
        String trimmed = baseUrl.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    /** Structured-logging hygiene: transaction references only, never secrets. */
    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static final Pattern JSON_MESSAGE_PATTERN =
            Pattern.compile("\"message\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");

    private static String readSanitizedErrorMessage(org.springframework.http.client.ClientHttpResponse response) {
        try {
            byte[] bytes = response.getBody().readNBytes(2048);
            if (bytes.length == 0) {
                return null;
            }
            String raw = new String(bytes, StandardCharsets.UTF_8);
            Matcher matcher = JSON_MESSAGE_PATTERN.matcher(raw);
            String candidate = matcher.find()
                    ? matcher.group(1).replace("\\\"", "\"")
                    : raw.replaceAll("\\s+", " ").trim();
            String cleaned = ChapaPaymentService.sanitize(candidate);
            return cleaned == null || cleaned.isBlank() ? null : cleaned;
        } catch (IOException ex) {
            return null;
        }
    }
}


