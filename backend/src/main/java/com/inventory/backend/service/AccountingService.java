package com.inventory.backend.service;

import com.inventory.backend.dto.AccountingDTO.*;
import com.inventory.backend.dto.PayrollDTO;
import com.inventory.backend.dto.TaxSummaryDTO;
import com.inventory.backend.exception.BusinessRuleViolationException;
import com.inventory.backend.finance.FinancialCalculationService;
import com.inventory.backend.finance.FinancialSummary;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.tenant.BranchContext;
import com.inventory.backend.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountingService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final AccountRepository accountRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final JournalLineRepository journalLineRepository;
    private final SaleOrderRepository saleOrderRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final ExpenseRepository expenseRepository;
    private final PayrollPeriodRepository payrollPeriodRepository;
    private final PaymentRepository paymentRepository;
    private final ReturnOrderRepository returnOrderRepository;
    private final FinancialCalculationService financialCalculationService;
    private final ObjectProvider<TaxService> taxServiceProvider;
    private final ObjectProvider<PayrollService> payrollServiceProvider;
    private final AccountingPeriodRepository accountingPeriodRepository;
    private final WarehouseStockRepository warehouseStockRepository;
    private final StockMovementRepository stockMovementRepository;
    private final AccountingOutboxEventRepository outboxEventRepository;
    private final AuditLogService auditLogService;
    private final BankAccountRepository bankAccountRepository;

    private static final AtomicLong ENTRY_SEQ = new AtomicLong(System.currentTimeMillis() % 10000);

    // ─── Chart of Accounts ───────────────────────────────────────────────────────

    @Transactional
    public void seedStandardAccountsIfEmpty() {
        List<Account> catalog = List.of(
                sysAcc("1010", "Cash on Hand", "ASSET", "CURRENT_ASSET", "DEBIT", false, "Physical cash at registers and safe"),
                sysAcc("1020", "Bank Accounts (CBE / Telebirr)", "ASSET", "CURRENT_ASSET", "DEBIT", false, "Commercial bank and mobile money accounts"),
                sysAcc("1100", "Accounts Receivable", "ASSET", "CURRENT_ASSET", "DEBIT", true, "Credit sales owed by customers"),
                sysAcc("1200", "Merchandise Inventory", "ASSET", "CURRENT_ASSET", "DEBIT", true, "Goods held for resale"),
                sysAcc("1300", "Input VAT Receivable", "ASSET", "CURRENT_ASSET", "DEBIT", false, "Recoverable VAT on qualified supplier purchases"),
                sysAcc("1500", "Property, Plant & Equipment", "ASSET", "FIXED_ASSET", "DEBIT", false, "Tangible long-lived operating assets"),
                sysAcc("1590", "Accumulated Depreciation", "ASSET", "FIXED_ASSET", "CREDIT", false, "Contra-asset accumulated depreciation"),
                sysAcc("2010", "Accounts Payable", "LIABILITY", "CURRENT_LIABILITY", "CREDIT", true, "Amounts owed to suppliers for inventory"),
                sysAcc("2020", "Output VAT Payable", "LIABILITY", "CURRENT_LIABILITY", "CREDIT", false, "15% Ethiopian VAT collected from customers"),
                sysAcc("2030", "Employment Income Tax Payable", "LIABILITY", "CURRENT_LIABILITY", "CREDIT", false, "Withheld salary tax payable to ERCA"),
                sysAcc("2040", "Pension Contributions Payable", "LIABILITY", "CURRENT_LIABILITY", "CREDIT", false, "Employee 7% + Employer 11% POESSA pension"),
                sysAcc("2050", "Salaries & Payroll Payable", "LIABILITY", "CURRENT_LIABILITY", "CREDIT", false, "Net salaries accrued and payable to employees"),
                sysAcc("3010", "Owner's Equity & Retained Earnings", "EQUITY", "EQUITY", "CREDIT", false, "Accumulated business earnings and capital"),
                sysAcc("3020", "Current Year Earnings", "EQUITY", "EQUITY", "CREDIT", false, "Unclosed net income for open fiscal periods"),
                sysAcc("4010", "Sales Revenue", "REVENUE", "OPERATING_REVENUE", "CREDIT", false, "Income from retail and wholesale merchandise sales"),
                sysAcc("4020", "Sales Returns & Allowances", "REVENUE", "CONTRA_REVENUE", "DEBIT", false, "Customer returns and credit note allowances"),
                sysAcc("5010", "Cost of Goods Sold (COGS)", "EXPENSE", "COGS", "DEBIT", false, "Purchase cost of inventory sold"),
                sysAcc("6010", "Operating & Administrative Expenses", "EXPENSE", "OPERATING_EXPENSE", "DEBIT", false, "Rent, utilities, office, and logistics costs"),
                sysAcc("6020", "Salaries & Payroll Expense", "EXPENSE", "OPERATING_EXPENSE", "DEBIT", false, "Gross employee salaries and employer pension"),
                sysAcc("6030", "Depreciation Expense", "EXPENSE", "OPERATING_EXPENSE", "DEBIT", false, "Periodic depreciation charge on fixed assets"),
                sysAcc("6040", "Inventory Shrinkage & Write-Off Expense", "EXPENSE", "OPERATING_EXPENSE", "DEBIT", false, "Approved inventory losses, spoilage, and adjustments"),
                sysAcc("6050", "Bank Charges & Fees", "EXPENSE", "OPERATING_EXPENSE", "DEBIT", false, "Bank transfer and payment processing fees")
        );

        List<Account> toSave = new ArrayList<>();
        for (Account candidate : catalog) {
            if (!accountRepository.existsByCode(candidate.getCode())) {
                toSave.add(candidate);
            }
        }
        if (!toSave.isEmpty()) {
            accountRepository.saveAll(toSave);
            log.info("Seeded {} standard Ethiopian Chart of Accounts entries", toSave.size());
        }
    }

    private Account sysAcc(String code, String name, String category, String subCategory,
                           String normalBalance, boolean control, String description) {
        return Account.builder()
                .code(code).name(name).category(category).subCategory(subCategory)
                .normalBalance(normalBalance).controlAccount(control)
                .description(description).systemAccount(true).active(true).build();
    }

    @Transactional
    public List<AccountResponse> listAccounts() {
        seedStandardAccountsIfEmpty();
        List<Account> accounts = accountRepository.findAllByOrderByCodeAsc();
        return accounts.stream().map(this::toAccountResponse).collect(Collectors.toList());
    }

    private AccountResponse toAccountResponse(Account a) {
        BigDecimal balance = computeAccountBalance(a);
        return new AccountResponse(
                a.getId(), a.getCode(), a.getName(), a.getCategory(),
                a.getSubCategory(), a.getDescription(), a.getActive(),
                a.getSystemAccount(), balance,
                a.getParentAccount() != null ? a.getParentAccount().getId() : null,
                a.getParentAccount() != null ? a.getParentAccount().getCode() : null,
                effectiveNormalBalance(a),
                Boolean.TRUE.equals(a.getControlAccount()),
                a.getOpeningBalance() != null ? a.getOpeningBalance() : ZERO
        );
    }

    private String effectiveNormalBalance(Account a) {
        if (a.getNormalBalance() != null && !a.getNormalBalance().isBlank()) {
            return a.getNormalBalance().toUpperCase(Locale.ROOT);
        }
        return ("ASSET".equalsIgnoreCase(a.getCategory()) || "EXPENSE".equalsIgnoreCase(a.getCategory()))
                ? "DEBIT" : "CREDIT";
    }

    private BigDecimal computeAccountBalance(Account a) {
        BigDecimal netDebitMinusCredit = journalLineRepository.computeNetBalanceBefore(a.getId(), LocalDate.now().plusDays(1));
        if (netDebitMinusCredit == null) netDebitMinusCredit = BigDecimal.ZERO;
        if ("DEBIT".equalsIgnoreCase(effectiveNormalBalance(a))) {
            return netDebitMinusCredit.setScale(2, RoundingMode.HALF_UP);
        }
        return netDebitMinusCredit.negate().setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal computeAccountBalance(Long accountId, String category) {
        Account acc = accountRepository.findById(accountId).orElse(null);
        if (acc != null) {
            return computeAccountBalance(acc);
        }
        BigDecimal netDebitMinusCredit = journalLineRepository.computeNetBalanceBefore(accountId, LocalDate.now().plusDays(1));
        if (netDebitMinusCredit == null) netDebitMinusCredit = BigDecimal.ZERO;
        if ("ASSET".equalsIgnoreCase(category) || "EXPENSE".equalsIgnoreCase(category)) {
            return netDebitMinusCredit.setScale(2, RoundingMode.HALF_UP);
        }
        return netDebitMinusCredit.negate().setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional
    public AccountResponse createAccount(CreateAccountRequest req) {
        if (accountRepository.existsByCode(req.code().trim())) {
            throw new IllegalArgumentException("Account with code " + req.code() + " already exists");
        }
        String cat = req.category().trim().toUpperCase();
        String normal = req.normalBalance() != null && !req.normalBalance().isBlank()
                ? req.normalBalance().trim().toUpperCase()
                : (("ASSET".equals(cat) || "EXPENSE".equals(cat)) ? "DEBIT" : "CREDIT");
        Account parent = null;
        if (req.parentAccountId() != null) {
            parent = accountRepository.findById(req.parentAccountId())
                    .orElseThrow(() -> new NoSuchElementException("Parent account not found: " + req.parentAccountId()));
        }
        Account account = Account.builder()
                .code(req.code().trim())
                .name(req.name().trim())
                .category(cat)
                .subCategory(req.subCategory() != null ? req.subCategory().trim() : null)
                .parentAccount(parent)
                .normalBalance(normal)
                .controlAccount(Boolean.TRUE.equals(req.controlAccount()))
                .description(req.description())
                .active(true)
                .systemAccount(false)
                .build();
        Account saved = accountRepository.save(account);
        return toAccountResponse(saved);
    }

    @Transactional
    public AccountResponse updateAccount(Long id, UpdateAccountRequest req) {
        Account account = accountRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Account not found with ID: " + id));
        account.setName(req.name().trim());
        if (req.subCategory() != null) account.setSubCategory(req.subCategory().trim());
        if (req.description() != null) account.setDescription(req.description());
        if (req.active() != null) account.setActive(req.active());
        return toAccountResponse(accountRepository.save(account));
    }

    @Transactional
    public void deleteAccount(Long id) {
        Account account = accountRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Account not found with ID: " + id));
        if (Boolean.TRUE.equals(account.getSystemAccount())) {
            throw new IllegalStateException("System accounts cannot be deleted as they are mapped to operational workflows");
        }
        if (journalLineRepository.existsByAccountId(id)) {
            throw new IllegalStateException("Account cannot be deleted because it contains posted or drafted journal entries");
        }
        boolean hasChildren = accountRepository.findAllByOrderByCodeAsc().stream()
                .anyMatch(a -> a.getParentAccount() != null && id.equals(a.getParentAccount().getId()));
        if (hasChildren) {
            throw new IllegalStateException("Account cannot be deleted while child accounts reference it");
        }
        accountRepository.delete(account);
    }

    // ─── Accounting Periods & Opening Balances ──────────────────────────────────

    @Transactional
    public List<AccountingPeriodResponse> listPeriods() {
        List<AccountingPeriod> periods = accountingPeriodRepository.findAllByOrderByPeriodCodeDesc();
        if (periods.isEmpty()) {
            YearMonth current = YearMonth.now();
            AccountingPeriod seeded = accountingPeriodRepository.save(AccountingPeriod.builder()
                    .periodCode(current.toString())
                    .startDate(current.atDay(1))
                    .endDate(current.atEndOfMonth())
                    .status("OPEN")
                    .notes("Active fiscal month")
                    .build());
            periods = List.of(seeded);
        }
        return periods.stream().map(this::toPeriodResponse).collect(Collectors.toList());
    }

    @Transactional
    public AccountingPeriodResponse closePeriod(String periodCode, String notes, User actor) {
        seedStandardAccountsIfEmpty();
        YearMonth ym = YearMonth.parse(periodCode.trim());
        AccountingPeriod period = accountingPeriodRepository.findByPeriodCode(ym.toString())
                .orElseGet(() -> accountingPeriodRepository.save(AccountingPeriod.builder()
                        .periodCode(ym.toString())
                        .startDate(ym.atDay(1))
                        .endDate(ym.atEndOfMonth())
                        .status("OPEN")
                        .build()));
        if ("CLOSED".equalsIgnoreCase(period.getStatus())) {
            throw new BusinessRuleViolationException("ACCOUNTING_PERIOD_CLOSED",
                    "Accounting period " + ym + " is already closed.");
        }

        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();
        Account retainedEarnings = resolveAccount(null, "3010");
        List<Account> allAccounts = accountRepository.findAllByOrderByCodeAsc();

        JournalEntry closing = JournalEntry.builder()
                .entryNumber("JE-CLOSE-" + ym)
                .entryDate(end)
                .accountingPeriod(ym.toString())
                .reference("CLOSE-" + ym)
                .description("Fiscal period closing entry for " + ym)
                .sourceType("PERIOD_CLOSE")
                .sourceId(ym.toString())
                .status("POSTED")
                .postedAt(LocalDateTime.now())
                .postedBy(actor)
                .build();

        BigDecimal netIncome = ZERO;
        int lineNum = 1;
        for (Account a : allAccounts) {
            if (!"REVENUE".equalsIgnoreCase(a.getCategory()) && !"EXPENSE".equalsIgnoreCase(a.getCategory())) {
                continue;
            }
            BigDecimal netDrMinusCr = journalLineRepository.computeNetBalanceBetween(a.getId(), start, end);
            if (netDrMinusCr == null || netDrMinusCr.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            netDrMinusCr = netDrMinusCr.setScale(2, RoundingMode.HALF_UP);
            if (netDrMinusCr.signum() < 0) {
                // Net credit balance (typical revenue) -> debit to zero out, credit Retained Earnings
                BigDecimal amt = netDrMinusCr.negate();
                closing.addLine(JournalLine.builder().account(a).debit(amt).credit(ZERO)
                        .description("Close revenue/credit balance: " + a.getCode()).lineNumber(lineNum++).build());
                netIncome = netIncome.add(amt);
            } else {
                // Net debit balance (typical expense/contra-revenue) -> credit to zero out
                closing.addLine(JournalLine.builder().account(a).debit(ZERO).credit(netDrMinusCr)
                        .description("Close expense/debit balance: " + a.getCode()).lineNumber(lineNum++).build());
                netIncome = netIncome.subtract(netDrMinusCr);
            }
        }

        if (netIncome.compareTo(BigDecimal.ZERO) > 0) {
            closing.addLine(JournalLine.builder().account(retainedEarnings).debit(ZERO).credit(netIncome)
                    .description("Transfer net profit to Retained Earnings").lineNumber(lineNum++).build());
        } else if (netIncome.compareTo(BigDecimal.ZERO) < 0) {
            closing.addLine(JournalLine.builder().account(retainedEarnings).debit(netIncome.negate()).credit(ZERO)
                    .description("Transfer net loss to Retained Earnings").lineNumber(lineNum++).build());
        }

        if (!closing.getLines().isEmpty()) {
            closing.setTotalDebit(closing.getLines().stream().map(JournalLine::getDebit).reduce(ZERO, BigDecimal::add));
            closing.setTotalCredit(closing.getLines().stream().map(JournalLine::getCredit).reduce(ZERO, BigDecimal::add));
            if (closing.getTotalDebit().compareTo(closing.getTotalCredit()) != 0) {
                throw new IllegalStateException("Period closing entry did not balance for " + ym);
            }
            closing = journalEntryRepository.save(closing);
            period.setClosingJournal(closing);
        }

        period.setStatus("CLOSED");
        period.setClosedAt(LocalDateTime.now());
        period.setClosedBy(actor);
        period.setNotes(notes);
        AccountingPeriod saved = accountingPeriodRepository.save(period);
        auditLogService.logChange(actor != null ? actor.getId() : null,
                actor != null ? actor.getUsername() : "system",
                "ACCOUNTING_PERIOD_CLOSED", "ACCOUNTING_PERIOD", ym.toString(),
                "OPEN", "CLOSED", "SUCCESS");
        return toPeriodResponse(saved);
    }

    @Transactional
    public AccountingPeriodResponse reopenPeriod(String periodCode, String reason, User actor) {
        YearMonth ym = YearMonth.parse(periodCode.trim());
        AccountingPeriod period = accountingPeriodRepository.findByPeriodCode(ym.toString())
                .orElseThrow(() -> new NoSuchElementException("Accounting period not found: " + ym));
        if (!"CLOSED".equalsIgnoreCase(period.getStatus())) {
            throw new IllegalStateException("Accounting period " + ym + " is already OPEN.");
        }
        period.setStatus("OPEN");
        period.setReopenedAt(LocalDateTime.now());
        period.setReopenedBy(actor);
        if (reason != null && !reason.isBlank()) {
            period.setNotes(reason);
        }
        if (period.getClosingJournal() != null && "POSTED".equals(period.getClosingJournal().getStatus())) {
            JournalEntry closing = period.getClosingJournal();
            reverseJournalEntryUnchecked(closing, "Period reopened: " + (reason != null ? reason : ym), actor);
            period.setClosingJournal(null);
        }
        AccountingPeriod saved = accountingPeriodRepository.save(period);
        auditLogService.logChange(actor != null ? actor.getId() : null,
                actor != null ? actor.getUsername() : "system",
                "ACCOUNTING_PERIOD_REOPENED", "ACCOUNTING_PERIOD", ym.toString(),
                "CLOSED", "OPEN (" + (reason != null ? reason : "") + ")", "SUCCESS");
        return toPeriodResponse(saved);
    }

    @Transactional
    public JournalEntryResponse postOpeningBalances(OpeningBalanceRequest req, User actor) {
        seedStandardAccountsIfEmpty();
        ensurePeriodOpen(req.entryDate());
        List<CreateJournalLineRequest> lines = req.lines().stream()
                .map(l -> new CreateJournalLineRequest(l.accountId(), l.accountCode(), l.debit(), l.credit(), l.description()))
                .collect(Collectors.toList());
        String sourceId = "OB-" + req.entryDate() + "-" + ENTRY_SEQ.incrementAndGet();
        JournalEntryResponse draft = createJournalEntry(new CreateJournalEntryRequest(
                req.entryDate(),
                req.reference() != null && !req.reference().isBlank() ? req.reference() : "OPENING-BALANCES",
                req.description() != null && !req.description().isBlank() ? req.description() : "Opening trial balance setup",
                "OPENING_BALANCE",
                sourceId,
                lines
        ), actor);
        for (OpeningBalanceLine line : req.lines()) {
            Account acc = resolveAccount(line.accountId(), line.accountCode());
            BigDecimal d = line.debit() != null ? line.debit().setScale(2, RoundingMode.HALF_UP) : ZERO;
            BigDecimal c = line.credit() != null ? line.credit().setScale(2, RoundingMode.HALF_UP) : ZERO;
            BigDecimal net = "DEBIT".equalsIgnoreCase(effectiveNormalBalance(acc)) ? d.subtract(c) : c.subtract(d);
            acc.setOpeningBalance((acc.getOpeningBalance() != null ? acc.getOpeningBalance() : ZERO).add(net));
            accountRepository.save(acc);
        }
        return postJournalEntry(draft.id(), actor);
    }

    public void ensurePeriodOpen(LocalDate entryDate) {
        if (entryDate == null) return;
        String periodCode = YearMonth.from(entryDate).toString();
        accountingPeriodRepository.findByPeriodCode(periodCode).ifPresent(p -> {
            if ("CLOSED".equalsIgnoreCase(p.getStatus())) {
                throw new BusinessRuleViolationException("ACCOUNTING_PERIOD_CLOSED",
                        "Cannot create or modify journal postings in closed accounting period " + periodCode + ".");
            }
        });
    }

    private AccountingPeriodResponse toPeriodResponse(AccountingPeriod p) {
        return new AccountingPeriodResponse(
                p.getId(), p.getPeriodCode(), p.getStartDate(), p.getEndDate(), p.getStatus(),
                p.getClosedAt(), p.getClosedBy() != null ? p.getClosedBy().getFullName() : null,
                p.getReopenedAt(), p.getReopenedBy() != null ? p.getReopenedBy().getFullName() : null,
                p.getClosingJournal() != null ? p.getClosingJournal().getId() : null,
                p.getNotes()
        );
    }

    // ─── Journal Entries ─────────────────────────────────────────────────────────

    @Transactional
    public JournalEntryResponse createJournalEntry(CreateJournalEntryRequest req, User user) {
        seedStandardAccountsIfEmpty();
        ensurePeriodOpen(req.entryDate());

        if (req.sourceType() != null && req.sourceId() != null
                && journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus(req.sourceType(), req.sourceId(), "POSTED")) {
            throw new IllegalArgumentException("A journal already exists for this source transaction.");
        }

        String period = YearMonth.from(req.entryDate()).toString();
        String entryNumber = generateEntryNumber(req.entryDate());

        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;

        JournalEntry entry = JournalEntry.builder()
                .entryNumber(entryNumber)
                .entryDate(req.entryDate())
                .accountingPeriod(period)
                .reference(req.reference())
                .description(req.description())
                .sourceType(req.sourceType() != null ? req.sourceType() : "MANUAL")
                .sourceId(req.sourceId())
                .status("DRAFT")
                .build();

        int lineNum = 1;
        for (CreateJournalLineRequest lineReq : req.lines()) {
            Account account = resolveAccount(lineReq.accountId(), lineReq.accountCode());
            BigDecimal d = lineReq.debit() != null ? lineReq.debit().setScale(2, RoundingMode.HALF_UP) : ZERO;
            BigDecimal c = lineReq.credit() != null ? lineReq.credit().setScale(2, RoundingMode.HALF_UP) : ZERO;
            if (d.signum() < 0 || c.signum() < 0) {
                throw new IllegalArgumentException("Journal line debit and credit must be non-negative.");
            }
            if (d.signum() > 0 && c.signum() > 0) {
                throw new IllegalArgumentException("A journal line cannot have both non-zero debit and credit.");
            }

            totalDebit = totalDebit.add(d);
            totalCredit = totalCredit.add(c);

            JournalLine line = JournalLine.builder()
                    .account(account)
                    .debit(d)
                    .credit(c)
                    .description(lineReq.description() != null ? lineReq.description() : req.description())
                    .lineNumber(lineNum++)
                    .build();
            entry.addLine(line);
        }

        entry.setTotalDebit(totalDebit);
        entry.setTotalCredit(totalCredit);

        JournalEntry saved = journalEntryRepository.save(entry);
        return toJournalEntryResponse(saved);
    }

    @Transactional
    public JournalEntryResponse postJournalEntry(Long id, User user) {
        JournalEntry entry = journalEntryRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Journal entry not found: " + id));
        ensurePeriodOpen(entry.getEntryDate());

        if (!"DRAFT".equals(entry.getStatus())) {
            throw new IllegalStateException("Only DRAFT journal entries can be posted. Current status: " + entry.getStatus());
        }

        if (entry.getTotalDebit().compareTo(entry.getTotalCredit()) != 0) {
            throw new IllegalArgumentException(String.format(
                    "Unbalanced journal entry cannot be posted: Total Debits (ETB %s) != Total Credits (ETB %s)",
                    entry.getTotalDebit(), entry.getTotalCredit()));
        }
        BigDecimal lineDebits = entry.getLines().stream().map(JournalLine::getDebit)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal lineCredits = entry.getLines().stream().map(JournalLine::getCredit)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (lineDebits.compareTo(entry.getTotalDebit()) != 0 || lineCredits.compareTo(entry.getTotalCredit()) != 0) {
            throw new IllegalStateException("Journal header totals do not match its lines; entry cannot be posted.");
        }
        if (entry.getTotalDebit().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Journal entry amount must be greater than zero");
        }

        entry.setStatus("POSTED");
        entry.setPostedAt(LocalDateTime.now());
        entry.setPostedBy(user);

        JournalEntry saved = journalEntryRepository.save(entry);
        auditLogService.log(user != null ? user.getId() : null,
                user != null ? user.getUsername() : "system",
                "JOURNAL_POSTED", "JOURNAL_ENTRY", String.valueOf(saved.getId()),
                saved.getEntryNumber() + " DR/CR=" + saved.getTotalDebit());
        return toJournalEntryResponse(saved);
    }

    @Transactional
    public JournalEntryResponse reverseJournalEntry(Long id, String reason, User user) {
        JournalEntry original = journalEntryRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Journal entry not found: " + id));
        ensurePeriodOpen(LocalDate.now());
        return toJournalEntryResponse(reverseJournalEntryUnchecked(original, reason, user));
    }

    private JournalEntry reverseJournalEntryUnchecked(JournalEntry original, String reason, User user) {
        if (!"POSTED".equals(original.getStatus())) {
            throw new IllegalStateException("Only POSTED journal entries can be reversed");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reversal reason is required.");
        }

        LocalDate today = LocalDate.now();
        String revNumber = "REV-" + original.getEntryNumber();
        JournalEntry reversal = JournalEntry.builder()
                .entryNumber(revNumber)
                .entryDate(today)
                .accountingPeriod(YearMonth.from(today).toString())
                .reference("Reversal of " + original.getEntryNumber())
                .description("Reversal: " + reason)
                .sourceType("REVERSAL")
                .sourceId(String.valueOf(original.getId()))
                .status("POSTED")
                .totalDebit(original.getTotalCredit())
                .totalCredit(original.getTotalDebit())
                .postedAt(LocalDateTime.now())
                .postedBy(user)
                .branch(original.getBranch())
                .build();

        int lineNum = 1;
        for (JournalLine line : original.getLines()) {
            JournalLine revLine = JournalLine.builder()
                    .account(line.getAccount())
                    .debit(line.getCredit())
                    .credit(line.getDebit())
                    .description("Reversal line: " + line.getDescription())
                    .lineNumber(lineNum++)
                    .build();
            reversal.addLine(revLine);
        }

        JournalEntry savedReversal = journalEntryRepository.save(reversal);

        original.setStatus("REVERSED");
        original.setReversedAt(LocalDateTime.now());
        original.setReversedBy(user);
        original.setReversalEntryId(savedReversal.getId());
        original.setReversalReason(reason);
        journalEntryRepository.save(original);

        auditLogService.log(user != null ? user.getId() : null,
                user != null ? user.getUsername() : "system",
                "JOURNAL_REVERSED", "JOURNAL_ENTRY", String.valueOf(original.getId()),
                original.getEntryNumber() + " -> " + revNumber + " (" + reason + ")");
        return savedReversal;
    }

    @Transactional(readOnly = true)
    public List<JournalEntryResponse> listJournalEntries(String status, String period, LocalDate from, LocalDate to) {
        List<JournalEntry> entries;
        if (from != null && to != null) {
            entries = journalEntryRepository.findByEntryDateBetweenOrderByEntryDateDescIdDesc(from, to);
        } else if (period != null && !period.isBlank()) {
            entries = journalEntryRepository.findByAccountingPeriodOrderByEntryDateDescIdDesc(period);
        } else if (status != null && !status.isBlank()) {
            entries = journalEntryRepository.findByStatusOrderByEntryDateDescIdDesc(status);
        } else {
            entries = journalEntryRepository.findAllByOrderByEntryDateDescIdDesc();
        }
        return entries.stream().map(this::toJournalEntryResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public JournalEntryResponse getJournalEntry(Long id) {
        return journalEntryRepository.findById(id)
                .map(this::toJournalEntryResponse)
                .orElseThrow(() -> new NoSuchElementException("Journal entry not found: " + id));
    }

    private JournalEntryResponse toJournalEntryResponse(JournalEntry e) {
        List<JournalLineResponse> lines = e.getLines().stream().map(l -> new JournalLineResponse(
                l.getId(),
                l.getAccount().getId(),
                l.getAccount().getCode(),
                l.getAccount().getName(),
                l.getDebit(),
                l.getCredit(),
                l.getDescription(),
                l.getLineNumber()
        )).collect(Collectors.toList());

        return new JournalEntryResponse(
                e.getId(),
                e.getEntryNumber(),
                e.getEntryDate(),
                e.getAccountingPeriod(),
                e.getReference(),
                e.getDescription(),
                e.getSourceType(),
                e.getSourceId(),
                e.getStatus(),
                e.getTotalDebit(),
                e.getTotalCredit(),
                e.getPostedAt(),
                e.getPostedBy() != null ? e.getPostedBy().getFullName() : null,
                e.getReversedAt(),
                e.getReversedBy() != null ? e.getReversedBy().getFullName() : null,
                e.getReversalEntryId(),
                e.getReversalReason(),
                lines
        );
    }

    private Account resolveAccount(Long id, String code) {
        if (id != null) {
            return accountRepository.findById(id)
                    .orElseThrow(() -> new NoSuchElementException("Account not found with ID: " + id));
        }
        if (code != null && !code.isBlank()) {
            return accountRepository.findByCode(code.trim())
                    .orElseThrow(() -> new NoSuchElementException("Account not found with code: " + code));
        }
        throw new IllegalArgumentException("Either accountId or accountCode must be provided");
    }

    private String generateEntryNumber(LocalDate date) {
        return String.format("JE-%d%02d-%05d", date.getYear(), date.getMonthValue(), ENTRY_SEQ.incrementAndGet());
    }

    // ─── Automatic Operational Transaction Sync & Event Engine (Idempotent) ─────

    @Transactional
    public int syncOperationalTransactions(User systemUser) {
        seedStandardAccountsIfEmpty();
        int synced = 0;

        if (journalEntryRepository.findAll().stream()
                .anyMatch(j -> "DRAFT".equalsIgnoreCase(j.getStatus()) && j.getSourceType() != null
                        && !"MANUAL".equalsIgnoreCase(j.getSourceType()))) {
            throw new IllegalStateException("Operational sync requires review of existing source-linked draft journals first.");
        }

        // 1. Sales Orders
        for (SaleOrder so : saleOrderRepository.findAll()) {
            if (postSaleJournal(so, systemUser)) synced++;
        }

        // 2. Approved Expenses
        for (Expense exp : expenseRepository.findAll()) {
            if (postExpenseJournal(exp, systemUser)) synced++;
        }

        // 3. Received Purchase Orders
        for (PurchaseOrder po : purchaseOrderRepository.findAll()) {
            String poKey = String.valueOf(po.getId());
            boolean alreadyPosted = journalEntryRepository.findAll().stream()
                    .anyMatch(j -> "PURCHASE".equals(j.getSourceType()) && !"REVERSED".equals(j.getStatus())
                            && j.getSourceId() != null
                            && (j.getSourceId().equals(poKey) || j.getSourceId().startsWith(poKey + "-PARTIAL-")));
            if (alreadyPosted) continue;
            if (PurchaseOrder.STATUS_RECEIVED.equalsIgnoreCase(po.getStatus())
                    || PurchaseOrder.STATUS_PARTIALLY_RECEIVED.equalsIgnoreCase(po.getStatus())) {
                BigDecimal receivedNet = po.getItems() == null ? ZERO : po.getItems().stream()
                        .map(i -> nz(i.getUnitCost()).multiply(BigDecimal.valueOf(i.getEffectiveReceived())))
                        .reduce(ZERO, BigDecimal::add);
                if (receivedNet.signum() > 0) {
                    BigDecimal totalAmt = nz(po.getTotalAmount());
                    BigDecimal taxAmt = nz(po.getTax());
                    BigDecimal netTotal = totalAmt.subtract(taxAmt).max(ZERO);
                    BigDecimal ratio = netTotal.signum() > 0
                            ? receivedNet.divide(netTotal, 6, RoundingMode.HALF_UP).min(BigDecimal.ONE)
                            : BigDecimal.ONE;
                    BigDecimal proportionalTax = taxAmt.multiply(ratio).setScale(2, RoundingMode.HALF_UP);
                    BigDecimal paidApplied = nz(po.getAmountPaid()).min(receivedNet.add(proportionalTax));
                    if (postPurchaseReceiptJournal(po, receivedNet, proportionalTax, paidApplied,
                            String.valueOf(po.getId()), systemUser)) {
                        synced++;
                    }
                }
            }
        }

        // 4. Completed Payments (Customer collections, Supplier payments, Tax settlements, Refunds)
        for (Payment pay : paymentRepository.findAll()) {
            if (postPaymentJournal(pay, systemUser)) synced++;
        }

        // 5. Approved Returns (Sales & Purchase)
        for (ReturnOrder ret : returnOrderRepository.findAll()) {
            if (postReturnJournal(ret, systemUser)) synced++;
        }

        // 6. Approved Inventory Adjustments / Shrinkage / Write-offs
        for (StockMovement sm : stockMovementRepository.findAll()) {
            if (postInventoryAdjustmentJournal(sm, systemUser)) synced++;
        }

        // 7. Finalized & Paid Payroll Periods
        for (PayrollPeriod period : payrollPeriodRepository.findAll()) {
            if ("FINALIZED".equalsIgnoreCase(period.getStatus()) || "PAID".equalsIgnoreCase(period.getStatus())) {
                if (postPayrollAccrualJournal(period, systemUser)) synced++;
            }
            if ("PAID".equalsIgnoreCase(period.getStatus())) {
                if (postPayrollDisbursementJournal(period, systemUser)) synced++;
            }
        }

        log.info("Synchronized {} operational transactions into double-entry journal", synced);
        return synced;
    }

    @Transactional
    public boolean postSaleJournal(SaleOrder so, User systemUser) {
        if (so == null || so.getId() == null) return false;
        String sourceId = String.valueOf(so.getId());
        if (journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("SALE", sourceId, "POSTED")) return false;
        if ("CANCELLED".equalsIgnoreCase(so.getStatus()) || "REFUNDED".equalsIgnoreCase(so.getStatus())) return false;
        // Pending Chapa sales have only temporary stock reservations (no physical
        // deduction and no confirmed payment), so revenue/COGS/AR are deferred until verified.
        if ("CHAPA".equalsIgnoreCase(so.getPaymentMethod()) && "PENDING".equalsIgnoreCase(so.getStatus())) {
            return false;
        }
        BigDecimal totalAmount = so.getFinalAmount() != null ? so.getFinalAmount()
                : (so.getTotalAmount() != null ? so.getTotalAmount() : ZERO);
        if (totalAmount.compareTo(BigDecimal.ZERO) <= 0) return false;

        seedStandardAccountsIfEmpty();
        LocalDate entryDate = so.getTransactionDate() != null ? so.getTransactionDate().toLocalDate() : LocalDate.now();
        ensurePeriodOpen(entryDate);

        Account cashAccount = resolveCashOrBankAccount(so.getPaymentMethod(), null);
        Account arAccount = reqSys("1100");
        Account invAccount = reqSys("1200");
        Account vatAccount = reqSys("2020");
        Account salesAccount = reqSys("4010");
        Account cogsAccount = reqSys("5010");

        BigDecimal taxAmount = nz(so.getTax());
        BigDecimal netSales = totalAmount.subtract(taxAmount);
        boolean chapa = "CHAPA".equalsIgnoreCase(so.getPaymentMethod() == null ? "" : so.getPaymentMethod());
        BigDecimal paid = chapa ? ZERO
                : (so.getAmountPaid() != null ? so.getAmountPaid()
                    : ("PAID".equalsIgnoreCase(so.getPaymentStatus()) || "PAID".equalsIgnoreCase(so.getStatus()) ? totalAmount : ZERO));
        BigDecimal unpaid = totalAmount.subtract(paid);
        BigDecimal cogs = nz(so.getCostOfGoodsSold());

        JournalEntry entry = buildPostedHeader("JE-SALE-" + so.getId(), entryDate,
                so.getOrderNumber() != null ? so.getOrderNumber() : "SO-" + so.getId(),
                "Sale order revenue recognition: " + (so.getCustomer() != null ? so.getCustomer().getName() : "Walk-in"),
                "SALE", sourceId, so.getBranch(), systemUser);

        int lNum = 1;
        if (paid.signum() > 0) {
            entry.addLine(JournalLine.builder().account(cashAccount).debit(paid).credit(ZERO).description("Receipt on sale (" + so.getPaymentMethod() + ")").lineNumber(lNum++).build());
        }
        if (unpaid.signum() > 0) {
            entry.addLine(JournalLine.builder().account(arAccount).debit(unpaid).credit(ZERO).description("Customer receivable").lineNumber(lNum++).build());
        }
        if (netSales.signum() > 0) {
            entry.addLine(JournalLine.builder().account(salesAccount).debit(ZERO).credit(netSales).description("Merchandise sales revenue").lineNumber(lNum++).build());
        }
        if (taxAmount.signum() > 0) {
            entry.addLine(JournalLine.builder().account(vatAccount).debit(ZERO).credit(taxAmount).description("15% Output VAT payable").lineNumber(lNum++).build());
        }
        if (cogs.signum() > 0) {
            entry.addLine(JournalLine.builder().account(cogsAccount).debit(cogs).credit(ZERO).description("Cost of goods sold").lineNumber(lNum++).build());
            entry.addLine(JournalLine.builder().account(invAccount).debit(ZERO).credit(cogs).description("Inventory reduction").lineNumber(lNum++).build());
        }

        saveBalancedOperationalEntry(entry, "SALE_RECOGNIZED");
        return true;
    }

    @Transactional
    public boolean postSaleReversalJournal(SaleOrder so, String reasonType, User actor) {
        if (so == null || so.getId() == null) return false;
        String sourceType = "SALE_REVERSAL";
        String sourceId = so.getId() + "-" + reasonType;
        if (journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus(sourceType, sourceId, "POSTED")) return false;
        BigDecimal totalAmount = nz(so.getFinalAmount() != null ? so.getFinalAmount() : so.getTotalAmount());
        if (totalAmount.signum() <= 0) return false;

        seedStandardAccountsIfEmpty();
        LocalDate entryDate = LocalDate.now();
        ensurePeriodOpen(entryDate);

        Account cashOrBank = resolveCashOrBankAccount(so.getPaymentMethod(), null);
        Account arAccount = reqSys("1100");
        Account invAccount = reqSys("1200");
        Account vatAccount = reqSys("2020");
        Account returnsAccount = reqSys("4020");
        Account cogsAccount = reqSys("5010");

        BigDecimal taxAmount = nz(so.getTax());
        BigDecimal netSales = totalAmount.subtract(taxAmount);
        BigDecimal paid = nz(so.getAmountPaid()).min(totalAmount);
        BigDecimal unpaid = totalAmount.subtract(paid);
        BigDecimal cogs = nz(so.getCostOfGoodsSold());

        JournalEntry entry = buildPostedHeader("JE-SREV-" + so.getId() + "-" + ENTRY_SEQ.incrementAndGet(),
                entryDate, so.getOrderNumber(),
                "Sale " + reasonType.toLowerCase(Locale.ROOT) + ": " + so.getOrderNumber(),
                sourceType, sourceId, so.getBranch(), actor);

        int lNum = 1;
        if (netSales.signum() > 0) {
            entry.addLine(JournalLine.builder().account(returnsAccount).debit(netSales).credit(ZERO).description("Sales reversal (" + reasonType + ")").lineNumber(lNum++).build());
        }
        if (taxAmount.signum() > 0) {
            entry.addLine(JournalLine.builder().account(vatAccount).debit(taxAmount).credit(ZERO).description("Output VAT reversed").lineNumber(lNum++).build());
        }
        if (paid.signum() > 0) {
            entry.addLine(JournalLine.builder().account(cashOrBank).debit(ZERO).credit(paid).description("Refund/credit on voided/refunded sale").lineNumber(lNum++).build());
        }
        if (unpaid.signum() > 0) {
            entry.addLine(JournalLine.builder().account(arAccount).debit(ZERO).credit(unpaid).description("Customer receivable cleared").lineNumber(lNum++).build());
        }
        if (cogs.signum() > 0) {
            entry.addLine(JournalLine.builder().account(invAccount).debit(cogs).credit(ZERO).description("Inventory restocked").lineNumber(lNum++).build());
            entry.addLine(JournalLine.builder().account(cogsAccount).debit(ZERO).credit(cogs).description("COGS reversed").lineNumber(lNum++).build());
        }

        saveBalancedOperationalEntry(entry, "SALE_" + reasonType);
        return true;
    }

    @Transactional
    public boolean postPurchaseReceiptJournal(PurchaseOrder po, BigDecimal netCost, BigDecimal taxAmount,
                                              BigDecimal paidNow, String sourceKey, User actor) {
        if (po == null || po.getId() == null) return false;
        String sourceType = "PURCHASE";
        if (journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus(sourceType, sourceKey, "POSTED")) return false;
        BigDecimal net = nz(netCost);
        BigDecimal tax = nz(taxAmount);
        BigDecimal gross = net.add(tax);
        if (gross.signum() <= 0) return false;

        seedStandardAccountsIfEmpty();
        LocalDate entryDate = LocalDate.now();
        ensurePeriodOpen(entryDate);

        Account invAccount = reqSys("1200");
        Account inputVatAccount = reqSys("1300");
        Account apAccount = reqSys("2010");
        Account cashAccount = reqSys("1010");

        BigDecimal paid = nz(paidNow).min(gross);
        BigDecimal payable = gross.subtract(paid);

        JournalEntry entry = buildPostedHeader("JE-PO-" + sourceKey + "-" + ENTRY_SEQ.incrementAndGet(),
                entryDate, po.getOrderNumber(),
                "Purchase receipt: " + (po.getSupplierName() != null ? po.getSupplierName() : po.getOrderNumber()),
                sourceType, sourceKey, po.getBranch(), actor);

        int lNum = 1;
        if (net.signum() > 0) {
            entry.addLine(JournalLine.builder().account(invAccount).debit(net).credit(ZERO).description("Inventory received at cost").lineNumber(lNum++).build());
        }
        if (tax.signum() > 0) {
            entry.addLine(JournalLine.builder().account(inputVatAccount).debit(tax).credit(ZERO).description("Recoverable Input VAT on purchase").lineNumber(lNum++).build());
        }
        if (paid.signum() > 0) {
            entry.addLine(JournalLine.builder().account(cashAccount).debit(ZERO).credit(paid).description("Opening payment on purchase").lineNumber(lNum++).build());
        }
        if (payable.signum() > 0) {
            entry.addLine(JournalLine.builder().account(apAccount).debit(ZERO).credit(payable).description("Accounts Payable to supplier").lineNumber(lNum++).build());
        }

        saveBalancedOperationalEntry(entry, "PURCHASE_RECEIVED");
        return true;
    }

    @Transactional
    public boolean postPaymentJournal(Payment pay, User actor) {
        if (pay == null || pay.getId() == null) return false;
        if (pay.isJournalSynced()) return false;
        if (pay.getDirection() == null || !Payment.STATUS_COMPLETED.equals(pay.getStatus())) return false;
        if (pay.getAmount() == null || pay.getAmount().signum() <= 0) return false;

        String sourceId = pay.getReference() != null ? pay.getReference() : String.valueOf(pay.getId());
        if (journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("PAYMENT", sourceId, "POSTED")) {
            pay.setJournalSynced(true);
            paymentRepository.save(pay);
            return false;
        }

        // Opening payment created inside SaleOrderService is already recognized by JE-SALE-{id}.
        // Chapa payments always settle separately via JE-PAY because JE-SALE records 1100 AR for CHAPA.
        if (pay.getSaleOrder() != null && pay.getReference() != null
                && !"CHAPA".equalsIgnoreCase(pay.getPaymentMethod())
                && pay.getReference().startsWith("PAY-" + pay.getSaleOrder().getOrderNumber())
                && Payment.DIRECTION_IN.equalsIgnoreCase(pay.getDirection())
                && journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("SALE", String.valueOf(pay.getSaleOrder().getId()), "POSTED")) {
            pay.setJournalSynced(true);
            paymentRepository.save(pay);
            return false;
        }

        seedStandardAccountsIfEmpty();
        LocalDate entryDate = pay.getTransactionDate() != null ? pay.getTransactionDate().toLocalDate() : LocalDate.now();
        ensurePeriodOpen(entryDate);

        Account cashOrBank = resolveCashOrBankAccount(pay.getPaymentMethod(), pay.getBankAccountId());
        Account arAccount = reqSys("1100");
        Account apAccount = reqSys("2010");
        Account vatPayable = reqSys("2020");

        JournalEntry entry = buildPostedHeader("JE-PAY-" + pay.getId() + "-" + ENTRY_SEQ.incrementAndGet(),
                entryDate, pay.getReference(),
                "Payment (" + pay.getPartyType() + "): " + pay.getReference(),
                "PAYMENT", sourceId, pay.getBranch(), actor);

        BigDecimal amt = pay.getAmount().setScale(2, RoundingMode.HALF_UP);
        if (Payment.PARTY_CUSTOMER.equalsIgnoreCase(pay.getPartyType())) {
            if (Payment.DIRECTION_OUT.equalsIgnoreCase(pay.getEffectiveDirection())) {
                entry.addLine(JournalLine.builder().account(arAccount).debit(amt).credit(ZERO).description("Customer refund settlement").lineNumber(1).build());
                entry.addLine(JournalLine.builder().account(cashOrBank).debit(ZERO).credit(amt).description("Refund disbursed (" + pay.getPaymentMethod() + ")").lineNumber(2).build());
            } else {
                entry.addLine(JournalLine.builder().account(cashOrBank).debit(amt).credit(ZERO).description("Customer collection (" + pay.getPaymentMethod() + ")").lineNumber(1).build());
                entry.addLine(JournalLine.builder().account(arAccount).debit(ZERO).credit(amt).description("Receipt applied to receivable").lineNumber(2).build());
            }
        } else if (Payment.PARTY_SUPPLIER.equalsIgnoreCase(pay.getPartyType())) {
            entry.addLine(JournalLine.builder().account(apAccount).debit(amt).credit(ZERO).description("Supplier payable settlement").lineNumber(1).build());
            entry.addLine(JournalLine.builder().account(cashOrBank).debit(ZERO).credit(amt).description("Supplier disbursement (" + pay.getPaymentMethod() + ")").lineNumber(2).build());
        } else if ("TAX".equalsIgnoreCase(pay.getPartyType())) {
            entry.addLine(JournalLine.builder().account(vatPayable).debit(amt).credit(ZERO).description("Tax liability settlement (ERCA)").lineNumber(1).build());
            entry.addLine(JournalLine.builder().account(cashOrBank).debit(ZERO).credit(amt).description("Tax payment disbursement").lineNumber(2).build());
        } else {
            entry.addLine(JournalLine.builder().account(cashOrBank).debit(amt).credit(ZERO).description(pay.getPaymentMethod()).lineNumber(1).build());
            entry.addLine(JournalLine.builder().account(apAccount).debit(ZERO).credit(amt).description("Other payment settlement").lineNumber(2).build());
        }

        saveBalancedOperationalEntry(entry, "PAYMENT_RECORDED");
        pay.setJournalSynced(true);
        paymentRepository.save(pay);
        return true;
    }

    @Transactional
    public boolean postExpenseJournal(Expense exp, User actor) {
        if (exp == null || exp.getId() == null) return false;
        String sourceId = String.valueOf(exp.getId());
        if (journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("EXPENSE", sourceId, "POSTED")) return false;
        if (!Expense.STATUS_APPROVED.equals(exp.getStatus()) || exp.getAmount() == null || exp.getAmount().signum() <= 0) {
            return false;
        }
        seedStandardAccountsIfEmpty();
        LocalDate entryDate = exp.getTransactionDate() != null ? exp.getTransactionDate().toLocalDate() : LocalDate.now();
        ensurePeriodOpen(entryDate);

        Account expAccount = reqSys("6010");
        Account cashAccount = reqSys("1010");
        BigDecimal amt = exp.getAmount().setScale(2, RoundingMode.HALF_UP);

        JournalEntry entry = buildPostedHeader("JE-EXP-" + exp.getId(), entryDate,
                exp.getReference() != null ? exp.getReference() : "EXP-" + exp.getId(),
                "Operating expense: " + (exp.getDescription() != null ? exp.getDescription() : exp.getCategory()),
                "EXPENSE", sourceId, exp.getBranch(), actor);
        entry.addLine(JournalLine.builder().account(expAccount).debit(amt).credit(ZERO).description(exp.getCategory()).lineNumber(1).build());
        entry.addLine(JournalLine.builder().account(cashAccount).debit(ZERO).credit(amt).description("Expense payment").lineNumber(2).build());

        saveBalancedOperationalEntry(entry, "EXPENSE_APPROVED");
        return true;
    }

    @Transactional
    public boolean postReturnJournal(ReturnOrder ret, User actor) {
        if (ret == null || ret.getId() == null) return false;
        String sourceId = String.valueOf(ret.getId());
        if (journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("RETURN", sourceId, "POSTED")) return false;
        if (!ReturnOrder.STATUS_APPROVED.equals(ret.getStatus()) || ret.getTotalAmount() == null || ret.getTotalAmount().signum() <= 0) {
            return false;
        }

        seedStandardAccountsIfEmpty();
        LocalDate entryDate = ret.getTransactionDate() != null ? ret.getTransactionDate().toLocalDate() : LocalDate.now();
        ensurePeriodOpen(entryDate);

        Account arAccount = reqSys("1100");
        Account invAccount = reqSys("1200");
        Account apAccount = reqSys("2010");
        Account returnsAccount = reqSys("4020");
        Account cogsAccount = reqSys("5010");

        BigDecimal returnAmt = ret.getTotalAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal restoredCost = ret.getItems() == null ? ZERO : ret.getItems().stream()
                .map(i -> nz(i.getUnitCost()).multiply(BigDecimal.valueOf(i.getQuantity() != null ? i.getQuantity() : 0)))
                .reduce(ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);

        JournalEntry entry = buildPostedHeader("JE-RET-" + ret.getId(), entryDate, ret.getReturnNumber(),
                (ret.isSalesReturn() ? "Sales return: " : "Purchase return: ") + ret.getReturnNumber(),
                "RETURN", sourceId, ret.getBranch(), actor);

        int lNum = 1;
        if (ret.isSalesReturn()) {
            entry.addLine(JournalLine.builder().account(returnsAccount).debit(returnAmt).credit(ZERO).description("Sales return - revenue allowance").lineNumber(lNum++).build());
            entry.addLine(JournalLine.builder().account(arAccount).debit(ZERO).credit(returnAmt).description("Customer credit/receivable reduction").lineNumber(lNum++).build());
            if (restoredCost.signum() > 0) {
                entry.addLine(JournalLine.builder().account(invAccount).debit(restoredCost).credit(ZERO).description("Inventory restored from customer return").lineNumber(lNum++).build());
                entry.addLine(JournalLine.builder().account(cogsAccount).debit(ZERO).credit(restoredCost).description("COGS reversed on returned goods").lineNumber(lNum++).build());
            }
        } else {
            entry.addLine(JournalLine.builder().account(apAccount).debit(returnAmt).credit(ZERO).description("Accounts Payable reversed on purchase return").lineNumber(lNum++).build());
            entry.addLine(JournalLine.builder().account(invAccount).debit(ZERO).credit(returnAmt).description("Inventory reduced by supplier return").lineNumber(lNum++).build());
        }

        saveBalancedOperationalEntry(entry, "RETURN_APPROVED");
        return true;
    }

    @Transactional
    public boolean postInventoryAdjustmentJournal(StockMovement sm, User actor) {
        if (sm == null || sm.getId() == null) return false;
        if (!StockMovement.Status.APPROVED.equals(sm.getStatus())) return false;
        String type = sm.getType();
        if (!StockMovement.TYPE_ADJUSTMENT.equals(type)
                && !StockMovement.TYPE_DAMAGE.equals(type)
                && !StockMovement.TYPE_EXPIRY.equals(type)
                && !StockMovement.TYPE_STOCK_COUNT.equals(type)) {
            return false;
        }
        String sourceId = String.valueOf(sm.getId());
        if (journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("INVENTORY_ADJUSTMENT", sourceId, "POSTED")) {
            return false;
        }
        int delta = sm.getQuantity() != null ? sm.getQuantity() : 0;
        if (delta == 0) return false;
        BigDecimal unitCost = sm.getUnitCost() != null ? sm.getUnitCost()
                : (sm.getProduct() != null ? nz(sm.getProduct().getPurchasePrice()) : ZERO);
        BigDecimal value = unitCost.multiply(BigDecimal.valueOf(Math.abs(delta))).setScale(2, RoundingMode.HALF_UP);
        if (value.signum() <= 0) return false;

        seedStandardAccountsIfEmpty();
        LocalDate entryDate = sm.getCreatedAt() != null ? sm.getCreatedAt().toLocalDate() : LocalDate.now();
        ensurePeriodOpen(entryDate);

        Account invAccount = reqSys("1200");
        Account shrinkageAccount = reqSys("6040");
        Account cogsAccount = reqSys("5010");

        JournalEntry entry = buildPostedHeader("JE-INV-" + sm.getId(), entryDate,
                sm.getReference() != null ? sm.getReference() : "ADJ-" + sm.getId(),
                "Inventory adjustment (" + type + "): " + (sm.getProduct() != null ? sm.getProduct().getName() : ""),
                "INVENTORY_ADJUSTMENT", sourceId, sm.getBranch(), actor);

        if (delta > 0) {
            entry.addLine(JournalLine.builder().account(invAccount).debit(value).credit(ZERO).description("Inventory positive count adjustment").lineNumber(1).build());
            entry.addLine(JournalLine.builder().account(cogsAccount).debit(ZERO).credit(value).description("Inventory variance gain").lineNumber(2).build());
        } else {
            entry.addLine(JournalLine.builder().account(shrinkageAccount).debit(value).credit(ZERO).description("Inventory shrinkage/write-off (" + type + ")").lineNumber(1).build());
            entry.addLine(JournalLine.builder().account(invAccount).debit(ZERO).credit(value).description("Inventory write-down").lineNumber(2).build());
        }

        saveBalancedOperationalEntry(entry, "INVENTORY_ADJUSTED");
        return true;
    }

    @Transactional
    public boolean postPayrollAccrualJournal(PayrollPeriod period, User actor) {
        if (period == null || period.getId() == null) return false;
        if (!"FINALIZED".equalsIgnoreCase(period.getStatus()) && !"PAID".equalsIgnoreCase(period.getStatus())) return false;
        String sourceId = String.valueOf(period.getId());
        if (journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("PAYROLL_ACCRUAL", sourceId, "POSTED")) return false;
        BigDecimal employerCost = nz(period.getEmployerCost());
        if (employerCost.signum() <= 0) return false;

        seedStandardAccountsIfEmpty();
        LocalDate entryDate = YearMonth.of(period.getYear(), period.getMonth()).atEndOfMonth();
        ensurePeriodOpen(entryDate);

        Account payrollExp = reqSys("6020");
        Account taxPayable = reqSys("2030");
        Account pensionPayable = reqSys("2040");
        Account salariesPayable = reqSys("2050");

        BigDecimal tax = nz(period.getEmploymentTax());
        BigDecimal totalPension = nz(period.getEmployeePension()).add(nz(period.getEmployerPension()));
        BigDecimal net = nz(period.getNetPayroll());

        JournalEntry entry = buildPostedHeader("JE-PR-ACC-" + period.getYear() + "-" + period.getMonth() + "-" + period.getId(),
                entryDate, "PAYROLL-" + period.getYear() + "-" + String.format("%02d", period.getMonth()),
                "Payroll accrual for " + period.getYear() + "-" + String.format("%02d", period.getMonth()),
                "PAYROLL_ACCRUAL", sourceId, null, actor);

        int lNum = 1;
        entry.addLine(JournalLine.builder().account(payrollExp).debit(employerCost).credit(ZERO).description("Gross salary & employer pension expense").lineNumber(lNum++).build());
        if (tax.signum() > 0) {
            entry.addLine(JournalLine.builder().account(taxPayable).debit(ZERO).credit(tax).description("Employment income tax withheld").lineNumber(lNum++).build());
        }
        if (totalPension.signum() > 0) {
            entry.addLine(JournalLine.builder().account(pensionPayable).debit(ZERO).credit(totalPension).description("Employee & employer pension payable").lineNumber(lNum++).build());
        }
        if (net.signum() > 0) {
            entry.addLine(JournalLine.builder().account(salariesPayable).debit(ZERO).credit(net).description("Net salaries payable").lineNumber(lNum++).build());
        }

        saveBalancedOperationalEntry(entry, "PAYROLL_FINALIZED");
        return true;
    }

    @Transactional
    public boolean postPayrollDisbursementJournal(PayrollPeriod period, User actor) {
        if (period == null || period.getId() == null) return false;
        if (!"PAID".equalsIgnoreCase(period.getStatus())) return false;
        String sourceId = String.valueOf(period.getId());
        if (journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("PAYROLL_PAY", sourceId, "POSTED")) return false;
        BigDecimal net = nz(period.getNetPayroll());
        if (net.signum() <= 0) return false;

        seedStandardAccountsIfEmpty();
        LocalDate entryDate = period.getPaidAt() != null ? period.getPaidAt().toLocalDate() : LocalDate.now();
        ensurePeriodOpen(entryDate);

        Account salariesPayable = reqSys("2050");
        Account bankAccount = reqSys("1020");

        JournalEntry entry = buildPostedHeader("JE-PR-PAY-" + period.getYear() + "-" + period.getMonth() + "-" + period.getId(),
                entryDate, "PAYROLL-PAY-" + period.getYear() + "-" + String.format("%02d", period.getMonth()),
                "Payroll salary disbursement for " + period.getYear() + "-" + String.format("%02d", period.getMonth()),
                "PAYROLL_PAY", sourceId, null, actor);
        entry.addLine(JournalLine.builder().account(salariesPayable).debit(net).credit(ZERO).description("Settle net salaries payable").lineNumber(1).build());
        entry.addLine(JournalLine.builder().account(bankAccount).debit(ZERO).credit(net).description("Bank disbursement for payroll").lineNumber(2).build());

        saveBalancedOperationalEntry(entry, "PAYROLL_PAID");
        return true;
    }

    @Transactional
    public boolean postTaxSettlementJournal(Payment taxPayment, String liabilityAccountCode, User actor) {
        if (taxPayment == null || taxPayment.getId() == null) return false;
        String sourceId = String.valueOf(taxPayment.getId());
        if (journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus("TAX_SETTLEMENT", sourceId, "POSTED")) return false;
        BigDecimal amt = nz(taxPayment.getAmount());
        if (amt.signum() <= 0) return false;

        seedStandardAccountsIfEmpty();
        LocalDate entryDate = taxPayment.getTransactionDate() != null ? taxPayment.getTransactionDate().toLocalDate() : LocalDate.now();
        ensurePeriodOpen(entryDate);

        Account liabilityAcc = reqSys(liabilityAccountCode != null ? liabilityAccountCode : "2020");
        Account bankOrCash = resolveCashOrBankAccount(taxPayment.getPaymentMethod(), taxPayment.getBankAccountId());

        JournalEntry entry = buildPostedHeader("JE-TAX-" + taxPayment.getId(), entryDate, taxPayment.getReference(),
                "Tax liability settlement (" + liabilityAcc.getCode() + "): " + taxPayment.getReference(),
                "TAX_SETTLEMENT", sourceId, taxPayment.getBranch(), actor);
        entry.addLine(JournalLine.builder().account(liabilityAcc).debit(amt).credit(ZERO).description("Settle tax/pension liability").lineNumber(1).build());
        entry.addLine(JournalLine.builder().account(bankOrCash).debit(ZERO).credit(amt).description("Tax remittance payment").lineNumber(2).build());

        saveBalancedOperationalEntry(entry, "TAX_SETTLED");
        taxPayment.setJournalSynced(true);
        paymentRepository.save(taxPayment);
        return true;
    }

    @Transactional
    public JournalEntry postGenericBalancedJournal(String entryPrefix, LocalDate date, String reference, String description,
                                                   String sourceType, String sourceId, Branch branch, User actor,
                                                   List<CreateJournalLineRequest> lines, String eventType) {
        seedStandardAccountsIfEmpty();
        ensurePeriodOpen(date);
        if (sourceType != null && sourceId != null
                && journalEntryRepository.existsBySourceTypeAndSourceIdAndStatus(sourceType, sourceId, "POSTED")) {
            return journalEntryRepository.findBySourceTypeAndSourceId(sourceType, sourceId).stream().findFirst().orElse(null);
        }
        JournalEntry entry = buildPostedHeader(entryPrefix + "-" + ENTRY_SEQ.incrementAndGet(),
                date, reference, description, sourceType, sourceId, branch, actor);
        int lNum = 1;
        for (CreateJournalLineRequest line : lines) {
            Account acc = resolveAccount(line.accountId(), line.accountCode());
            entry.addLine(JournalLine.builder()
                    .account(acc)
                    .debit(nz(line.debit()))
                    .credit(nz(line.credit()))
                    .description(line.description() != null ? line.description() : description)
                    .lineNumber(lNum++)
                    .build());
        }
        return saveBalancedOperationalEntry(entry, eventType);
    }

    private JournalEntry buildPostedHeader(String entryNumber, LocalDate entryDate, String reference,
                                           String description, String sourceType, String sourceId,
                                           Branch branch, User actor) {
        return JournalEntry.builder()
                .entryNumber(entryNumber)
                .entryDate(entryDate)
                .accountingPeriod(YearMonth.from(entryDate).toString())
                .reference(reference)
                .description(description)
                .sourceType(sourceType)
                .sourceId(sourceId)
                .status("POSTED")
                .postedAt(LocalDateTime.now())
                .postedBy(actor)
                .branch(branch)
                .build();
    }

    private JournalEntry saveBalancedOperationalEntry(JournalEntry entry, String eventType) {
        BigDecimal totalD = entry.getLines().stream().map(JournalLine::getDebit).reduce(ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalC = entry.getLines().stream().map(JournalLine::getCredit).reduce(ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        entry.setTotalDebit(totalD);
        entry.setTotalCredit(totalC);
        if (totalD.compareTo(totalC) != 0 || totalD.signum() <= 0) {
            throw new IllegalStateException("Operational journal " + entry.getEntryNumber() + " is unbalanced (" + totalD + " vs " + totalC + ").");
        }
        JournalEntry saved = journalEntryRepository.save(entry);
        if (saved.getSourceType() != null && saved.getSourceId() != null
                && !outboxEventRepository.existsBySourceTypeAndSourceIdAndEventType(saved.getSourceType(), saved.getSourceId(), eventType)) {
            outboxEventRepository.save(AccountingOutboxEvent.builder()
                    .branchId(saved.getBranch() != null ? saved.getBranch().getId() : BranchContext.getCurrentBranchId())
                    .eventType(eventType)
                    .sourceType(saved.getSourceType())
                    .sourceId(saved.getSourceId())
                    .payload("{\"journalEntryId\":" + saved.getId() + ",\"amount\":" + totalD + "}")
                    .status("PROCESSED")
                    .processedAt(LocalDateTime.now())
                    .build());
        }
        return saved;
    }

    private Account reqSys(String code) {
        return accountRepository.findByCode(code)
                .orElseThrow(() -> new IllegalStateException("Required Chart of Accounts code missing: " + code));
    }

    private Account resolveCashOrBankAccount(String paymentMethod, Long bankAccountId) {
        if (bankAccountId != null) {
            var bankOpt = bankAccountRepository.findById(bankAccountId);
            if (bankOpt.isPresent() && bankOpt.get().getGlAccount() != null) {
                return bankOpt.get().getGlAccount();
            }
        }
        if (paymentMethod != null) {
            String m = paymentMethod.trim().toUpperCase(Locale.ROOT);
            if ("BANK_TRANSFER".equals(m) || "CARD".equals(m) || "MOBILE_MONEY".equals(m)
                    || "CHAPA".equals(m) || "CHEQUE".equals(m)) {
                return reqSys("1020");
            }
        }
        return reqSys("1010");
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }


    // ─── Financial Statements & Reports ──────────────────────────────────────────

    @Transactional
    public GeneralLedgerReport getGeneralLedger(Long accountId, LocalDate from, LocalDate to) {
        seedStandardAccountsIfEmpty();

        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new NoSuchElementException("Account not found with ID: " + accountId));

        LocalDate start = from != null ? from : LocalDate.now().withDayOfMonth(1);
        LocalDate end = to != null ? to : LocalDate.now();

        boolean isNormalDebit = "DEBIT".equalsIgnoreCase(effectiveNormalBalance(account));
        BigDecimal priorNet = journalLineRepository.computeNetBalanceBefore(accountId, start);
        if (priorNet == null) priorNet = BigDecimal.ZERO;
        if (!isNormalDebit) {
            priorNet = priorNet.negate();
        }

        List<JournalLine> lines = journalLineRepository.findPostedLinesForAccountBetween(accountId, start, end);

        BigDecimal runningBalance = priorNet;
        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;
        List<LedgerTransaction> txs = new ArrayList<>();

        for (JournalLine line : lines) {
            BigDecimal d = line.getDebit();
            BigDecimal c = line.getCredit();
            totalDebit = totalDebit.add(d);
            totalCredit = totalCredit.add(c);

            if (isNormalDebit) {
                runningBalance = runningBalance.add(d).subtract(c);
            } else {
                runningBalance = runningBalance.add(c).subtract(d);
            }

            JournalEntry parent = line.getJournalEntry();
            txs.add(new LedgerTransaction(
                    parent.getEntryDate(),
                    parent.getId(),
                    parent.getEntryNumber(),
                    parent.getReference(),
                    line.getDescription() != null ? line.getDescription() : parent.getDescription(),
                    d, c, runningBalance
            ));
        }

        return new GeneralLedgerReport(
                toAccountResponse(account),
                start, end,
                priorNet.setScale(2, RoundingMode.HALF_UP),
                txs,
                totalDebit.setScale(2, RoundingMode.HALF_UP),
                totalCredit.setScale(2, RoundingMode.HALF_UP),
                runningBalance.setScale(2, RoundingMode.HALF_UP)
        );
    }

    @Transactional
    public TrialBalanceReport getTrialBalance(LocalDate asOfDate) {
        seedStandardAccountsIfEmpty();
        LocalDate cutoff = asOfDate != null ? asOfDate : LocalDate.now();

        List<Account> accounts = accountRepository.findAllByOrderByCodeAsc();
        List<TrialBalanceItem> items = new ArrayList<>();
        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;

        for (Account a : accounts) {
            BigDecimal net = journalLineRepository.computeNetBalanceBefore(a.getId(), cutoff.plusDays(1));
            if (net == null) net = BigDecimal.ZERO;

            BigDecimal dBalance = ZERO;
            BigDecimal cBalance = ZERO;

            if (net.compareTo(BigDecimal.ZERO) > 0) {
                dBalance = net.setScale(2, RoundingMode.HALF_UP);
                totalDebit = totalDebit.add(dBalance);
            } else if (net.compareTo(BigDecimal.ZERO) < 0) {
                cBalance = net.negate().setScale(2, RoundingMode.HALF_UP);
                totalCredit = totalCredit.add(cBalance);
            }

            items.add(new TrialBalanceItem(
                    a.getCode(), a.getName(), a.getCategory(), dBalance, cBalance
            ));
        }

        boolean balanced = totalDebit.compareTo(totalCredit) == 0;
        BigDecimal discrepancy = totalDebit.subtract(totalCredit).abs();

        return new TrialBalanceReport(cutoff, items, totalDebit, totalCredit, balanced, discrepancy);
    }

    @Transactional
    public ProfitLossReport getProfitLoss(LocalDate from, LocalDate to) {
        seedStandardAccountsIfEmpty();

        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(29);

        List<Account> allAccounts = accountRepository.findAllByOrderByCodeAsc();
        BigDecimal grossRevenue = ZERO;
        BigDecimal salesReturns = ZERO;
        BigDecimal cogs = ZERO;
        BigDecimal operatingExpenses = ZERO;
        BigDecimal payrollExpense = ZERO;
        List<FinancialStatementItem> expenseItems = new ArrayList<>();

        for (Account a : allAccounts) {
            BigDecimal netDrMinusCr = journalLineRepository.computeNetBalanceBetween(a.getId(), start, end);
            if (netDrMinusCr == null) netDrMinusCr = ZERO;
            netDrMinusCr = netDrMinusCr.setScale(2, RoundingMode.HALF_UP);

            if ("REVENUE".equalsIgnoreCase(a.getCategory())) {
                if ("CONTRA_REVENUE".equalsIgnoreCase(a.getSubCategory()) || "4020".equals(a.getCode())) {
                    salesReturns = salesReturns.add(netDrMinusCr);
                } else {
                    grossRevenue = grossRevenue.add(netDrMinusCr.negate());
                }
            } else if ("EXPENSE".equalsIgnoreCase(a.getCategory())) {
                if ("COGS".equalsIgnoreCase(a.getSubCategory()) || "5010".equals(a.getCode())) {
                    cogs = cogs.add(netDrMinusCr);
                } else {
                    if ("6020".equals(a.getCode())) {
                        payrollExpense = payrollExpense.add(netDrMinusCr);
                    } else {
                        operatingExpenses = operatingExpenses.add(netDrMinusCr);
                    }
                    expenseItems.add(new FinancialStatementItem(
                            a.getCode(), a.getName(),
                            a.getSubCategory() != null ? a.getSubCategory() : "OPERATING_EXPENSE",
                            netDrMinusCr));
                }
            }
        }

        BigDecimal netSales = grossRevenue.subtract(salesReturns);
        BigDecimal grossProfit = netSales.subtract(cogs);
        BigDecimal marginPercent = netSales.signum() > 0
                ? grossProfit.multiply(BigDecimal.valueOf(100)).divide(netSales, 2, RoundingMode.HALF_UP)
                : ZERO;
        BigDecimal totalExpenses = operatingExpenses.add(payrollExpense);
        BigDecimal netProfit = grossProfit.subtract(totalExpenses);

        return new ProfitLossReport(
                start, end,
                grossRevenue, salesReturns, netSales, cogs,
                grossProfit, marginPercent,
                expenseItems,
                operatingExpenses,
                payrollExpense,
                netProfit,
                "Double-entry general ledger basis derived strictly from posted Journal Entries"
        );
    }

    @Transactional
    public BalanceSheetReport getBalanceSheet(LocalDate asOfDate) {
        seedStandardAccountsIfEmpty();

        LocalDate cutoff = asOfDate != null ? asOfDate : LocalDate.now();
        LocalDate exclusiveEnd = cutoff.plusDays(1);
        List<Account> allAccounts = accountRepository.findAllByOrderByCodeAsc();

        List<FinancialStatementItem> currentAssets = new ArrayList<>();
        List<FinancialStatementItem> nonCurrentAssets = new ArrayList<>();
        List<FinancialStatementItem> currentLiabilities = new ArrayList<>();
        List<FinancialStatementItem> nonCurrentLiabilities = new ArrayList<>();
        List<FinancialStatementItem> equityItems = new ArrayList<>();

        BigDecimal totalAssets = ZERO;
        BigDecimal totalLiabilities = ZERO;
        BigDecimal explicitEquity = ZERO;
        BigDecimal unclosedNetIncome = ZERO;

        for (Account a : allAccounts) {
            BigDecimal netDrMinusCr = journalLineRepository.computeNetBalanceBefore(a.getId(), exclusiveEnd);
            if (netDrMinusCr == null) netDrMinusCr = ZERO;
            netDrMinusCr = netDrMinusCr.setScale(2, RoundingMode.HALF_UP);

            String cat = a.getCategory() != null ? a.getCategory().toUpperCase(Locale.ROOT) : "";
            String sub = a.getSubCategory() != null ? a.getSubCategory().toUpperCase(Locale.ROOT) : "";

            switch (cat) {
                case "ASSET" -> {
                    totalAssets = totalAssets.add(netDrMinusCr);
                    if (sub.contains("FIXED") || sub.contains("NON_CURRENT") || a.getCode().startsWith("15")) {
                        nonCurrentAssets.add(new FinancialStatementItem(a.getCode(), a.getName(), sub.isEmpty() ? "NON_CURRENT_ASSET" : sub, netDrMinusCr));
                    } else {
                        currentAssets.add(new FinancialStatementItem(a.getCode(), a.getName(), sub.isEmpty() ? "CURRENT_ASSET" : sub, netDrMinusCr));
                    }
                }
                case "LIABILITY" -> {
                    BigDecimal liabBal = netDrMinusCr.negate();
                    totalLiabilities = totalLiabilities.add(liabBal);
                    if (sub.contains("NON_CURRENT") || sub.contains("LONG_TERM")) {
                        nonCurrentLiabilities.add(new FinancialStatementItem(a.getCode(), a.getName(), sub, liabBal));
                    } else {
                        currentLiabilities.add(new FinancialStatementItem(a.getCode(), a.getName(), sub.isEmpty() ? "CURRENT_LIABILITY" : sub, liabBal));
                    }
                }
                case "EQUITY" -> {
                    if (!"3020".equals(a.getCode())) {
                        BigDecimal eqBal = netDrMinusCr.negate();
                        explicitEquity = explicitEquity.add(eqBal);
                        equityItems.add(new FinancialStatementItem(a.getCode(), a.getName(), "EQUITY", eqBal));
                    }
                }
                case "REVENUE", "EXPENSE" -> {
                    // Cumulative unclosed net income (credits minus debits -> positive is profit)
                    unclosedNetIncome = unclosedNetIncome.subtract(netDrMinusCr);
                }
                default -> {
                    // Ignore unknown category
                }
            }
        }

        equityItems.add(new FinancialStatementItem("3020", "Current Year Earnings (Unclosed GL)", "EQUITY", unclosedNetIncome));
        BigDecimal totalEquity = explicitEquity.add(unclosedNetIncome);
        BigDecimal totalLiabilitiesAndEquity = totalLiabilities.add(totalEquity);
        BigDecimal discrepancy = totalAssets.subtract(totalLiabilitiesAndEquity).abs();
        boolean balanced = discrepancy.compareTo(BigDecimal.ZERO) == 0;

        return new BalanceSheetReport(
                cutoff,
                currentAssets,
                nonCurrentAssets,
                totalAssets,
                currentLiabilities,
                nonCurrentLiabilities,
                totalLiabilities,
                equityItems,
                unclosedNetIncome,
                totalEquity,
                totalLiabilitiesAndEquity,
                balanced,
                discrepancy,
                "Double-entry general ledger basis derived strictly from posted Journal Entries"
        );
    }

    @Transactional
    public CashFlowStatementReport getCashFlowStatement(LocalDate from, LocalDate to) {
        seedStandardAccountsIfEmpty();
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(29);

        Set<Long> cashAccountIds = accountRepository.findAllByOrderByCodeAsc().stream()
                .filter(a -> "1010".equals(a.getCode()) || "1020".equals(a.getCode())
                        || (a.getParentAccount() != null && ("1010".equals(a.getParentAccount().getCode())
                        || "1020".equals(a.getParentAccount().getCode()))))
                .map(Account::getId)
                .collect(Collectors.toSet());

        BigDecimal openingCash = ZERO;
        for (Long accId : cashAccountIds) {
            BigDecimal prior = journalLineRepository.computeNetBalanceBefore(accId, start);
            if (prior != null) openingCash = openingCash.add(prior);
        }
        openingCash = openingCash.setScale(2, RoundingMode.HALF_UP);

        List<JournalLine> periodLines = journalLineRepository.findAllPostedLinesBetween(start, end);
        BigDecimal operating = ZERO;
        BigDecimal investing = ZERO;
        BigDecimal financing = ZERO;
        List<CashFlowLine> details = new ArrayList<>();

        for (JournalLine jl : periodLines) {
            if (!cashAccountIds.contains(jl.getAccount().getId())) continue;
            BigDecimal delta = nz(jl.getDebit()).subtract(nz(jl.getCredit()));
            if (delta.signum() == 0) continue;
            JournalEntry je = jl.getJournalEntry();
            String src = je.getSourceType() != null ? je.getSourceType().toUpperCase(Locale.ROOT) : "MANUAL";
            String section;
            if ("FIXED_ASSET".equals(src) || "ASSET_DISPOSAL".equals(src) || "PROJECT".equals(src)) {
                section = "INVESTING";
                investing = investing.add(delta);
            } else if ("OPENING_BALANCE".equals(src) || "EQUITY".equals(src) || "LOAN".equals(src)) {
                section = "FINANCING";
                financing = financing.add(delta);
            } else {
                section = "OPERATING";
                operating = operating.add(delta);
            }
            details.add(new CashFlowLine(
                    section,
                    je.getReference() != null ? je.getReference() : je.getEntryNumber(),
                    je.getEntryDate(),
                    jl.getDescription() != null ? jl.getDescription() : je.getDescription(),
                    delta));
        }

        BigDecimal netCashFlow = operating.add(investing).add(financing);
        BigDecimal closingCash = openingCash.add(netCashFlow);

        return new CashFlowStatementReport(
                start, end, openingCash, operating, investing, financing,
                netCashFlow, closingCash, details,
                "Direct method cash flow derived from posted Cash & Bank general ledger lines"
        );
    }

    private BigDecimal computeAccountBalance(String code, String category) {
        return accountRepository.findByCode(code)
                .map(this::computeAccountBalance)
                .orElse(ZERO);
    }

    private BigDecimal computeAccountBalanceAsOf(String code, LocalDate cutoff) {
        return accountRepository.findByCode(code)
                .map(a -> {
                    BigDecimal net = journalLineRepository.computeNetBalanceBefore(a.getId(), cutoff.plusDays(1));
                    if (net == null) net = ZERO;
                    return ("DEBIT".equalsIgnoreCase(effectiveNormalBalance(a)) ? net : net.negate())
                            .setScale(2, RoundingMode.HALF_UP);
                })
                .orElse(ZERO);
    }

    @Transactional
    public ReconciliationReport getReconciliation(LocalDate asOfDate) {
        seedStandardAccountsIfEmpty();
        LocalDate cutoff = asOfDate != null ? asOfDate : LocalDate.now();
        List<ReconciliationItem> items = new ArrayList<>();

        // 1. Tax reconciliation: VAT GL (2020 - 1300) vs Tax Service
        TaxService taxSvc = taxServiceProvider.getIfAvailable();
        BigDecimal expectedNetVat = taxSvc != null
                ? nz(taxSvc.summary(YearMonth.from(cutoff)).outstandingLiabilities()) : ZERO;
        BigDecimal glVatLiability = computeAccountBalanceAsOf("2020", cutoff)
                .subtract(computeAccountBalanceAsOf("1300", cutoff));
        BigDecimal taxVariance = expectedNetVat.subtract(glVatLiability);
        items.add(new ReconciliationItem(
                "TAX", "VAT-" + YearMonth.from(cutoff),
                "ERCA Net VAT Subledger vs GL (2020 - 1300)",
                expectedNetVat, glVatLiability, taxVariance,
                taxVariance.compareTo(BigDecimal.ZERO) == 0 ? "RECONCILED" : "DISCREPANCY",
                taxVariance.compareTo(BigDecimal.ZERO) == 0 ? "VAT GL matches tax subledger" : "Review unposted VAT entries or settlements"
        ));

        // 2. Payroll reconciliation: GL Liabilities (2030 + 2040 + 2050) vs unpaid payroll
        PayrollService payrollSvc = payrollServiceProvider.getIfAvailable();
        BigDecimal payrollOutstanding = ZERO;
        if (payrollSvc != null) {
            for (PayrollPeriod p : payrollPeriodRepository.findAll()) {
                if ("FINALIZED".equalsIgnoreCase(p.getStatus())) {
                    payrollOutstanding = payrollOutstanding.add(nz(p.getEmployerCost()));
                } else if ("PAID".equalsIgnoreCase(p.getStatus())) {
                    payrollOutstanding = payrollOutstanding.add(nz(p.getEmploymentTax()))
                            .add(nz(p.getEmployeePension())).add(nz(p.getEmployerPension()));
                }
            }
        }
        BigDecimal glPayrollLiab = computeAccountBalanceAsOf("2030", cutoff)
                .add(computeAccountBalanceAsOf("2040", cutoff))
                .add(computeAccountBalanceAsOf("2050", cutoff));
        BigDecimal payrollVariance = payrollOutstanding.subtract(glPayrollLiab);
        items.add(new ReconciliationItem(
                "PAYROLL", "PAYROLL-" + YearMonth.from(cutoff),
                "Payroll & Statutory Liabilities vs GL (2030+2040+2050)",
                payrollOutstanding, glPayrollLiab, payrollVariance,
                payrollVariance.compareTo(BigDecimal.ZERO) == 0 ? "RECONCILED" : "DISCREPANCY",
                payrollVariance.compareTo(BigDecimal.ZERO) == 0 ? "Payroll GL matches accrued liabilities" : "Unposted or unmatched payroll run"
        ));

        // 3. Accounts Receivable Control: Open Sales Receivables vs GL 1100
        BigDecimal totalCreditSales = saleOrderRepository.findAll().stream()
                .filter(s -> !"CANCELLED".equalsIgnoreCase(s.getStatus()) && !"REFUNDED".equalsIgnoreCase(s.getPaymentStatus()))
                .filter(s -> "UNPAID".equalsIgnoreCase(s.getPaymentStatus()) || "PARTIAL".equalsIgnoreCase(s.getPaymentStatus()))
                .map(s -> nz(s.getFinalAmount() != null ? s.getFinalAmount() : s.getTotalAmount()).subtract(nz(s.getAmountPaid())))
                .reduce(ZERO, BigDecimal::add);
        BigDecimal recordedAr = computeAccountBalanceAsOf("1100", cutoff);
        BigDecimal arVariance = totalCreditSales.subtract(recordedAr);
        items.add(new ReconciliationItem(
                "RECEIVABLE", "AR-RECON",
                "Customer Order Receivables vs AR Control GL (1100)",
                totalCreditSales, recordedAr, arVariance,
                arVariance.compareTo(BigDecimal.ZERO) == 0 ? "RECONCILED" : "INVESTIGATE",
                arVariance.compareTo(BigDecimal.ZERO) == 0 ? "AR ledger matches open sales invoices" : "Discrepancy between open credit sales and AR ledger"
        ));

        // 4. Accounts Payable Control: Received Unpaid POs vs GL 2010
        BigDecimal totalOpenPayables = purchaseOrderRepository.findAll().stream()
                .filter(po -> PurchaseOrder.STATUS_RECEIVED.equalsIgnoreCase(po.getStatus())
                        || PurchaseOrder.STATUS_PARTIALLY_RECEIVED.equalsIgnoreCase(po.getStatus()))
                .map(PurchaseOrder::getBalanceDue)
                .reduce(ZERO, BigDecimal::add);
        BigDecimal recordedAp = computeAccountBalanceAsOf("2010", cutoff);
        BigDecimal apVariance = totalOpenPayables.subtract(recordedAp);
        items.add(new ReconciliationItem(
                "PAYABLE", "AP-RECON",
                "Received Supplier Payables vs AP Control GL (2010)",
                totalOpenPayables, recordedAp, apVariance,
                apVariance.compareTo(BigDecimal.ZERO) == 0 ? "RECONCILED" : "INVESTIGATE",
                apVariance.compareTo(BigDecimal.ZERO) == 0 ? "AP ledger matches unpaid supplier receipts" : "Discrepancy between received PO balances and AP ledger"
        ));

        // 5. Inventory Valuation vs GL 1200
        BigDecimal warehouseValue = warehouseStockRepository.findAll().stream()
                .map(ws -> {
                    int qty = ws.getQuantity();
                    BigDecimal cost = ws.getAverageCost() != null && ws.getAverageCost().signum() > 0
                            ? ws.getAverageCost()
                            : (ws.getProduct() != null ? nz(ws.getProduct().getPurchasePrice()) : ZERO);
                    return cost.multiply(BigDecimal.valueOf(qty));
                })
                .reduce(ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal recordedInv = computeAccountBalanceAsOf("1200", cutoff);
        BigDecimal invVariance = warehouseValue.subtract(recordedInv);
        items.add(new ReconciliationItem(
                "INVENTORY", "INV-RECON",
                "Warehouse Stock Valuation vs Inventory Control GL (1200)",
                warehouseValue, recordedInv, invVariance,
                invVariance.compareTo(BigDecimal.ZERO) == 0 ? "RECONCILED" : "INVESTIGATE",
                invVariance.compareTo(BigDecimal.ZERO) == 0 ? "Inventory GL matches physical warehouse valuation" : "Variance between stock valuation and Inventory GL (1200)"
        ));

        int discrepancies = (int) items.stream().filter(i -> !"RECONCILED".equals(i.status())).count();
        BigDecimal totalDiscrepancy = items.stream().map(i -> i.variance().abs()).reduce(ZERO, BigDecimal::add);

        return new ReconciliationReport(
                cutoff, items, items.size(), discrepancies, totalDiscrepancy,
                discrepancies == 0 ? "ALL_RECONCILED" : "ACTION_REQUIRED"
        );
    }

    @Transactional
    public AiAccountingInsight getAiAccountingInsights(LocalDate from, LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now();
        LocalDate start = from != null ? from : end.minusDays(29);

        ProfitLossReport pnl = getProfitLoss(start, end);
        TaxService taxSvc = taxServiceProvider.getIfAvailable();
        TaxSummaryDTO tax = taxSvc != null ? taxSvc.summary(YearMonth.from(end)) : null;
        PayrollService payrollSvc = payrollServiceProvider.getIfAvailable();
        PayrollDTO.Dashboard payroll = payrollSvc != null ? payrollSvc.dashboard() : null;

        List<String> keyTrends = new ArrayList<>();
        List<String> anomalies = new ArrayList<>();
        List<String> recommendations = new ArrayList<>();

        if (pnl.netSales() != null && pnl.netSales().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal margin = pnl.grossMarginPercent() != null ? pnl.grossMarginPercent() : ZERO;
            keyTrends.add(String.format("Net sales reached ETB %s with a gross profit margin of %s%%.", pnl.netSales(), margin));
            if (margin.compareTo(new BigDecimal("15")) < 0) {
                anomalies.add("Gross profit margin is below the healthy 15% threshold; review discounting and purchase prices.");
            }
        } else {
            keyTrends.add("No GL sales revenue recorded in the active reporting window.");
        }

        if (tax != null && tax.estimatedNetVat() != null && tax.estimatedNetVat().compareTo(BigDecimal.ZERO) > 0) {
            keyTrends.add(String.format("Net VAT liability stands at ETB %s (Output: ETB %s, Recoverable Input: ETB %s).",
                    tax.estimatedNetVat(), tax.outputVat(), tax.eligibleInputVat()));
            if (tax.outstandingLiabilities() != null && tax.outstandingLiabilities().compareTo(BigDecimal.ZERO) > 0) {
                recommendations.add(String.format("Settle outstanding VAT liability of ETB %s with ERCA before month-end penalty window.", tax.outstandingLiabilities()));
            }
        }

        if (payroll != null && payroll.hasData() && payroll.draftPeriods() > 0) {
            anomalies.add(String.format("%d payroll period(s) remain in DRAFT status and have not been finalized.", payroll.draftPeriods()));
            recommendations.add("Review and finalize draft payroll periods to calculate accurate statutory tax and pension liabilities.");
        }

        if (recommendations.isEmpty()) {
            recommendations.add("All primary accounts and statutory obligations are in regular order.");
        }

        return new AiAccountingInsight(
                "Accounting & Compliance Intelligence Summary",
                String.format("Comprehensive financial review for period %s to %s based on %s posted records.",
                        start, end, journalEntryRepository.countPosted()),
                keyTrends, anomalies, recommendations,
                start + " to " + end,
                LocalDateTime.now().toString()
        );
    }
}
