# StockFlow Database & Migration Engineering Report

**Date:** 2026-12-01  
**Database Engine:** PostgreSQL 16 (`stockflow-test-db` `PostgreSQL 16.14` locally)  
**Migration Framework:** Flyway (`V1` through `V15`) + JPA/Hibernate 6.6.53

---

## 1. Migration Inventory (`backend/src/main/resources/db/migration`)

All 15 Flyway migrations were tested end-to-end against a clean blank PostgreSQL database (`flyway_verify_db`):

| Rank | Version | Script | Summary | Verified |
| --- | --- | --- | --- | --- |
| 1 | `V1` | `V1__initial_schema.sql` | Core users, roles, permissions, categories, products, customers, suppliers, warehouses, orders, movements, payments | **LOCALLY VERIFIED** |
| 2 | `V2` | `V2__performance_indexes.sql` | Query optimization indexes | **LOCALLY VERIFIED** |
| 3 | `V3` | `V3__integrity_and_check_constraints.sql` | Domain integrity constraints (`products.quantity >= 0`, etc.) | **LOCALLY VERIFIED** |
| 4 | `V4` | `V4__tax_payroll_receipt_tables.sql` | Tax rules, tax receipts, payroll profiles/periods/items | **LOCALLY VERIFIED** |
| 5 | `V5` | `V5__accounting_ledger_tables.sql` | Chart of accounts, journal entries, journal lines | **LOCALLY VERIFIED** |
| 6 | `V6` | `V6__user_permission_overrides.sql` | Fine-grained per-user grant/revoke permission overrides | **LOCALLY VERIFIED** |
| 7 | `V7` | `V7__chapa_sandbox_payments.sql` | Chapa transaction persistence | **LOCALLY VERIFIED** |
| 8 | `V8` | `V8__chapa_retry_idempotency.sql` | Retry & idempotency tracking for Chapa | **LOCALLY VERIFIED** |
| 9 | `V9` | `V9__chapa_refunds.sql` | Chapa refund persistence | **LOCALLY VERIFIED** |
| 10 | `V10` | `V10__sale_branch_name.sql` | `sale_orders.branch_name` snapshot column | **LOCALLY VERIFIED** |
| 11 | `V11` | `V11__tenant_organization_branch_foundation.sql` | `organizations`, `branches`, tenant foundation columns | **LOCALLY VERIFIED** |
| 12 | `V12` | `V12__tenant_scoped_business_identifiers.sql` | Tenant-scoped unique business keys | **LOCALLY VERIFIED** |
| 13 | `V13` | `V13__enforce_branch_tenant_relationships.sql` | Foreign keys & tenant/branch structural integrity | **LOCALLY VERIFIED** |
| 14 | `V14` | `V14__pos_branch_warehouse_resolution.sql` | `branches.default_selling_warehouse_id` & warehouse selling flag | **LOCALLY VERIFIED** |
| 15 | `V15` | `V15__version_column_defaults.sql` | Idempotent `version` column creation/backfill (`0`) and `DEFAULT 0` on `products`, `purchase_orders`, `sale_orders` | **LOCALLY VERIFIED** |

---

## 2. Schema & Persistence Remediations

1. **Hibernate `@Version` Nullability (`V15__version_column_defaults.sql` & `InventoryIntegrityInitializer.java`):**
   - **Defect:** Legacy or Flyway-created rows without `version` defaulted to `NULL` when Hibernate added `@Version Integer version` via `ddl-auto=update`, causing `NullPointerException` (`IntegerJavaType.next`: `"current" is null`) during product/order updates.
   - **Initial `V15` Bug Found During Verification:** Our first verification pass showed `V15` checked `IF EXISTS (... column_name = 'version')`, which evaluated to false on a clean DB because Hibernate had not yet added `version` during Flyway execution.
   - **Final Fix:** Updated `V15` to check table existence, execute `ALTER TABLE ... ADD COLUMN IF NOT EXISTS version INTEGER DEFAULT 0`, backfill `UPDATE ... SET version = 0 WHERE version IS NULL`, and enforce `ALTER TABLE ... ALTER COLUMN version SET DEFAULT 0` for `products`, `purchase_orders`, and `sale_orders`. Added matching `SET DEFAULT 0` statements in `InventoryIntegrityInitializer`.
   - **Verification:** Re-tested cleanly on blank `flyway_verify_db` -> all 15 migrations succeeded (`4.3s`), `column_default = 0` confirmed on all 3 tables via `information_schema.columns`, and `BackendApplication` booted `HTTP 200` on `/actuator/health`.
2. **Product `quantity >= 0` Parity (`Product.java`):**
   - Added `@Check(constraints = "quantity >= 0")` to `Product` so Hibernate `create-drop` test schemas enforce the same non-negative quantity invariant as Flyway `V3`.
3. **Schema-Scoped Integrity Tests (`DatabaseSchemaIntegrityTest.java`):**
   - Scoped `information_schema` queries (`tables`, `table_constraints`, `columns`) to `current_schema()` so tests succeed inside isolated `sf_test_ctx_*` PostgreSQL schemas instead of assuming `'public'`.
4. **Role-Permission Duplicate Key Fix (`RolePermissionCatalog.java`, `Permission.java`):**
   - Eliminated duplicate `"RETURN_CREATE", "RETURN_READ", "RETURN_APPROVE"` entries from `ALL_PERMISSIONS` and added natural-key `equals`/`hashCode` on `Permission` so `role_permissions` primary keys never collide on startup.

---

## 3. Finding: `ddl-auto=validate` vs `ddl-auto=update` on `@Lob` Columns

- Testing `BackendApplication` with explicit `--spring.jpa.hibernate.ddl-auto=validate` surfaced:
  `Schema-validation: wrong column type encountered in column [candidate_metrics] in table [ai_model_versions]; found [text (Types#VARCHAR)], but expecting [oid (Types#CLOB)]`.
- Cause: `AiModelVersion` (`candidate_metrics`, `hyperparameters`) and `AiQueryLog` use `@Lob String`, which Hibernate 6 maps to `Types#CLOB` (`oid`) on PostgreSQL, whereas `V1__initial_schema.sql` defined those columns as `TEXT`.
- Current configuration (`application.properties` line 68) uses `spring.jpa.hibernate.ddl-auto=update`, which boots cleanly against `TEXT` columns. Switching to `ddl-auto=validate` in the future should annotate those `String` fields with `@JdbcTypeCode(SqlTypes.LONGVARCHAR)` alongside `@Column(columnDefinition = "TEXT")`.

---

## 4. Production Database Connectivity Status

- **Live Supabase / Render PostgreSQL:** **BLOCKED / NOT VERIFIED** in this environment because Render backend (`https://inventory-system-vxcz.onrender.com`) timed out (`curl (28)`) and direct production database verification is disallowed/unconfigured without Render environment credentials.
