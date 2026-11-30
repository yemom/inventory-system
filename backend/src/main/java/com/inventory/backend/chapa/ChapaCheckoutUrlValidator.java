package com.inventory.backend.chapa;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * Strict validation of the Chapa hosted-checkout URL before any customer is
 * redirected to it. No substring matching.
 *
 * <ul>
 *   <li>Proper URI parsing (malformed URLs rejected).</li>
 *   <li>Scheme must be exactly {@code https}.</li>
 *   <li>Hostname must match an exact trusted Chapa checkout host
 *       (case-insensitive), never a substring; malicious subdomains
 *       ({@code evil.checkout.chapa.co}, {@code checkout.chapa.co.evil.com})
 *       are rejected.</li>
 *   <li>No user-info ({@code https://x@evil.com}, {@code https://evil.com@checkout.chapa.co}).</li>
 *   <li>Only default port 443 (or unspecified); unexpected ports rejected.</li>
 *   <li>No fragments/query tricks that change host; no non-http(s) schemes.</li>
 * </ul>
 *
 * <p>Trusted hosts: officially documented Chapa checkout domain
 * {@code checkout.chapa.co} plus {@code chapa.co}/{@code www.chapa.co}, and any
 * explicitly configured {@code chapa.checkout-trusted-hosts}. The trusted host
 * derived from {@code CHAPA_BASE_URL}'s hostname is NOT added implicitly; it
 * must be listed if needed.
 */
public final class ChapaCheckoutUrlValidator {

    /** Officially documented Chapa checkout hostname. */
    public static final String CHAPA_CHECKOUT_HOST = "checkout.chapa.co";

    /** Explicitly documented/trusted Chapa hosts. */
    public static final List<String> DEFAULT_TRUSTED_HOSTS = List.of(
            "checkout.chapa.co", "chapa.co", "www.chapa.co");

    private ChapaCheckoutUrlValidator() {
    }

    public static boolean isSafeCheckoutUrl(String url) {
        return isSafeCheckoutUrl(url, DEFAULT_TRUSTED_HOSTS);
    }

    public static boolean isSafeCheckoutUrl(String url, List<String> trustedHosts) {
        if (url == null || url.isBlank()) {
            return false;
        }
        URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (IllegalArgumentException e) {
            return false; // malformed
        }
        // reject whitespace/control sneaking into the URL
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c <= 0x20 || c == 0x7f) {
                return false;
            }
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            return false;
        }
        if (uri.getRawUserInfo() != null) {
            return false; // user-info
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return false; // no host / IP-literal tricks rejected by exact match anyway
        }
        // reject explicit port unless default 443
        int port = uri.getPort();
        if (port != -1 && port != 443) {
            return false;
        }
        // reject scheme-relative / opaque
        if (uri.isOpaque()) {
            return false;
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        for (String trusted : trustedHosts) {
            if (trusted != null && normalizedHost.equals(trusted.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false; // exact match only
    }

    /** Combined trusted list: defaults + any explicitly configured extras. */
    public static List<String> trustedHosts(List<String> extra) {
        java.util.ArrayList<String> list = new java.util.ArrayList<>(DEFAULT_TRUSTED_HOSTS);
        if (extra != null) {
            for (String h : extra) {
                if (h != null && !h.isBlank()) list.add(h.trim().toLowerCase(Locale.ROOT));
            }
        }
        return list;
    }
}
