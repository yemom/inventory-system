package com.inventory.backend.tenant;

/** Request-scoped branch selection, always established from an authenticated user. */
public final class BranchContext {
    private static final ThreadLocal<String> CURRENT_BRANCH = new ThreadLocal<>();

    private BranchContext() {}

    public static void setCurrentBranchId(String branchId) {
        if (branchId == null || branchId.isBlank()) CURRENT_BRANCH.remove();
        else CURRENT_BRANCH.set(branchId.trim());
    }

    public static String getCurrentBranchId() { return CURRENT_BRANCH.get(); }

    public static void clear() { CURRENT_BRANCH.remove(); }
}
