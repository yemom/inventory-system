package com.inventory.backend.controller;

import com.inventory.backend.dto.ApiResponse;
import com.inventory.backend.service.BankManagementService;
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
    public ResponseEntity<ApiResponse<Map<String, Object>>> createAccount(@RequestBody Map<String, Object> body) {
        String name = str(body, "accountName");
        String number = str(body, "accountNumber");
        String bankName = str(body, "bankName");
        String type = str(body, "accountType");
        String glCode = str(body, "glAccountCode");
        BigDecimal opening = body != null && body.get("openingBalance") != null
                ? new BigDecimal(String.valueOf(body.get("openingBalance"))) : BigDecimal.ZERO;
        return ResponseEntity.status(201).body(ApiResponse.ok("Bank account created",
                bankService.createAccount(name, number, bankName, type, glCode, opening)));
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
            @RequestBody Map<String, Object> body) {
        LocalDate date = body != null && body.get("transactionDate") != null
                ? LocalDate.parse(String.valueOf(body.get("transactionDate"))) : LocalDate.now();
        String type = str(body, "transactionType");
        BigDecimal amount = new BigDecimal(String.valueOf(body.get("amount")));
        String offset = str(body, "offsetAccountCode");
        String ref = str(body, "reference");
        String desc = str(body, "description");
        Long counterparty = body != null && body.get("counterpartyAccountId") != null
                ? Long.valueOf(String.valueOf(body.get("counterpartyAccountId"))) : null;
        return ResponseEntity.status(201).body(ApiResponse.ok("Bank transaction recorded",
                bankService.recordTransaction(id, date, type, amount, offset, ref, desc, counterparty)));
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
            @RequestBody Map<String, Object> body) {
        LocalDate stmtDate = body != null && body.get("statementDate") != null
                ? LocalDate.parse(String.valueOf(body.get("statementDate"))) : LocalDate.now();
        BigDecimal stmtBal = new BigDecimal(String.valueOf(body.get("statementEndingBalance")));
        @SuppressWarnings("unchecked")
        List<Number> rawIds = body != null && body.get("clearedTransactionIds") instanceof List<?> list
                ? (List<Number>) list : List.of();
        List<Long> txIds = rawIds.stream().map(Number::longValue).toList();
        String notes = str(body, "notes");
        return ResponseEntity.ok(ApiResponse.ok("Bank reconciliation saved",
                bankService.reconcile(id, stmtDate, stmtBal, txIds, notes)));
    }

    private String str(Map<String, Object> body, String key) {
        return body == null || body.get(key) == null ? null : String.valueOf(body.get(key));
    }
}
