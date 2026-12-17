# StockFlow — Production Deployment & Operations

**Date:** 2026-12-16  
See also: [Deployment guide](../deployment.md), [Database operations](../database-operations.md), [Production readiness checklist](production-readiness-checklist.md).

---

## 1. Topology

| Component | Hosting | Configuration |
|---|---|---|
| Frontend (Next.js) | Vercel | `NEXT_PUBLIC_API_BASE_URL=https://inventory-system-vxcz.onrender.com/api/v1` |
| Backend API (Spring Boot) | Render Docker service | `render.yaml`, health check `/actuator/health/readiness` |
| Database | Managed PostgreSQL (Render/Supabase) | Flyway migrates on boot |
| Redis | Managed Redis | Rate limiting, optional cache |

Production URLs: frontend `https://yemom-inventory-system.vercel.app/`, backend `https://inventory-system-vxcz.onrender.com` (API base `/api/v1`).

## 2. Required Environment Variables

| Variable | Purpose |
|---|---|
| `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` | Database (or platform-injected components) |
| `JWT_SECRET` | ≥ 32-byte hex secret (`openssl rand -hex 32`); startup refuses weak/missing |
| `SUPER_ADMIN_PASSWORD` | ≥ 12 chars; no default |
| `CORS_ALLOWED_ORIGINS` | Exact frontend origin(s) |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | Rate limiting / cache |
| `CHAPA_ENABLED`, `CHAPA_MODE`, `CHAPA_SECRET_KEY`, `CHAPA_WEBHOOK_SECRET`, `CHAPA_CALLBACK_URL`, `CHAPA_RETURN_URL` | Payments when enabled |
| `NEXT_PUBLIC_API_BASE_URL`, `NEXT_PUBLIC_APP_URL` | Frontend build-time values |

Secrets live in the hosting dashboard or a secret manager; never in Git.

## 3. Deployment Procedure

1. Ensure the target commit passes the full backend suite, frontend tests, and production build.
2. Back up the production database and verify the backup restores to a scratch instance.
3. Confirm `flyway_schema_history` is at the previous version; deploy the backend.
4. Watch logs for Flyway migration completion and Hibernate schema validation errors.
5. Verify `/actuator/health/readiness` returns UP.
6. Deploy the frontend build (Vercel) with the correct `NEXT_PUBLIC_*` values.
7. Run the production smoke test (below).
8. If anything fails: redeploy the previous backend image; migrations are forward-only, so a failed migration requires a reviewed corrective migration, not a manual schema edit.

## 4. Production Smoke Test

| Step | Expected |
|---|---|
| Login as cashier | 200 + JWT |
| GET `/api/v1/sales/pos-context` | 200 with branch/warehouse |
| POS cash sale | 201; stock deducted; journal posted |
| Chapa sandbox sale | Checkout URL; after payment, verify settles once |
| Stock movement history | Shows the sale and Chapa movements |
| Unauthorized request (no token) | 401 |
| Cashier calling an admin endpoint | 403 |

## 5. Monitoring

- `/actuator/health`, `/actuator/health/readiness`, `/actuator/metrics`, `/actuator/prometheus`.
- Request correlation via `X-Request-ID` / `requestId` in logs and error envelopes.
- Alerting thresholds are an open item (see readiness checklist).

## 6. Backup & Recovery

- Requires automated managed PostgreSQL backups (daily) with a documented retention period.
- Restore drill: restore the latest backup to a scratch database, boot the backend against it with `ddl-auto=validate`, and run the smoke test.
- **Status: OPEN** — no automated backup/restore has been verified in this environment.

## 7. Rollback

- Application: redeploy the previous image/tag.
- Database: forward-only corrective migration. Never hand-edit a production schema.

## 8. Known Production Constraints

1. Render backend was unreachable at audit time (health/CORS timeouts).
2. `render.yaml` database is on the expiring free plan.
3. Tax receipt files are stored on container-local disk.
4. Chapa live credentials and sandbox verification are unavailable in this environment.
5. Ethiopian statutory tax/payroll rules require professional review.
