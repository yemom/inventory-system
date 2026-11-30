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
 * Separate outgoing refund workflow for verified Chapa payments.
 * Gateway execution requires the existing refund approval to be in place and
 * {@code SALE_REFUND_APPROVE} authority (enforced in the service as well).
 */
@RestController
@RequestMapping("/api/v1/payments/chapa/refunds")
public class ChapaRefundController {

    private final ChapaRefundService chapaRefundService;
    private final UserRepository userRepository;

    public ChapaRefundController(ChapaRefundService chapaRefundService, UserRepository userRepository) {
        this.chapaRefundService = chapaRefundService;
        this.userRepository = userRepository;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PAYMENT_CREATE')")
    public ResponseEntity<ApiResponse<ChapaRefundService.ChapaRefundResult>> initiate(
            @Valid @RequestBody ChapaRefundRequestDto body) {
        return ResponseEntity.ok(ApiResponse.ok("Refund initiated; awaiting Chapa confirmation",
                chapaRefundService.initiate(
                        new ChapaRefundService.ChapaRefundCommand(
                                body.txRef(), body.amount(), body.reason(), body.idempotencyKey()),
                        currentUser(), ChapaPaymentService.currentTenant())));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PAYMENT_READ')")
    public ResponseEntity<ApiResponse<ChapaRefundService.ChapaRefundResult>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Refund status",
                chapaRefundService.get(id, ChapaPaymentService.currentTenant())));
    }

    /** Reconcile a refund with Chapa's official verification endpoint. */
    @PostMapping("/{id}/verify")
    @PreAuthorize("hasAuthority('PAYMENT_CREATE')")
    public ResponseEntity<ApiResponse<ChapaRefundService.ChapaRefundResult>> verify(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Refund verification",
                chapaRefundService.verifyAndSettle(id, currentUser(), ChapaPaymentService.currentTenant())));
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

    public record ChapaRefundRequestDto(
            @NotNull String txRef,
            @NotNull @Positive BigDecimal amount,
            String reason,
            @NotNull String idempotencyKey
    ) {
    }
}
