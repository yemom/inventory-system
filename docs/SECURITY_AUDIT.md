# StockFlow Security & Isolation Audit Report

**Audit Date:** 2026-12-01  
**Authentication Mechanism:** Stateless JWT (`JwtAuthenticationFilter`) + Spring Security `@PreAuthorize`  
**Filter Chain Order:** `RateLimitFilter` -> `JwtAuthenticationFilter` -> `TenantFilter` -> `BranchFilter`

---

## 1. Security Controls Verified & Remediated

| Control Area | Status | Findings & Actions |
| --- | --- | --- |
| Password & Secret Exposure (`User`, `Expense`) | **LOCALLY VERIFIED** | Added `@JsonIgnore` on `User.passwordHash`, `Expense.createdByUser`, and `Expense.approvedBy` to prevent credential hash serialization and lazy graph leakage |
| POS Server-Side Authority (`POSContextService`, `SaleOrderService`, `BranchFilter`) | **LOCALLY VERIFIED** | Backend owns `organization`, `branch`, `warehouse`, `taxRate`, and `maxDiscountPercent`; browser-supplied mismatched `warehouseId` rejected (`409 WAREHOUSE_MISMATCH`); discount limit enforced server-side (`403` without `PRICE_CHANGE_APPROVE`) |
| Multi-Tenant & Multi-Branch Isolation | **LOCALLY VERIFIED** | `TenantIsolationIntegrationTest` (8/8), `PosContextIntegrationTest` (5/5), and `PosNegativeIntegrationTest` (9/9) verify cross-tenant isolation, `BRANCH_DISABLED` conflict handling, and `AccessDeniedException` enforcement |
| Client Session & Cache Cleanup (`AuthProvider`, `QueryProvider`, `apiClient`) | **LOCALLY VERIFIED** | Dispatched `LOGOUT_EVENT` (`stockflow:logout`) on logout and cleared TanStack `QueryClient` on logout & `SESSION_EXPIRED_EVENT` (401) so stale user/tenant cache never leaks across logins |
| Role-Permission Seeding Integrity (`RolePermissionCatalog`, `Permission`) | **LOCALLY VERIFIED** | Deduplicated permission definitions and implemented `Permission.equals`/`hashCode` on natural key `name`; eliminated startup seeding exceptions |
| Rate Limiting & CORS Configuration | **LOCALLY VERIFIED / PROD BLOCKED** | `SecurityConfigCorsTest` passed locally; live Render CORS preflight (`https://yemom-inventory-system.vercel.app` -> `https://inventory-system-vxcz.onrender.com`) **BLOCKED** (Render timed out) |
| Production Bundle Host Leakage Check | **LOCALLY VERIFIED** | `apiClient.ts` statically accesses `process.env.NEXT_PUBLIC_API_BASE_URL`; Next.js prod build verified 0 `localhost:8081` occurrences in `.next/static` and 100% `apiBaseUrl.test.ts` pass |
| Chapa Webhook & Payment Trust Boundary | **LOCALLY VERIFIED (Unit/Mock)** | Webhook signature & payment direction enforced server-side (`chapa.enabled=false` in test profile; live Chapa sandbox/prod not executed) |

---

## 2. Specific Vulnerability Fixes Made

1. **Unauthorized Discount Bypass (`SaleOrderService.createSale`):**
   - Previously, `enforceDiscountLimit(...)` was not invoked on line and order discounts inside `createSale`. Both are now validated before totals and journal entries are posted.
2. **Stale Cache Retention Across Logout (`AuthProvider.tsx` & `QueryProvider.tsx`):**
   - Previously, logging out cleared `localStorage` tokens but left cached React Query responses in memory for up to `gcTime = 10m`. Logging out now fires `stockflow:logout`, clearing `QueryClient` immediately.
3. **Production URL Env Inlining (`apiClient.ts`):**
   - Previously, `process.env[PRODUCTION_API_VARIABLE]` prevented Webpack/Turbopack from statically inlining `NEXT_PUBLIC_API_BASE_URL` into client bundles, risking `ApiConfigurationError` or broken API routing in browser builds. Static `process.env.NEXT_PUBLIC_API_BASE_URL` now compiles cleanly into client chunks.

---

## 3. Repository Hygiene Check

- Confirmed no real secrets were committed (`frontend/.env.local` remains gitignored and untracked; test passwords and test JWT secrets are strictly isolated to test configs and temporary local verification commands).
