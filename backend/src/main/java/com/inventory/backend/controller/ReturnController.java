package com.inventory.backend.controller;

import com.inventory.backend.dto.ApiResponse;
import com.inventory.backend.dto.CreateReturnRequest;
import com.inventory.backend.dto.ReturnDecisionRequest;
import com.inventory.backend.dto.ReturnOrderDTO;
import com.inventory.backend.service.ReturnService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Customer returns and supplier returns.
 *
 * <p>Both used to live in the browser's {@code localStorage}, which meant they
 * existed on one device, appeared in no report and left the stock ledger holding
 * an unexplained adjustment. They are documents here, subject to approval, and
 * every one of them leaves a trail in the movement ledger and the cash figures.
 */
@RestController
@RequestMapping("/api/v1/returns")
@RequiredArgsConstructor
public class ReturnController {

    private final ReturnService returnService;

    @GetMapping
    @PreAuthorize("hasAuthority('RETURN_READ')")
    public ResponseEntity<ApiResponse<Page<ReturnOrderDTO>>> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok("Returns retrieved",
                returnService.search(type, status, pageable(page, size))));
    }

    /** Returns awaiting a decision. */
    @GetMapping("/pending")
    @PreAuthorize("hasAuthority('RETURN_APPROVE')")
    public ResponseEntity<ApiResponse<Page<ReturnOrderDTO>>> pending(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok("Returns awaiting approval",
                returnService.pending(pageable(page, size))));
    }

    /**
     * Raises a return of goods from a customer against an existing sale.
     *
     * <p>The quantities are capped at what is left of each sale line, so the same
     * unit cannot be returned twice.
     */
    @PostMapping("/sales/{saleOrderId}")
    @PreAuthorize("hasAuthority('RETURN_CREATE')")
    public ResponseEntity<ApiResponse<ReturnOrderDTO>> salesReturn(
            @PathVariable Long saleOrderId,
            @Valid @RequestBody CreateReturnRequest body) {
        ReturnOrderDTO created = returnService.createSalesReturn(
                saleOrderId, lines(body), body.getReason(), body.getNotes());
        return ResponseEntity.ok(ApiResponse.ok(
                "Sales return recorded (awaiting approval)", created));
    }

    /** Raises a return of goods back to a supplier. */
    @PostMapping("/purchases/{purchaseOrderId}")
    @PreAuthorize("hasAuthority('RETURN_CREATE')")
    public ResponseEntity<ApiResponse<ReturnOrderDTO>> purchaseReturn(
            @PathVariable Long purchaseOrderId,
            @Valid @RequestBody CreateReturnRequest body) {
        ReturnOrderDTO created = returnService.createPurchaseReturn(
                purchaseOrderId, lines(body), body.getReason(), body.getNotes());
        return ResponseEntity.ok(ApiResponse.ok(
                "Purchase return recorded (awaiting approval)", created));
    }

    /**
     * Accepts a return.
     *
     * <p>Stock moves and the financial reversal is posted here, not when the
     * return was raised: goods being accepted back is a judgement about whether
     * they are resellable, and an unreviewed return should not have changed any
     * balances.
     */
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('RETURN_APPROVE')")
    public ResponseEntity<ApiResponse<ReturnOrderDTO>> approve(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) ReturnDecisionRequest body) {
        return ResponseEntity.ok(ApiResponse.ok("Return approved",
                returnService.approve(id, body == null ? null : body.getNote())));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAuthority('RETURN_APPROVE')")
    public ResponseEntity<ApiResponse<ReturnOrderDTO>> reject(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) ReturnDecisionRequest body) {
        return ResponseEntity.ok(ApiResponse.ok("Return rejected",
                returnService.reject(id, body == null ? null : body.getNote())));
    }

    private static List<ReturnService.LineRequest> lines(CreateReturnRequest body) {
        return body.getLines().stream()
                .map(line -> new ReturnService.LineRequest(line.getItemId(), line.getQuantity()))
                .toList();
    }

    private static Pageable pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.max(1, Math.min(size, 100)));
    }
}