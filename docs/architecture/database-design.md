# StockFlow — Database Design (Architecture View)

**Date:** 2026-12-16  
**Engine:** PostgreSQL 15/16  
**Migration framework:** Flyway, forward-only, `V1`..`V22` (`backend/src/main/resources/db/migration`)

---

## 1. Schema Ownership

`application.properties` configures:

- `spring.flyway.enabled=true` (schema is migrated by Flyway before Hibernate starts).
- `spring.jpa.hibernate.ddl-auto=validate` (Hibernate only verifies entity mapping; it never issues DDL in production).

Test profiles use `create-drop` against disposable databases.

## 2. Migration Inventory

| Migration | Purpose |
|---|---|
| V1 | Core schema: users, roles, permissions, categories, products, customers, suppliers, warehouses, orders, movements |
| V2 | Performance indexes (search, FK, composite) |
| V3 | Integrity & CHECK constraints (non-negative stock/amounts, positive quantities, status enums) |
| V4 | Tax rules, payroll profiles/periods, tax receipts |
| V5 | Accounting: chart of accounts, journal entries/lines, periods |
| V6 | Per-user permission overrides |
| V7 | Chapa sandbox payments (`chapa_transactions`, `chapa_webhook_events`) |
| V8 | Chapa retry idempotency |
| V9 | Chapa refunds |
| V10 | Sale branch-name snapshot |
| V11 | Tenant/organization/branch foundation, `tenant_id` across core tables |
| V12 | Tenant-scoped business identifiers (unique per tenant) |
| V13 | Branch/tenant composite FK enforcement |
| V14 | POS branch/warehouse resolution (`default_selling_warehouse_id`) |
| V15 | Optimistic-lock `version` defaults/backfill |
| V16 | Approvals, policies, audit-log enhancements |
| V17 | Banking, AR/AP credit notes, financial tables |
| V18 | Procurement/inventory phase 3 (landed costs, cycle counts, reorder) |
| V19 | HR, CRM, manufacturing |
| V20 | Landed-cost total repair |
| V21 | POS default-warehouse backfill |
| V22 | Stock reservation lifecycle, Chapa reconciliation columns |

## 3. Tenant Model

Every tenant-owned table carries `tenant_id varchar(100) NOT NULL DEFAULT 'default'`. Hibernate `@TenantId` (66/70 entities) appends the discriminator automatically. `Organization`, `Role`, and `Permission` are platform-global; `ChapaWebhookEvent` is keyed by a globally unique event key and stores no business amounts.

## 4. Integrity Controls

- Primary keys on every table; FKs for all relationships.
- Unique constraints: SKU per tenant, order numbers per tenant, `chapa_transactions.tx_ref`, `chapa_transactions.payment_id`, `chapa_refunds.idempotency_key` scope, `stock_reservations` active-per-line partial unique index.
- CHECK constraints: `quantity >= 0` on stock tables, positive order-line quantities, non-negative monetary amounts, valid payment direction/status, stock-movement status, reservation status/positive quantity.
- Optimistic locking (`@Version`) on `Product`, `SaleOrder`, `PurchaseOrder`, `ProductionOrder`, `ApprovalRequest`, `ChapaTransaction`, `ChapaRefund`, `StockReservation`.
- Pessimistic write locks for stock mutation (`WarehouseStockRepository.findForUpdate`).

## 5. Concurrency Model

Stock-changing operations lock in a deterministic order (`SaleOrder → ChapaTransaction → StockReservation → Product → WarehouseStock`) to prevent deadlocks. Sale and checkout settlement re-lock and re-check state before writing, so concurrent checkout/webhook processing settles each payment exactly once.

## 6. Operational Guidance

See [Database operations](../database-operations.md) for backup/restore, and the [production readiness checklist](../operations/production-readiness-checklist.md) for pre-release database gates.
