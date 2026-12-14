# StockFlow — Comprehensive Engineering, Security & API Quality Audit

- **Repository:** `https://github.com/yemom/inventory-system`
- **Audited Baseline Commit SHA:** `f1a6cbc78f2ba07d2dd25064b70d7d1080e2b8f3`
- **Audit Date:** `2026-12-09`
- **Audit Branch Created for Remediation:** `audit/stockflow-engineering-security-api`

---

## 1. Executive Summary

StockFlow is a multi-tenant, branch-aware Spring Boot 3.5.16 (Java 17) + Next.js 16 (TypeScript/React Query) ERP platform backed by PostgreSQL, Flyway (`V1..V21`), and Redis.

Substantial engineering investments are already evident in the codebase:
- **Strong Transactional Inventory & POS Foundation:** Stock quantities flow through `StockLedgerService` backed by `WarehouseStockRepository.findForUpdate` (`PESSIMISTIC_WRITE`), backend-derived POS context (`POSContextService`), server-authoritative pricing/VAT/discount/credit-limit enforcement (`SaleOrderService`), sale idempotency keys, and `V1..V21` Flyway migrations validated against `ddl-auto=validate` (`FlywaySchemaAndHibernateValidationTest`).
- **Genuine Chapa & Accounting Integration:** Real Chapa hosted-checkout verification, HMAC webhook signature checking, bounded HTTP client timeouts, CSV formula-injection escaping (`ExportService`), and Maker-Checker approval enforcement (`ApprovalService`).
- **Real Test Depth:** `674` backend JUnit tests passing against PostgreSQL 16.14 + `293` frontend Jest tests + Chrome Playwright E2E suite.

However, deep code inspection uncovered **high-severity security, multi-tenancy, validation, schema-governance, and DevOps defects** that prevent the baseline commit (`f1a6cbc`) from being **PRODUCTION-READY** without targeted fixes and operational hardening.

---

## 2. Architecture & Maintainability Findings

| ID | Severity | Location | Finding |
|---|---|---|---|
| `ARCH-01` | **MEDIUM** | `AccountingService.java` (1,725 lines), `SaleOrderService.java` (918 lines), `TaxService.java` (556 lines), `pos/page.tsx` (1,070 lines) | God-service / oversized-component concentration combining CRUD, posting rules, period closing, and reporting in single classes (`AccountingService`, `pos/page.tsx`). |
| `ARCH-02` | **LOW-MEDIUM** | `SaleOrderService.java:414-434` (`resolveSellingWarehouse`) | Dead legacy helper superseded by `POSContextService.resolve()`. |
| `ARCH-03` | **LOW** | `CacheService.java` (120 lines) | Unused Redis cache bean; `0` production callers outside `CacheIntegrationTest`. |
| `ARCH-04` | **MEDIUM** | `ProductController`, `ExpenseController`, `AuditLogController`, `AiController`, `TaxController`, `ApprovalController` | Controllers directly return JPA entities (`TaxRule`, `Expense`, `AuditLog`, `AiQueryLog`, `ApprovalPolicy`) or accept `TaxRule` `@Entity` as `@RequestBody`. |
| `ARCH-05` | **MEDIUM** | `PurchaseOrderRepository`, `SaleOrderRepository`, `ReturnOrderRepository` | Paginated JPQL queries use `LEFT JOIN FETCH` on collections, triggering Hibernate `HHH90003004: firstResult/maxResults specified with collection fetch; applying in memory` (observed live during `CashierSaleVisibilityIntegrationTest` and `TenantIsolationIntegrationTest`). |
| `ARCH-06` | **HIGH** | `application.properties:61-68,273-276`, `PerformanceIndexInitializer.java` | Contradiction between comments ("Do NOT enable Flyway; Hibernate ddl-auto=update owns schema") and active config enabling Flyway (`enabled=true`, `baseline-on-migrate=true`) alongside `ddl-auto=update` and startup SQL index runner. |

---

## 3. Baseline Engineering Scorecard (Audited Commit `f1a6cbc`)

| Area | Score | Evidence |
|---|---:|---|
| Backend architecture | **6.5 / 10** | Clean layered structure and ledger isolation, offset by monolithic services (`AccountingService` 1,725 lines), dead `CacheService`, and `TaxRule` entity binding. |
| Frontend architecture | **6.5 / 10** | Strong `AuthProvider`, permission-gated sidebar, `POSContext` gating, React Query; offset by 1,070-line `pos/page.tsx`, 193 `any` occurrences, and 144 ESLint warnings. |
| Code maintainability | **6.5 / 10** | High inline architectural commentary ("why" docs), clean modular Chapa/AI packages; minor dead code (`useDeleteSale` unused import, `CacheService`, legacy helpers). |
| Authentication | **6.0 / 10** | BCrypt + HMAC-SHA256 JWT + `StartupConfigValidator` + proper `401` EntryPoint; penalized for `SEC-01` (deactivated/suspended/deleted users reuse live JWTs up to 24h) and `SEC-03` (spoofable login rate limit IP). |
| Authorization / RBAC | **8.0 / 10** | All 254 protected endpoints carry `@PreAuthorize`, maker-checker enforced, Cashier IDOR protection (`requireVisibleSale`); minor gap in per-user rate limit & raw `Map` role/permission payloads. |
| Multi-tenant isolation | **7.5 / 10** | 64/70 entities use Hibernate `@TenantId`, `TenantFilter` clears `ThreadLocal` in `finally`, `BranchFilter` validates branch ownership against DB; penalized for `REL-01` (`ChatbotRetentionService` ignores non-default tenants) and `Chapa*` manual scoping. |
| API design | **5.5 / 10** | Standardized `ApiResponse<T>` envelope and error sanitization, **but** `52` raw `Map<String, Object>` `@RequestBody` endpoints, `23` DTOs missing `@Valid`, raw JPA entities exposed, and no OpenAPI spec. |
| API implementation correctness | **7.0 / 10** | Transactional business rules verified end-to-end (`POSContext`, VAT, credit limits, idempotency); penalized for invalid `?sort=` & optimistic lock returning `500` (`SEC-08`) and silent enum catch blocks in Customer/Supplier services (`DB-02`). |
| Frontend/API integration | **7.0 / 10** | POS flow and core ERP pages align cleanly; penalized for `7` broken dead wrappers/hooks hitting `404`/`405` (`salesApi.update/delete`, `purchasesApi.update`, `expensesApi.get/update`, `auditLogsApi.get`, `warehousesApi.get`). |
| Database integrity | **7.5 / 10** | PostgreSQL CHECK constraints (`V3`), composite tenant constraints (`V12`–`V14`), `PESSIMISTIC_WRITE` on stock rows, and Flyway `ddl-auto=validate` test pass; penalized for `DB-01` (`ddl-auto=update` + Flyway contradiction) and `repo.count() + 1` numbering (`DB-02`). |
| Inventory consistency | **8.5 / 10** | Single ledger (`StockLedgerService`), `PESSIMISTIC_WRITE` row locks (`findForUpdate`), branch-verified POS/sales/returns, negative stock refusal tested concurrently. |
| Financial correctness | **7.5 / 10** | Balanced journal entries, period close checks, maker-checker reversals, payment-to-balance reconciliation; penalized for Ethiopian statutory tax/payroll rules requiring external CPA/legal verification before claiming statutory compliance. |
| Payment security | **8.0 / 10** | Real Chapa server-side verification, HMAC webhook verification, bounded HTTP timeouts, idempotent `tx_ref`, URL validation; penalized for raw `Map<String, Object>` on `PaymentController` endpoints (`SEC-05`). |
| AI/forecasting reliability | **8.0 / 10** | Honest statistical methods (Holt linear smoothing, MAD anomaly detection, EOQ/safety stock), explicitly rejects sparse/zero history rather than fabricating predictions; penalized for N+1 queries in `InventoryOptimizationService`. |
| Performance | **6.0 / 10** | Bounded export caps and connection pools configured, **but** Hibernate `HHH90003004` in-memory collection pagination warnings, 30+ `findAll()` in-memory aggregations, and uncapped `Pageable` max size (default 2000). |
| Automated testing | **8.0 / 10** | Real PostgreSQL 16 integration coverage (`674` passing), Jest (`293` passing), Flyway validation, and Chrome E2E; penalized for Jest force-exit open-handle leak, mocked `RateLimitIntegrationTest` hiding filter order bug, and missing disabled-JWT/upload security tests. |
| CI/CD | **8.0 / 10** | GitHub Actions (`ci.yml`) runs backend compile+test on Postgres 16, frontend type-check/lint/jest/build, Docker image builds, and Chrome E2E (`cd.yml` deploys over SSH); relies on SSH root key deployment and lacks dependency CVE gate. |
| Production configuration | **4.5 / 10** | Good `StartupConfigValidator` and CORS origin allowlist, **but** `render.yaml` specifies expiring `free` Postgres, misconfigured frontend `NEXT_PUBLIC_APP_URL` pointing to the backend URL, ephemeral local disk for tax receipt uploads, and `ddl-auto=update` conflict. |
| **Overall engineering quality** | **6.9 / 10** | Solid transactional ERP core undermined by operational/security hygiene gaps being remediated in branch `audit/stockflow-engineering-security-api`. |

---

## 4. Production Readiness Decision (At Baseline Commit `f1a6cbc`)

**Decision: `NOT PRODUCTION-READY` (Baseline) -> Conditionally deployable only after code remediations AND production hosting fixes**

### Blocking Issues Preventing Production Trust at Baseline:
1. **`SEC-01` (HIGH):** Disabled/suspended/deleted user accounts retain API access until JWT expiry (up to 24h).
2. **`SEC-03` (HIGH):** `RateLimitFilter` per-user limits are inactive due to filter ordering + principal type check, and login brute-force protection is bypassable via spoofed `X-Forwarded-For` headers.
3. **`REL-01` (HIGH):** `ChatbotRetentionService` only purges `"default"` tenant records, leaving provisioned organization chat data past retention expiry.
4. **`SEC-04` (HIGH):** `TaxService.saveReceipt()` accepts unrestricted file types (`.html`/`.svg`/`.exe`) on ephemeral container filesystem.
5. **`DB-01` / `DEVOPS-01` (HIGH):** `render.yaml` configures expiring 30-day free PostgreSQL + mispoints `NEXT_PUBLIC_APP_URL` to backend domain; `application.properties` mixes `ddl-auto=update` with Flyway.
6. **`SEC-05` / `SEC-08` (MEDIUM-HIGH):** Raw `Map` request bodies (`52` endpoints) and unhandled `?sort=` / `@Version` exceptions returning HTTP `500`.

### Verification Scope Matrix (Baseline)
- **Verified Locally:** Backend (`674/674` against PostgreSQL 16.14), Frontend (`type-check`, `lint`, `293/293` Jest, `next build` 71 routes), Flyway `V1..V21` vs Hibernate `validate`, Playwright Chrome E2E (running).
- **Verified in CI:** Workflow `.github/workflows/ci.yml` inspected; live CI run status not queried remotely.
- **Verified in Staging / Production:** **Not tested** (per audit constraint: never touch live production or run real payments).
- **Blocked by External Services:** Live Chapa disbursement/production payments & external OpenAI-compatible LLM inference (tested via local/mock/sandbox config).

*See individual domain reports in `docs/audit/` and post-fix results in `docs/audit/FINAL_VERIFICATION_REPORT.md`.*
