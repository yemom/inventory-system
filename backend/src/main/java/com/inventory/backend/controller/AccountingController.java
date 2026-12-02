package com.inventory.backend.controller;

import com.inventory.backend.dto.AccountingDTO.*;
import com.inventory.backend.dto.ApiResponse;
import com.inventory.backend.model.User;
import com.inventory.backend.security.CustomUserDetails;
import com.inventory.backend.service.AccountingService;
import com.inventory.backend.service.ArApCreditNoteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/accounting")
@RequiredArgsConstructor
public class AccountingController {

    private final AccountingService accountingService;
    private final ArApCreditNoteService arApCreditNoteService;

    // ─── Chart of Accounts ───────────────────────────────────────────────────────

    @GetMapping("/accounts")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'FINANCIAL_REPORT_VIEW')")
    public ResponseEntity<ApiResponse<List<AccountResponse>>> listAccounts() {
        return ResponseEntity.ok(ApiResponse.ok("Chart of accounts", accountingService.listAccounts()));
    }

    @PostMapping("/accounts")
    @PreAuthorize("hasAuthority('ACCOUNTING_JOURNAL_CREATE')")
    public ResponseEntity<ApiResponse<AccountResponse>> createAccount(@Valid @RequestBody CreateAccountRequest req) {
        return ResponseEntity.status(201).body(ApiResponse.ok("Account created", accountingService.createAccount(req)));
    }

    @PutMapping("/accounts/{id}")
    @PreAuthorize("hasAuthority('ACCOUNTING_JOURNAL_CREATE')")
    public ResponseEntity<ApiResponse<AccountResponse>> updateAccount(
            @PathVariable Long id,
            @Valid @RequestBody UpdateAccountRequest req) {
        return ResponseEntity.ok(ApiResponse.ok("Account updated", accountingService.updateAccount(id, req)));
    }

    @DeleteMapping("/accounts/{id}")
    @PreAuthorize("hasAuthority('ACCOUNTING_JOURNAL_CREATE')")
    public ResponseEntity<ApiResponse<Void>> deleteAccount(@PathVariable Long id) {
        accountingService.deleteAccount(id);
        return ResponseEntity.ok(ApiResponse.ok("Account deleted", null));
    }

    // ─── Journal Entries ─────────────────────────────────────────────────────────

    @GetMapping("/journal-entries")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'FINANCIAL_REPORT_VIEW')")
    public ResponseEntity<ApiResponse<List<JournalEntryResponse>>> listJournalEntries(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.ok("Journal entries", accountingService.listJournalEntries(status, period, from, to)));
    }

    @GetMapping("/journal-entries/{id}")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'FINANCIAL_REPORT_VIEW')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> getJournalEntry(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Journal entry details", accountingService.getJournalEntry(id)));
    }

    @PostMapping("/journal-entries")
    @PreAuthorize("hasAuthority('ACCOUNTING_JOURNAL_CREATE')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> createJournalEntry(
            @Valid @RequestBody CreateJournalEntryRequest req,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        User user = userDetails != null ? userDetails.getUser() : null;
        return ResponseEntity.status(201).body(ApiResponse.ok("Draft journal entry created", accountingService.createJournalEntry(req, user)));
    }

    @PostMapping("/journal-entries/{id}/post")
    @PreAuthorize("hasAuthority('ACCOUNTING_JOURNAL_POST')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> postJournalEntry(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        User user = userDetails != null ? userDetails.getUser() : null;
        return ResponseEntity.ok(ApiResponse.ok("Journal entry posted to ledger", accountingService.postJournalEntry(id, user)));
    }

    @PostMapping("/journal-entries/{id}/reverse")
    @PreAuthorize("hasAuthority('ACCOUNTING_JOURNAL_REVERSE')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> reverseJournalEntry(
            @PathVariable Long id,
            @Valid @RequestBody ReverseJournalRequest req,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        User user = userDetails != null ? userDetails.getUser() : null;
        return ResponseEntity.ok(ApiResponse.ok("Journal entry reversed", accountingService.reverseJournalEntry(id, req.reason(), user)));
    }

    @PostMapping("/sync")
    @PreAuthorize("hasAuthority('ACCOUNTING_JOURNAL_POST')")
    public ResponseEntity<ApiResponse<Integer>> syncOperationalTransactions(
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        User user = userDetails != null ? userDetails.getUser() : null;
        int count = accountingService.syncOperationalTransactions(user);
        return ResponseEntity.ok(ApiResponse.ok("Synchronized operational transactions into journal", count));
    }

    // ─── Financial Statements & Reports ──────────────────────────────────────────

    @GetMapping("/ledger")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW')")
    public ResponseEntity<ApiResponse<GeneralLedgerReport>> getGeneralLedger(
            @RequestParam Long accountId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.ok("General ledger", accountingService.getGeneralLedger(accountId, from, to)));
    }

    @GetMapping("/trial-balance")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW')")
    public ResponseEntity<ApiResponse<TrialBalanceReport>> getTrialBalance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return ResponseEntity.ok(ApiResponse.ok("Trial balance", accountingService.getTrialBalance(asOf)));
    }

    @GetMapping("/profit-loss")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW', 'PROFIT_LOSS_READ')")
    public ResponseEntity<ApiResponse<ProfitLossReport>> getProfitLoss(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.ok("Profit and loss statement", accountingService.getProfitLoss(from, to)));
    }

    @GetMapping("/balance-sheet")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW')")
    public ResponseEntity<ApiResponse<BalanceSheetReport>> getBalanceSheet(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return ResponseEntity.ok(ApiResponse.ok("Balance sheet", accountingService.getBalanceSheet(asOf)));
    }

    @GetMapping("/reconciliation")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'ACCOUNTING_RECONCILE')")
    public ResponseEntity<ApiResponse<ReconciliationReport>> getReconciliation(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return ResponseEntity.ok(ApiResponse.ok("Reconciliation report", accountingService.getReconciliation(asOf)));
    }

    @GetMapping("/ai-insights")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW')")
    public ResponseEntity<ApiResponse<AiAccountingInsight>> getAiInsights(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.ok("AI Accounting Insights", accountingService.getAiAccountingInsights(from, to)));
    }

    @GetMapping("/cash-flow")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW', 'FINANCIAL_REPORT_VIEW')")
    public ResponseEntity<ApiResponse<CashFlowStatementReport>> getCashFlow(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.ok("Cash flow statement", accountingService.getCashFlowStatement(from, to)));
    }

    // ─── Accounting Periods & Opening Balances ──────────────────────────────────

    @GetMapping("/periods")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW')")
    public ResponseEntity<ApiResponse<List<AccountingPeriodResponse>>> listPeriods() {
        return ResponseEntity.ok(ApiResponse.ok("Accounting periods", accountingService.listPeriods()));
    }

    @PostMapping("/periods/{periodCode}/close")
    @PreAuthorize("hasAuthority('ACCOUNTING_PERIOD_CLOSE')")
    public ResponseEntity<ApiResponse<AccountingPeriodResponse>> closePeriod(
            @PathVariable String periodCode,
            @RequestBody(required = false) Map<String, String> body,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        User user = userDetails != null ? userDetails.getUser() : null;
        return ResponseEntity.ok(ApiResponse.ok("Accounting period closed",
                accountingService.closePeriod(periodCode, body == null ? null : body.get("notes"), user)));
    }

    @PostMapping("/periods/{periodCode}/reopen")
    @PreAuthorize("hasAuthority('ACCOUNTING_PERIOD_CLOSE')")
    public ResponseEntity<ApiResponse<AccountingPeriodResponse>> reopenPeriod(
            @PathVariable String periodCode,
            @RequestBody(required = false) Map<String, String> body,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        User user = userDetails != null ? userDetails.getUser() : null;
        return ResponseEntity.ok(ApiResponse.ok("Accounting period reopened",
                accountingService.reopenPeriod(periodCode, body == null ? null : body.get("reason"), user)));
    }

    @PostMapping("/opening-balances")
    @PreAuthorize("hasAuthority('ACCOUNTING_JOURNAL_POST')")
    public ResponseEntity<ApiResponse<JournalEntryResponse>> postOpeningBalances(
            @Valid @RequestBody OpeningBalanceRequest req,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        User user = userDetails != null ? userDetails.getUser() : null;
        return ResponseEntity.status(201).body(ApiResponse.ok("Opening balances posted",
                accountingService.postOpeningBalances(req, user)));
    }

    // ─── AR / AP Aging, Statements, and Credit Notes ────────────────────────────

    @GetMapping("/ar/aging")
    @PreAuthorize("hasAnyAuthority('RECEIVABLE_READ', 'ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW')")
    public ResponseEntity<ApiResponse<AgingReport>> arAging(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return ResponseEntity.ok(ApiResponse.ok("AR aging report", arApCreditNoteService.getArAging(asOf)));
    }

    @GetMapping("/ap/aging")
    @PreAuthorize("hasAnyAuthority('PAYABLE_READ', 'ACCOUNTING_VIEW', 'ACCOUNTING_REPORTS_VIEW')")
    public ResponseEntity<ApiResponse<AgingReport>> apAging(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return ResponseEntity.ok(ApiResponse.ok("AP aging report", arApCreditNoteService.getApAging(asOf)));
    }

    @GetMapping("/ar/statement/{customerId}")
    @PreAuthorize("hasAnyAuthority('RECEIVABLE_READ', 'ACCOUNTING_VIEW')")
    public ResponseEntity<ApiResponse<PartnerStatementReport>> customerStatement(@PathVariable Long customerId) {
        return ResponseEntity.ok(ApiResponse.ok("Customer statement", arApCreditNoteService.getCustomerStatement(customerId)));
    }

    @GetMapping("/ap/statement/{supplierId}")
    @PreAuthorize("hasAnyAuthority('PAYABLE_READ', 'ACCOUNTING_VIEW')")
    public ResponseEntity<ApiResponse<PartnerStatementReport>> supplierStatement(@PathVariable Long supplierId) {
        return ResponseEntity.ok(ApiResponse.ok("Supplier statement", arApCreditNoteService.getSupplierStatement(supplierId)));
    }

    @GetMapping("/credit-notes")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'RECEIVABLE_READ', 'PAYABLE_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listCreditNotes() {
        return ResponseEntity.ok(ApiResponse.ok("Credit notes", arApCreditNoteService.listCreditNotes()));
    }

    @PostMapping("/credit-notes")
    @PreAuthorize("hasAuthority('CREDIT_NOTE_CREATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> issueCreditNote(@RequestBody Map<String, Object> body) {
        String noteType = body.get("noteType") == null ? "CUSTOMER" : String.valueOf(body.get("noteType"));
        Long customerId = body.get("customerId") != null ? Long.valueOf(String.valueOf(body.get("customerId"))) : null;
        Long supplierId = body.get("supplierId") != null ? Long.valueOf(String.valueOf(body.get("supplierId"))) : null;
        Long saleOrderId = body.get("saleOrderId") != null ? Long.valueOf(String.valueOf(body.get("saleOrderId"))) : null;
        Long purchaseOrderId = body.get("purchaseOrderId") != null ? Long.valueOf(String.valueOf(body.get("purchaseOrderId"))) : null;
        BigDecimal amount = new BigDecimal(String.valueOf(body.get("amount")));
        String reason = body.get("reason") != null ? String.valueOf(body.get("reason")) : null;
        return ResponseEntity.status(201).body(ApiResponse.ok("Credit note issued",
                arApCreditNoteService.issueCreditNote(noteType, customerId, supplierId, saleOrderId, purchaseOrderId, amount, reason)));
    }

    @PostMapping("/credit-notes/{id}/apply")
    @PreAuthorize("hasAuthority('CREDIT_NOTE_CREATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> applyCreditNote(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        Long targetOrderId = Long.valueOf(String.valueOf(body.get("targetOrderId")));
        return ResponseEntity.ok(ApiResponse.ok("Credit note applied",
                arApCreditNoteService.applyCreditNote(id, targetOrderId)));
    }
}
