# StockFlow API Endpoint & Frontend Integration Audit

**Audit Date:** 2026-12-01  
**API Base Prefix:** `/api/v1`  
**Total Controllers:** 27 (`backend/src/main/java/com/inventory/backend/controller/*.java`)  
**Total Frontend API Modules:** 22 (`frontend/src/lib/api/*.ts`)

---

## 1. Controller Inventory & Primary Contracts

| Controller | Base Path | Key Endpoints Audited | Frontend API Module | Status |
| --- | --- | --- | --- | --- |
| `AuthController` | `/api/v1/auth` | `POST /login`, `POST /register` | `auth` via `apiClient.ts` | **LOCALLY VERIFIED** (Chrome E2E + Integration) |
| `OrganizationController` | `/api/v1/organizations` | `POST`, `GET /current`, `GET /branches`, `POST /branches` | Tenant / branch settings | **LOCALLY VERIFIED** |
| `SaleOrderController` | `/api/v1/sales` | `GET`, `GET /pos-context`, `POST`, `GET /{id}`, `/approvals`, `/void-*`, `/refund-*` | `salesApi.ts` | **LOCALLY VERIFIED** (Integration + Chrome E2E) |
| `ProductController` | `/api/v1/products` | `GET (?warehouseId=...)`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}` | `productsApi.ts` | **LOCALLY VERIFIED** (Integration + Chrome E2E) |
| `CategoryController` | `/api/v1/categories` | `GET`, `GET /roots`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}` | `categoriesApi.ts` | **LOCALLY VERIFIED** |
| `WarehouseController` | `/api/v1/warehouses` | `GET`, `POST`, `PUT /{id}`, `DELETE /{id}` | `warehousesApi.ts` | **LOCALLY VERIFIED** |
| `StockMovementController` | `/api/v1/inventory/movements` | `GET`, `POST`, `POST /{id}/approve`, `POST /{id}/reject`, `POST /transfer`, `GET /product/{id}`, `GET /search`, `GET /pending` | `inventoryApi.ts` | **LOCALLY VERIFIED** (Integration tests) |
| `CustomerController` | `/api/v1/customers` | `GET`, `POST`, `GET /{id}`, `PUT /{id}` | `customersApi.ts` | **LOCALLY VERIFIED** |
| `SupplierController` | `/api/v1/suppliers` | `GET`, `POST`, `GET /{id}`, `PUT /{id}` | `suppliersApi.ts` | **LOCALLY VERIFIED** |
| `PurchaseOrderController` | `/api/v1/purchases` | `GET`, `POST`, `POST /{id}/receive`, `POST /{id}/receive-partial`, `POST /{id}/cancel`, `GET /outstanding` | `purchasesApi.ts` | **LOCALLY VERIFIED** |
| `ReturnController` | `/api/v1/returns` | `GET`, `GET /pending`, `POST /sales/{id}`, `POST /purchases/{id}`, `POST /{id}/approve`, `POST /{id}/reject` | Sales / Purchase return pages | **LOCALLY VERIFIED** |
| `PaymentController` | `/api/v1/payments` | `GET`, `POST /sales/{id}`, `POST /purchases/{id}`, `POST /refunds` | `paymentsApi.ts` | **LOCALLY VERIFIED** |
| `ChapaPaymentController` | `/api/v1/payments/chapa` | `status`, `initialize`, `verify/{txRef}`, `cancel/{txRef}`, `reconcile/{txRef}`, `refunds`, `transactions` | `paymentsApi.ts` | **LOCALLY VERIFIED** (Integration + Unit tests; see `docs/payments-chapa.md`) |
| `ExpenseController` | `/api/v1/expenses` | `GET`, `GET /pending`, `POST`, `POST /{id}/approve`, `POST /{id}/reject`, `DELETE /{id}` | `expensesApi.ts` | **LOCALLY VERIFIED** (Integration + Jest + Chrome E2E) |
| `FinanceController` | `/api/v1/finance` | `GET /summary`, `GET /intelligence`, `GET /cash-flow`, `GET /receivables`, `GET /periods` | `aiApi.ts`, `financeApi.ts` | **LOCALLY VERIFIED** |
| `AccountingController` | `/api/v1/accounting` | Accounts CRUD, `journal-entries`, `post`, `reverse`, `sync`, `ledger`, `trial-balance`, `profit-loss`, `balance-sheet`, `reconciliation`, `ai-insights` | `accountingApi.ts` | **LOCALLY VERIFIED** (Chrome E2E + Integration) |
| `PayrollController` | `/api/v1/payroll` | `dashboard`, `profiles`, `periods`, `finalize`, `pay`, `items/{itemId}/payslip` | `payrollApi.ts` | **LOCALLY VERIFIED** (Chrome E2E + Integration) |
| `TaxController` | `/api/v1/tax` | `summary`, `rules`, `verify`, `transactions`, `calculate-receipt`, `receipts` upload/delete | `taxApi.ts` | **LOCALLY VERIFIED** (Chrome E2E + Integration) |
| `ComplianceController` | `/api/v1/compliance` | `GET /summary`, `POST /ai-analyze`, `POST /ask` | `complianceApi.ts` | **LOCALLY VERIFIED** |
| `AiController` | `/api/v1/ai` | `dashboard`, `insights`, `forecast`, `forecast/product/{id}`, `forecast/products`, `anomalies`, `reorder`, `stockouts`, `slow-moving`, `overstocked`, `warehouses`, `assistant`, `assistant/capabilities`, `models`, `assistant/log` | `aiApi.ts` | **LOCALLY VERIFIED** (Integration + Chrome E2E) |
| `ChatbotController` | `/api/v1/chatbot` | Staff + customer session/ask/conversation endpoints | `chatbotApi.ts` | **LOCALLY VERIFIED** |
| `DashboardController` | `/api/v1/dashboard` | `stats`, `financial`, `sales-summary`, `operational-forecast`, `insights`, `health` | `aiApi.ts` | **LOCALLY VERIFIED** |
| `ReportController` & `SalesReportController` | `/api/v1/reports` | `sales`, `sales-detail`, `purchases-detail`, `inventory`, `inventory-value`, `inventory-summary`, `profit-loss`, `profit-loss-detail`, `product-profitability`, `inventory-valuation`, `movements`, `transfers`, `shrinkage`, `slow-moving`, `receivables`, `payables`, `export`, `income-expenses`, `cash-flow` | `salesApi.ts`, `aiApi.ts` | **LOCALLY VERIFIED** |
| `UserController` & `StaffController` | `/api/v1/users`, `/api/v1/staff` | CRUD, status, role, reset-password, permissions overrides/reset | `usersApi.ts` | **LOCALLY VERIFIED** |
| `AuditLogController` | `/api/v1/audit-logs` | `GET /api/v1/audit-logs` | `auditLogsApi.ts` | **LOCALLY VERIFIED** |
| `ApiErrorController` | `/error` | Standardized error JSON envelope | Global error handling | **LOCALLY VERIFIED** |

---

## 2. Specific Endpoint Contracts Fixed During Remediation

1. **`GET /api/v1/products?warehouseId={id}`** (`ProductController.java`, `ProductService.java`, `WarehouseStockService.java`):
   - Added optional `warehouseId` query parameter. When supplied, returns per-warehouse stock quantity (`WarehouseStockService.stockMapForWarehouse(warehouseId)`) in `ProductDTO.quantity` rather than tenant-wide aggregate quantity.
2. **`GET /api/v1/sales/pos-context` + `POST /api/v1/sales`**:
   - Exempted headerless `/api/v1/sales/pos-context` in `BranchFilter` so inactive user branches surface a structured `409 BRANCH_DISABLED` error instead of a generic `403`.
   - Enforced `enforceDiscountLimit` inside `SaleOrderService.createSale` for line and order discounts (`403` when discount exceeds role limit without `PRICE_CHANGE_APPROVE`).
3. **`GET /api/v1/expenses` & `POST /api/v1/expenses/{id}/approve|reject`**:
   - Added `@JsonIgnore` on `Expense.createdByUser`, `Expense.approvedBy`, and `User.passwordHash` to prevent recursive JSON serialization errors (`Branch <-> Warehouse`).
   - Added `expensesApi.approve`, `expensesApi.reject`, `useApproveExpense`, and `useRejectExpense` in frontend.
4. **Production URL Resolution & Retry Behavior (`frontend/src/lib/api/apiClient.ts`, `QueryProvider.tsx`)**:
   - Switched to static `process.env.NEXT_PUBLIC_API_BASE_URL` access so Next.js Turbopack/Webpack replaces the env var in browser bundles.
   - Disabled automatic retries on deterministic `4xx` responses (`400, 401, 403, 404, 409, 422`) and cleared `QueryClient` on logout / session expiration.

---

## 3. Contract Observations for Future Cleanup

- `expensesApi.ts` contains unused `get` (`GET /expenses/{id}`) and `update` (`PUT /expenses/{id}`) helpers that are not exposed on `ExpenseController` (`ExpenseController` uses `POST`, `POST /{id}/approve`, `POST /{id}/reject`, `DELETE /{id}` and no UI calls `expensesApi.get`/`update`).
- `salesApi.ts` exposes `update` (`PUT /sales/{id}`) and `delete` (`DELETE /sales/{id}`) legacy methods while `SaleOrderController` enforces void/refund workflows (`POST /{id}/void-*`, `POST /{id}/refund-*`) rather than mutable `PUT`/`DELETE`.
