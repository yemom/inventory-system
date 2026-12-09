# StockFlow — Database & Data Integrity Audit

- **Audited Commit SHA:** `f1a6cbc78f2ba07d2dd25064b70d7d1080e2b8f3`
- **Audit Date:** `2026-12-09`
- **Database Engine:** PostgreSQL (CI: `postgres:16-alpine`, `docker-compose.yml`: `postgres:15-alpine`, Test helper: `docker-compose.test.yml`)

---

## 1. Schema Evolution & Migration Governance

### 1.1 Findings

#### `DB-01` (HIGH) — Contradictory Schema Ownership Between `application.properties`, Flyway, and `PerformanceIndexInitializer`
- **Locations:**
  - `backend/src/main/resources/application.properties:61-68,273-276`
  - `backend/src/main/java/com/inventory/backend/config/PerformanceIndexInitializer.java:23-29`
  - `backend/src/main/resources/application-test.properties:19,58`
- **Evidence:**
  - `application.properties:61-68` explicitly documents *"Do NOT enable Flyway here: schema is owned by Hibernate (ddl-auto=update)..."*, yet lines `273-276` enable Flyway (`spring.flyway.enabled=true`, `baseline-on-migrate=true`, `baseline-version=1`) **simultaneously** with `spring.jpa.hibernate.ddl-auto=update`.
  - Furthermore, `PerformanceIndexInitializer` executes `db/performance-indexes.sql` (`56` indexes) on `ApplicationReadyEvent` (`ddl-auto=update` + startup runner), overlapping with `V2__performance_indexes.sql` (`60` indexes).
  - Conversely, `application-test.properties` sets `spring.flyway.enabled=false`, `spring.jpa.hibernate.ddl-auto=create-drop`, and `app.performance-indexes.enabled=false`.
- **Positive Mitigation Already in Repo:** `FlywaySchemaAndHibernateValidationTest.java` creates an isolated disposable database, migrates `V1..V20`, seeds POS data, runs `V21`, validates Flyway checksums, and boots Hibernate with `hibernate.hbm2ddl.auto=validate`, proving `V1..V21` currently align with JPA entities.
- **Residual Risk:** Running `ddl-auto=update` alongside `spring.flyway.enabled=true` in production allows undocumented Hibernate auto-DDL drift outside versioned Flyway migrations, and `baseline-on-migrate=true` with `baseline-version=1` on a non-empty unbaselined schema skips `V1` while still running `V2..V21`.

#### `DB-02` (MEDIUM) — Non-Atomic Business Number Generation in `CustomerService` & `SupplierService`
- **Locations:**
  - `backend/src/main/java/com/inventory/backend/service/CustomerService.java:33-34`
  - `backend/src/main/java/com/inventory/backend/service/SupplierService.java:32-33`
- **Observed Code:** `"CUST-" + date + "-" + String.format("%04d", repo.count() + 1)` and `"SUPP-" + ... + repo.count() + 1`.
- **Impact:** Unlike `SaleOrderService` / `PurchaseOrderService` (which insert first to obtain database identity `id` and format `SO-%06d` / `PO-%06d`), `repo.count() + 1` is non-atomic under concurrent requests and collides with existing numbers if records were deleted or across sequence gaps, triggering a `DataIntegrityViolationException` (`409`).
- **Silent Exception Swallowing Nearby (`CustomerService:37,57,60`, `SupplierService:54`):** Invalid `customerType` or `status` strings are silently ignored via `catch (Exception ignored) {}` instead of throwing a `400 BAD_REQUEST`.

---

## 2. Flyway Migration Inventory (`V1__initial_schema.sql` .. `V21__backfill_pos_default_warehouse.sql`)

| Migration | Purpose | Tables Created | `ALTER TABLE` | Indexes Created |
|---|---|---:|---:|---:|
| `V1__initial_schema.sql` | Core users, roles, permissions, categories, products, customers, suppliers, warehouses, orders, movements | 26 | 0 | 0 |
| `V2__performance_indexes.sql` | Search, FK, filter, and composite query indexes | 0 | 0 | 60 |
| `V3__integrity_and_check_constraints.sql` | Non-negative stock & financial CHECK constraints | 0 | 16 | 0 |
| `V4__tax_payroll_receipt_tables.sql` | Tax rules, payroll profiles/periods, receipts | 5 | 0 | 12 |
| `V5__accounting_ledger_tables.sql` | Chart of accounts, journal entries/lines, periods | 3 | 0 | 10 |
| `V6__user_permission_overrides.sql` | Per-user grant/deny permission overrides | 2 | 0 | 0 |
| `V7__chapa_sandbox_payments.sql` | `chapa_transactions`, `chapa_webhook_events` | 2 | 1 | 12 |
| `V8__chapa_retry_idempotency.sql` | Retry metadata & idempotency constraints | 0 | 1 | 2 |
| `V9__chapa_refunds.sql` | `chapa_refunds` table & constraints | 1 | 0 | 7 |
| `V10__sale_branch_name.sql` | `sale_orders.branch_name` snapshot column | 0 | 1 | 1 |
| `V11__tenant_organization_branch_foundation.sql` | `organizations`, `branches`, `tenant_id` across core tables | 2 | 15 | 1 |
| `V12__tenant_scoped_business_identifiers.sql` | Unique constraints scoped per `(tenant_id, identifier)` | 0 | 18 | 1 |
| `V13__enforce_branch_tenant_relationships.sql` | Branch/tenant composite FK & integrity constraints | 0 | 7 | 2 |
| `V14__pos_branch_warehouse_resolution.sql` | `branches.default_selling_warehouse_id` + branch selling flag | 0 | 9 | 3 |
| `V15__version_column_defaults.sql` | Optimistic `@Version` defaults on existing rows | 0 | 6 | 0 |
| `V16__phase1_foundation_audit_approvals.sql` | Approval workflows, policies, audit log enhancements | 3 | 19 | 7 |
| `V17__phase2_accounting_ar_ap_banking.sql` | Banking, AR/AP credit notes, financial tables | 6 | 6 | 5 |
| `V18__phase3_procurement_inventory.sql` | Landed costs, reorder/stock count tables | 11 | 2 | 1 |
| `V19__hr_crm_manufacturing.sql` | HR leave/attendance/contracts, CRM, BOM/production | 12 | 0 | 13 |
| `V20__repair_landed_cost_total.sql` | Landed cost total backfill/constraint repair | 0 | 2 | 0 |
| `V21__backfill_pos_default_warehouse.sql` | Safe deterministic single-warehouse default backfill | 0 | 0 | 0 |

---

## 3. Entity Isolation, Locking & Concurrency Review

- **Tenant Coverage (`64 / 70` Entities Scoped):** `64` of `70` `@Entity` classes extend `TenantScopedEntity` or declare `@TenantId`. The `6` exceptions are:
  - `Organization`, `Role`, `Permission` (intentionally platform-global metadata/tenant registry).
  - `ChapaTransaction`, `ChapaRefund`, `ChapaWebhookEvent` in package `com.inventory.backend.chapa` (not extending `TenantScopedEntity`, instead storing `tenantId` column and filtering explicitly in `ChapaTransactionRepository` / `ChapaRefundRepository` — requires discipline on every future query).
- **Stock Concurrency & Overselling Protection:**
  - `WarehouseStockRepository.findForUpdate` (`43-50`) acquires `LockModeType.PESSIMISTIC_WRITE` on `(product_id, warehouse_id)` inside `@Transactional` when `StockLedgerService` deducts/adjusts stock, preventing lost updates during concurrent checkouts.
  - `WarehouseStock` (`@Table uk_warehouse_stock_product_warehouse`) enforces one balance row per `(product_id, warehouse_id)`.
- **Optimistic Locking Coverage (`7 / 70` Entities):** `ApprovalRequest`, `Product`, `ProductionOrder`, `PurchaseOrder`, `SaleOrder`, `ChapaTransaction`, and `ChapaRefund` declare `@Version`. **Defect:** `GlobalExceptionHandler` lacks an `@ExceptionHandler(OptimisticLockingFailureException.class)` / `ObjectOptimisticLockingFailureException` mapping, causing optimistic lock races to return HTTP `500` instead of `409 Conflict`.
- **PostgreSQL-vs-Version Compatibility Note:** `docker-compose.yml` pins `postgres:15-alpine`, whereas `.github/workflows/ci.yml` and `docker-compose.test.yml` test against `postgres:16-alpine`. Both should be aligned on PostgreSQL 16.
