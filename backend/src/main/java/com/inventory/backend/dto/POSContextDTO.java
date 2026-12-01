package com.inventory.backend.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Backend-resolved POS context for the authenticated cashier.
 *
 * <p>Every value here is computed on the server from the validated security
 * context; nothing security-sensitive is taken from the browser. The frontend
 * renders these values; it does not choose them.
 */
public record POSContextDTO(
        /** Organization / tenant. */
        NamedRef organization,
        /** Assigned, active, sales-permitted selling branch. */
        NamedRef branch,
        /** Resolved default selling warehouse for the branch. */
        NamedRef warehouse,
        /** Authenticated cashier (no secrets). */
        CashierDTO cashier,
        /** Applicable sales permissions for this cashier. */
        List<String> permissions,
        /** Whether the cashier holds {@code SALE_CREATE}. */
        boolean canSell,
        /** Whether the cashier may apply discounts (authorized discounts). */
        boolean canDiscount,
        /** ISO-4217 currency. */
        String currency,
        /** Applicable output VAT rate (e.g. 0.15), or 0 when unknown. */
        BigDecimal taxRate,
        /** Whether VAT is applied to POS sales. */
        boolean taxEnabled,
        /** Payment methods this cashier may use. */
        List<String> paymentMethods,
        /** Walk-in customer label used when no customer is attached. */
        String walkInCustomerName,
        /** Relevant POS configuration. */
        PosConfig config
) {
    public record NamedRef(String id, String name) {
    }

    public record CashierDTO(Long id, String username, String name, String email) {
    }

    public record PosConfig(
            /** Whether a customer may be attached to a POS sale. POS itself does not require one. */
            boolean customerOptional,
            /** Whether the branch and warehouse are resolved server-side (always true). */
            boolean serverResolvedBranchAndWarehouse,
            /** Maximum discount percentage a cashier may apply (0..100), or null for no extra cap. */
            BigDecimal maxDiscountPercent
    ) {
    }
}
