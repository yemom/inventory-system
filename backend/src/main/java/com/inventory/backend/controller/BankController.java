package com.inventory.backend.controller;

import com.inventory.backend.dto.ApiResponse;
import com.inventory.backend.dto.CreateBankAccountRequest;
import com.inventory.backend.dto.ReconcileBankRequest;
import com.inventory.backend.dto.RecordBankTransactionRequest;
import com.inventory.backend.service.BankManagementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/banking")
@RequiredArgsConstructor
public class BankController {

    private final BankManagementService bankService;

    @GetMapping("/accounts")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'PAYMENT_READ', 'FINANCIAL_REPORT_VIEW')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> accounts() {
        return ResponseEntity.ok(ApiResponse.ok("Bank & cash accounts", bankService.listAccounts()));
    }

    @PostMapping("/accounts")
    @PreAuthorize("hasAuthority('BANK_ACCOUNT_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createAccount(
            @Valid @RequestBody CreateBankAccountRequest body) {
        BigDecimal opening = body.getOpeningBalance() == null ? BigDecimal.ZERO : body.getOpeningBalance();
        return ResponseEntity.status(201).body(ApiResponse.ok("Bank account created",
                bankService.createAccount(body.getAccountName(), body.getAccountNumber(), body.getBankName(),
                        body.getAccountType(), body.getGlAccountCode(), opening)));
    }

    @GetMapping("/accounts/{id}/transactions")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_VIEW', 'PAYMENT_READ', 'ACCOUNTING_RECONCILE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> transactions(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Bank transactions", bankService.listTransactions(id)));
    }

    @PostMapping("/accounts/{id}/transactions")
    @PreAuthorize("hasAnyAuthority('BANK_ACCOUNT_MANAGE', 'PAYMENT_CREATE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordTransaction(
            @PathVariable Long id,
            @Valid @RequestBody RecordBankTransactionRequest body) {
        LocalDate date = body.getTransactionDate() == null || body.getTransactionDate().isBlank()
                ? LocalDate.now() : parseDate(body.getTransactionDate(), "transactionDate");
        return ResponseEntity.status(201).body(ApiResponse.ok("Bank transaction recorded",
                bankService.recordTransaction(id, date, body.getTransactionType(), body.getAmount(),
                        body.getOffsetAccountCode(), body.getReference(), body.getDescription(),
                        body.getCounterpartyAccountId())));
    }

    @GetMapping("/reconciliations")
    @PreAuthorize("hasAnyAuthority('ACCOUNTING_RECONCILE', 'ACCOUNTING_VIEW')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> reconciliations(
            @RequestParam(required = false) Long bankAccountId) {
        return ResponseEntity.ok(ApiResponse.ok("Bank reconciliations", bankService.listReconciliations(bankAccountId)));
    }

    @PostMapping("/accounts/{id}/reconcile")
    @PreAuthorize("hasAuthority('ACCOUNTING_RECONCILE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reconcile(
            @PathVariable Long id,
            @Valid @RequestBody ReconcileBankRequest body) {
        LocalDate stmtDate = body.getStatementDate() == null || body.getStatementDate().isBlank()
                ? LocalDate.now() : parseDate(body.getStatementDate(), "statementDate");
        List<Long> txIds = body.getClearedTransactionIds() == null ? List.of() : body.getClearedTransactionIds();
        return ResponseEntity.ok(ApiResponse.ok("Bank reconciliation saved",
                bankService.reconcile(id, stmtDate, body.getStatementEndingBalance(), txIds, body.getNotes())));
    }

    private static LocalDate parseDate(String value, String field) {
        try {
            return LocalDate.parse(value.trim());
        } catch (Exception e) {
            throw new IllegalArgumentException(field + " must be an ISO date (yyyy-MM-dd), got '" + value + "'.");
        }
    }
}
