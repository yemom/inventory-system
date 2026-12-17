# StockFlow POS Engineering Report

**Date:** 2026-12-01  
**Primary Modules:**
- Backend: `POSContextService.java`, `SaleOrderController.java`, `SaleOrderService.java`, `WarehouseStockService.java`, `BranchFilter.java`
- Frontend: `frontend/src/app/(dashboard)/sales/pos/page.tsx`, `frontend/src/app/(dashboard)/sales/page.tsx`, `frontend/src/app/(dashboard)/sales/[id]/page.tsx`, `frontend/src/hooks/useProducts.ts`, `frontend/src/lib/api/productsApi.ts`

---

## 1. Backend-Owned POS Context Design

POS authority resides strictly on the server via `GET /api/v1/sales/pos-context` (`POSContextService`):

1. Resolves the authenticated `User` directly from `UserRepository.findById(...)` so lazy `branchEntity` associations resolve deterministically.
2. Validates organization, active branch (`409 BRANCH_DISABLED` if inactive), and configured `defaultSellingWarehouse` (`409 NO_DEFAULT_SELLING_WAREHOUSE` if missing/inactive/non-selling).
3. Returns `PosContext`: `organization`, `branch`, `warehouse`, `cashier`, `currency`, `taxRate`, `taxEnabled`, `maxDiscountPercent`, and `canSell`.
4. `SaleOrderService.createSale` re-validates branch & default selling warehouse server-side and rejects mismatched client `warehouseId` payloads (`409 WAREHOUSE_MISMATCH`), while omitting `warehouseId` cleanly defaults to the branch's selling warehouse.

---

## 2. Remediations Implemented in This Cycle

1. **Discount Policy Enforcement (`SaleOrderService.java`):**
   - Wired `enforceDiscountLimit(...)` inside `SaleOrderService.createSale` for both item-level discounts and order-level discounts. Unauthorized discounts without `PRICE_CHANGE_APPROVE` now fail cleanly with HTTP `403`.
   - Frontend POS disables discount presets exceeding `context.maxDiscountPercent` unless the user holds `PRICE_CHANGE_APPROVE`.
2. **Warehouse-Scoped Product Stock (`ProductController.java`, `WarehouseStockService.java`, `PosPage`):**
   - Added `WarehouseStockService.stockMapForWarehouse(Long warehouseId)` and optional `warehouseId` query parameter on `GET /api/v1/products`.
   - `PosPage` now calls `useProducts(resolvedWarehouseId, enabled)` so stock badges and out-of-stock guards reflect the resolved selling warehouse rather than cross-warehouse totals.
3. **Barcode Search & Tax Alignment (`PosPage`):**
   - Product filtering matches `name`, `sku`, and `barcode`.
   - Tax calculation honors `context.taxEnabled === false ? 0 : Number(context.taxRate ?? 0.15)`.
4. **Transaction Safety (`WarehouseStockService.java`):**
   - Added `noRollbackFor = {BusinessRuleViolationException.class, IllegalStateException.class}` on `resolveDefaultWarehouse` to eliminate `UnexpectedRollbackException` when caught inside outer transactions (`ProductService.createProduct`).
5. **Saved Order Traceability (`PosPage`, `sales/page.tsx`, `sales/[id]/page.tsx`):**
   - `ReceiptOrder` retains `id`, rendering a `"View Order"` action that routes directly to `/sales/${orderId}`.
   - Sales list and order detail pages render persisted `branchName ?? branch?.name` and `warehouseName` separately with zero hardcoded `'Main Branch'` fallback.
6. **Chapa Temporary Stock Reservation (`StockReservationService`, `SaleOrderService`, `ChapaPaymentService`, `StockReservationExpirationScheduler`):**
   - `CHAPA` POS sales now reserve stock temporarily in `stock_reservations` (`ACTIVE`, configurable `CHAPA_STOCK_RESERVATION_MINUTES=15`) without deducting `warehouse_stock.quantity` or posting sales/COGS journals until Chapa payment is verified server-side.
   - Available-to-sell stock (`physicalOnHand - activeReservedQuantity`) is enforced across POS catalog queries, barcode lookups, `SaleOrderService`, and `WarehouseStockService.applyMovement`.
   - Verified payments consume reservations atomically (`ACTIVE -> CONSUMED`) and post `StockMovement.TYPE_SALE` + accounting journals once; failed, cancelled, or expired checkouts release reservations (`RELEASED` / `EXPIRED`) with zero physical deduction. See `docs/payments-chapa.md` Section 15.

---

## 3. Verification Evidence

| Check | Result | Scope |
| --- | --- | --- |
| `PosContextIntegrationTest` | **PASS (5/5)** | PosContext resolution, `NO_DEFAULT_SELLING_WAREHOUSE`, persisted branch/warehouse & balanced journal, `WAREHOUSE_MISMATCH`, warehouse-scoped `/products?warehouseId=...` |
| `PosNegativeIntegrationTest` | **PASS (9/9)** | Inactive branch (`BRANCH_DISABLED`), discount limit refusal (`unauthorizedDiscountIsRefused`), insufficient warehouse stock, cross-tenant rejection |
| Jest `posWarehouse.test.tsx`, `posChapa.test.tsx`, `posAndExpensesFixes.test.tsx`, `salesCashierBranch.test.tsx` | **PASS** | Warehouse omission from POST payload, Chapa redirect flow, warehouse-scoped `useProducts`, View Order receipt navigation, cashier/branch display |
| Chrome Playwright E2E (`products.spec.ts`, `erp-workflows.spec.ts`) | **PASS (2/2 POS specs)** | Real Chrome + Spring Boot + PostgreSQL: product creation, POS search & sale, `201` order creation, stock decrement verification, View Order navigation to `/sales/[id]` showing `Main Branch` and `Main Warehouse` |
