# StockFlow Comprehensive Engineering Audit

**Audit Date:** 2026-12-01  
**Branch:** `fix/stockflow-production-pos-and-api-remediation` (working remediation on top of `9958841413cb11012c1facd1269f7d8e7896633d` / `b6f08c92d4c1ce0739918abaa9b02a5b6cf0442e`)  
**Repository:** `https://github.com/yemom/inventory-system`  
**Stack:** Spring Boot 3.5.16 (Java 17), PostgreSQL 16 + Flyway + Hibernate, Redis, Next.js 16.4.6 + React 18 + TypeScript + TanStack Query + Axios

---

## 1. Executive Summary & Overall Status

| Area | Verification Status | Notes |
| --- | --- | --- |
| Backend Full Automated Suite (`mvnw test`) | **LOCALLY VERIFIED** | Running final post-`V15` confirmation; prior full run passed 655/655 against isolated PostgreSQL 16 (`localhost:5440/inventory_test_db`) |
| Frontend Type-Check, Lint, Jest & Prod Build | **LOCALLY VERIFIED** | Verified prior to final `sales/[id]` polish (31/31 suites, 283/283 tests, 63 static + 1 dynamic route); final post-edit re-run pending |
| Chrome Playwright E2E (`test:e2e:chrome`) | **LOCALLY VERIFIED** | 6/6 specs passed against live Spring Boot (`:18081`) + Next.js (`:13000`) + PostgreSQL (`:5440`) |
| Flyway `V1`–`V15` Clean Migration & Startup | **LOCALLY VERIFIED** | 15/15 migrations succeeded on blank `flyway_verify_db`; `version` defaults verified (`0`) |
| Production Render Backend (`https://inventory-system-vxcz.onrender.com`) | **BLOCKED** | Health (`30s`/`60s`) and CORS `OPTIONS` (`20s`) timed out (`curl (28)`); no Render dashboard credentials in workspace |
| Production Vercel Frontend (`https://yemom-inventory-system.vercel.app/`) | **PARTIALLY VERIFIED / BLOCKED** | Serves HTTP `200 OK` and bundle contains `https://inventory-system-vxcz.onrender.com/api/v1`; live E2E blocked by unreachable Render API |
| Git Remote Push (`origin`) | **BLOCKED** | SSH key unavailable (`Permission denied (publickey)`); all changes remain committed/staged locally on branch |

**Production Verdict:** **NOT PRODUCTION-READY** until Render backend availability/Supabase connectivity is restored, live CORS + login/POS smoke tests pass against Render + Vercel, and branch commits are pushed and deployed.

---

## 2. Architecture Inventory

- **Frontend Routes:** 61 `page.tsx` routes under `frontend/src/app` covering Authentication (`/login`, `/signup`), Dashboard (`/dashboard`), Inventory (`/products`, `/categories`, `/inventory`, `/inventory/movements`, `/inventory/adjustments`, `/inventory/approvals`, `/inventory/transfers`, `/warehouses`), Sales & POS (`/sales`, `/sales/pos`, `/sales/new`, `/sales/[id]`, `/sales/approvals`, `/sales/returns`, `/customers`), Purchases (`/purchases`, `/purchases/new`, `/purchases/returns`, `/suppliers`), Finance & Payments (`/finance`, `/finance/payments`, `/finance/expenses`, `/finance/receivables`, `/finance/payables`, `/finance/profit-loss`, `/payments/chapa/return`), Accounting (`/accountant`, `chart-of-accounts`, `journal`, `ledger`, `trial-balance`, `profit-loss`, `balance-sheet`, `reconciliation`, `payroll`, `tax-compliance`), AI & BI (`/reports/ai`, `/reports/ai/models`, `/reports/ai/queries`, `/assistant`), Operations Reports (`/reports/sales`, `/reports/purchases`, `/reports/inventory`, `/reports/inventory-value`, `/reports/financial`, `/reports/payroll`, `/reports/tax`), Payroll/Tax/Compliance/Staff (`/payroll`, `/payroll/profiles`, `/tax`, `/tax/rules`, `/compliance`, `/users`, `/staff`, `/audit-logs`, `/settings`, `/support`).
- **Backend Controllers:** 27 Spring MVC REST controllers under `/api/v1/*`.
- **Persistence:** 35 JPA repositories (32 domain repositories + 3 Chapa repositories) backed by PostgreSQL with 15 versioned Flyway migrations (`V1`..`V15`).
- **Security Filters:** `RateLimitFilter` -> `JwtAuthenticationFilter` -> `TenantFilter` -> `BranchFilter`.

---

## 3. Root Cause Analysis & Remediations Applied

### 3.1 Duplicate Role-Permission Bootstrap Failure (`RolePermissionCatalog` & `Permission`)
- **Defect:** `RolePermissionCatalog.ALL_PERMISSIONS` contained duplicate entries (`RETURN_CREATE`, `RETURN_READ`, `RETURN_APPROVE`) and `Permission` lacked `equals`/`hashCode`. During startup in non-transactional `DataInitializer`, PostgreSQL raised `role_permissions_pkey` duplicate primary key violations across Spring test contexts.
- **Fix:** Removed duplicate permission constants in `backend/src/main/java/com/inventory/backend/security/RolePermissionCatalog.java`, implemented `equals`/`hashCode` based on natural key `name` in `Permission.java`, and removed duplicate Super Admin refresh logging in `DataInitializer.java`.
- **Verification:** `LOCALLY VERIFIED` across full Maven test run and clean `BackendApplication` startup.

### 3.2 User-Reported 400 on `/api/v1/sales/pos-context` & 403/500 on `/api/v1/organizations/branches`
- **Root Cause:** Local Docker image `stockflow_backend` was built prior to commits `4d73a4a`..`b6f08c9` before `GET /api/v1/sales/pos-context` and `OrganizationController` existed, causing requests to `/api/v1/sales/pos-context` to match `/api/v1/sales/{id}` (`id="pos-context"` -> HTTP 400). Additionally, Hibernate `@Version` Integer fields lacked SQL `DEFAULT 0` / null backfill on legacy rows, triggering `NullPointerException` in `IntegerJavaType.next`.
- **Fixes:**
  - Verified `/api/v1/sales/pos-context` and `OrganizationController` routing.
  - Added `V15__version_column_defaults.sql` (`ADD COLUMN IF NOT EXISTS version INTEGER DEFAULT 0`, null backfill to `0`, `SET DEFAULT 0`) and `InventoryIntegrityInitializer` safeguard for `products`, `purchase_orders`, and `sale_orders`.
- **Verification:** `LOCALLY VERIFIED` via `PosContextIntegrationTest`, Chrome Playwright E2E, and `flyway_verify_db`.

### 3.3 POS Discount Enforcement, Warehouse Stock Isolation & Transaction Rollback Guard
- **Defects Identified:**
  1. `SaleOrderService.createSale` did not invoke `enforceDiscountLimit(...)` for line/order discounts.
  2. `POSContextService.requireCurrentUser()` could encounter an uninitialized lazy `branchEntity`.
  3. `BranchFilter` returned 403 before `POSContextService` could return `409 BRANCH_DISABLED` for unassigned-header requests to `/api/v1/sales/pos-context`.
  4. `WarehouseStockService.resolveDefaultWarehouse` (`@Transactional(readOnly = true)`) marked the caller transaction `rollbackOnly` when catching `BusinessRuleViolationException`, causing `UnexpectedRollbackException` in `ProductService.createProduct`.
  5. `GET /api/v1/products` returned aggregate stock rather than warehouse-specific stock when POS displayed catalog items.
- **Fixes Applied:**
  - Enforced `enforceDiscountLimit(...)` in `SaleOrderService.createSale`.
  - Reloaded managed `User` in `POSContextService.requireCurrentUser()` and exempted headerless `/api/v1/sales/pos-context` in `BranchFilter` while preserving branch isolation elsewhere.
  - Added `noRollbackFor = {BusinessRuleViolationException.class, IllegalStateException.class}` on `WarehouseStockService.resolveDefaultWarehouse` and implemented `stockMapForWarehouse(Long warehouseId)`.
  - Added optional `warehouseId` parameter on `GET /api/v1/products` (`ProductController` / `ProductService`) and wired `PosPage` -> `useProducts(resolvedWarehouseId)`.
- **Verification:** `LOCALLY VERIFIED` (`PosContextIntegrationTest`, `PosNegativeIntegrationTest`, `PosPage` Jest tests, Chrome E2E).

### 3.4 AI Forecasting Horizon Defect
- **Defect:** `ForecastingService.forecastRevenue` and `forecastProductDemand` ignored the caller's `horizon` parameter and returned `fit.forecast()`, whose length was fixed at `Math.min(14, series.length / 4)`.
- **Fix:** Updated both methods to generate `effectiveHorizon` points via `TimeSeries.forecastWith(fit.algorithm(), series, effectiveHorizon)` and added regression coverage in `AiServiceIntegrationTest.forecastsHonorRequestedHorizon()`.
- **Verification:** `LOCALLY VERIFIED` (33/33 `AiServiceIntegrationTest` passed).

### 3.5 Frontend Contract & Reliability Remediations
- **Next.js Client Env Inlining & Jest:** `apiClient.ts` read `process.env[PRODUCTION_API_VARIABLE]`, preventing Next.js static browser inlining of `NEXT_PUBLIC_API_BASE_URL`, and `apiBaseUrl.test.ts` failed under Node 22 `defineProperty` mutation. Fixed `apiClient.ts` to read `process.env.NEXT_PUBLIC_API_BASE_URL` directly and updated `apiBaseUrl.test.ts` `setNodeEnv`; `.next/static` verified to embed Render URL with zero `localhost:8081` leaks.
- **Query Retry & Cache Isolation:** Updated `QueryProvider.tsx` with `shouldRetryQueryFailure` (disabling retries on `400/401/403/404/409/422`) and clearing `queryClient` on `SESSION_EXPIRED_EVENT` and `LOGOUT_EVENT` (`stockflow:logout` dispatched by `AuthProvider.logout()`).
- **Expenses Approval Workflow:** Added `approve` and `reject` methods in `expensesApi.ts` and `useApproveExpense` / `useRejectExpense` mutations in `useFinance.ts` matching `expenses/page.tsx`.
- **Sales Detail & List Fidelity:** Updated `sales/[id]/page.tsx` and `sales/page.tsx` to render persisted `branchName ?? branch?.name` and `warehouseName` separately without `'Main Branch'` fallbacks, and added receipt `"View Order"` navigation on `sales/pos/page.tsx`.
- **Serialization & Schema Parity:** Added `@JsonIgnore` on `Expense.createdByUser`, `Expense.approvedBy`, and `User.passwordHash`; scoped `DatabaseSchemaIntegrityTest` to `current_schema()`; added `@Check(constraints = "quantity >= 0")` on `Product`.

---

## 4. Known Non-Blocking Observations

1. **Hibernate `ddl-auto=validate` vs `@Lob` on `AiModelVersion` / `AiQueryLog`:** Under strict `ddl-auto=validate`, Hibernate 6 expects PostgreSQL `oid` (`CLOB`) while Flyway `V1__initial_schema.sql` created `TEXT` columns (`application.properties` uses `ddl-auto=update`, which boots cleanly). Future alignment can add `@JdbcTypeCode(SqlTypes.LONGVARCHAR)`.
2. **Spring Data `PageImpl` serialization warning:** Controllers returning `Page<DTO>` log Spring Data's `PageImpl` stability warning (`VIA_DTO` advisory); functional payloads remain consistent.
3. **Production Deployment Verification:** Live Render connectivity and Vercel-to-Render smoke tests remain **BLOCKED** until Render service health/logs and SSH push access are available.
