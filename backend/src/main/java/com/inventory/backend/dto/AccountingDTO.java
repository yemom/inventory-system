package com.inventory.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class AccountingDTO {

    private AccountingDTO() {}

    public record AccountResponse(
            Long id,
            String code,
            String name,
            String category,
            String subCategory,
            String description,
            Boolean active,
            Boolean systemAccount,
            BigDecimal balance,
            Long parentAccountId,
            String parentAccountCode,
            String normalBalance,
            Boolean controlAccount,
            BigDecimal openingBalance
    ) {
        public AccountResponse(Long id, String code, String name, String category, String subCategory,
                               String description, Boolean active, Boolean systemAccount, BigDecimal balance) {
            this(id, code, name, category, subCategory, description, active, systemAccount, balance,
                    null, null, ("ASSET".equalsIgnoreCase(category) || "EXPENSE".equalsIgnoreCase(category)) ? "DEBIT" : "CREDIT",
                    false, BigDecimal.ZERO);
        }
    }

    public record CreateAccountRequest(
            @NotBlank String code,
            @NotBlank String name,
            @NotBlank String category,
            String subCategory,
            String description,
            Long parentAccountId,
            String normalBalance,
            Boolean controlAccount
    ) {
        public CreateAccountRequest(String code, String name, String category, String subCategory, String description) {
            this(code, name, category, subCategory, description, null, null, false);
        }
    }

    public record UpdateAccountRequest(
            @NotBlank String name,
            String subCategory,
            String description,
            Boolean active
    ) {}

    public record JournalLineResponse(
            Long id,
            Long accountId,
            String accountCode,
            String accountName,
            BigDecimal debit,
            BigDecimal credit,
            String description,
            Integer lineNumber
    ) {}

    public record JournalEntryResponse(
            Long id,
            String entryNumber,
            LocalDate entryDate,
            String accountingPeriod,
            String reference,
            String description,
            String sourceType,
            String sourceId,
            String status,
            BigDecimal totalDebit,
            BigDecimal totalCredit,
            LocalDateTime postedAt,
            String postedByName,
            LocalDateTime reversedAt,
            String reversedByName,
            Long reversalEntryId,
            String reversalReason,
            List<JournalLineResponse> lines
    ) {}

    public record CreateJournalLineRequest(
            Long accountId,
            String accountCode,
            BigDecimal debit,
            BigDecimal credit,
            String description
    ) {}

    public record CreateJournalEntryRequest(
            @NotNull LocalDate entryDate,
            String reference,
            @NotBlank String description,
            String sourceType,
            String sourceId,
            @NotEmpty List<CreateJournalLineRequest> lines
    ) {}

    public record ReverseJournalRequest(
            @NotBlank String reason
    ) {}

    public record LedgerTransaction(
            LocalDate date,
            Long entryId,
            String entryNumber,
            String reference,
            String description,
            BigDecimal debit,
            BigDecimal credit,
            BigDecimal runningBalance
    ) {}

    public record GeneralLedgerReport(
            AccountResponse account,
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal openingBalance,
            List<LedgerTransaction> transactions,
            BigDecimal totalDebit,
            BigDecimal totalCredit,
            BigDecimal closingBalance
    ) {}

    public record TrialBalanceItem(
            String accountCode,
            String accountName,
            String category,
            BigDecimal debitBalance,
            BigDecimal creditBalance
    ) {}

    public record TrialBalanceReport(
            LocalDate asOfDate,
            List<TrialBalanceItem> items,
            BigDecimal totalDebit,
            BigDecimal totalCredit,
            boolean balanced,
            BigDecimal discrepancy
    ) {}

    public record FinancialStatementItem(
            String code,
            String name,
            String subCategory,
            BigDecimal amount
    ) {}

    public record ProfitLossReport(
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal salesRevenue,
            BigDecimal salesReturnsAndDiscounts,
            BigDecimal netSales,
            BigDecimal costOfGoodsSold,
            BigDecimal grossProfit,
            BigDecimal grossMarginPercent,
            List<FinancialStatementItem> operatingExpenseItems,
            BigDecimal totalOperatingExpenses,
            BigDecimal payrollExpenses,
            BigDecimal netProfitOrLoss,
            String basis
    ) {}

    public record BalanceSheetReport(
            LocalDate asOfDate,
            List<FinancialStatementItem> currentAssets,
            List<FinancialStatementItem> nonCurrentAssets,
            BigDecimal totalAssets,
            List<FinancialStatementItem> currentLiabilities,
            List<FinancialStatementItem> nonCurrentLiabilities,
            BigDecimal totalLiabilities,
            List<FinancialStatementItem> equityItems,
            BigDecimal retainedEarnings,
            BigDecimal totalEquity,
            BigDecimal totalLiabilitiesAndEquity,
            boolean balanced,
            BigDecimal discrepancy,
            String basis
    ) {}

    public record ReconciliationItem(
            String category,
            String reference,
            String description,
            BigDecimal expectedAmount,
            BigDecimal actualAmount,
            BigDecimal variance,
            String status,
            String notes
    ) {}

    public record ReconciliationReport(
            LocalDate asOfDate,
            List<ReconciliationItem> items,
            int totalChecked,
            int discrepanciesCount,
            BigDecimal totalDiscrepancyAmount,
            String reviewStatus
    ) {}

    public record AiAccountingInsight(
            String title,
            String summary,
            List<String> keyTrends,
            List<String> anomalies,
            List<String> recommendations,
            String period,
            String timestamp
    ) {}

    public record OpeningBalanceLine(
            Long accountId,
            String accountCode,
            BigDecimal debit,
            BigDecimal credit,
            String description
    ) {}

    public record OpeningBalanceRequest(
            @NotNull LocalDate entryDate,
            String reference,
            String description,
            @NotEmpty List<OpeningBalanceLine> lines
    ) {}

    public record AccountingPeriodResponse(
            Long id,
            String periodCode,
            LocalDate startDate,
            LocalDate endDate,
            String status,
            LocalDateTime closedAt,
            String closedByName,
            LocalDateTime reopenedAt,
            String reopenedByName,
            Long closingJournalId,
            String notes
    ) {}

    public record CashFlowLine(
            String section,
            String reference,
            LocalDate date,
            String description,
            BigDecimal amount
    ) {}

    public record CashFlowStatementReport(
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal openingCashBalance,
            BigDecimal operatingCashFlow,
            BigDecimal investingCashFlow,
            BigDecimal financingCashFlow,
            BigDecimal netCashFlow,
            BigDecimal closingCashBalance,
            List<CashFlowLine> details,
            String basis
    ) {}

    public record AgingBucketRow(
            Long partnerId,
            String partnerName,
            int openDocumentCount,
            BigDecimal current0To30,
            BigDecimal days31To60,
            BigDecimal days61To90,
            BigDecimal daysOver90,
            BigDecimal totalOutstanding
    ) {}

    public record AgingReport(
            String reportType,
            LocalDate asOfDate,
            BigDecimal totalCurrent0To30,
            BigDecimal total31To60,
            BigDecimal total61To90,
            BigDecimal totalOver90,
            BigDecimal grandTotalOutstanding,
            List<AgingBucketRow> rows
    ) {}

    public record StatementLine(
            LocalDate date,
            String documentType,
            String reference,
            String description,
            BigDecimal debit,
            BigDecimal credit,
            BigDecimal runningBalance
    ) {}

    public record PartnerStatementReport(
            String partnerType,
            Long partnerId,
            String partnerName,
            BigDecimal openingBalance,
            BigDecimal totalCharges,
            BigDecimal totalPaymentsAndCredits,
            BigDecimal closingBalance,
            List<StatementLine> lines
    ) {}
}
