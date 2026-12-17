# StockFlow — Test Report

**Date:** 2026-12-17  
**Branch:** `fix/lighthouse-performance-optimization` (working tree)  
**Environment:** Windows 11, Java 17.0.21.1, Maven wrapper, Node (frontend), Docker 28.5.1, PostgreSQL 16.14 (backend tests) / 15.19 (Compose runtime).

---

## 1. Backend

**Command:** `powershell -File scripts/test-backend.ps1 clean verify`  
(provisions a disposable `postgres:16-alpine` container, runs Flyway + Hibernate validation, full JUnit suite)

| Metric | Result |
|---|---|
| Tests run | **714** |
| Failures | **0** |
| Errors | **0** |
| Skipped | **0** |
| Build | **BUILD SUCCESS** |
| Duration | 18:31 min |

Includes: `FlywaySchemaAndHibernateValidationTest` (`V1..V22` + `ddl-auto=validate`), POS end-to-end and negative suites, stock ledger/approval suites, Chapa payment/refund/reservation/concurrency suites, payroll period idempotency, CRM status contract, tenant isolation, RBAC enforcement, and security/validation remediation.

### Targeted re-runs during remediation

| Class(es) | Result |
|---|---|
| `CrmStatusIntegrationTest` + `BusinessModulesIntegrationTest` | 12/12 pass |
| `ChapaIdempotencyAuthorizationIntegrationTest` + `ChapaRetryLifecycleIntegrationTest` | 15/15 pass |
| `ChapaPaymentIntegrationTest` | 22/22 pass |
| `ChapaRefundIntegrationTest` | 4/4 pass |
| `ChapaStockReservationIntegrationTest` | 11/11 pass |
| `PayrollPeriodIdempotencyIntegrationTest` | 2/2 pass |

## 2. Frontend

| Check | Command | Result |
|---|---|---|
| Type check | `npx tsc --noEmit` | PASS (0 errors) |
| Production build | `npm run build` | PASS — 71 routes generated (Next.js 16.4.6, Turbopack) |
| Unit/component tests | `npx jest --ci --silent --forceExit` | See section 4 |

## 3. Docker

| Check | Command | Result |
|---|---|---|
| Backend image (no cache) | `docker compose build --no-cache backend` | PASS — `stockflow-backend:local` built; Maven `BUILD SUCCESS` |
| Stack start | `docker compose up -d db redis backend` | PASS — all three containers Up/healthy |
| Backend health | `GET http://localhost:8081/actuator/health` | `{"status":"UP"}` |
| Readiness | `GET /actuator/health/readiness` | `{"status":"UP"}` |
| Startup logs | `docker compose logs backend` | `Started BackendApplication in 49.195 seconds`; Flyway applied on PostgreSQL 15.19; no ERROR/Exception |
| CRM smoke (HTTP) | login + `GET /api/v1/crm/leads` | 200, `success=true` |
| CRM validation | `PATCH /crm/leads/{id}/status` blank status | 400 |
| CRM security | `GET /crm/leads` without token | 401 |

**Frontend container:** not started because host port `3005` is already bound by another project on this machine (`yemombizgrow-frontend-1`), which was left untouched. The frontend is verified by its production build and Jest suite instead.

## 4. Open Items

- Jest exits with a known "worker process failed to exit gracefully" teardown warning; `--forceExit` is required to terminate the run. `sidebarPermissions.test.tsx` is the slowest suite (~55-165 s depending on machine load).
- Ethiopian statutory tax/payroll rules still require qualified professional verification.
