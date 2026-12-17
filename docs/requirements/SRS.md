# Software Requirements Specification (SRS)

## StockFlow — Inventory, Sales, Finance & Business Operations Platform

| | |
|---|---|
| **Project** | StockFlow (Group 11) |
| **Repository** | https://github.com/yemom/inventory-system |
| **Production frontend** | https://yemom-inventory-system.vercel.app/ |
| **Production backend** | https://inventory-system-vxcz.onrender.com (API base `/api/v1`) |
| **Document version** | 2.0 (reconciled) |
| **Date** | 2026-12-17 |
| **Status** | Reconciled against the implemented system; approved-baseline discrepancies recorded in Appendix B |
| **Template** | IEEE Std 29148-2018 / IEEE 830 structure (university-submission friendly) |

**Document control.** The approved requirements baseline is `StockFlow_SRS_Group11.pdf` at the repository root. This document restates and reconciles that baseline against the current implementation, the repository documentation set (`docs/`), and executed verification evidence (`docs/quality/test-report.md`). It supersedes the earlier reconciliation note.

---

## Table of contents

1. [Introduction](#1-introduction)
2. [Overall description](#2-overall-description)
3. [Functional requirements](#3-functional-requirements)
4. [External interface requirements](#4-external-interface-requirements)
5. [Non-functional requirements](#5-non-functional-requirements)
6. [Data requirements](#6-data-requirements)
7. [Verification and acceptance](#7-verification-and-acceptance)
8. [Assumptions, dependencies and limitations](#8-assumptions-dependencies-and-limitations)
9. [Appendices](#9-appendices)

---

# 1. Introduction

## 1.1 Purpose

This SRS specifies the requirements for **StockFlow**, a multi-tenant business management platform for small and medium enterprises that combines inventory management, point of sale, purchasing, finance, double-entry accounting, HR/payroll, CRM, manufacturing and business intelligence in one web application.

It is intended for:

- **Project stakeholders and instructors** evaluating scope and completeness.
- **Developers and maintainers** implementing or changing the system.
- **QA engineers** deriving test cases.
- **Business owners and accountants** deciding whether the system fits their operations.

## 1.2 Document conventions

- Requirement IDs: `FR-<AREA>-<nnn>` (functional), `NFR-<ATTR>-<nnn>` (non-functional), `IR-<nnn>` (interface).
- Priority uses **MoSCoW**: **Must** (contractual core), **Should** (important), **Could** (desirable).
- Status uses the traceability vocabulary: **Implemented**, **Partial**, **Not implemented**, **Blocked (external)**. Overall status counts live in `docs/quality/requirements-traceability-matrix.md`.
- The words *shall*/*must* indicate a mandatory requirement, *should* a recommended one, *may* an optional one.
- Figures are in Ethiopian Birr (ETB) unless stated otherwise.

## 1.3 Intended audience and reading suggestions

| Reader | Recommended sections |
|---|---|
| Instructor / evaluator | 1, 2, 3 (summaries), 7, 9 |
| Developer | 3, 4, 5, 6, 8 |
| QA | 3, 7 |
| Business user | 1, 2, 3 (business rules), 8 |

## 1.4 Product scope

**In scope**

- Organization → branch → warehouse structure with multi-tenant data isolation.
- Product/category management and a warehouse-level stock ledger with transfers, adjustments, counts and reservations.
- Point of sale with server-authoritative pricing, discounts, taxes, stock deduction, receipts and approval-based void/refund.
- Purchasing with supplier management, approvals, partial receiving, returns and payments.
- Customer management, sales history and returns.
- Payments: manual methods and Chapa hosted checkout (initialize, verify, webhook, refunds) plus bank reconciliation records.
- Finance: expenses with approval, receivables/payables, cash flow.
- Double-entry accounting: chart of accounts, journals, ledger, trial balance, P&L, balance sheet, cash flow, AR/AP aging and statements, credit notes, periods and closing.
- Tax configuration/summaries/receipts/settlements, HR and payroll, CRM, manufacturing and reporting.
- Statistical business intelligence (forecasts, anomalies, reorder advice) and a business assistant/chatbot.
- English/Amharic interface dictionaries.

**Out of scope (current release)**

- Full product variants (single-SKU products only).
- Multi-currency conversion (ETB only).
- Full lot/batch traceability of stock.
- Automated bank-transfer verification integrations (bank payments are manually verified).
- Statutory tax filing/certification (rules are configurable and require professional review).
- Native mobile applications (responsive web only).

## 1.5 References

| Document | Location |
|---|---|
| Approved baseline SRS (Group 11) | `StockFlow_SRS_Group11.pdf` |
| Project README | `README.md` |
| Requirements traceability matrix | `docs/quality/requirements-traceability-matrix.md` |
| Completion audit | `docs/audit/stockflow-completion-audit.md` |
| System architecture | `docs/architecture.md`, `docs/architecture/stockflow-architecture.md` |
| Backend / frontend architecture | `docs/backend-architecture.md`, `docs/frontend-architecture.md` |
| Database design | `docs/database-design.md`, `docs/architecture/database-design.md` |
| Financial calculations | `docs/financial-calculations.md` |
| Roles and permissions | `docs/roles-and-permissions.md` |
| Chapa payments | `docs/payments-chapa.md`, `docs/implementation/chapa-payment-implementation.md` |
| Intelligence / assistant | `docs/intelligence.md`, `docs/chatbot.md` |
| Tax and payroll rule register | `docs/ethiopian-tax-payroll-rule-register.md`, `TAX_RULE_VALIDATION.md` |
| Testing evidence | `docs/testing.md`, `docs/quality/test-report.md` |
| Deployment | `docs/deployment.md`, `docs/operations/production-deployment.md` |

---

# 2. Overall description

## 2.1 Product perspective

StockFlow is a **new, self-contained web system** (not a replacement of a named legacy product) built as a modular monolith:

```text
Browser ── Next.js 16 (React 18, TypeScript, TanStack Query, Axios)
   │  HTTPS / REST / bearer JWT
   ▼
Spring Boot 3.5 API  /api/v1
   ├─ Security: JWT → rate limit → tenant → branch context
   ├─ Controllers → Services → Repositories (Spring Data JPA)
   └─ Integrations: Chapa, optional OpenAI-compatible assistant provider
   ▼
PostgreSQL 15/16 (Flyway V1..V22)        Redis (rate limiting, optional cache)
```

The backend owns all business rules and financial arithmetic; the frontend is not an authorization or calculation boundary.

## 2.2 Product functions (summary)

1. Authenticate users and enforce role/permission-based access.
2. Manage organizations, branches, warehouses and staff.
3. Maintain products, categories and warehouse stock through an auditable ledger.
4. Sell through POS, record payments, print receipts, process returns/refunds through approvals.
5. Procure goods: purchase orders, approvals, receiving, invoices, payments, returns.
6. Track expenses, receivables and payables; reconcile bank accounts.
7. Post balanced double-entry accounting records and produce financial statements.
8. Configure and summarize taxes; manage payroll and HR records.
9. Provide CRM, manufacturing and reporting capabilities.
10. Produce statistical forecasts, anomaly alerts, reorder advice and answer business questions.
11. Support English and Amharic interfaces.
12. Provide audit trails for security- and finance-relevant actions.

## 2.3 User classes and characteristics

| User class | Description | Frequency | Key restrictions |
|---|---|---|---|
| **Super Admin** | System owner/administrator | Daily | None within the product; cannot be assigned by a Manager |
| **Manager** | Runs the business: sales, purchases, staff, settings | Daily | Cannot create Managers/Super Admins; no system-settings access in the matrix |
| **Supervisor** | Operational oversight and approvals | Daily | No profit/valuation access; no staff management; read-only product catalog |
| **Cashier** | Sells at the POS | Continuous | Own sales only; no approving own void/refund; no financial reports |
| **Inventory Staff** | Receives, transfers, counts stock | Daily | No selling; no sales/financial reports; adjustments go to approval |
| **Accountant** (legacy, not assignable) | Financial reporting | Occasional | Retained for existing accounts only |
| **HR** | Workforce records and payroll preparation | Daily | No selling, no journal posting, no system settings |
| **Manufacturing** | Production orders and bills of materials | Daily | No selling, no financial reporting |
| **Storekeeper** (deprecated alias of Inventory Staff) | Stock operations | Occasional | Same permissions as Inventory Staff |
| **Customer** (chatbot only) | Receipt-holding customer asking support questions | Occasional | Token-scoped session; no staff data |

The exact permission matrix is defined in `RolePermissionCatalog` and summarized in `docs/roles-and-permissions.md`; the code is the contract.

## 2.4 Operating environment

- **Client:** modern desktop/mobile browser (Chrome verified for E2E), minimum width ~360 px responsive layout.
- **Backend runtime:** Java 17, Spring Boot 3.5.x, served via Docker (`eclipse-temurin:17-jre-alpine`).
- **Database:** PostgreSQL 15 (Compose) / 16 (CI and tests) with Flyway migrations.
- **Cache/rate limiter:** Redis 7 (fails open when unavailable).
- **Deployment:** Render (backend), Vercel (frontend), Docker Compose for local/staging.

## 2.5 Design and implementation constraints

- REST over HTTPS; JSON payloads; API prefix `/api/v1`.
- Stateless JWT authentication (HMAC-SHA256, 24-hour expiry); BCrypt password hashing.
- Tenant discriminator resolved from the authenticated principal, never from client input.
- PostgreSQL is the only relational store; schema changes only through forward-only Flyway migrations.
- Chapa is the only automated payment gateway; secrets live only in server environment variables.
- Frontend uses Next.js App Router with server-side rendering where practical.
- UI languages are English (default) and Amharic; no RTL layout.

## 2.6 User documentation

- `README.md` (setup, architecture, roles, limitations).
- `docs/` guides (architecture, deployment, testing, database, finance, permissions, payments, intelligence, assistant).
- In-application guidance: empty states, validation messages, permission notices, reconciliation warnings.

## 2.7 Assumptions and dependencies

- A reachable PostgreSQL instance and (for rate limiting) Redis are configured.
- Chapa features require a merchant account, sandbox/live keys and webhook configuration; without them Chapa is disabled and manual payment methods remain available.
- The optional assistant phrasing provider requires an OpenAI-compatible endpoint and key; the deterministic provider is the default.
- Business tax/pension rates are configured by the organization and require qualified local review.
- Users have stable network access; browsers allow the configured CORS origin.

---

# 3. Functional requirements

Each feature lists its purpose, priority, the actors, the main flow, exception flows, and numbered requirements. Cross-module rules are in section 5.5.

## 3.1 Authentication and session management

**Purpose:** Establish verified identity for every request.  
**Actors:** All users. **Priority:** Must.

**Main flow:** user opens the app → logs in with identifier (username/email) and password → receives JWT and profile → uses the token on all requests.  
**Exception flows:** invalid credentials → 401; disabled/suspended/deleted account → 401 (even with an existing token); expired token → 401 and the client clears its session.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-AUTH-001 | The system shall authenticate a user with identifier and password and return a signed JWT plus the user's role and permissions. | Must | Implemented |
| FR-AUTH-002 | The system shall reject requests without a valid, unexpired JWT on every protected endpoint with HTTP 401. | Must | Implemented |
| FR-AUTH-003 | The system shall reject tokens belonging to disabled, suspended, locked or soft-deleted accounts with HTTP 401. | Must | Implemented |
| FR-AUTH-004 | The system shall hash passwords with BCrypt and never return password hashes through any API. | Must | Implemented |
| FR-AUTH-005 | The system shall expire tokens after a configured lifetime (default 24 h). | Must | Implemented |
| FR-AUTH-006 | The system shall provide self-registration limited to the Cashier role, with the role not controllable by the request body. | Must | Implemented |
| FR-AUTH-007 | The system shall support refresh-token rotation and server-side logout invalidation. | Should | Not implemented (see Appendix B) |
| FR-AUTH-008 | The system shall rate-limit login attempts per client (default 5 per 60 s) and signup (3 per hour). | Must | Implemented |

## 3.2 Organizations, branches and multi-tenancy

**Purpose:** Keep each organization's data independent and let staff operate within branches.  
**Actors:** Super Admin, Manager. **Priority:** Must.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-MT-001 | The system shall model Organization → Branch → Warehouse → User/Role/Permission. | Must | Implemented |
| FR-MT-002 | The system shall resolve the tenant from the authenticated principal only and shall never trust a tenant identifier supplied by the client. | Must | Implemented |
| FR-MT-003 | The system shall scope every tenant-owned query to the current tenant (Hibernate `@TenantId` for tenant-scoped entities; explicit checks for Chapa payment records). | Must | Implemented |
| FR-MT-004 | The system shall validate a client-selected `X-Branch-Id` against the caller's tenant and branch grant, rejecting foreign/inactive branches with 403. | Must | Implemented |
| FR-MT-005 | The system shall return 404 rather than confirm the existence of a resource the caller may not see (IDOR-safe). | Must | Implemented |
| FR-MT-006 | The system shall scope scheduled jobs (reservation reclamation, chatbot retention) to every provisioned tenant. | Must | Implemented |
| FR-MT-007 | The system shall allow an administrator to provision an organization and its first branch. | Must | Implemented |
| FR-MT-008 | The system shall allow an administrator to configure a branch's default selling warehouse. | Must | Implemented |

## 3.3 Staff, roles and permissions

**Purpose:** Control who may do what. **Actors:** Super Admin, Manager. **Priority:** Must.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-RBAC-001 | The system shall enforce permissions at the backend on every protected endpoint (`@PreAuthorize` or a service check). | Must | Implemented |
| FR-RBAC-002 | The system shall provide the roles Super Admin, Manager, Supervisor, Cashier, Inventory Staff (plus legacy Accountant and deprecated Storekeeper alias). | Must | Implemented |
| FR-RBAC-003 | The system shall prevent a Manager from creating or assigning Manager or Super Admin roles. | Must | Implemented |
| FR-RBAC-004 | The system shall support per-user permission overrides (grant/deny) managed by authorized administrators. | Must | Implemented |
| FR-RBAC-005 | The system shall record an audit event for user creation, role changes, permission changes, deactivation and deletion. | Must | Implemented |
| FR-RBAC-006 | The system shall support activate/deactivate/suspend, soft delete and administrative password reset. | Must | Implemented |
| FR-RBAC-007 | The system shall hide UI navigation the user cannot use, without relying on that hiding as a security control. | Must | Implemented |

## 3.4 Product and category management

**Purpose:** Maintain the sellable catalogue. **Actors:** Manager, Inventory Staff (read), Cashier (read). **Priority:** Must.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-PRD-001 | The system shall create, read, update and deactivate products with name, SKU, barcode, unit, category, purchase/selling/min prices, stock levels and active flag. | Must | Implemented |
| FR-PRD-002 | The system shall enforce unique SKUs per tenant and validate non-negative quantities and prices. | Must | Implemented |
| FR-PRD-003 | The system shall support hierarchical categories (parent/child) with CRUD. | Must | Implemented |
| FR-PRD-004 | The system shall support product search by name/SKU/barcode and warehouse-scoped stock in the POS catalogue. | Must | Implemented |
| FR-PRD-005 | The system shall require `PRICE_CHANGE_APPROVE` to change prices or deactivate products. | Must | Implemented |
| FR-PRD-006 | The system shall support product variants (size/colour). | Could | Not implemented |
| FR-PRD-007 | The system shall support configurable units of measurement with conversion. | Could | Partial (free-text unit only) |

## 3.5 Warehouses and the stock ledger

**Purpose:** Keep one auditable record of every stock change. **Actors:** Inventory Staff, Manager, Supervisor (approvals). **Priority:** Must.

**Main flow (any stock change):** authenticate → authorize → validate tenant/branch/warehouse → lock stock rows → validate available quantity → write ledger movement → update warehouse balance → commit → audit.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-INV-001 | The system shall record every stock change as an immutable `StockMovement` in the ledger (never overwrite balances directly). | Must | Implemented |
| FR-INV-002 | The system shall support movement types for purchase receipt, sale, sales return, purchase return, transfer, adjustment, stock count, damage, expiry, production and opening stock. | Must | Implemented |
| FR-INV-003 | The system shall make movements idempotent per `movementGroup` so a retried request cannot move stock twice. | Must | Implemented |
| FR-INV-004 | The system shall execute warehouse transfers as two ledger legs (source and destination) in one atomic transaction. | Must | Implemented |
| FR-INV-005 | The system shall prevent negative stock for operational movements; approved count corrections clamp at zero and record the clamp in the movement note. | Must | Implemented |
| FR-INV-006 | The system shall acquire pessimistic row locks on warehouse stock during deductions to prevent overselling under concurrency. | Must | Implemented |
| FR-INV-007 | The system shall require maker-checker approval for stock adjustments and stock counts unless the submitter already holds the approve permission. | Must | Implemented |
| FR-INV-008 | The system shall refuse to approve a pending movement twice. | Must | Implemented |
| FR-INV-009 | The system shall value inventory using moving weighted-average cost and snapshot unit cost on sale lines. | Must | Implemented |
| FR-INV-010 | The system shall expose stock movement history per product, warehouse and date range, plus pending approvals. | Must | Implemented |
| FR-INV-011 | The system shall provide low-stock and inventory valuation reporting. | Must | Implemented |
| FR-INV-012 | The system shall reserve stock for pending Chapa checkouts (without deducting on-hand quantity) with an expiry and release/consume lifecycle. | Must | Implemented |
| FR-INV-013 | The system shall reclaim expired reservations and abandoned checkouts for all tenants on a schedule. | Must | Implemented |
| FR-INV-014 | The system shall enforce non-negative stock and positive line quantities with database CHECK constraints as well as application rules. | Must | Implemented |

## 3.6 Point of sale and sales management

**Purpose:** Record sales reliably, quickly and correctly. **Actors:** Cashier, Supervisor/Manager (approvals). **Priority:** Must.

**Preconditions:** authenticated cashier, active assigned branch with a valid default selling warehouse, products in stock.  
**Main flow:** POS resolves context → cashier searches/scans → cart → discounts → payment method → server validates and creates the sale (stock, ledger, payment, accounting) → receipt → optional Chapa checkout.  
**Exception flows:** no branch/warehouse → 409 with administrator guidance; insufficient stock → sale refused and nothing persisted; tax changed → refresh required; discount over limit → 400.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-SAL-001 | The system shall resolve the cashier's selling branch and default warehouse automatically and shall not require manual warehouse selection. | Must | Implemented |
| FR-SAL-002 | The system shall display the selling branch, warehouse and cashier on the POS. | Must | Implemented |
| FR-SAL-003 | The system shall support product search and barcode entry for adding items. | Must | Implemented |
| FR-SAL-004 | The system shall recalculate all totals, taxes and discounts on the backend and ignore client-supplied totals. | Must | Implemented |
| FR-SAL-005 | The system shall enforce stock availability inside the sale transaction. | Must | Implemented |
| FR-SAL-006 | The system shall enforce discount limits (`enforceDiscountLimit`) and authorize price overrides. | Must | Implemented |
| FR-SAL-007 | The system shall persist the sale, its items, stock movements, payment records and accounting postings atomically, with the correct branch and warehouse. | Must | Implemented |
| FR-SAL-008 | The system shall support walk-in customers without creating duplicate customer records. | Must | Implemented |
| FR-SAL-009 | The system shall generate a printable/downloadable receipt from persisted server data. | Must | Implemented |
| FR-SAL-010 | The system shall provide paginated sales history, with cashiers limited to their own sales unless they hold a reporting permission. | Must | Implemented |
| FR-SAL-011 | The system shall implement void and refund as maker-checker workflows (request requires one permission, approval another, never self-approval). | Must | Implemented |
| FR-SAL-012 | The system shall restore stock under the same lock when a void/refund is approved. | Must | Implemented |
| FR-SAL-013 | The system shall support sales returns capped at each line's remaining returned quantity. | Must | Implemented |
| FR-SAL-014 | The system shall support an idempotency key per sale so retried submissions do not create duplicate sales. | Must | Implemented |
| FR-SAL-015 | The system shall provide an approval queue for sales awaiting void/refund decisions. | Must | Implemented |
| FR-POS-12 | **Chapa exception to immediate stock deduction:** when a sale is submitted with Chapa as the payment method, the system shall reserve the required stock (making it unavailable to other sales) and create a PENDING payment instead of deducting physical stock or recognizing payment accounting. Physical deduction and accounting recognition shall occur exactly once, only after server-side Chapa verification confirms the payment. A failed, cancelled or expired payment shall release the reservation. | Must | Implemented |
| FR-POS-13 | The available quantity shown to a new sale shall be on-hand minus active reservations, and confirmation shall convert the reservation into a deduction exactly once (never subtracting it twice). | Must | Implemented |
| FR-POS-14 | A delayed payment confirmed after reservation expiry shall follow the reconciliation policy: if stock was re-reserved and consumed, restore the sale; otherwise record the payment as requiring reconciliation without marking the sale paid or creating negative stock. | Must | Implemented |

**Business rules:** totals are `Σ line subtotals − order discount`; tax is excluded from revenue; a cancelled sale reverses stock and accounting; a cashier cannot widen their own visibility.

## 3.7 Payments and Chapa integration

**Purpose:** Record money in/out against documents and integrate the Chapa gateway safely. **Actors:** Cashier, Manager, Accountant. **Priority:** Must (manual), Should (Chapa where configured).

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-PAY-001 | The system shall record payments only against an existing document (sale, purchase, refund) and derive direction, party and status server-side. | Must | Implemented |
| FR-PAY-002 | The system shall support payment methods CASH, BANK_TRANSFER, MOBILE_MONEY, CARD, CHEQUE, CREDIT and CHAPA. | Must | Implemented |
| FR-PAY-003 | The system shall refuse a payment amount larger than the document's outstanding balance. | Must | Implemented |
| FR-PAY-004 | The system shall update the document's amount paid and payment status from the payment ledger. | Must | Implemented |
| FR-PAY-005 | The system shall initialize a Chapa hosted checkout for a sale, persist a PENDING transaction with a server-generated unique `tx_ref`, and return the checkout URL. | Should | Implemented |
| FR-PAY-006 | The system shall treat a Chapa transaction as paid only after server-side verification matching reference, amount, currency and provider status. | Must | Implemented |
| FR-PAY-007 | The system shall never treat a browser redirect or webhook payload alone as proof of payment. | Must | Implemented |
| FR-PAY-008 | The system shall verify webhook authenticity with HMAC signatures and process events idempotently. | Must | Implemented |
| FR-PAY-009 | The system shall enforce a documented transaction state machine (PENDING → COMPLETED/FAILED/CANCELLED/EXPIRED/UNKNOWN) and reject illegal transitions. | Must | Implemented |
| FR-PAY-010 | The system shall settle each Chapa payment into at most one ledger payment under row locks (unique `payment_id`). | Must | Implemented |
| FR-PAY-011 | The system shall support Chapa refunds with their own approval, idempotency and verification. | Should | Implemented |
| FR-PAY-012 | The system shall never expose Chapa secret keys to the frontend. | Must | Implemented |
| FR-PAY-013 | The system shall handle failed, cancelled, expired and abandoned checkouts by releasing reservations and cancelling unpaid pending sales. | Must | Implemented |
| FR-PAY-014 | The system shall support safe retry of an identical checkout request without duplicate provider charges. | Must | Implemented |
| FR-PAY-015 | The system shall require manual verification by authorized staff for bank-transfer payments and never auto-verify them. | Must | Implemented |
| FR-PAY-016 | The system shall record bank accounts, bank transactions and reconciliations against the accounting ledger. | Should | Implemented |
| FR-PAY-017 | The system shall reconcile a late Chapa payment whose stock reservation expired by flagging it for manual resolution instead of creating negative stock or marking the sale paid. | Must | Implemented |

## 3.8 Purchasing and supplier management

**Purpose:** Procure goods and manage supplier balances. **Actors:** Manager, Inventory Staff (receiving), Supervisor (approval). **Priority:** Must.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-PUR-001 | The system shall manage supplier records with unique supplier numbers per tenant. | Must | Implemented |
| FR-PUR-002 | The system shall create purchase orders with line items, costs, taxes and discounts. | Must | Implemented |
| FR-PUR-003 | The system shall require approval before a purchase order is processed (maker-checker). | Must | Implemented |
| FR-PUR-004 | The system shall increase stock only on goods receipt, never on order creation, and shall support partial receiving. | Must | Implemented |
| FR-PUR-005 | The system shall refuse receiving more than the outstanding quantity per line. | Must | Implemented |
| FR-PUR-006 | The system shall record supplier payments against purchase orders and update payables. | Must | Implemented |
| FR-PUR-007 | The system shall support purchase returns that restore supplier balance and stock on approval. | Must | Implemented |
| FR-PUR-008 | The system shall refuse cancellation of received orders (a return is required instead). | Must | Implemented |
| FR-PUR-009 | The system shall provide supplier balances, AP aging and statements. | Must | Implemented |
| FR-PUR-010 | The system shall refuse both full and partial receiving unless the purchase order is in an approved state (`ORDERED` or `PARTIALLY_RECEIVED`). Draft, pending-approval, rejected, cancelled, returned and already-received orders shall be refused with a descriptive 400 error. | Must | Implemented |
| FR-PUR-011 | The system shall enforce maker-checker on purchase approval: a creator may not approve their own order when separation is required, and a Super Admin is also blocked when the organization enables strict maker-checker. | Must | Implemented |
| FR-PUR-012 | The system shall validate the purchase order state again inside the receiving transaction under a row lock, and reject receiving when an unresolved approval request exists. | Must | Implemented |
| FR-PUR-013 | The system shall require `PURCHASE_APPROVE` or `INVENTORY_RECEIVE` for receiving, and `PURCHASE_APPROVE` for approval/rejection. | Must | Implemented |
| FR-PUR-014 | The system shall validate each partial-receipt line: it must belong to the order, the quantity must be positive, and it must not exceed the outstanding approved quantity. | Must | Implemented |
| FR-PUR-015 | The system shall support an idempotency key for receiving so a retried submission does not duplicate stock movements or accounting entries. | Must | Implemented |
| FR-PUR-016 | The system shall record the approver, the receiver and their timestamps separately (approval metadata is never overwritten by receiving) and write audit events for approval, rejection, receiving and cancellation. | Must | Implemented |
| FR-PUR-017 | The system shall refuse receiving (full or partial) once an order is cancelled, and refuse cancelling an order that has received goods (a purchase return is required). | Must | Implemented |
| FR-PUR-018 | The system shall enforce workflow statuses and line receiving bounds with database CHECK constraints. | Must | Implemented |

## 3.9 Returns and approval workflows

**Purpose:** Reverse sales/purchases with evidence and second-person control. **Actors:** Cashier/Inventory Staff (request), Supervisor/Manager (approve). **Priority:** Must.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-RET-001 | The system shall raise a return against an existing sale or purchase order with lines capped at the remaining quantities. | Must | Implemented |
| FR-RET-002 | The system shall not change stock or balances when a return is raised; only approval posts the stock movement and financial reversal. | Must | Implemented |
| FR-RET-003 | The system shall support approve/reject with a recorded reviewer and note. | Must | Implemented |
| FR-RET-004 | The system shall provide a pending-approval queue restricted to users holding the approve permission. | Must | Implemented |
| FR-RET-005 | The system shall support generic approval policies (required permission, threshold, levels, maker-checker) with delegation and escalation. | Should | Implemented |

## 3.10 Expenses

**Purpose:** Capture operating costs with approval. **Actors:** Manager, Accountant, Supervisor (approve). **Priority:** Must.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-EXP-001 | The system shall record an expense with amount, category, description, transaction date and notes, always in PENDING state. | Must | Implemented |
| FR-EXP-002 | The system shall require `EXPENSE_APPROVE` to approve or reject an expense, recording the approver and note. | Must | Implemented |
| FR-EXP-003 | The system shall include only approved expenses in financial summaries. | Must | Implemented |
| FR-EXP-004 | The system shall refuse deleting an approved expense (reject instead) and post approved expenses to accounting. | Must | Implemented |
| FR-EXP-005 | The system shall list expenses filtered by date, status and category with pagination. | Must | Implemented |

## 3.11 Accounting

**Purpose:** Produce auditable double-entry financial records. **Actors:** Accountant, Manager. **Priority:** Must.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-ACC-001 | The system shall maintain a chart of accounts with codes, names and types. | Must | Implemented |
| FR-ACC-002 | The system shall create journal entries with lines and refuse unbalanced entries (total debits ≠ total credits). | Must | Implemented |
| FR-ACC-003 | The system shall treat posted journal entries as immutable and correct them only through reversal entries. | Must | Implemented |
| FR-ACC-004 | The system shall synchronize operational transactions (sales, purchases, payments, returns, expenses, payroll) into the journal idempotently. | Must | Implemented |
| FR-ACC-005 | The system shall produce a general ledger, trial balance, profit and loss, balance sheet and cash-flow statement. | Must | Implemented |
| FR-ACC-006 | The system shall manage accounting periods and refuse postings into a closed period. | Must | Implemented |
| FR-ACC-007 | The system shall support period close/reopen under `ACCOUNTING_PERIOD_CLOSE`. | Must | Implemented |
| FR-ACC-008 | The system shall provide AR/AP aging, customer/supplier statements and credit notes with application. | Must | Implemented |
| FR-ACC-009 | The system shall maintain an audit trail of financial actions (who, what, when). | Must | Implemented |
| FR-ACC-010 | The system shall support opening-balance posting. | Should | Implemented |
| FR-ACC-011 | The system shall provide bank reconciliations tied to bank transactions. | Should | Partial |

## 3.12 Tax management

**Purpose:** Summarize and manage tax obligations. **Actors:** Accountant, Manager. **Priority:** Must (records), Conditional (statutory compliance).

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-TAX-001 | The system shall store effective-dated tax rules (code, name, type, rate, source, notes, verification status, active). | Must | Implemented |
| FR-TAX-002 | The system shall require accountant verification before a tax rule is treated as verified. | Must | Implemented |
| FR-TAX-003 | The system shall produce VAT summaries and contributing transaction drill-downs per period. | Must | Implemented |
| FR-TAX-004 | The system shall store tax receipts (with a file-upload allowlist) and calculate receipt tax previews. | Must | Implemented |
| FR-TAX-005 | The system shall record tax settlements and post them to the accounting ledger. | Must | Implemented |
| FR-TAX-006 | The system shall keep statutory rates configurable rather than hardcoded, and shall not claim regulatory certification. | Must | Implemented |

## 3.13 HR and payroll

**Purpose:** Workforce records and payroll processing. **Actors:** Manager, HR/Accountant. **Priority:** Must (records), Conditional (statutory payroll).

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-HR-001 | The system shall record attendance, leave requests with approval, and employment contracts. | Must | Implemented |
| FR-HR-002 | The system shall manage payroll profiles (salary, effective date, pension eligibility, masked bank account), periods and items. | Must | Implemented |
| FR-HR-003 | The system shall calculate payroll from verified effective tax and pension rules and refuse finalization when required rules are unverified. | Must | Implemented |
| FR-HR-004 | The system shall make payroll period creation, finalization and payment idempotent under concurrency. | Must | Implemented |
| FR-HR-005 | The system shall generate payslips and post payroll to accounting. | Must | Implemented |
| FR-HR-006 | The system shall enforce that configured statutory rates are professionally reviewed before real payroll use. | Must | Blocked (external) |

## 3.14 Reporting and exports

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-RPT-001 | The system shall provide sales, purchases, inventory, inventory valuation, low stock, financial, payroll, tax and AI reports. | Must | Implemented |
| FR-RPT-002 | The system shall export reports server-side to CSV/PDF from the same figures the screen shows, refusing rather than truncating beyond a row cap. | Must | Implemented |
| FR-RPT-003 | The system shall neutralize spreadsheet formula injection in CSV exports. | Must | Implemented |
| FR-RPT-004 | The system shall restrict sensitive reports by permission. | Must | Implemented |

## 3.15 AI and business intelligence

**Purpose:** Decision support without fabricating certainty. **Actors:** Allowed staff. **Priority:** Should.

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-AI-001 | The system shall forecast revenue and product demand from recorded history with model selection by chronological backtesting. | Should | Implemented |
| FR-AI-002 | The system shall honor a caller-specified forecast horizon. | Must | Implemented |
| FR-AI-003 | The system shall report evaluation metrics (MAE, RMSE, MAPE) and prediction intervals. | Should | Implemented |
| FR-AI-004 | The system shall explain insufficient data instead of fabricating predictions. | Must | Implemented |
| FR-AI-005 | The system shall detect anomalies, identify slow-moving/overstocked stock and recommend reorders with safety stock. | Should | Implemented |
| FR-AI-006 | The system shall be strictly read-only: no AI function may modify stock, prices, payments or accounting. | Must | Implemented |
| FR-AI-007 | The system shall check permissions for the resolved question and return no figures to callers lacking the underlying report permission. | Must | Implemented |
| FR-AI-008 | The system shall provide a deterministic assistant by default and optionally rephrase validated results through an OpenAI-compatible provider, discarding invented numbers. | Should | Implemented |
| FR-AI-009 | The system shall persist model versions and query logs for traceability. | Should | Implemented |
| FR-AI-010 | The system shall never send another tenant's data to the assistant or provider. | Must | Implemented |

## 3.16 CRM, manufacturing and compliance

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-ERP-001 | The system shall manage CRM leads with status changes (NEW/QUALIFIED/DISQUALIFIED), conversion to opportunities, quotations with status transitions, conversion to sales and commission payouts. | Must | Implemented |
| FR-ERP-002 | The system shall manage bills of materials and production orders (planned → in progress → completed/cancelled) that consume components and receive finished goods through the stock ledger. | Could | Implemented |
| FR-ERP-003 | The system shall provide compliance summaries and AI-assisted compliance analysis gated by permissions. | Should | Implemented |

## 3.17 Audit, notifications and settings

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-AUD-001 | The system shall record audit log entries (actor, action, entity, before/after where applicable, IP, timestamp) for security- and finance-relevant operations. | Must | Implemented |
| FR-AUD-002 | The system shall expose audit logs only to `AUDIT_LOG_VIEW` holders with filtering/pagination. | Must | Implemented |
| FR-AUD-003 | The system shall provide toast/dialog feedback with success, validation, and API error states. | Should | Implemented |
| FR-AUD-004 | The system shall provide organization and system settings (maker-checker strictness, branch defaults) to authorized administrators. | Must | Implemented |

## 3.18 Internationalization

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-I18N-001 | The system shall offer English and Amharic. | Should | Implemented |
| FR-I18N-002 | The system shall persist the user's language preference. | Should | Implemented |
| FR-I18N-003 | The system shall translate navigation, forms, validation messages, dialogs and tables with correct Ge'ez rendering, and shall never show raw translation keys. | Should | Partial (coverage unverified) |
| FR-I18N-004 | The system shall format dates, numbers and currency per locale. | Should | Partial |

## 3.19 Frontend user experience

| ID | Requirement | Priority | Status |
|---|---|---|---|
| FR-UIX-001 | Every data screen shall provide loading, empty, success and error states. | Must | Partial (inconsistent) |
| FR-UIX-002 | The UI shall be responsive and keyboard accessible. | Must | Partial |
| FR-UIX-003 | The UI shall not contain dead buttons or fake success messages. | Must | Implemented (broken API wrappers removed) |
| FR-UIX-004 | The UI shall centralize API access through the shared client and domain modules. | Must | Implemented |
| FR-UIX-005 | The UI shall never perform client-only authorization for sensitive actions. | Must | Implemented |

## 3.20 Use-case specifications

Numbering follows the approved SRS naming (UC-01, UC-04) so sections can be traced to the original document; the detailed functional IDs in this document (FR-*) are the implementation-level requirements.

### UC-01 — POS Sales (immediate payment vs. Chapa payment)

**Actors:** Cashier (primary), Supervisor/Manager (void/refund approver), Chapa gateway (external system), Finance/accounting services (internal).

**Preconditions:** the cashier is authenticated and assigned to an active branch with an active default selling warehouse; products are active; Chapa is enabled and configured for the Chapa variant.

**Trigger:** the cashier submits a cart.

**Main flow (immediate payment: cash/bank/credit):**

1. The system resolves the cashier's branch and selling warehouse.
2. The cashier searches/scans products and adjusts the cart.
3. The system validates products, quantities, prices and discount limits, and recalculates totals, tax and change on the server.
4. The system validates stock availability and locks the warehouse stock rows.
5. The system deducts the sold quantities and records `SALE` stock movements.
6. The system records the payment (COMPLETED when money was taken; PENDING for credit/unpaid).
7. The system posts the balanced accounting entries.
8. The sale is marked paid/completed as appropriate and the receipt is returned.

**Alternative flow A (Chapa payment initiated):**

1. Steps 1–3 as above; the payment method is CHAPA.
2. The system creates the sale in a pending-payment state.
3. The system reserves the required quantities (reservations are ACTIVE with an expiry) and records a PENDING Chapa payment.
4. The system does **not** deduct physical stock and does **not** post success accounting.
5. The system initializes the Chapa checkout and returns the checkout URL/instructions to the frontend.

**Alternative flow B (Chapa payment successfully confirmed):**

1. The backend receives a webhook, return-URL verification or manual verification request.
2. The system verifies the transaction with Chapa server-to-server; a frontend callback or redirect alone is never accepted.
3. The system verifies the transaction belongs to the sale and that amount, currency and mode match; it checks the transaction has not already been processed.
4. The system converts the active reservation into a finalized stock deduction and records the movement.
5. The system records the payment and required accounting entries exactly once.
6. The sale and payment statuses are updated, and the confirmation is audited.

**Alternative flow C (Chapa payment fails or is cancelled):**

1. The system updates the payment/transaction state.
2. The system releases the reservation(s), making the stock available again.
3. No stock deduction and no successful-payment accounting entries are recorded.
4. The failure/cancellation reason is recorded and the sale remains unpaid or is cancelled.

**Alternative flow D (payment timeout / reservation expiry):**

1. A scheduled per-tenant sweep reclaims expired reservations and abandoned checkouts.
2. Expired payments release reservations and mark the checkout expired.
3. If Chapa later confirms payment after expiry, the reconciliation policy applies (FR-POS-14): re-reserve and consume if possible; otherwise flag reconciliation without marking the sale paid and without negative stock.

**Exception flows:** no branch/warehouse assigned → 409 with administrator guidance; insufficient available stock → refusal with no persisted sale; tax changed since cart load → refresh required; discount above limit → 400.

**Postconditions:** for immediate payment, stock, payment and accounting are final. For Chapa, a reservation and pending payment exist until confirmation (final) or failure/expiry (released).

**Business rules:** available = on-hand − active reservations; the reservation is converted, never deducted twice; repeated webhooks are idempotent.

### UC-04 — Purchase Order Management

**Actors:** Maker (Manager/authorized buyer), Checker (approver), Receiver (store/inventory staff).

**Preconditions:** authenticated staff with purchasing permissions; supplier and warehouse available.

**Main flow:**

1. **Draft creation.** The maker creates the order with items, costs, tax and warehouse. Unless the existing policy auto-approves (Super Admin, approve permission, non-strict maker-checker), the order is `DRAFT`/`PENDING_APPROVAL`, and stock does not change.
2. **Independent approval.** A checker holding `PURCHASE_APPROVE` approves the order; `enforceMakerChecker` refuses self-approval (including for Super Admin when strict maker-checker is enabled). The order becomes `ORDERED` with approver and timestamp recorded.
3. **Receiving (full or partial).** A receiver holding `PURCHASE_APPROVE` or `INVENTORY_RECEIVE` posts `/receive` or `/receive-partial`. Inside one transaction the system locks the order, revalidates the state, quantities and approval, posts stock movements, updates received quantities, records the receiver and posts accounting.
4. **Completion.** When all lines are received the order becomes `RECEIVED`; otherwise `PARTIALLY_RECEIVED`.

**Alternative flows:**

- **Rejection.** A checker rejects a `DRAFT`/`PENDING_APPROVAL` order → `REJECTED`; it can never be received.
- **Cancellation.** An authorized user cancels an unreceived order → `CANCELLED`; it can never be received. Cancelling an order with received goods is refused (use a purchase return).
- **Invalid receiving.** Draft, pending-approval, rejected, cancelled, returned, already-received, unresolved-approval or over-quantity requests are refused with 400 and change nothing.

**Postconditions:** stock increases only for received goods; approval, rejection, receiving and cancellation are audited with actors and timestamps.

**State diagram (purchase order):**

```mermaid
stateDiagram-v2
    [*] --> DRAFT: maker creates
    DRAFT --> PENDING_APPROVAL: submitted
    DRAFT --> ORDERED: auto-approve policy
    PENDING_APPROVAL --> ORDERED: checker approves
    PENDING_APPROVAL --> REJECTED: checker rejects
    DRAFT --> REJECTED: checker rejects
    ORDERED --> PARTIALLY_RECEIVED: partial receipt
    ORDERED --> RECEIVED: full receipt
    PARTIALLY_RECEIVED --> RECEIVED: remaining receipt
    DRAFT --> CANCELLED: cancel
    PENDING_APPROVAL --> CANCELLED: cancel
    ORDERED --> CANCELLED: cancel (no goods received)
    RECEIVED --> RETURNED: purchase return
    REJECTED --> [*]
    CANCELLED --> [*]
    RECEIVED --> [*]
    RETURNED --> [*]
```

Only `ORDERED` and `PARTIALLY_RECEIVED` permit receiving. The database enforces the same status vocabulary (V23 CHECK constraint).

**State diagram (Chapa transaction):**

```mermaid
stateDiagram-v2
    [*] --> PENDING: checkout initialized
    PENDING --> COMPLETED: verified success
    PENDING --> FAILED: verified failure
    PENDING --> CANCELLED: cancelled / abandoned
    PENDING --> EXPIRED: reservation expired
    PENDING --> PENDING: still pending (safe retry)
    EXPIRED --> COMPLETED: late verified payment (reconciliation policy)
    COMPLETED --> [*]
    FAILED --> [*]
    CANCELLED --> [*]
    EXPIRED --> [*]
```


---

# 4. External interface requirements

## 4.1 User interfaces

- Responsive web application (Next.js App Router); dark/light theme; English/Amharic selector.
- Route groups: authentication (`/login`, `/signup`), dashboard shell (POS, inventory, sales, purchases, finance, accounting, payroll, tax, compliance, assistant, reports, settings, staff, CRM, HR, manufacturing), Chapa return page.
- Accessibility target: WCAG 2.1 AA (partially verified).

## 4.2 Hardware interfaces

- No direct hardware control. Receipt printing uses the browser's print/download capability; barcode entry accepts scanner keyboard input.

## 4.3 Software interfaces

| ID | Interface | Purpose | Direction | Data |
|---|---|---|---|---|
| IR-001 | Chapa REST API (`https://api.chapa.co/v1`) | Payment initialize/verify/refund | Outbound | tx_ref, amount, currency, customer, checkout URL |
| IR-002 | Chapa webhook/callback | Payment events | Inbound | HMAC-signed payload; re-verified server-side |
| IR-003 | PostgreSQL | Persistence | Bidirectional | All business records, Flyway history |
| IR-004 | Redis | Rate limiting, optional cache | Bidirectional | Token buckets, cached values |
| IR-005 | OpenAI-compatible chat completions (optional) | Assistant phrasing | Outbound | Validated tool results only |
| IR-006 | Browser storage | JWT and UI preferences | Client | Bearer token, language, pending checkout |
| IR-007 | Actuator/Prometheus | Operations | Outbound (scrape) | Health, metrics |

## 4.4 Communication interfaces

- HTTP/1.1 over TLS; REST with JSON; bearer JWT; `X-Branch-Id` selector; `X-Request-ID` correlation.
- Webhook endpoint receives JSON over HTTPS with Chapa signature headers.
- Timeout budgets: Chapa connect 5 s, read 15 s; DB socket timeout 30 s.

---

# 5. Non-functional requirements

## 5.1 Performance

| ID | Requirement | Status |
|---|---|---|
| NFR-PERF-001 | Read endpoints shall respond within ~1 s for typical datasets and paginated lists (max page size 100). | Implemented (indexed schema, pagination caps) |
| NFR-PERF-002 | Sale creation shall complete in a single transaction with row-level locking, suitable for a single-store POS workload. | Implemented |
| NFR-PERF-003 | The system shall avoid N+1 queries in catalogue-wide intelligence/report operations. | Partial (optimized in AI inventory advice; other reports remain backlog) |
| NFR-PERF-004 | The frontend shall meet Lighthouse targets (Performance 95–100, Accessibility 100, Best Practices 100, SEO 95–100). | Not verified (no Lighthouse report yet) |
| NFR-PERF-005 | Background sweeps shall be bounded and configurable (default 60 s interval). | Implemented |

## 5.2 Reliability and availability

| ID | Requirement | Status |
|---|---|---|
| NFR-REL-001 | Business writes shall be ACID and roll back completely on failure. | Implemented |
| NFR-REL-002 | Rate limiting shall fail open if Redis is unavailable, without 503-ing the API. | Implemented |
| NFR-REL-003 | The backend shall expose health and readiness probes. | Implemented |
| NFR-REL-004 | The system shall tolerate retried webhooks and duplicate payment notifications exactly once. | Implemented |
| NFR-REL-005 | The system shall provide documented backup and restore procedures. | Partial (documented; no automated backups verified) |
| NFR-REL-006 | Data shall survive container replacement (external managed DB). | Implemented (DB external); tax receipts on local disk are a known risk |

## 5.3 Security

| ID | Requirement | Status |
|---|---|---|
| NFR-SEC-001 | All protected endpoints shall return 401 without valid authentication and 403 without permission. | Implemented |
| NFR-SEC-002 | Tenant and branch isolation shall apply to all sensitive data paths (see `docs/security/tenant-isolation-verification.md`). | Implemented |
| NFR-SEC-003 | Passwords shall be BCrypt-hashed; JWT secrets shall be ≥256-bit and never committed. | Implemented |
| NFR-SEC-004 | Uploads shall be restricted by extension and MIME allowlist with path containment. | Implemented |
| NFR-SEC-005 | The system shall not leak stack traces, SQL, secrets or tokens in API errors. | Implemented |
| NFR-SEC-006 | The system shall apply CORS with exact allowed origins and credentials (no wildcard). | Implemented |
| NFR-SEC-007 | The system shall add standard browser security headers (CSP, X-Frame-Options, X-Content-Type-Options). | Partial (nosniff/frame options set by Spring defaults; no CSP) |
| NFR-SEC-008 | Dependencies shall be free of known critical vulnerabilities. | Open (`npm audit` findings) |
| NFR-SEC-009 | The system shall rate-limit authentication and API traffic with trusted-proxy handling. | Implemented |

## 5.4 Usability, maintainability and portability

| ID | Requirement | Status |
|---|---|---|
| NFR-USE-001 | Errors shall be actionable for end users (e.g., "branch has no selling warehouse; contact administrator") with a request id for support. | Implemented |
| NFR-MNT-001 | Business rules shall live in services, not controllers or React components. | Implemented |
| NFR-MNT-002 | The schema shall be managed exclusively by versioned Flyway migrations with Hibernate validation. | Implemented |
| NFR-MNT-003 | The backend and frontend shall be covered by automated tests (unit, integration, E2E). | Implemented — 714 backend, 313 frontend, Playwright E2E |
| NFR-PORT-001 | The system shall run via Docker Compose and deploy to Render/Vercel. | Implemented |
| NFR-DATA-001 | The system shall be auditable: financial records immutable once posted, corrections via reversal. | Implemented |

## 5.5 Global business rules

1. Money is server-calculated with `BigDecimal`; tax is a liability, not revenue.
2. Revenue is recognized on sale; cash on payment. Receivables/payables are reported separately.
3. A purchase order is not stock; goods are stock when received.
4. Warehouse transfers are neither sales nor purchases.
5. A pending expense is not a cost; a pending return is not a reversal.
6. Unit costs are frozen at sale time; later price changes never rewrite history.
7. Pending is not paid; a redirect is not a payment; only provider verification settles.
8. Posted journals balance (debits = credits) and are immutable.
9. Cashiers never see other cashiers' sales without a reporting permission.
10. Stock adjustments move quantity only upon approval.
11. Purchase goods can be received only from the approved states (`ORDERED`, `PARTIALLY_RECEIVED`); draft, pending, rejected, cancelled, returned or completed orders are refused on both receiving endpoints.
12. Receiving preserves the approval evidence: the approver is never overwritten by the receiver; both are recorded with timestamps.
13. A Chapa sale reserves stock and records a pending payment; physical deduction and payment accounting happen exactly once on verified confirmation, and reservations are released on failure, cancellation or expiry.

---

# 6. Data requirements

## 6.1 Persistent data

The PostgreSQL schema (Flyway `V1..V23`) comprises, by domain:

| Domain | Principal tables |
|---|---|
| Identity | `users`, `roles`, `permissions`, `role_permissions`, `user_permission_overrides` |
| Organization | `organizations`, `branches`, `warehouses`, `warehouse_locations` |
| Catalogue | `categories`, `products` |
| Inventory | `warehouse_stock`, `stock_movements`, `stock_reservations`, `stock_lots`, `cycle_counts` |
| Sales | `sale_orders`, `sale_order_items`, `payments`, `customers` |
| Purchasing | `purchase_orders`, `purchase_order_items`, `suppliers`, `supplier_invoices`, `supplier_quotations`, `purchase_requisitions`, `rfqs` |
| Returns | `return_orders`, `return_order_items` |
| Finance/accounting | `expenses`, `accounts`, `journal_entries`, `journal_lines`, `accounting_periods`, `credit_notes`, `bank_accounts`, `bank_transactions`, `bank_reconciliations`, `accounting_outbox` |
| Payments (Chapa) | `chapa_transactions`, `chapa_refunds`, `chapa_webhook_events` |
| Tax/payroll | `tax_rules`, `tax_receipts`, `payroll_profiles`, `payroll_periods`, `payroll_items` |
| HR/CRM/Manufacturing | `hr_attendance`, `hr_leave_requests`, `hr_employment_contracts`, `crm_leads`, `crm_opportunities`, `crm_quotations`, `crm_commissions`, `manufacturing_boms`, `production_orders` |
| Chat/AI | `chat_conversations`, `chat_messages`, `chat_customer_sessions`, `chat_support_tickets`, `ai_model_versions`, `ai_query_log` |
| Audit | `audit_logs`, `approval_requests`, `approval_policies`, `approval_history` |

## 6.2 Data integrity

- Primary keys everywhere; foreign keys for relationships; composite branch/tenant FKs.
- Unique business identifiers scoped per tenant; `chapa_transactions.tx_ref` and `payment_id` unique.
- CHECK constraints for non-negative quantities/amounts and valid enums.
- Timestamps (`created_at`, `updated_at`), optimistic `version` columns and audit actors.
- Money precision: `NUMERIC(12,2)`/`(15,2)` amounts, `NUMERIC(12,4)` unit costs (standardization to `(15,x)` is a backlog item).

## 6.3 Retention and privacy

- Business records are retained for statutory/accounting needs; no automated archival exists.
- Chatbot conversations are retained per configured policy (staff 90 days, customers 30 days defaults) and purged per tenant by a scheduled job.
- Passwords, tokens and keys are never stored in plaintext (BCrypt, HMAC-signed JWT, hashed session tokens).

## 6.4 Backup and recovery

Logical PostgreSQL backups with restore drill are documented in `docs/operations/production-deployment.md`; managed daily backups are required before production use.

---

# 7. Verification and acceptance

## 7.1 Verification methods

Inspection, automated unit/integration tests, browser E2E, migration validation and manual smoke tests against running containers.

## 7.2 Executed evidence (2026-12-16/17)

| Check | Result |
|---|---|
| Backend `clean verify` on disposable PostgreSQL 16.14 | **714 tests, 0 failures, 0 errors, 0 skipped** |
| Frontend type-check | 0 errors |
| Frontend Jest | **35/35 suites, 313/313 tests** |
| Frontend production build | 71 routes |
| Flyway `V1..V22` + Hibernate `validate` | Pass |
| Docker images (no cache) | `stockflow-backend:local`, `stockflow-frontend:local` built |
| Runtime | backend health/readiness UP; frontend `/login` 200; CRM endpoint 200/400/401 checks pass |

## 7.3 Acceptance criteria

A requirement is accepted only when: business need defined; backend and (where applicable) frontend implemented; persistence correct; authorization enforced; validation and failure handling implemented; audit recorded where required; automated tests pass; docs match; no critical defect remains. Per-requirement status is maintained in `docs/quality/requirements-traceability-matrix.md`.

## 7.4 Release gates (not yet met)

1. Live Chapa sandbox verification with real test keys (**blocked**: no credentials).
2. Production backend reachability and smoke test (**blocked**: Render service unreachable at audit time).
3. Professional review of Ethiopian tax/payroll rules (**blocked**: external).
4. Dependency advisories and security headers addressed.
5. Lighthouse audit for the current build.

---

# 8. Assumptions, dependencies and limitations

| # | Item | Type |
|---|---|---|
| 1 | Chapa sandbox/live credentials and network access to Chapa | Dependency (currently unavailable) |
| 2 | Reachable managed PostgreSQL (non-expiring plan) | Dependency (Render free DB expires) |
| 3 | Ethiopian tax/payroll rules verified by a qualified professional | External constraint |
| 4 | Multi-currency, product variants and lot traceability are out of scope | Limitation |
| 5 | The assistant's LLM is optional; the deterministic provider is default | Assumption |
| 6 | Tax receipt files use host-local storage | Limitation (durable storage required for multi-instance) |
| 7 | Legacy `ACCOUNTANT` role exists but is not assignable | Limitation |
| 8 | Frontend container host port is configurable (`FRONTEND_PORT`, default 3005) | Environment |

---

# 9. Appendices

## Appendix A. Glossary

| Term | Meaning |
|---|---|
| Tenant | An independent organization's data partition |
| Branch | Selling/operating location within an organization |
| Warehouse | Physical stock location belonging to a branch |
| Stock movement / ledger | Immutable record of a stock change |
| Reservation | Temporary hold of stock for a pending payment |
| Maker-checker | One person requests, another approves |
| TxRef | Server-generated Chapa transaction reference |
| Idempotency key | Client key preventing duplicate operations |
| COGS | Cost of goods sold |
| AR / AP | Accounts receivable / payable |
| JWT | JSON Web Token (bearer authentication) |
| HMAC | Keyed hash used to verify webhook authenticity |
| ETB | Ethiopian Birr |
| POS | Point of sale |

## Appendix B. Reconciliation with the approved baseline

The following differences between the approved SRS intent and the implementation are accepted and recorded (see `docs/requirements/SRS.md` history / traceability matrix):

1. **Session management** — 24 h JWTs; refresh-token rotation and a revocation list are not implemented (FR-AUTH-007).
2. **Chapa tenant scoping** — `ChapaTransaction`/`ChapaRefund` use explicit tenant equality checks instead of Hibernate `@TenantId` (the webhook has no JWT tenant and resolves ownership from `tx_ref`); `ChapaWebhookEvent` is intentionally unscoped and stores no amounts or customer data.
3. **Bank payments** — manual staff verification only; no automated bank integration exists, so bank transfers never auto-verify.
4. **Product variants and multi-currency** — not implemented.
5. **Statutory tax/payroll** — rules are configurable and marked `ACCOUNTANT_REVIEW_REQUIRED`; the product makes no compliance certification claim.
6. **Amharic coverage** — dictionaries exist; complete translation coverage is unverified.
7. **Tax receipt storage** — container-local filesystem; durable object storage is required for replaceable/multi-instance deployments.

## Appendix C. Traceability

The requirements-traceability matrix (`docs/quality/requirements-traceability-matrix.md`) maps every requirement area to backend endpoints/services, frontend pages/components, database entities, permissions, automated tests, status and verification evidence. The completion audit (`docs/audit/stockflow-completion-audit.md`) records per-area findings and remediation priorities.

## Appendix D. Template note

This document follows the IEEE 29148/830 section structure commonly required for university submissions. If a course-specific Word/LaTeX template is provided, the content can be reflowed into it without changing any requirement text.
