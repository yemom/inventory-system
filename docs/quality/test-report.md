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
| Tests run | **723** |
| Failures | **0** |
| Errors | **0** |
| Skipped | **0** |
| Build | **BUILD SUCCESS** |
| Duration | 13:53 min |

Includes: `FlywaySchemaAndHibernateValidationTest` (`V1..V23` + `ddl-auto=validate`), POS end-to-end and negative suites, purchase approval/receiving workflow suites, stock ledger/approval suites, Chapa payment/refund/reservation/concurrency suites, payroll period idempotency, CRM status contract, tenant isolation, RBAC enforcement, and security/validation remediation.

### Targeted re-runs during remediation

| Class(es) | Result |
|---|---|
| `CrmStatusIntegrationTest` + `BusinessModulesIntegrationTest` | 12/12 pass |
| `ChapaIdempotencyAuthorizationIntegrationTest` + `ChapaRetryLifecycleIntegrationTest` | 15/15 pass |
| `ChapaPaymentIntegrationTest` | 22/22 pass |
| `ChapaRefundIntegrationTest` | 4/4 pass |
| `ChapaStockReservationIntegrationTest` | 11/11 pass |
| `PayrollPeriodIdempotencyIntegrationTest` | 2/2 pass |
| `PurchaseOrderApprovalAndReceivingIntegrationTest` + `PurchasingAndWarehouseIntegrationTest` + `ChapaStockReservationIntegrationTest` + `ChapaPaymentIntegrationTest` | **50/50 pass** (6 + 11 + 11 + 22), BUILD SUCCESS |
| `RolePermissionCatalogTest` (clean) | **52/52 pass**, including 4 new HR/MANUFACTURING role tests (assignability, permission scope, cashier read-only assistant) |
| `AiServiceIntegrationTest` + `UserManagementIntegrationTest` + `RolePermissionEnforcementIntegrationTest` | **55/55 pass** (34 + 2 + 19), BUILD SUCCESS |
| Frontend `chatbotWidget` + `sidebarPermissions` + `roleDashboard` + `i18n` | **38/38 pass** (4 suites) |

## 2. Frontend

| Check | Command | Result |
|---|---|---|
| Type check | `npx tsc --noEmit` | PASS (0 errors) |
| Production build | `npm run build` | PASS — 71 routes generated (Next.js 16.4.6, Turbopack) |
| Unit/component tests | `npx jest --ci --silent --forceExit` | **PASS — 35/35 suites, 313/313 tests** (65 s) |

The one initially failing suite, `posChapaReservation.test.tsx`, exposed a real infinite-render loop: the pending-Chapa restore effect called `setPendingChapa(readPendingChapa())` on every run with a fresh object and no one-time guard. The effect now restores once per mount (`useRef` guard).

## 3. Docker

| Check | Command | Result |
|---|---|---|
| Backend image (no cache) | `docker compose build --no-cache backend` | PASS — `stockflow-backend:local` built; Maven `BUILD SUCCESS` |
| Frontend image | `FRONTEND_PORT=3006 FRONTEND_PUBLIC_URL=http://localhost:3006 docker compose up -d --build frontend` | PASS — `stockflow-frontend:local` built (`next build`, 71 routes) |
| Stack start | `docker compose up -d db redis backend` + frontend on 3006 | PASS — db/redis/backend/frontend all Up (healthy) |
| Backend health | `GET http://localhost:8081/actuator/health` | `{"status":"UP"}` |
| Readiness | `GET /actuator/health/readiness` | `{"status":"UP"}` |
| Frontend HTTP | `GET http://localhost:3006/login` | 200 (20,745 bytes) |
| Startup logs | `docker compose logs backend` | `Started BackendApplication in 49.195 seconds`; Flyway applied on PostgreSQL 15.19; no ERROR/Exception |
| CRM smoke (HTTP) | login + `GET /api/v1/crm/leads` | 200, `success=true` |
| CRM validation | `PATCH /crm/leads/{id}/status` blank status | 400 |
| CRM security | `GET /crm/leads` without token | 401 |
| Purchase workflow smoke (HTTP, live) | create PO → receive → receive again → cancel → receive (full/partial) | PO `ORDERED` → `RECEIVED`; second receive **400**; cancelled full **400**; cancelled partial **400** |

The frontend runs on host port **3006** because `3005` is bound by another project on this machine (`yemombizgrow-frontend-1`, left untouched). The Compose file now takes `FRONTEND_PORT`/`FRONTEND_PUBLIC_URL` with the original 3005 defaults, so nothing changes when the port is free.

## 4. Open Items

- Jest can leave worker processes alive after all suites pass. An in-band `--detectOpenHandles` run reported no open handles, so `forceExit: true` is configured (documented in `jest.config.js`) to make `npm test` terminate deterministically; the warning line may still be printed. `sidebarPermissions.test.tsx` is the slowest suite (~55-165 s depending on machine load).
- Ethiopian statutory tax/payroll rules still require qualified professional verification.
