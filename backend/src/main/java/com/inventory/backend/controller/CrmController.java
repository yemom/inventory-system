package com.inventory.backend.controller;

import com.inventory.backend.dto.ApiResponse;
import com.inventory.backend.dto.CrmDTO;
import com.inventory.backend.dto.CrmStatusRequest;
import com.inventory.backend.service.CrmService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/crm")
@RequiredArgsConstructor
public class CrmController {
    private final CrmService crmService;

    @GetMapping("/leads")
    @PreAuthorize("hasAuthority('CUSTOMER_READ') or hasAuthority('SALE_READ')")
    public ResponseEntity<ApiResponse<List<CrmDTO.Lead>>> leads() {
        return ResponseEntity.ok(ApiResponse.ok("CRM leads retrieved", crmService.leads()));
    }

    @PostMapping("/leads")
    @PreAuthorize("hasAuthority('CUSTOMER_CREATE') or hasAuthority('SALE_CREATE')")
    public ResponseEntity<ApiResponse<CrmDTO.Lead>> createLead(@Valid @RequestBody CrmDTO.LeadRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("CRM lead created", crmService.createLead(request)));
    }

    @PatchMapping("/leads/{id}/status")
    @PreAuthorize("hasAuthority('CUSTOMER_UPDATE') or hasAuthority('SALE_UPDATE')")
    public ResponseEntity<ApiResponse<CrmDTO.Lead>> updateLeadStatus(
            @PathVariable Long id, @Valid @RequestBody CrmStatusRequest body) {
        return ResponseEntity.ok(ApiResponse.ok("CRM lead status updated",
                crmService.updateLeadStatus(id, body.getStatus())));
    }

    @PostMapping("/leads/{id}/convert")
    @PreAuthorize("hasAuthority('CUSTOMER_CREATE') or hasAuthority('SALE_CREATE')")
    public ResponseEntity<ApiResponse<CrmDTO.Opportunity>> convertLead(
            @PathVariable Long id, @Valid @RequestBody CrmDTO.OpportunityRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("CRM lead converted to opportunity",
                        crmService.convertLead(id, request)));
    }

    @GetMapping("/opportunities")
    @PreAuthorize("hasAuthority('SALE_READ')")
    public ResponseEntity<ApiResponse<List<CrmDTO.Opportunity>>> opportunities() {
        return ResponseEntity.ok(ApiResponse.ok("CRM opportunities retrieved", crmService.opportunities()));
    }

    @PostMapping("/opportunities")
    @PreAuthorize("hasAuthority('SALE_CREATE')")
    public ResponseEntity<ApiResponse<CrmDTO.Opportunity>> createOpportunity(
            @Valid @RequestBody CrmDTO.OpportunityRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("CRM opportunity created", crmService.createOpportunity(request)));
    }

    @PutMapping("/opportunities/{id}")
    @PreAuthorize("hasAuthority('SALE_UPDATE')")
    public ResponseEntity<ApiResponse<CrmDTO.Opportunity>> updateOpportunity(
            @PathVariable Long id, @Valid @RequestBody CrmDTO.OpportunityRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("CRM opportunity updated",
                crmService.updateOpportunity(id, request)));
    }

    @GetMapping("/quotations")
    @PreAuthorize("hasAuthority('SALE_READ')")
    public ResponseEntity<ApiResponse<List<CrmDTO.Quotation>>> quotations() {
        return ResponseEntity.ok(ApiResponse.ok("CRM quotations retrieved", crmService.quotations()));
    }

    @PostMapping("/quotations")
    @PreAuthorize("hasAuthority('SALE_CREATE')")
    public ResponseEntity<ApiResponse<CrmDTO.Quotation>> createQuotation(
            @Valid @RequestBody CrmDTO.QuotationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("CRM quotation created", crmService.createQuotation(request)));
    }

    @PatchMapping("/quotations/{id}/status")
    @PreAuthorize("hasAuthority('SALE_UPDATE')")
    public ResponseEntity<ApiResponse<CrmDTO.Quotation>> updateQuotationStatus(
            @PathVariable Long id, @Valid @RequestBody CrmStatusRequest body) {
        return ResponseEntity.ok(ApiResponse.ok("CRM quotation status updated",
                crmService.updateQuotationStatus(id, body.getStatus())));
    }

    @PostMapping("/quotations/{id}/convert")
    @PreAuthorize("hasAuthority('SALE_CREATE')")
    public ResponseEntity<ApiResponse<CrmDTO.Quotation>> convertQuotation(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("CRM quotation converted to sale",
                crmService.convertQuotation(id)));
    }

    @GetMapping("/commissions")
    @PreAuthorize("hasAuthority('SALE_READ') or hasAuthority('PAYROLL_DETAIL_VIEW')")
    public ResponseEntity<ApiResponse<List<CrmDTO.Commission>>> commissions() {
        return ResponseEntity.ok(ApiResponse.ok("CRM commissions retrieved", crmService.commissions()));
    }

    @PostMapping("/commissions/{id}/payout")
    @PreAuthorize("hasAuthority('PAYROLL_PROCESS') or hasAuthority('SALE_UPDATE')")
    public ResponseEntity<ApiResponse<CrmDTO.Commission>> recordCommissionPayout(
            @PathVariable Long id, @Valid @RequestBody CrmDTO.CommissionPayoutRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Manual commission payout recorded",
                crmService.recordCommissionPayout(id, request == null ? null : request.payoutReference())));
    }
}
