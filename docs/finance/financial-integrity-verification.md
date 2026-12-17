# StockFlow — Financial Integrity Verification

**Date:** 2026-12-16  
**Branch:** `fix/lighthouse-performance-optimization`  
**Scope:** Double-entry controls, posting idempotency, reversals, periods, payment accounting, and reconciliation.

---

## 1. Accounting Controls (as implemented)

| Control | Implementation | Evidence |
|---|---|---|
| Balanced journal entries | Posting rejects entries where total debits ≠ total credits | `AccountingService` |
| Immutable posted entries | Posted journals are never edited; corrections are reversal entries | `AccountingService.reverseJournalEntry` |
| Period restrictions | Posting into a CLOSED period is refused; close/reopen require `ACCOUNTING_PERIOD_CLOSE` | `AccountingService.closePeriod/reopenPeriod`, `accounting_periods` |
| Idempotent payment posting | `Payment.journalSynced` flag prevents double journal creation for the same payment row | `AccountingService`, `payments.journal_synced` |
| Exactly-once Chapa settlement | `ChapaTransaction.paymentId` is UNIQUE; settlement only transitions PENDING→COMPLETED once under row locks | `chapa_transactions.payment_id`, `ChapaPaymentService.settleCompleted` |
| Audit trail | `AuditLogService` records approvals, settlements, reversals with actor and reason | `audit_logs` |
| DB-level sanity constraints | Non-negative amounts/balances, valid payment direction/status, balanced line quantities (`V3`) | `V3__integrity_and_check_constraints.sql` |

## 2. Transaction-Type Posting Matrix

| Source transaction | Debit | Credit | Status |
|---|---|---|---|
| Cash sale | Cash/Bank, COGS | Revenue, VAT output, Inventory | Implemented (`AccountingService`), pending suite verification |
| Chapa sale | Chapa clearing account | Revenue, VAT output | Settled only after provider verification |
| Credit sale | Accounts receivable | Revenue, VAT output | Implemented |
| Purchase receipt | Inventory, Input VAT | Accounts payable | Implemented |
| Supplier payment | Accounts payable | Cash/Bank | Implemented |
| Customer payment | Cash/Bank | Accounts receivable | Implemented |
| Sales return | Revenue, VAT output, Inventory | Receivable/Cash, COGS | Implemented (approved returns only) |
| Purchase return | Accounts payable, Inventory | Input VAT, COGS | Implemented (approved returns only) |
| Expense approval | Expense account | Cash/Bank or payable | Implemented (approved only) |
| Payroll finalization | Wages expense | Statutory deductions, Net pay payable | Implemented; statutory rates require professional review |
| Tax settlement | Tax liability | Cash/Bank | Implemented |

## 3. Payment State Controls

- **PENDING is not SUCCESS.** A Chapa transaction only reaches COMPLETED after server-side verification matching `tx_ref`, amount, currency, and provider status.
- **A browser redirect is not proof.** The return page calls the verify endpoint; it never marks a payment paid from query parameters.
- **Webhooks are HMAC-verified** and processed idempotently through `chapa_webhook_events(event_key)`.
- **Amount manipulation is rejected** by comparing the provider response to the persisted `init_amount_snapshot`.
- **Inventory is not permanently deducted before commitment:** pending Chapa checkouts hold a temporary `stock_reservations` row with an expiry, released or consumed on settlement/expiry.
- **Repeated webhooks cannot double-post**: the unique `payment_id` on `chapa_transactions` and the PENDING→COMPLETED transition under `PESSIMISTIC_WRITE` locks guarantee one ledger payment per transaction.

## 4. Reconciliation

| Check | Mechanism |
|---|---|
| Trial balance | `GET /api/v1/accounting/trial-balance` |
| Balance sheet | `GET /api/v1/accounting/balance-sheet` |
| Profit & loss | `GET /api/v1/accounting/profit-loss` |
| Cash flow | `GET /api/v1/accounting/cash-flow` |
| AR/AP aging | `GET /api/v1/accounting/ar/aging`, `/ap/aging` |
| Bank reconciliation | `bank_reconciliations`, `POST /api/v1/banking/accounts/{id}/reconcile` |
| Operational vs accounting sync | `POST /api/v1/accounting/sync` (`syncOperationalTransactions`) |

## 5. Statutory Rule Caveat

Ethiopian VAT (15%), employment income tax, and pension rates are configurable tax rules with `verificationStatus` starting at `ACCOUNTANT_REVIEW_REQUIRED`. They require qualified local professional sign-off (see `TAX_RULE_VALIDATION.md` and `docs/ethiopian-tax-payroll-rule-register.md`) before any statutory compliance claim. StockFlow does not assert regulatory compliance.

## 6. Verification Status

| Item | Status |
|---|---|
| Double-entry balance enforcement | Implemented — exercised by `Phase2FinanceAndAccountingIntegrationTest`, `FinancialCalculationsTest` |
| Exactly-once Chapa accounting | Implemented — exercised by `ChapaAccountingIntegrationTest`, `ChapaConcurrencyIntegrationTest` |
| Period close lockdown | Implemented — exercised by phase 2 integration tests |
| Full backend suite | Executed in this session; results recorded in `docs/quality/test-report.md` |
| Professional tax review | **BLOCKED — external dependency** (Ethiopian CPA/legal sign-off) |
