# StockFlow — SRS Baseline & Reconciliation

**Date:** 2026-12-16

The approved requirements baseline is `StockFlow_SRS_Group11.pdf` at the repository root. This document records how the implemented system relates to that baseline; the traceability matrix (`docs/quality/requirements-traceability-matrix.md`) maps each requirement area to backend, frontend, database, permissions, and tests.

---

## 1. Functional Scope (as implemented)

| Area | Summary |
|---|---|
| Authentication & authorization | JWT login, role/permission-based access, branch context |
| Multi-tenancy | Organization → branch → warehouse hierarchy with Hibernate tenant discriminator |
| Inventory | Products, categories, warehouses, stock ledger, movements, adjustments, transfers, reservations, valuation |
| Sales & POS | POS context resolution, sale creation with server-side totals, approvals for void/refund, returns, history |
| Payments | Cash/bank/mobile/card/cheque/credit records; Chapa hosted checkout with verification, webhook, refunds |
| Purchasing | Suppliers, purchase orders, approval, (partial) receiving, supplier payments, purchase returns |
| Returns | Sales and purchase returns with maker-checker approval |
| Finance | Payments, expenses (approval workflow), receivables/payables, cash flow |
| Accounting | Chart of accounts, journals, posting/reversal, ledger, trial balance, P&L, balance sheet, cash flow, AR/AP aging, periods, credit notes, banking/reconciliation |
| Tax & payroll | Configurable tax rules (verification status), tax summaries/receipts/settlements, payroll profiles/periods/payslips |
| HR, CRM, manufacturing | Employees/attendance/leave/contracts; leads/opportunities/quotations/commissions; BOM/production |
| Intelligence | Statistical forecasting (naive, moving average, Holt, seasonal), anomaly detection, reorder advice, assistant (deterministic default, optional LLM phrasing) |
| Internationalization | English and Amharic dictionaries |
| Reporting | Sales, inventory, financial, payroll, tax reports with server-side CSV/PDF export |

## 2. Non-Functional Requirements (evidence)

| NFR | Implementation |
|---|---|
| Consistency | ACID transactions; pessimistic stock locks; immutable ledger |
| Security | `@PreAuthorize` on protected endpoints; tenant isolation; HMAC webhooks; BCrypt; sanitized errors |
| Auditability | `AuditLogService`, immutable posted journals, webhook event records |
| Maintainability | Layered modules, DTO contracts, Flyway versioned schema, automated suites |
| Availability | Actuator health/readiness; fail-open Redis degradation for rate limiting |
| Performance | Indexed schema (`V2`), pagination caps, fetch-joined sale queries; known N+1 debt in AI inventory optimization |
| Portability | Docker images; Render backend; Vercel frontend |

## 3. Documented Discrepancies Between SRS Intent and Implementation

1. **Session management:** the system issues 24-hour JWTs; there is no refresh-token rotation or server-side revocation list.
2. **Chapa entities:** `ChapaWebhookEvent` is intentionally not tenant-scoped (stores no amounts or customer data); `ChapaTransaction`/`ChapaRefund` were tenant-scoped in this work.
3. **Bank payments:** manual verification workflow exists; there is no automated bank verification integration, so a bank transfer never auto-verifies.
4. **Product variants:** not implemented (products are single-SKU); variants are out of current scope.
5. **Multi-currency:** amounts are ETB; conversion is not implemented.
6. **Tax/payroll statutory rules:** configurable, marked `ACCOUNTANT_REVIEW_REQUIRED` until professionally verified; no compliance claim is made.
7. **Amharic coverage:** dictionaries exist; full translation coverage is not yet verified.
8. **Tax receipt storage:** container-local filesystem; durable object storage is required for multi-instance deployments.

## 4. Change Control

Any change to an SRS-level behavior (API contract, status machine, permission) must be reflected here, in the SDS, and in the traceability matrix in the same change.
