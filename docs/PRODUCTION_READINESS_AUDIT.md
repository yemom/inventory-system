# StockFlow ERP — Production Readiness Audit

**Audit Date:** 2026-12-22
**Repository:** `https://github.com/yemom/inventory-system`
**Architecture Preserved:** Next.js 16 / React 18 / TypeScript frontend · Java 17 / Spring Boot backend · PostgreSQL + Flyway · Redis · Docker Compose

---

## 1. Initial Problems & Findings Matrix

| # | Area | Root Cause | Affected Files | Modification Implemented | Verification | Result |
|---|------|-----------|----------------|--------------------------|--------------|--------|
| 1 | Tracked local logs & empty backup | `logfile`, `logfile.txt`, and 0-byte `stockflow_backup.tar` committed at root; `.gitignore` missing archive/key/upload rules | `logfile`, `logfile.txt`, `stockflow_backup.tar`, `.gitignore` | Removed from Git tracking via `git rm`; hardened `.gitignore` (`*.tar`, `*.dump`, `*.sql.gz`, `*.bak`, `*.pem`, `*.key`, `uploads/`, `storage/`) | `git ls-files` check | **FIXED** |
| 2 | Historical password string in docs & Git history | `docs/database-operations.md:77` contained literal `stockflowpassword`; 17 historical commits contain that string (since `19dfacc`) | `docs/database-operations.md`, Git history | Replaced with `<CHANGE_ME_DATABASE_PASSWORD>`; documented owner-approved `git-filter-repo` remediation plan in `docs/SECURITY_AUDIT.md` | `git grep` + history scan | **DOC FIXED / HISTORY OWNER ACTION** |
| 3 | Missing automated security scanning | No `.github/dependabot.yml` or security workflow | `.github/dependabot.yml`, `.github/workflows/security.yml` | Added Dependabot (Maven, npm, Docker, GitHub Actions) and CI workflow (Gitleaks secret scan, `npm audit --omit=dev --audit-level=high`, Trivy image scan) | YAML created; runs on GitHub push/PR/weekly | **CONFIGURED** |
| 4 | Tax rule save audit attributed to `"system"` | `TaxService.saveRule()` passed `null, "system"` instead of authenticated user | `backend/src/main/java/com/inventory/backend/service/TaxService.java` | Updated to log authenticated `actor.getId()` and `actor.getUsername()` | `.\mvnw.cmd compile` + `TaxCalculationUnitTest` | **FIXED** |
| 5 | Ephemeral local file storage for tax receipts | `TaxService.saveReceipt()` wrote directly to `~/stockflow-uploads/receipts` | `TaxService.java`, `storage/ObjectStorageService.java`, `storage/LocalObjectStorageService.java` | Introduced `ObjectStorageService` interface + `LocalObjectStorageService` adapter with tenant-scoped namespaces; ready for S3/MinIO adapter swap | `.\mvnw.cmd compile` + unit tests | **ABSTRACTED (S3 adapter pending creds)** |
| 6 | Sales Orders HTTP 500 on Cashier `/sales` | 8-arg `SaleOrderService.listSales()` lacked `@Transactional(readOnly = true)`; paginated fetch-join queries lacked explicit `countQuery` | `SaleOrderService.java`, `SaleOrderRepository.java` | Added `@Transactional(readOnly = true)`, explicit `countQuery` without fetch joins, and missing `warehouse`/`branch` fetch joins (commit `dfab074`) | Backend compile + CI backend test job | **FIXED** |
| 7 | i18n test/E2E mismatches & HTML entities | 20 literal HTML entities (`&amp;`, `&apos;`, etc.) and mismatched interpolation placeholders in `en.ts`/`am-ET.ts` | `en.ts`, `am-ET.ts`, `SalesOrderTable.tsx`, `check-i18n.js` | Decoded entities, restored exact strings/placeholders/plurals (commits `74814c8`, `acef988`) | `i18n:check`, Jest, `type-check` | **FIXED** |
| 8 | Dashboard performance (Lighthouse) | Heavy dashboard tabs/charts & 157 KB `am-ET.ts` eagerly bundled | `dashboard/page.tsx`, `i18n/*`, `layout.tsx`, `NotificationsMenu.tsx` | Dynamic imports for tabs/charts, lazy-loaded `am-ET.ts`, API `<link rel="preconnect">`, deferred notification poll (commit `7818748`) | `type-check`, `i18n:check`, `i18n.test.tsx` | **OPTIMIZED (re-measure in Incognito)** |

---

## 2. Existing Strong Controls Verified in Repository
- **Startup fail-fast validation:** `StartupConfigValidator` refuses to start if `JWT_SECRET` is missing/short. `application.properties` has no hardcoded `DATABASE_PASSWORD` or `JWT_SECRET`.
- **Filter chain:** `RateLimitFilter` → `JwtAuthenticationFilter` → `TenantFilter` → `BranchFilter`.
- **Schema management:** Flyway `V1`–`V23` with `spring.jpa.hibernate.ddl-auto=validate` and `spring.jpa.open-in-view=false`.
- **Purchasing integrity:** `PurchaseOrderService.RECEIVABLE_STATUSES` strictly restricts receiving to `ORDERED` / `PARTIALLY_RECEIVED` (drafts cannot be received).
- **Multi-tenant & branch isolation:** Enforced via `TenantContext`, `BranchContext`, and `@PreAuthorize` authorities across controllers/services.
- **Role-scoped notifications:** Live `GET /api/v1/notifications` implemented and permission-gated per role/branch (commit `b25cc79`).

---

## 3. Remaining Production Blockers (Require External Action)
1. **Git history rewrite:** Requires explicit repository owner approval + credential rotation before running `git-filter-repo` and force-pushing.
2. **Ethiopian tax & payroll legal sign-off:** Seeded rules remain `ACCOUNTANT_REVIEW_REQUIRED` until verified by an Ethiopian tax accountant / legal counsel.
3. **Production object storage (S3/MinIO):** Provision private bucket and credentials, then add an `S3ObjectStorageService` implementation of `ObjectStorageService`.
4. **Automated PostgreSQL backup scheduling:** Configure nightly encrypted `pg_dump` job with offsite retention and scheduled restore drill on the hosting platform (e.g. Render / AWS).
5. **Live Render / Vercel redeployment:** Push commits to deploy the `/sales` 500 fix, notifications endpoint, and dashboard performance improvements.
