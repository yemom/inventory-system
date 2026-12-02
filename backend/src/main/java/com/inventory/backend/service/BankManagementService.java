package com.inventory.backend.service;

import com.inventory.backend.dto.AccountingDTO.CreateJournalLineRequest;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.tenant.BranchContext;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class BankManagementService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final BankAccountRepository bankAccountRepository;
    private final BankTransactionRepository bankTransactionRepository;
    private final BankReconciliationRepository reconciliationRepository;
    private final AccountRepository accountRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final AccountingService accountingService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAccounts() {
        String branchId = BranchContext.getCurrentBranchId();
        return bankAccountRepository.findAllByOrderByAccountNameAsc().stream()
                .filter(b -> branchId == null || b.getBranch() == null || branchId.equals(b.getBranch().getId()))
                .map(this::toAccountMap)
                .toList();
    }

    @Transactional
    public Map<String, Object> createAccount(String accountName, String accountNumber, String bankName,
                                             String accountType, String glAccountCode, BigDecimal openingBalance) {
        if (accountName == null || accountName.isBlank() || accountNumber == null || accountNumber.isBlank()) {
            throw new IllegalArgumentException("accountName and accountNumber are required.");
        }
        accountingService.seedStandardAccountsIfEmpty();
        String type = accountType == null || accountType.isBlank() ? "BANK" : accountType.trim().toUpperCase(Locale.ROOT);
        String defaultCode = "CASH".equals(type) ? "1010" : "1020";
        Account glAccount = accountRepository.findByCode(glAccountCode != null && !glAccountCode.isBlank() ? glAccountCode.trim() : defaultCode)
                .orElseThrow(() -> new EntityNotFoundException("GL account not found for bank mapping."));

        Branch branch = resolveBranch();
        BigDecimal initial = openingBalance != null ? openingBalance.setScale(2, RoundingMode.HALF_UP) : ZERO;
        if (initial.signum() < 0) {
            throw new IllegalArgumentException("Opening balance cannot be negative.");
        }

        BankAccount saved = bankAccountRepository.save(BankAccount.builder()
                .branch(branch)
                .accountName(accountName.trim())
                .accountNumber(accountNumber.trim())
                .bankName(bankName == null || bankName.isBlank() ? "Commercial Bank" : bankName.trim())
                .accountType(type)
                .currency("ETB")
                .glAccount(glAccount)
                .currentBalance(initial)
                .active(true)
                .build());

        User actor = currentUser();
        if (initial.signum() > 0) {
            accountingService.postGenericBalancedJournal(
                    "JE-BNK-OB-" + saved.getId(), LocalDate.now(), "BNK-OB-" + saved.getId(),
                    "Opening balance for bank account " + saved.getAccountName(),
                    "BANK_OPENING", String.valueOf(saved.getId()), branch, actor,
                    List.of(
                            new CreateJournalLineRequest(glAccount.getId(), null, initial, ZERO, "Bank opening balance"),
                            new CreateJournalLineRequest(null, "3010", ZERO, initial, "Owner equity opening offset")
                    ),
                    "BANK_OPENING_BALANCE");
        }
        auditLogService.log(actor != null ? actor.getId() : null,
                actor != null ? actor.getUsername() : "system",
                "BANK_ACCOUNT_CREATED", "BANK_ACCOUNT", String.valueOf(saved.getId()),
                saved.getAccountName() + " (" + saved.getAccountNumber() + ")");
        return toAccountMap(saved);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTransactions(Long bankAccountId) {
        BankAccount account = findAuthorizedAccount(bankAccountId);
        return bankTransactionRepository.findByBankAccountIdOrderByTransactionDateDescIdDesc(account.getId()).stream()
                .map(this::toTxMap)
                .toList();
    }

    @Transactional
    public Map<String, Object> recordTransaction(Long bankAccountId, LocalDate date, String type,
                                                 BigDecimal amount, String offsetAccountCode,
                                                 String reference, String description,
                                                 Long counterpartyAccountId) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Transaction amount must be positive.");
        }
        BigDecimal amt = amount.setScale(2, RoundingMode.HALF_UP);
        LocalDate txDate = date != null ? date : LocalDate.now();
        String txType = type == null ? "RECEIPT" : type.trim().toUpperCase(Locale.ROOT);
        BankAccount account = bankAccountRepository.findByIdForUpdate(bankAccountId)
                .orElseThrow(() -> new EntityNotFoundException("Bank account not found: " + bankAccountId));
        authorizeBranch(account);

        User actor = currentUser();
        Branch branch = account.getBranch() != null ? account.getBranch() : resolveBranch();
        Account bankGl = account.getGlAccount() != null
                ? account.getGlAccount()
                : accountRepository.findByCode("CASH".equals(account.getAccountType()) ? "1010" : "1020").orElseThrow();

        if ("TRANSFER".equals(txType)) {
            if (counterpartyAccountId == null || counterpartyAccountId.equals(bankAccountId)) {
                throw new IllegalArgumentException("A distinct destination bank/cash account is required for transfers.");
            }
            if (account.getCurrentBalance().compareTo(amt) < 0) {
                throw new IllegalArgumentException("Insufficient balance on source account " + account.getAccountName());
            }
            BankAccount dest = bankAccountRepository.findByIdForUpdate(counterpartyAccountId)
                    .orElseThrow(() -> new EntityNotFoundException("Destination bank account not found: " + counterpartyAccountId));
            Account destGl = dest.getGlAccount() != null
                    ? dest.getGlAccount()
                    : accountRepository.findByCode("CASH".equals(dest.getAccountType()) ? "1010" : "1020").orElseThrow();

            account.setCurrentBalance(account.getCurrentBalance().subtract(amt));
            dest.setCurrentBalance(dest.getCurrentBalance().add(amt));
            bankAccountRepository.save(account);
            bankAccountRepository.save(dest);

            String ref = reference != null && !reference.isBlank() ? reference : "TRF-" + System.currentTimeMillis();
            JournalEntry je = accountingService.postGenericBalancedJournal(
                    "JE-BNK-TRF", txDate, ref,
                    description != null ? description : "Transfer from " + account.getAccountName() + " to " + dest.getAccountName(),
                    "BANK_TRANSFER", ref, branch, actor,
                    List.of(
                            new CreateJournalLineRequest(destGl.getId(), null, amt, ZERO, "Transfer in to " + dest.getAccountName()),
                            new CreateJournalLineRequest(bankGl.getId(), null, ZERO, amt, "Transfer out from " + account.getAccountName())
                    ),
                    "BANK_TRANSFER");

            BankTransaction outTx = bankTransactionRepository.save(BankTransaction.builder()
                    .branch(branch).bankAccount(account).transactionDate(txDate)
                    .transactionType("TRANSFER_OUT").amount(amt).reference(ref)
                    .description("Transfer to " + dest.getAccountName())
                    .counterpartyAccount(dest).journalEntry(je).createdBy(actor).build());
            bankTransactionRepository.save(BankTransaction.builder()
                    .branch(branch).bankAccount(dest).transactionDate(txDate)
                    .transactionType("TRANSFER_IN").amount(amt).reference(ref)
                    .description("Transfer from " + account.getAccountName())
                    .counterpartyAccount(account).journalEntry(je).createdBy(actor).build());
            auditLogService.log(actor != null ? actor.getId() : null, actor != null ? actor.getUsername() : "system",
                    "BANK_TRANSFER", "BANK_ACCOUNT", String.valueOf(account.getId()),
                    amt + " -> " + dest.getAccountName());
            return toTxMap(outTx);
        }

        boolean inflow = "RECEIPT".equals(txType) || "DEPOSIT".equals(txType);
        if (!inflow && account.getCurrentBalance().compareTo(amt) < 0) {
            throw new IllegalArgumentException("Insufficient balance on account " + account.getAccountName());
        }
        String offsetCode = (offsetAccountCode != null && !offsetAccountCode.isBlank())
                ? offsetAccountCode.trim()
                : (inflow ? "4010" : "6050");
        String ref = reference != null && !reference.isBlank() ? reference : "BNK-" + System.currentTimeMillis();
        String desc = description != null && !description.isBlank()
                ? description : (txType + " on " + account.getAccountName());

        List<CreateJournalLineRequest> lines = inflow
                ? List.of(
                        new CreateJournalLineRequest(bankGl.getId(), null, amt, ZERO, desc),
                        new CreateJournalLineRequest(null, offsetCode, ZERO, amt, desc))
                : List.of(
                        new CreateJournalLineRequest(null, offsetCode, amt, ZERO, desc),
                        new CreateJournalLineRequest(bankGl.getId(), null, ZERO, amt, desc));

        JournalEntry je = accountingService.postGenericBalancedJournal(
                "JE-BNK", txDate, ref, desc, "BANK_TX", ref, branch, actor, lines, "BANK_TRANSACTION");

        account.setCurrentBalance(inflow
                ? account.getCurrentBalance().add(amt)
                : account.getCurrentBalance().subtract(amt));
        bankAccountRepository.save(account);

        BankTransaction saved = bankTransactionRepository.save(BankTransaction.builder()
                .branch(branch).bankAccount(account).transactionDate(txDate)
                .transactionType(inflow ? "RECEIPT" : "DISBURSEMENT").amount(amt)
                .reference(ref).description(desc).journalEntry(je).createdBy(actor).build());
        auditLogService.log(actor != null ? actor.getId() : null, actor != null ? actor.getUsername() : "system",
                "BANK_TX_" + (inflow ? "RECEIPT" : "DISBURSEMENT"), "BANK_ACCOUNT",
                String.valueOf(account.getId()), ref + " " + amt);
        return toTxMap(saved);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listReconciliations(Long bankAccountId) {
        List<BankReconciliation> rows = bankAccountId != null
                ? reconciliationRepository.findByBankAccountIdOrderByStatementDateDescIdDesc(findAuthorizedAccount(bankAccountId).getId())
                : reconciliationRepository.findAllByOrderByStatementDateDescIdDesc();
        return rows.stream().map(this::toReconMap).toList();
    }

    @Transactional
    public Map<String, Object> reconcile(Long bankAccountId, LocalDate statementDate,
                                         BigDecimal statementEndingBalance,
                                         List<Long> clearedTransactionIds, String notes) {
        if (statementEndingBalance == null) {
            throw new IllegalArgumentException("statementEndingBalance is required.");
        }
        BankAccount account = bankAccountRepository.findByIdForUpdate(bankAccountId)
                .orElseThrow(() -> new EntityNotFoundException("Bank account not found: " + bankAccountId));
        authorizeBranch(account);

        LocalDate stmtDate = statementDate != null ? statementDate : LocalDate.now();
        BigDecimal stmtBal = statementEndingBalance.setScale(2, RoundingMode.HALF_UP);
        BigDecimal bookBal = account.getCurrentBalance() != null
                ? account.getCurrentBalance().setScale(2, RoundingMode.HALF_UP) : ZERO;
        BigDecimal diff = stmtBal.subtract(bookBal).setScale(2, RoundingMode.HALF_UP);
        String status = diff.compareTo(BigDecimal.ZERO) == 0 ? "RECONCILED" : "VARIANCE";

        User actor = currentUser();
        BankReconciliation recon = reconciliationRepository.save(BankReconciliation.builder()
                .bankAccount(account)
                .statementDate(stmtDate)
                .statementEndingBalance(stmtBal)
                .bookBalance(bookBal)
                .difference(diff)
                .status(status)
                .reconciledBy(actor)
                .reconciledAt(LocalDateTime.now())
                .notes(notes)
                .build());

        if (clearedTransactionIds != null && !clearedTransactionIds.isEmpty()) {
            List<BankTransaction> txs = bankTransactionRepository.findAllById(clearedTransactionIds);
            for (BankTransaction tx : txs) {
                if (tx.getBankAccount() != null && bankAccountId.equals(tx.getBankAccount().getId())) {
                    tx.setReconciled(true);
                    tx.setReconciliation(recon);
                    bankTransactionRepository.save(tx);
                }
            }
        }
        auditLogService.log(actor != null ? actor.getId() : null, actor != null ? actor.getUsername() : "system",
                "BANK_RECONCILED", "BANK_ACCOUNT", String.valueOf(account.getId()),
                "stmt=" + stmtBal + ", book=" + bookBal + ", diff=" + diff);
        return toReconMap(recon);
    }

    private BankAccount findAuthorizedAccount(Long id) {
        BankAccount account = bankAccountRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Bank account not found: " + id));
        authorizeBranch(account);
        return account;
    }

    private void authorizeBranch(BankAccount account) {
        String branchId = BranchContext.getCurrentBranchId();
        if (branchId != null && account.getBranch() != null && !branchId.equals(account.getBranch().getId())) {
            throw new EntityNotFoundException("Bank account not found: " + account.getId());
        }
    }

    private Branch resolveBranch() {
        String branchId = BranchContext.getCurrentBranchId();
        if (branchId == null) return null;
        return branchRepository.findById(branchId).orElse(null);
    }

    private User currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) return null;
        return userRepository.findByEmail(auth.getName())
                .or(() -> userRepository.findByUsername(auth.getName()))
                .orElse(null);
    }

    private Map<String, Object> toAccountMap(BankAccount b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("accountName", b.getAccountName());
        m.put("accountNumber", b.getAccountNumber());
        m.put("bankName", b.getBankName());
        m.put("accountType", b.getAccountType());
        m.put("currency", b.getCurrency());
        m.put("currentBalance", b.getCurrentBalance());
        m.put("glAccountCode", b.getGlAccount() != null ? b.getGlAccount().getCode() : null);
        m.put("branchId", b.getBranch() != null ? b.getBranch().getId() : null);
        m.put("active", b.getActive());
        return m;
    }

    private Map<String, Object> toTxMap(BankTransaction t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("bankAccountId", t.getBankAccount() != null ? t.getBankAccount().getId() : null);
        m.put("transactionDate", t.getTransactionDate());
        m.put("transactionType", t.getTransactionType());
        m.put("amount", t.getAmount());
        m.put("reference", t.getReference());
        m.put("description", t.getDescription());
        m.put("reconciled", t.isReconciled());
        m.put("journalEntryId", t.getJournalEntry() != null ? t.getJournalEntry().getId() : null);
        return m;
    }

    private Map<String, Object> toReconMap(BankReconciliation r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("bankAccountId", r.getBankAccount() != null ? r.getBankAccount().getId() : null);
        m.put("bankAccountName", r.getBankAccount() != null ? r.getBankAccount().getAccountName() : null);
        m.put("statementDate", r.getStatementDate());
        m.put("statementEndingBalance", r.getStatementEndingBalance());
        m.put("bookBalance", r.getBookBalance());
        m.put("difference", r.getDifference());
        m.put("status", r.getStatus());
        m.put("reconciledAt", r.getReconciledAt());
        m.put("notes", r.getNotes());
        return m;
    }
}
