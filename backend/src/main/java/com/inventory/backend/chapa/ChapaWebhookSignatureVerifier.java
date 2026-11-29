package com.inventory.backend.chapa;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Verifies Chapa webhook authenticity using the exact mechanism documented at
 * https://developer.chapa.co/integrations/webhooks ("Verify webhook origin"):
 *
 * <ul>
 *   <li><b>{@code chapa-signature}</b> header: HMAC-SHA256 signature of your
 *       secret key, signed using your secret key (i.e.
 *       {@code hex(HMAC_SHA256(secret, secret))}).</li>
 *   <li><b>{@code x-chapa-signature}</b> header: HMAC-SHA256 signature of the
 *       event payload, signed using your secret key
 *       ({@code hex(HMAC_SHA256(secret, payload))}; Chapa's example hashes
 *       {@code JSON.stringify(body)}, so both raw-body and compact-JSON forms
 *       are accepted).</li>
 *   <li>Check if either header is present and matches; if both are present but
 *       one is valid, that is sufficient. Missing/invalid signatures are
 *       rejected.</li>
 * </ul>
 *
 * <p>Comparison is constant-time ({@link MessageDigest#isEqual}). The secret
 * used as the HMAC key is {@code CHAPA_WEBHOOK_SECRET}, falling back to
 * {@code CHAPA_SECRET_KEY} (Chapa's documented example signs with the Chapa
 * secret key). Nothing is ever logged about the secret or the signature.
 */
@Component
public class ChapaWebhookSignatureVerifier {

    /** Documented header: HMAC-SHA256 of the secret key, signed with the secret key. */
    public static final String CHAPA_SIGNATURE_HEADER = "chapa-signature";
    /** Documented header: HMAC-SHA256 of the event payload, signed with the secret key. */
    public static final String X_CHAPA_SIGNATURE_HEADER = "x-chapa-signature";

    private static final Logger log = LoggerFactory.getLogger(ChapaWebhookSignatureVerifier.class);
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final ChapaProperties properties;
    private final ObjectMapper objectMapper;

    public ChapaWebhookSignatureVerifier(ChapaProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * @param rawBody exact raw request body bytes-as-string, preserved for signature checks
     * @param chapaSignature value of the {@code chapa-signature} header (may be null)
     * @param xChapaSignature value of the {@code x-chapa-signature} header (may be null)
     * @throws ChapaWebhookSecurityException if neither documented signature matches
     */
    public void verify(String rawBody, String chapaSignature, String xChapaSignature) {
        String secret = properties.webhookSigningSecret();
        if (secret == null || secret.isBlank()) {
            // Fail safe: no secret configured -> cannot authenticate -> reject.
            throw new ChapaWebhookSecurityException("webhook secret is not configured");
        }

        boolean chapaOk = chapaSignature != null && !chapaSignature.isBlank()
                && constantTimeEquals(chapaSignature.trim(), hmacSha256Hex(secret, secret));
        boolean xChapaOk = xChapaSignature != null && !xChapaSignature.isBlank()
                && (constantTimeEquals(xChapaSignature.trim(), hmacSha256Hex(secret, rawBody == null ? "" : rawBody))
                    || constantTimeEquals(xChapaSignature.trim(), hmacSha256Hex(secret, canonicalJson(rawBody))));

        // If either header is present and valid, that is sufficient.
        if (!chapaOk && !xChapaOk) {
            log.warn("chapa.webhook rejected: invalid or missing signature");
            throw new ChapaWebhookSecurityException("invalid webhook signature");
        }
    }

    /** HMAC-SHA256 hex. Never logs key or message. */
    public static String hmacSha256Hex(String secret, String message) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException | java.security.InvalidKeyException e) {
            throw new ChapaWebhookSecurityException("HMAC-SHA256 unavailable", e);
        }
    }

    /** Constant-time comparison; case-insensitive hex. */
    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        byte[] aBytes = a.toLowerCase().getBytes(StandardCharsets.UTF_8);
        byte[] bBytes = b.toLowerCase().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(aBytes, bBytes);
    }

    /** Re-serialize parsed JSON compactly (Chapa's documented JSON.stringify form). */
    private String canonicalJson(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            return rawBody == null ? "" : rawBody;
        }
        try {
            JsonNode node = objectMapper.readTree(rawBody);
            return objectMapper.writeValueAsString(node);
        } catch (Exception e) {
            return rawBody; // not JSON; raw check already applies
        }
    }
}
