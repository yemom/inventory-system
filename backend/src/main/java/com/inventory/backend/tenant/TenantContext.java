package com.inventory.backend.tenant;

import java.util.function.Supplier;
import java.lang.Runnable;

/**
 * Thread-local tenant context for multi-tenancy support.
 * <p>
 * The tenant ID is resolved from the JWT token by the TenantFilter
 * and stored in this context for the duration of the request.
 * All cache keys and database queries use this context to ensure
 * tenant data isolation.
 * <p>
 * If no tenant is set, "default" is used (single-tenant mode).
 */
public final class TenantContext {

    private static final ThreadLocal<String> CURRENT_TENANT = new ThreadLocal<>();

    private static final String DEFAULT_TENANT = "default";

    private TenantContext() {
    }

    public static void setCurrentTenantId(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("Tenant ID must not be blank");
        }
        CURRENT_TENANT.set(tenantId.trim());
    }

    public static String getCurrentTenantId() {
        String tenantId = CURRENT_TENANT.get();
        return tenantId != null ? tenantId : DEFAULT_TENANT;
    }

    public static void clear() {
        CURRENT_TENANT.remove();
    }

    public static <T> T callAs(String tenantId, Supplier<T> action) {
        String previous = CURRENT_TENANT.get();
        setCurrentTenantId(tenantId);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                clear();
            } else {
                setCurrentTenantId(previous);
            }
        }
    }

    public static void runAs(String tenantId, Runnable action) {
        callAs(tenantId, () -> {
            action.run();
            return null;
        });
    }
}
