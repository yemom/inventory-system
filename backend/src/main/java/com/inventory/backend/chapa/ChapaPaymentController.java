package com.inventory.backend.chapa;

import com.inventory.backend.dto.ApiResponse;
import com.inventory.backend.model.User;
import com.inventory.backend.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/**
 * Secure Chapa payment endpoints. All require authentication + permissions;
 * none accept or trust a transaction reference supplied as an existing
 * authorization. The webhook is a separate public endpoint with signature
 * verification ({@link ChapaWebhookController}).
 */
@RestController
@RequestMapping("/api/v1/payments/chapa")
public class ChapaPaymentController {

    private final ChapaPaymentService chapaPaymentService;
    private final UserRepository userRepository;

    public ChapaPaymentController(ChapaPaymentService chapaPaymentService, UserRepository userRepository) {
        this.chapaPaymentService = chapaPaymentService;
        this.userRepository = userRepository;
    }

    /** Whether Chapa is enabled (for UI); never exposes secrets. */
    @GetMapping("/status")
    @PreAuthorize("hasAuthority('PAYMENT_READ') or hasAuthority('PAYMENT_CREATE')")
    public ResponseEntity<ApiResponse<ChapaStatusResponse>> status() {
        return ResponseEntity.ok(ApiResponse.ok("Chapa status",
                new ChapaStatusResponse(chapaPaymentService.isEnabled(), chapaPaymentService.mode(),
                        ChapaPaymentService.CURRENCY_ETB)));
    }

    /**
     * POST /api/v1/payments/chapa/initialize
     * Requires PAYMENT_CREATE. Verifies sale, tenant, branch, amount,
     * currency, outstanding balance; creates local PENDING; returns
     * Chapa-hosted checkout URL. Nothing is marked completed.
     */
    @PostMapping("/initialize")
    @PreAuthorize("hasAuthority('PAYMENT_CREATE')")
    public ResponseEntity<ApiResponse<ChapaInitializationResult>> initialize(
            @Valid @RequestBody ChapaInitializeRequestDto body) {
        ChapaInitializationResult result = chapaPaymentService.initialize(
                new ChapaPaymentService.ChapaInitializeCommand(
                        body.saleOrderId(),
                        body.amount(),
                        body.currency(),
                        body.customerEmail(),
                        body.firstName(),
                        body.lastName(),
                        body.phoneNumber(),
                        body.idempotencyKey()),
                currentUser(),
                ChapaPaymentService.currentTenant());
        return ResponseEntity.ok(ApiResponse.ok("Chapa checkout created; payment pending", result));
    }

    /**
     * GET /api/v1/payments/chapa/verify/{txRef}
     * Requires PAYMENT_READ. Server-side verification; browser query params
     * are never trusted. Idempotent.
     */
    @GetMapping("/verify/{txRef}")
    @PreAuthorize("hasAuthority('PAYMENT_READ')")
    public ResponseEntity<ApiResponse<ChapaVerificationResult>> verify(@PathVariable String txRef) {
        ChapaVerificationResult result = chapaPaymentService.verifyAndSettle(
                txRef, currentUser(), currentUser() == null ? "system" : currentUser().getUsername(),
                ChapaPaymentService.currentTenant(), "return");
        return ResponseEntity.ok(ApiResponse.ok(
                result.verified() ? "Payment verified" : "Payment not verified", result));
    }

    /** Read-only transaction status. Requires PAYMENT_READ. */
    @GetMapping("/transactions/{txRef}")
    @PreAuthorize("hasAuthority('PAYMENT_READ')")
    public ResponseEntity<ApiResponse<ChapaTransactionStatusView>> getTransaction(@PathVariable String txRef) {
        ChapaTransaction tx = chapaPaymentService.getTransaction(txRef, ChapaPaymentService.currentTenant());
        return ResponseEntity.ok(ApiResponse.ok("Chapa transaction", ChapaTransactionStatusView.of(tx)));
    }

    /** Completed Chapa payments for a sale, for refund selection. */
    @GetMapping("/transactions/by-sale/{saleOrderId}")
    @PreAuthorize("hasAuthority('PAYMENT_READ')")
    public ResponseEntity<ApiResponse<java.util.List<ChapaTransactionStatusView>>> completedForSale(
            @PathVariable Long saleOrderId) {
        return ResponseEntity.ok(ApiResponse.ok("Completed Chapa transactions",
                chapaPaymentService.listCompletedForSale(saleOrderId, ChapaPaymentService.currentTenant())
                        .stream().map(ChapaTransactionStatusView::of).toList()));
    }

    /**
     * POST /api/v1/payments/chapa/cancel/{txRef}
     * Reconciles with Chapa before releasing reservations: never cancels a paid
     * transaction, and never assumes a customer back-button means Chapa failed.
     */
    @PostMapping("/cancel/{txRef}")
    @PreAuthorize("hasAuthority('PAYMENT_CREATE') or hasAuthority('SALE_CREATE')")
    public ResponseEntity<ApiResponse<ChapaVerificationResult>> cancel(@PathVariable String txRef) {
        User actor = currentUser();
        ChapaVerificationResult result = chapaPaymentService.cancelPendingCheckout(
                txRef, actor, actor == null ? "system" : actor.getUsername(),
                ChapaPaymentService.currentTenant());
        return ResponseEntity.ok(ApiResponse.ok(result.message(), result));
    }

    /**
     * POST /api/v1/payments/chapa/reconcile/{txRef}
     * Reconciles a pending or ambiguous Chapa initialization with Chapa's
     * verification API.
     */
    @PostMapping("/reconcile/{txRef}")
    @PreAuthorize("hasAuthority('PAYMENT_CREATE') or hasAuthority('PAYMENT_READ')")
    public ResponseEntity<ApiResponse<ChapaVerificationResult>> reconcile(@PathVariable String txRef) {
        User actor = currentUser();
        ChapaVerificationResult result = chapaPaymentService.verifyAndSettle(
                txRef, actor, actor == null ? "system" : actor.getUsername(),
                ChapaPaymentService.currentTenant(), "reconcile");
        return ResponseEntity.ok(ApiResponse.ok(result.message(), result));
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null
                || "anonymousUser".equals(authentication.getName())) {
            return null;
        }
        return userRepository.findByEmail(authentication.getName())
                .or(() -> userRepository.findByUsername(authentication.getName()))
                .orElse(null);
    }

    public record ChapaInitializeRequestDto(
            @NotNull(message = "saleOrderId is required") Long saleOrderId,
            @NotNull(message = "A positive amount is required") @Positive(message = "Amount must be positive")
            BigDecimal amount,
            String currency,
            String customerEmail,
            String firstName,
            String lastName,
            String phoneNumber,
            String idempotencyKey
    ) {
    }

    public record ChapaStatusResponse(boolean enabled, String mode, String currency) {
    }
}
