# StockFlow — Completion Progress Tracker

**Current Branch:** `fix/lighthouse-performance-optimization`  
**Default Branch:** `main`  
**Last Updated:** 2026-12-17  
**Working Tree:** not committed

---

## Completed

| Phase | Description | Status |
|-------|-------------|--------|
| Phase 1 | Complete repository audit (`docs/audit/stockflow-completion-audit.md`) | COMPLETE |
| Phase 2 | Requirements traceability matrix (`docs/quality/requirements-traceability-matrix.md`) | COMPLETE |
| Phase 3 | Typed DTOs: every DTO `@RequestBody` is `@Valid`; only one dynamic-key map endpoint remains (validated) | COMPLETE |
| Phase 4 | Tenant isolation verification (`docs/security/tenant-isolation-verification.md`) | COMPLETE |
| Phase 7 | Chapa payment hardening + implementation doc (`docs/implementation/chapa-payment-implementation.md`) | COMPLETE (sandbox live test BLOCKED: no credentials) |
| Phase 9 | Financial integrity verification (`docs/finance/financial-integrity-verification.md`) | COMPLETE |
| Phase 15 | Security fixes in working tree (JWT revocation, rate-limit order, upload allowlist, exception mapping) | COMPLETE |
| Phase 16 | `ddl-auto=validate` + Flyway ownership; V22 committed to migration chain; max page size capped | COMPLETE |
| Phase 17 | Backend suite 714/714 green; CRM status contract tests added | COMPLETE |
| Phase 19 | Backend Docker image built no-cache; db/redis/backend healthy; health+readiness UP; CRM smoke 200/400/401 | COMPLETE (frontend container blocked by host port 3005) |
| Phase 20 | SRS/SDS/architecture/API/database/domain/operations docs reconciled | COMPLETE |

## Verification Evidence

| Check | Result |
|---|---|
| Backend `clean verify` | **714 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS** (PostgreSQL 16.14, 18:31 min) |
| CRM targeted suite | 12/12 pass |
| Chapa concurrency suites | 15/15 pass |
| Frontend type check | PASS (0 errors) |
| Frontend production build | PASS (71 routes) |
| Frontend Jest | **35/35 suites, 313/313 tests pass** |
| Docker backend image | `stockflow-backend:local` built (no cache) |
| Backend health/readiness | UP / UP |

## Key Remediation Decisions

1. **Webhook self-duplicate bug fixed:** the event row was persisted before the duplicate check; the check now runs first and the save is guarded by the unique `event_key`.
2. **In-flight idempotency race fixed:** a concurrent request that finds a `PENDING` Chapa row without its checkout URL now retries outside the sale lock (sentinel result, bounded backoff) instead of reporting a false "ambiguous provider outcome".
3. **Chapa entities keep explicit tenant checks** (an `@TenantId` prototype was reverted after it changed established 403/409 semantics and broke payment concurrency tests). Documented in the tenant-isolation verification.
4. **Payroll year validation relaxed** to any positive year (the service accepts arbitrary years; tests isolate periods with future years).
5. **N+1 removed in `InventoryOptimizationService`:** one grouped sales query and one grouped stock query per request instead of per product, with identical formulas.
6. **Tax rule save no longer binds a JPA entity:** typed `TaxRuleRequest`, and `verificationStatus` can only change through the accountant verification endpoint.
7. **POS pending-Chapa restore fixed:** the restore effect looped because it set a freshly parsed object on every run; it now runs once per mount, fixing `posChapaReservation.test.tsx` and the "Maximum update depth exceeded" warning.

## Remaining / Blocked

1. Live Chapa sandbox verification — **BLOCKED** (no sandbox credentials).
2. Render production verification — **BLOCKED** (backend unreachable at audit time; no dashboard access).
3. Ethiopian tax/payroll professional sign-off — external dependency.
4. Lighthouse report not yet produced for the current build.
5. `npm audit` dependency findings and security headers remain open.
6. Git push to origin unavailable (no credentials in this environment).

## Local Runtime

The complete stack runs locally: backend `http://localhost:8081` (health UP), frontend `http://localhost:3006` (HTTP 200; 3005 is used by another project, so `FRONTEND_PORT=3006`), PostgreSQL `5434`, Redis `6380`.
