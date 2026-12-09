# StockFlow — Test Quality & Coverage Audit

- **Audited Commit SHA:** `f1a6cbc78f2ba07d2dd25064b70d7d1080e2b8f3`
- **Audit Date:** `2026-12-09`
- **Baseline Test Execution Results:**
  - **Backend (`./scripts/test-backend.ps1` against PostgreSQL 16.14):** `674` tests run, `0` failures, `0` errors, `0` skipped (`08:15 min`).
  - **Frontend (`npm test -- --ci` via Jest + RTL):** `32` test suites passed (`293` tests passed, `0` failed, `0` skipped, `72.852 s`).
  - **Frontend Static Checks:** `npm run type-check` (`0` errors), `npm run lint` (`0` errors, `144` warnings), `npm run build` (`71` routes built cleanly).
  - **Playwright Chrome E2E (`./scripts/test-e2e.ps1`):** Executed in real Chromium against isolated PostgreSQL + Spring Boot + built Next.js server (`2` `.spec.ts` files: `erp-workflows.spec.ts`, `hr-crm-manufacturing.spec.ts`).

---

## 1. Suite Inventory & Authenticity Assessment

| Layer | Files / Cases | Strengths Verified | Gaps / Weaknesses Identified |
|---|---:|---|---|
| **Backend Integration Tests (PostgreSQL 16)** | ~64 test classes under `integration/`, `chapa/`, `security/`, `service/`, `tenant/`, `system/` | Real Spring Boot + real PostgreSQL 16.14 + real `MockMvc` / `TestRestTemplate` HTTP requests; `FlywaySchemaAndHibernateValidationTest` validates `V1..V21` + `ddl-auto=validate`; `ChapaConcurrencyIntegrationTest`, `TenantIsolationIntegrationTest`, `RolePermissionEnforcementIntegrationTest`, `PosContextIntegrationTest`, `PosEndToEndWorkflowIntegrationTest`, `PosNegativeIntegrationTest`, and `SystemLifecycleE2ETest` test real DB transactions, row locks, and RBAC 403 denials. | Several test files commit outside `@Transactional` or share database state cleaned via `BaseIntegrationTest` `TRUNCATE TABLE ... CASCADE` before each test (sensitive to new tables added without updating the `TRUNCATE` list). No test verifies disabled/suspended/deleted user JWT revocation (`SEC-01`), multi-tenant `ChatbotRetentionService` (`REL-01`), invalid `?sort=` -> `400` (`SEC-08`), or malicious receipt extension upload rejection (`SEC-04`). |
| **Backend Unit & Mocked Tests** | `16` test files declare `@Mock` / `mock()` (`AuthControllerTest`, `UserServiceTest`, `CustomerServiceTest`, `SupplierServiceTest`, `RateLimitIntegrationTest`, `CacheIntegrationTest`, `TimeSeriesTest`, etc.) | `RateLimitIntegrationTest` and `CacheIntegrationTest` accurately test Lua return paths and cache serialization contracts; `TimeSeriesTest` exhaustively tests forecasting math. | `RateLimitIntegrationTest` mocks `StringRedisTemplate` (no real Redis container execution in CI/local suite) and never tests `RateLimitFilter` filter-chain ordering or `CustomUserDetails` principal extraction — which allowed `SEC-03` (dead per-user rate limit & spoofable `X-Forwarded-For`) to slip through completely undetected! |
| **Frontend Jest / RTL Tests** | `32` files, `293` tests | Zero skipped tests (`0` `it.skip`/`describe.skip`); covers POS Chapa/warehouse/cashier branch contracts, error states, `apiClient`, permissions sidebar, and report screens. | **Slow & open-handle warning:** `sidebarPermissions.test.tsx` takes `60.841s` (~83% of total Jest runtime), and Jest exits with `"A worker process has failed to exit gracefully and has been force exited"` due to uncleaned timers/handles. Also `salesCashierBranch.test.tsx:21` mocks dead `useDeleteSale` export from `useSales.ts`. |
| **Playwright Chrome E2E** | `2` `.spec.ts` files (`erp-workflows.spec.ts`, `hr-crm-manufacturing.spec.ts`) | Real Chromium browser driving actual API login, product creation, POS sale, order receipt navigation, supplier/purchase/payment ledger, and HR/CRM/manufacturing screens against PostgreSQL, asserting zero HTTP `>= 500` responses. | Covers Super Admin end-to-end flows extensively; lacks dedicated browser E2E coverage for Cashier restricted navigation + disabled/deactivated user lockout + concurrent POS oversell + multi-page tax/accounting close workflows in Playwright. |

---

## 2. Specific Test Smells & Missing Regression Guards

1. **False Confidence from Mocked `RateLimitIntegrationTest`:** Named `*IntegrationTest` despite being a pure `@Mock` Mockito test of `RateLimiterService`; never wired `RateLimitFilter` through `SecurityFilterChain`, leaving `RateLimitFilter` broken for authenticated per-user keys (`SEC-03`).
2. **Test Database Cleanup Fragility (`BaseIntegrationTest.java:68-71`):** Hardcodes `TRUNCATE TABLE chapa_refunds, ... stock_movements CASCADE`. Newer Phase 2/3 tables (`journal_entries`, `employees`, `production_orders`, `bank_transactions`, etc.) added in `V17`–`V19` must rely on `@Transactional` rollback or be kept isolated manually when concurrency tests commit directly.
3. **Critical Missing Security Regression Tests:**
   - Using an active JWT after the user is deactivated (`status=INACTIVE`), suspended (`status=SUSPENDED`), or soft-deleted (`isDeleted=true`).
   - Running `ChatbotRetentionService.purgeExpired()` with expired records in a **non-default** organization tenant (`tenant_id != 'default'`).
   - Uploading dangerous file extensions (`.html`, `.svg`, `.exe`) to `POST /api/v1/tax/receipts`.
   - Invalid `?sort=nonExistentProperty` query parameters producing HTTP `400` rather than `500`.
   - Invalid `PaymentController` payloads (`/api/v1/payments/sales/{id}`, `/purchases/{id}`, `/refunds`) rejected via standard Bean Validation (`400 VALIDATION_ERROR`).
