# StockFlow — Frontend & Backend Contract Audit

- **Audited Commit SHA:** `f1a6cbc78f2ba07d2dd25064b70d7d1080e2b8f3`
- **Audit Date:** `2026-12-09`
- **Frontend API Modules Audited:** 27 files in `frontend/src/lib/api/` + direct callers in `frontend/src/app/` and `frontend/src/hooks/`

---

## 1. Contract Coverage Summary

- **Total Backend Endpoints Mapped:** `266` (across `36` `@RestController`/`@Controller` classes)
- **Active Frontend Match Rate:** `191 / 266` backend endpoints are invoked by frontend modules (`frontend/src/lib/api/*.ts`, `frontend/src/app/**/*.tsx`, `frontend/src/components/**/*.tsx`). The remaining `75` endpoints are either administrative/CLI/external webhook/callback endpoints (`chapa/webhook`, `chapa/callback`, `/actuator/**`), alternative export/detail views, or unused REST endpoints.
- **Confirmed Broken Frontend API Wrappers / Hooks:** `7` frontend API functions target HTTP methods or paths that do **not** exist on the backend (producing `404` or `405`).

---

## 2. Broken Frontend-to-Backend Mappings

| # | Frontend Location | Hook / Caller | HTTP Request | Backend Reality | Runtime Failure |
|---:|---|---|---|---|---|
| 1 | `frontend/src/lib/api/salesApi.ts:252` | `useUpdateSale` (`hooks/useSales.ts:17`) | `PUT /api/v1/sales/{id}` | `SaleOrderController` maps `GET /{id}`, approval POSTs only (`void-*`, `refund-*`) | `405 Method Not Allowed` |
| 2 | `frontend/src/lib/api/salesApi.ts:257` | `useDeleteSale` (`hooks/useSales.ts:22`; still imported unused in `sales/page.tsx:14`) | `DELETE /api/v1/sales/{id}` | Immutable ledger design intentionally forbids deleting sales | `405 Method Not Allowed` |
| 3 | `frontend/src/lib/api/purchasesApi.ts:44` | `useUpdatePurchase` (`hooks/usePurchases.ts:20`) | `PUT /api/v1/purchases/{id}` | `PurchaseOrderController` only maps `GET /{id}`, `POST /approve`, `receive`, `receive-partial`, `cancel` | `405 Method Not Allowed` |
| 4 | `frontend/src/lib/api/warehousesApi.ts:36` | `useWarehouse` (`hooks/useWarehouses.ts:21`) | `GET /api/v1/warehouses/{id}` | `WarehouseController` maps list `GET`, `POST`, `PUT /{id}`, `DELETE /{id}` — no single-item `GET /{id}` | `405 Method Not Allowed` |
| 5 | `frontend/src/lib/api/expensesApi.ts:21` | Dead wrapper (`expensesApi.get`) | `GET /api/v1/expenses/{id}` | `ExpenseController` only maps `DELETE /{id}` on path `/{id}` | `405 Method Not Allowed` |
| 6 | `frontend/src/lib/api/expensesApi.ts:29` | Dead wrapper (`expensesApi.update`) | `PUT /api/v1/expenses/{id}` | No update handler on `ExpenseController` | `405 Method Not Allowed` |
| 7 | `frontend/src/lib/api/auditLogsApi.ts:35` | Dead wrapper (`auditLogsApi.get`) | `GET /api/v1/audit-logs/{id}` | `AuditLogController` only maps `GET /api/v1/audit-logs` | `404 Not Found` |

---

## 3. POS & Branch Context Contract Verification

Inspected `frontend/src/app/(dashboard)/sales/pos/page.tsx`, `frontend/src/hooks/useProducts.ts`, `frontend/src/lib/api/salesApi.ts`, and `backend/.../service/POSContextService.java`:

1. **Context-Before-Products Ordering (`pos/page.tsx:108-121`):** `productsEnabled` explicitly gates `useProducts(resolvedWarehouseId, productsEnabled)` until `!contextLoading && !contextError && Number.isFinite(resolvedWarehouseId)`. Zero premature `/products` calls occur on `409 Conflict`.
2. **Cache Key Scoping (`useProducts.ts:13`):** Uses `queryKey: ['products', warehouseId ?? 'all']`, preventing cross-warehouse stale cache bleed when switching branches. Wait: `useProducts` does not yet include `branchId` or `tenantId` in the query key explicitly, though switching branches emits `BRANCH_CHANGED_EVENT` and triggers `queryClient.invalidateQueries({ queryKey: ["products"] })` (`pos/page.tsx:150`).
3. **Configuration Recovery Workflow (`pos/page.tsx:165-180`):** When a `SUPER_ADMIN` gets `NO_ASSIGNED_BRANCH` or `BRANCH_DISABLED`, POS fetches `/organizations/branches` directly via `apiClient.get` rather than an `organizationsApi` wrapper.

---

## 4. Type Safety, Validation & Error Parsing Observations

- **TypeScript Strictness vs `any` Usage:** `tsc --noEmit` passes with `0` errors (`tsconfig.json`), yet `52` non-test files contain `193` explicit `any` usages (e.g., `useProducts.ts:34,57` `create`/`update` accept `data: any`, `sales/page.tsx:56,69` casts rows to `any[]` / `Column<any>[]`), bypassing compile-time DTO drift detection.
- **API Envelope Handling (`apiClient` + wrappers):** Backend standardizes on `ApiResponse<T>` (`{ success, message, data, error, requestId }`), except several older or special endpoints return raw `List`/`Map` or Spring entities (`OrganizationController.branches()` returns `List<Branch>`, `TaxController.rules()` wraps `List<TaxRule>` entity). Frontend API modules handle unwrapping consistently, though defensive checks `res.data?.data ?? res.data` are scattered across every module instead of a single helper.
- **ESLint Quality Warnings:** `npm run lint` passes with `0` errors but **`144` warnings** (`react-hooks/set-state-in-effect`, `react-hooks/immutability` in `ThemeProvider.tsx:13-19`, `@typescript-eslint/no-unused-vars`, and `react-hooks/incompatible-library` in `signup/page.tsx:75`).
- **Open-Handle Teardown Warning in Jest:** `npm test -- --ci` passes all 32 suites / 293 tests, but exits with `"A worker process has failed to exit gracefully and has been force exited"` due to leaked timers/listeners in one or more test suites, and `sidebarPermissions.test.tsx` takes `60.8s` alone out of `72.9s`.

---

## 5. Recommendations

1. **Remove or align broken API wrappers & hooks** (`salesApi.update/delete`, `purchasesApi.update`, `expensesApi.get/update`, `auditLogsApi.get`, `warehousesApi.get`, plus unused `useDeleteSale` import in `sales/page.tsx:14`) so no developer or UI flow triggers guaranteed `404`/`405` failures.
2. **Replace `any` types in React Query mutation hooks** (`useProducts.ts`) with typed `CreateProductRequest` / `UpdateProductRequest` interfaces.
3. **Add `tenantId` + `branchId` to `useProducts` / `useDashboard` query keys** or clear React Query cache uniformly on auth/logout/branch-switch.
