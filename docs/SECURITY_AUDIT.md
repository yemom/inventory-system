# StockFlow Security & Isolation Audit Report

**Audit Date:** 2026-12-22
**Authentication Mechanism:** Stateless JWT (`JwtAuthenticationFilter`) + Spring Security `@PreAuthorize`
**Filter Chain Order:** `RateLimitFilter` → `JwtAuthenticationFilter` → `TenantFilter` → `BranchFilter`

---

## 1. Secret Management & Git History Assessment

- **Current tracked files:** No real production secrets found in tracked source code, `application.properties`, `docker-compose.yml`, or `.env-example`.
  - `application.properties` uses `${DATABASE_PASSWORD:}` and `${JWT_SECRET:}` with fail-fast `StartupConfigValidator`.
  - `docker-compose.yml` uses mandatory `${POSTGRES_PASSWORD:?...}` and `${REDIS_PASSWORD:?...}` syntax.
  - `.env-example` contains placeholders only (`CHANGE_ME_*`).
  - `docs/database-operations.md:77` previously contained `export PGPASSWORD=stockflowpassword` — **replaced** with `<CHANGE_ME_DATABASE_PASSWORD>`.
- **Historical Git exposure (`stockflowpassword`):**
  - Found in **17 historical commits** starting from `19dfacc` (`Initial commit`).
  - Values are **never reproduced** here.
  - **Required remediation (owner action):**
    1. Confirm any real database/environment using that credential has been rotated.
    2. With explicit owner approval, run `git-filter-repo --replace-text` on a fresh mirror clone.
    3. Force-push updated refs and instruct all collaborators to re-clone or hard-reset.
- **Tracked root artifacts removed:** `logfile` (PostgreSQL startup log, no credentials), `logfile.txt` (PostgreSQL startup log, no credentials), and `stockflow_backup.tar` (0-byte empty file) removed via `git rm` and excluded in `.gitignore`.
- **Note on untracked local files:** `.env` (gitignored), `backend.zip` (3.65 GB, gitignored), `hs_err_*.log` and `replay_*.log` (gitignored) remain local only.

---

## 2. Dependency & Automated Security Scanning

- **Configured:**
  - `.github/dependabot.yml` (weekly updates for Maven, npm, Docker, GitHub Actions).
  - `.github/workflows/security.yml` (Gitleaks secret scanning, `npm audit --omit=dev --audit-level=high`, Trivy container image scanning).
- **Local `npm audit --omit=dev` result (2026-12-22):**
  - **Critical:** 0
  - **High:** 0
  - **Moderate:** 1 — `semver` `7.0.0 - 7.8.5` (GHSA-rfgr-cjwv-66j6, ReDoS in range parsing under `node_modules/sharp/node_modules/semver`). Fix available via `npm audit fix` when upgrading `sharp`.
  - **Low / Info:** 0

---

## 3. Application Security Controls Verified

| Control Area | Status | Evidence |
| --- | --- | --- |
| JWT Validation (`JwtUtilTest`) | **VERIFIED** | 10/10 unit tests passed |
| Startup Secret Validation (`StartupConfigValidatorTest`) | **VERIFIED** | 8/8 unit tests passed |
| Role-Permission Catalog (`RolePermissionCatalogTest`) | **VERIFIED** | 52/52 unit tests passed |
| Role-Permission Enforcement (`RolePermissionEnforcementIntegrationTest`) | **VERIFIED** | 19/19 tests passed |
| CORS Policy (`SecurityConfigCorsTest`) | **VERIFIED** | 8/8 unit tests passed |
| Chapa Webhook Signature & Config | **VERIFIED** | `ChapaWebhookSignatureVerifierTest` (10/10), `ChapaConfigurationValidatorTest` (17/17) |
| Tax Rule Audit Attribution (`TaxService.saveRule`) | **FIXED** | Now logs authenticated `actor.getId()` and `actor.getUsername()` instead of `"system"` |
| File Upload Storage Abstraction | **IMPROVED** | `ObjectStorageService` + `LocalObjectStorageService` with tenant-scoped namespace & path-traversal check; extension + content-type allowlist preserved |
| Cross-Tenant & Branch Isolation | **IMPLEMENTED** | `TenantContext` / `BranchContext` enforced; `TenantIsolationIntegrationTest` requires live PostgreSQL `TEST_DATABASE_URL` |
| Sales Orders Cashier Scoping | **FIXED** | `@Transactional(readOnly = true)` + explicit `countQuery` in `SaleOrderService` / `SaleOrderRepository` |
| Notifications Permission Scoping | **IMPLEMENTED** | `NotificationService` filters every source by caller's authorities & branch |
| Client Session & Cache Cleanup | **IMPLEMENTED** | Logout & 401 clear TanStack `QueryClient` and auth state |

---

## 4. Residual Risks
1. `LocalObjectStorageService` is for single-node/dev use; configure an S3-compatible adapter for production multi-instance durability and signed download URLs.
2. Live Chapa webhook/payment tests and cross-tenant PostgreSQL integration tests require environment credentials / running Postgres container.
