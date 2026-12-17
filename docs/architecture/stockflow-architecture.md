# StockFlow — System Architecture

**Date:** 2026-12-16  
**Style:** Modular monolith (Spring Boot backend + Next.js frontend)  
See also: [Database design](database-design.md), [API conventions](api-conventions.md), [Backend architecture](../backend-architecture.md), [Frontend architecture](../frontend-architecture.md).

---

## 1. Runtime Topology

```text
Browser (Next.js App Router + React)
   │  HTTPS / REST / JWT
   ▼
Spring Boot API  /api/v1
   ├─ Security filter chain
   │    JwtAuthenticationFilter → RateLimitFilter (per-user) → TenantFilter → BranchFilter
   ├─ Controllers (HTTP boundary, @PreAuthorize)
   ├─ Services (business rules, transactions)
   ├─ Repositories (Spring Data JPA)
   └─ Infrastructure (Chapa client, chatbot provider, schedulers)
   ▼
PostgreSQL 15/16 (Flyway-managed)      Redis (rate limiting, optional cache)
```

## 2. Backend Layering

| Layer | Responsibility | Example |
|---|---|---|
| Controller | HTTP mapping, validation (`@Valid`), permission annotations | `SaleOrderController`, `ChapaPaymentController` |
| Application service | Use-case orchestration, transactions | `SaleOrderService`, `ChapaPaymentService` |
| Domain model | Entities, invariants, state machines | `SaleOrder`, `ChapaTransaction.Status`, `StockReservation` |
| Repository | Persistence, locking | `WarehouseStockRepository.findForUpdate` |
| DTO / mapper | API contracts | `SaleOrderDTO`, `ChapaInitializeRequestDto` |
| Security | Identity and authorization | `JwtAuthenticationFilter`, `RolePermissionCatalog` |
| Infrastructure | External integrations and jobs | `ChapaRestClient`, `StockReservationExpirationScheduler` |

Rules enforced: business logic never lives in controllers; entities are not returned directly on validated surfaces; each state-changing operation is transactional.

## 3. Key Design Decisions

1. **Backend-authoritative money and stock.** The frontend never supplies trusted totals; the server recalculates and locks stock rows (`PESSIMISTIC_WRITE`) before deduction.
2. **Immutable stock ledger.** `StockLedgerService` is the only writer of stock movements; corrections are opposite movements, and idempotency is enforced by `movementGroup`.
3. **Two-phase payment calls.** No DB transaction or row lock is held during an outbound Chapa HTTP call (`SaleOrder → ChapaTransaction → StockReservation → Product → WarehouseStock` lock order).
4. **Verified-only settlement.** Chapa transactions settle exactly once, only after server-side verification matching reference, amount, currency, and mode.
5. **Tenant discriminator by Hibernate `@TenantId`.** Tenant identity comes from the JWT principal, never from a client parameter. Public webhook flows resolve the tenant from the server-generated `tx_ref` after HMAC verification.
6. **Maker-checker approvals.** Voids, refunds, returns, expenses, purchase approvals, and stock adjustments require a separate approver.
7. **Idempotent background jobs.** Expired reservation/checkout sweeps run per tenant in short transactions under row locks.

## 4. Business Workflows

- **Sales:** POS context (branch → default warehouse) → cart → server-side validation (stock lock, discount limits, tax) → sale order + ledger + payment + accounting → receipt.
- **Chapa:** initialize (PENDING) → hosted checkout → webhook/return verify → settle once or fail/expire → reservation consumed or released.
- **Purchasing:** PO → approval → goods receipt (stock+) → invoice/AP → supplier payment/return.
- **Returns:** request → approval (maker-checker) → stock restoration + financial reversal.
- **Accounting:** operational transaction → `AccountingService.syncOperationalTransactions` → balanced journal → periods/reports.

## 5. Architecture Constraints & Known Debt

- `AccountingService` is large (≈1,700 lines) and should be decomposed by domain.
- `InventoryOptimizationService` contains N+1 queries over products.
- Some controllers still accept dynamic-key maps (`/purchases/{id}/receive-partial`) or return raw maps for reporting.
- `ChapaWebhookEvent` is deliberately not tenant-scoped (no business amounts are stored).
