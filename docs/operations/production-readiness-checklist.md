# StockFlow — Production Readiness Checklist

**Date:** 2026-12-16  
**Verdict:** **NOT PRODUCTION-READY** until every BLOCKER below is resolved with evidence.

---

## 1. Application Tier

| # | Item | Status | Evidence / Action |
|---|---|---|---|
| 1 | Backend compiles | PASS | `mvnw compile` (2026-12-16) |
| 2 | Backend test suite | See `docs/quality/test-report.md` | Executed 2026-12-16 |
| 3 | Frontend type-check | PASS | `npx tsc --noEmit` (0 errors) |
| 4 | Frontend lint | See test report | `npx eslint` (0 errors; warnings remain) |
| 5 | Frontend unit tests | See test report | `npx jest --ci` |
| 6 | Frontend production build | REQUIRED | `npm run build` before release |
| 7 | Flyway migrations validate against entities | REQUIRED | `FlywaySchemaAndHibernateValidationTest` (V1..V22) |
| 8 | No raw `Map` DTO endpoints | PASS (one documented dynamic-key map) | 2026-12-16 |
| 9 | All DTO request bodies `@Valid` | PASS | 2026-12-16 |

## 2. Data & Schema

| # | Item | Status | Action |
|---|---|---|---|
| 10 | `ddl-auto=validate` + Flyway owns schema | DONE in `application.properties` | Confirm production `flyway_schema_history` covers V1..V22 before deploying |
| 11 | Production database backed up before migration | REQUIRED | Take and verify a backup |
| 12 | Managed database on a non-expiring plan | **BLOCKER** | `render.yaml` still `plan: free` (expires after 30 days) — owner billing decision |
| 13 | Restore procedure tested | REQUIRED | No automated backup/restore exists yet |

## 3. Security

| # | Item | Status | Action |
|---|---|---|---|
| 14 | JWT secret strong and unique per environment | REQUIRED | Render `generateValue`/dashboard |
| 15 | No committed secrets | PASS | `.env` ignored; placeholder-only examples |
| 16 | CORS exact origins | CONFIGURED | `CORS_ALLOWED_ORIGINS=https://yemom-inventory-system.vercel.app` |
| 17 | Security headers (CSP, X-Frame-Options, X-Content-Type-Options) | OPEN | Not yet customized |
| 18 | Refresh-token rotation / logout revocation | OPEN | JWTs are 24 h; no revocation list |
| 19 | Dependency vulnerabilities | OPEN | `npm audit` reports critical/high findings |
| 20 | Tax receipt storage is durable | OPEN | Writes to container-local disk (`user.home/stockflow-uploads`) — lost on redeploy |
| 21 | Git history secret cleanup | OWNER ACTION | Historical `stockflowpassword` requires owner-approved force-push |

## 4. Payments

| # | Item | Status | Action |
|---|---|---|---|
| 22 | Chapa configured with real sandbox key | **BLOCKED** | No credentials available |
| 23 | Chapa sandbox end-to-end (init → pay → webhook → verify → settle) | **BLOCKED** | Requires #22 |
| 24 | Chapa webhook secret configured | REQUIRED | `CHAPA_WEBHOOK_SECRET` |
| 25 | Bank payment verification workflow tested with staff role | REQUIRED | Manual verification path |

## 5. Operations

| # | Item | Status | Action |
|---|---|---|---|
| 26 | Render backend reachable | **BLOCKER** | Health/CORS timed out at audit time |
| 27 | Vercel frontend reachable | PARTIAL | Serves 200; depends on backend |
| 28 | Monitoring/alerting | PARTIAL | Actuator + Prometheus exposed; no alerting dashboard verified |
| 9 | Backup/recovery plan | **OPEN** | Required before real business data |

## 6. Compliance

| # | Item | Status | Action |
|---|---|---|---|
| 29 | Ethiopian VAT/payroll rules reviewed by a qualified professional | **BLOCKED** | External CPA/legal sign-off; see `TAX_RULE_VALIDATION.md` |
| 30 | No unsupported statutory compliance claims | PASS | Documentation states the caveat |

---

## Definition of Done

A release is approved only when: rows 2, 5, 6, 7 have recorded PASS evidence for the exact commit; no BLOCKER remains; and the production smoke test (login, POS cash sale, Chapa sandbox sale, stock deduction, journal entry) passes against the deployed environment.
