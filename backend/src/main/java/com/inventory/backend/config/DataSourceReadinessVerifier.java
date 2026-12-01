package com.inventory.backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Opens one real connection to PostgreSQL <b>before</b> JPA/Hibernate is
 * initialised, so a database problem is reported as a database problem.
 *
 * <p>Why this exists: when Hibernate cannot read JDBC metadata it fails with
 * {@code "Unable to determine Dialect without JDBC metadata (please set
 * 'jakarta.persistence.jdbc.url' ...)"} — even though a perfectly good URL is
 * configured. That single message covers every possible cause: an unusable URL,
 * wrong credentials, a refused connection, an unreachable host, an expired or
 * asleep free-tier database, a TLS mismatch. The deploy log then contains 120
 * lines of Spring bean-creation noise and zero actionable information.
 *
 * <p>This verifier runs on the {@code DataSource} bean after it is initialised.
 * That is early enough to matter: {@code LocalContainerEntityManagerFactoryBean}
 * receives the DataSource by autowiring, so the DataSource is fully created —
 * including this check — before Hibernate is built. A failure therefore surfaces
 * with the real cause instead of the misleading dialect error.
 *
 * <p>It deliberately does <b>not</b> implement its own retry loop. HikariCP
 * already retries for {@code initialization-fail-timeout} (60s, see
 * {@code application.properties}) while filling the pool, so a single
 * {@code getConnection()} already absorbs a database that is still starting up.
 * Once that window is exhausted the database really is unreachable and failing
 * fast is the correct behaviour.
 *
 * <p>Credentials are never logged: the URL is sanitised first.
 */
@Component
public class DataSourceReadinessVerifier implements BeanPostProcessor {

    private static final Logger log = LoggerFactory.getLogger(DataSourceReadinessVerifier.class);

    private final Environment environment;

    public DataSourceReadinessVerifier(Environment environment) {
        this.environment = environment;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof DataSource dataSource) {
            verify(dataSource);
        }
        return bean;
    }

    void verify(DataSource dataSource) {
        String url = sanitizeJdbcUrl(environment.getProperty("spring.datasource.url"));

        try (Connection ignored = dataSource.getConnection()) {
            log.info("PostgreSQL connection established via {}", url);
        } catch (SQLException | RuntimeException ex) {
            // RuntimeException matters: when the driver simply refuses the URL,
            // HikariCP's DriverDataSource throws
            //   RuntimeException: Driver org.postgresql.Driver claims to not
            //   accept jdbcUrl, postgresql://…
            // *before* any SQLException exists. Catching only SQLException let
            // that raw driver message escape — which is precisely the case an
            // operator needs explained.
            Throwable root = rootCause(ex);
            throw new IllegalStateException(buildFailureMessage(url, root), root);
        }
    }

    private static String buildFailureMessage(String url, Throwable root) {
        String reason = root.getMessage() == null || root.getMessage().isBlank()
                ? root.getClass().getName()
                : root.getClass().getSimpleName() + ": " + root.getMessage();

        StringBuilder sb = new StringBuilder();
        sb.append("Unable to connect to PostgreSQL at ").append(url).append(".").append(System.lineSeparator());
        sb.append("Diagnosis: ").append(classify(root, reason)).append(System.lineSeparator());

        if (url.contains("//db:") || url.contains("//db/") || reason.contains("UnknownHostException: db")) {
            sb.append("""
                    The hostname 'db' is a Docker Compose service name and cannot be resolved on Render.
                    Set DATABASE_URL to the Supabase Session Pooler JDBC URL in the Render Environment tab.
                    """);
        }

        sb.append("""
                Check, in order:
                  1. DNS: is the pooler hostname resolvable from this host? (UnknownHostException)
                  2. Network: Supabase's direct endpoint may expose only IPv6; use the Session Pooler hostname,
                     which is reachable over IPv4. A SocketException 'Network unreachable' points here.
                  3. Port: Session Pooler uses the port shown by Supabase for the selected connection mode;
                     do not assume 5432.
                  4. Authentication: DATABASE_USERNAME must be the exact pooler username and DATABASE_PASSWORD
                     the database password. 'password authentication failed' points here.
                  5. TLS: Supabase requires sslmode=require.
                  6. Availability: the database may be paused/unavailable; retry after checking its status.
                  7. Flyway: a migration failure is reported separately by Flyway, not by this check.
                Never log or print the database password or a credential-bearing URL.
                """);

        return sb.toString();
    }

    /** Names the failure class without exposing credentials. */
    private static String classify(Throwable root, String reason) {
        String lower = reason.toLowerCase(java.util.Locale.ROOT);
        if (root instanceof java.net.UnknownHostException) {
            return "DNS failure - the configured hostname could not be resolved.";
        }
        if (root instanceof java.net.SocketException || lower.contains("network unreachable")) {
            return "IPv4/IPv6 network unreachable - prefer the Supabase Session Pooler hostname over the direct endpoint.";
        }
        if (root instanceof java.net.SocketTimeoutException || lower.contains("timeout")) {
            return "Connection or socket timeout - the host did not respond in time.";
        }
        if (lower.contains("password authentication failed") || lower.contains("authentication failed")) {
            return "Authentication failure - check DATABASE_USERNAME / DATABASE_PASSWORD (pooler username format).";
        }
        if (lower.contains("connection refused")) {
            return "Database unavailable - the host is up but refused the connection.";
        }
        if (lower.contains("ssl") || lower.contains("sslmode")) {
            return "TLS/SSL mismatch - Supabase requires sslmode=require.";
        }
        return "Database unavailable or misconfigured: " + reason;
    }
    /**
     * Replaces any {@code user:password@} component with {@code ***} so the URL
     * can be logged. Handles both JDBC and URI-shaped values.
     */
    static String sanitizeJdbcUrl(String url) {
        if (url == null || url.isBlank()) {
            return "(not configured)";
        }
        String value = url.trim();

        int authorityStart = value.indexOf("://");
        if (authorityStart < 0) {
            return value;
        }
        authorityStart += 3;

        int authorityEnd = value.indexOf('/', authorityStart);
        if (authorityEnd < 0) {
            authorityEnd = value.length();
        }

        String authority = value.substring(authorityStart, authorityEnd);
        int at = authority.lastIndexOf('@');
        if (at < 0) {
            return value;
        }
        return value.substring(0, authorityStart)
                + "***@"
                + authority.substring(at + 1)
                + value.substring(authorityEnd);
    }

    private static Throwable rootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }
}