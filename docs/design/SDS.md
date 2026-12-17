# StockFlow — Software Design Specification (SDS)

**Date:** 2026-12-16  
**Status:** Describes the implemented design; reconciled with the current source tree.  
Related: [Architecture](../architecture/stockflow-architecture.md), [Domain models](../architecture/domain-models.md), [Database design](../architecture/database-design.md), [API conventions](../architecture/api-conventions.md), [SRS](../requirements/SRS.md).

---

## 1. Purpose & Scope

StockFlow is an inventory, sales, purchasing, finance, accounting, and ERP platform for small and medium businesses. This SDS documents the software design of the deployed system: modules, responsibilities, interfaces, data design, state machines, and the design rationale for the critical paths (stock ledger, payments, accounting).

Out of scope: statutory tax/payroll compliance (requires professional sign-off), multi-currency conversion, lot/batch full traceability.

## 2. Design Goals

1. Backend-owned business rules and money.
2. Atomic, auditable stock and financial mutations.
3. Exactly-once payment settlement with provider verification.
4. Tenant isolation by construction.
5. Honest intelligence: statistical forecasts with data-sufficiency checks.
6. Maintainability: layered Spring Boot modules, typed DTO boundaries, versioned schema.

## 3. System Context

```text
Actors: Super Admin, Manager, Supervisor, Cashier, Inventory Staff, Accountant, Customer (chatbot)
External systems: Chapa payment gateway, optional OpenAI-compatible provider, PostgreSQL, Redis
Interfaces: REST /api/v1 (JWT), webhook (HMAC), Next.js web UI
```

## 4. Module Design

| Module | Key classes | Responsibility |
|---|---|---|
| Security | `SecurityConfig`, `JwtAuthenticationFilter`, `JwtUtil`, `RolePermissionCatalog`, `RoleGrantPolicy` | Authentication, RBAC, route protection |
| Tenancy | `TenantFilter`, `TenantContext`, `BranchFilter`, `BranchContext`, `HibernateTenantConfiguration` | Tenant/branch scoping |
| Inventory | `StockLedgerService`, `WarehouseStockService`, `StockMovementService`, `StockReservationService` | Ledger, balances, reservations |
| Sales | `SaleOrderService`, `POSContextService`, `WalkInCustomerService`, `ApprovalService` | POS, order lifecycle, approvals |
| Purchasing | `PurchaseOrderService`, `SupplierService` | Procurement, receiving |
| Returns | `ReturnService` | Return approval and reversal |
| Finance | `FinanceService`, `AccountingService`, `ArApCreditNoteService`, `BankManagementService` | Payments, journals, AR/AP, banking |
| Tax/Payroll | `TaxService`, `PayrollService`, `HrService` | Tax rules, payroll, HR |
| Payments | `ChapaPaymentService`, `ChapaRefundService`, `ChapaRestClient`, `ChapaWebhookSignatureVerifier` | Chapa lifecycle |
| Intelligence | `ForecastingService`, `InventoryOptimizationService`, `BusinessAssistantService`, `ChatbotService` | Forecasts, advice, assistant |
| Reporting | `ReportService`, `SalesReportService`, `InventoryReportService`, `ExportService` | Reports and server-side exports |
| Manufacturing/CRM | `ManufacturingService`, `CrmService` | BOM/production, CRM |

## 5. Critical Path Designs

### 5.1 POS sale (sequence)

```mermaid
sequenceDiagram
  actor Cashier
  participant UI as POS page
  participant SC as SaleOrderController
  participant SS as SaleOrderService
  participant WS as WarehouseStockService
  participant SL as StockLedgerService
  participant AC as AccountingService
  Cashier->>UI: scan/add items, choose payment
  UI->>SC: POST /api/v1/sales
  SC->>SS: createSale(request, principal)
  SS->>SS: validate branch/warehouse, discounts, totals
  SS->>WS: lock & validate available stock (on-hand - reserved)
  WS-->>SS: available quantity
  alt Immediate payment (Cash / Bank / Credit)
    SS->>SL: post SALE movement(s)
    SL->>WS: applyMovement (locked)
    SS->>AC: sync sale & payment journal
    SS-->>SC: SaleOrderDTO (paid / credit)
  else Chapa checkout (Reserve -> Verify -> Settle / Release)
    SS->>SL: reserve stock (ACTIVE, 15m TTL)
    SS-->>SC: SaleOrderDTO (UNPAID + reservation)
    Note over UI,AC: Physical deduction & payment accounting wait for server-side Chapa verify()
  end
  SC-->>UI: 201 receipt / pending Chapa data
```

Failure: any stock shortfall rolls back the whole transaction; no partial sale persists. On Chapa failure, cancellation, or scheduled expiration, active reservations are released without deducting physical stock.

### 5.2 Chapa payment lifecycle (state machine)

```text
PENDING ──verify(COMPLETED)──> COMPLETED
   │  └─(late, after EXPIRED)─> COMPLETED + reconciliationRequired
   ├──verify(FAILED)─────────> FAILED
   ├──verify(CANCELLED)──────> CANCELLED
   ├──reservation expired────> EXPIRED
   └──verify(UNKNOWN/PENDING)> unchanged (safe retry)
Illegal transitions are rejected by ChapaStatusMapper.
```

Phases: (1) short DB tx reserve slot and persist PENDING; (2) outbound HTTP without locks; (3) short DB tx record outcome. Settlement re-locks, re-validates amount/currency/mode/reference, then credits exactly one ledger payment (unique `payment_id`).

### 5.3 Stock ledger invariants

- Single writer: `StockLedgerService`.
- Idempotency: unique `movementGroup` per logical posting.
- Transfers: two legs, one transaction, one group.
- Approvals: `recordPending` then `applyApprovedPending` (maker-checker).
- Concurrency: `WarehouseStockRepository.findForUpdate` (`PESSIMISTIC_WRITE`) in ascending product order.

### 5.4 Accounting posting

Operational documents are synchronized into balanced journal entries. Idempotency is per source payment (`journalSynced`). Posted entries are immutable; corrections are reversals. Period status gates posting.

## 6. Data Design

See [Database design](../architecture/database-design.md): 23 Flyway migrations (`V1..V23`), tenant discriminator, FK/unique/CHECK constraints (including purchase order workflow status & receiving bounds in `V23`), optimistic versions, and pessimistic stock locks.

## 7. Interface Design

See [API conventions](../architecture/api-conventions.md): `ApiResponse<T>` envelope, pageable reads, status codes 200/201/400/401/403/404/405/409/422/503.

## 8. Security Design

- Stateless JWT (HMAC-SHA256, 24 h expiry), BCrypt hashing.
- Method-level `@PreAuthorize` on 254/266 endpoints; 12 documented public endpoints.
- Tenant from JWT; branch header validated server-side.
- Rate limiting in Redis with per-IP (pre-auth) and per-user (post-auth) keys; proxy headers only when trusted.
- Webhook authenticity by HMAC; no secrets in the frontend bundle.
- IDOR-safe 404 responses; sanitized error messages with request ids.
- Known gaps: no refresh-token rotation/revocation list; security headers (CSP/X-Frame-Options) not yet customized; dependency advisories open.

## 9. Reliability & Operations

- Health/readiness via Actuator; Prometheus metrics; request correlation (`X-Request-ID`).
- Scheduled per-tenant reservation reclamation; idempotent under multi-instance execution.
- Flyway forward-only migrations; restore procedure documented in [Production deployment](../operations/production-deployment.md).

## 10. Verification Approach

Backend integration tests against real PostgreSQL 16, frontend Jest/RTL suites, Playwright E2E in Chrome, Flyway/Hibernate validation, and concurrency tests for stock and Chapa settlement. Current results are recorded in the [test report](../quality/test-report.md).
