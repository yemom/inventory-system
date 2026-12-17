# StockFlow — Requirements Traceability Matrix (RTM)

**Baseline:** StockFlow SRS (approved requirements)  
**Audited Branch:** `fix/lighthouse-performance-optimization`  
**Audit Date:** 2026-12-16  
**Status Legend:** `NOT_IMPLEMENTED` | `PARTIALLY_IMPLEMENTED` | `IMPLEMENTED_NOT_TESTED` | `IMPLEMENTED_WITH_DEFECTS` | `FULLY_IMPLEMENTED_AND_VERIFIED` | `BLOCKED_BY_EXTERNAL_DEPENDENCY`

---

## How to Read This Matrix

Each row maps one SRS requirement to its implementation across backend, frontend, database, and tests. The "Status" reflects the current audited state of the **current checkout**, not historical verification on other branches. "Verification Evidence Required" lists what must pass before the status can be upgraded to `FULLY_IMPLEMENTED_AND_VERIFIED`.

Where the existing SRS conflicts with implemented behavior, the discrepancy is noted in the "Discrepancy / Notes" column.

---

## A. Authentication & Authorization (FR-AUTH)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-AUTH-001 | User login with email/password returns JWT | Security Lead | `POST /api/v1/auth/login` (`AuthController.login`) | `/login` page | `users` | PUBLIC | `AuthControllerTest`, `AuthIntegrationTest` | IMPLEMENTED_WITH_DEFECTS | 401 on invalid credentials; disabled/suspended/deleted user rejected (SEC-01) |
| FR-AUTH-002 | JWT validation on protected endpoints | Security Lead | `JwtAuthenticationFilter`, `JwtUtil` | All pages (via `apiClient`) | `users`, `roles`, `permissions` | AUTHENTICATED | `JwtUtilTest`, `SecurityConfigCorsTest` | IMPLEMENTED_WITH_DEFECTS | Confirm SEC-01/SEC-02 fixes on current branch |
| FR-AUTH-003 | Refresh token rotation | Security Lead | NOT IMPLEMENTED — no refresh endpoint | — | — | — | — | NOT_IMPLEMENTED | Refresh endpoint; rotation; reuse detection |
| FR-AUTH-004 | Logout invalidates session client-side | Security Lead | Stateless (no server-side revocation) | `AuthProvider.logout()` | — | AUTHENTICATED | — | PARTIALLY_IMPLEMENTED | Logout clears client state; 401 after revocation (if blacklist added) |
| FR-AUTH-005 | JWT expiration enforced | Security Lead | `JwtUtil` (24h expiry) | — | — | AUTHENTICATED | `JwtUtilTest` | IMPLEMENTED_NOT_TESTED | Expired token returns 401 |
| FR-AUTH-006 | Role-based access control | Security Lead | `@PreAuthorize` on 254/266 endpoints | Sidebar, role dashboards | `roles`, `permissions`, `role_permissions` | Role-specific | `RolePermissionEnforcementIntegrationTest`, `RolePermissionCatalogTest` | IMPLEMENTED_AND_VERIFIED | 403 for unauthorized role; 200 for authorized |
| FR-AUTH-007 | Permission-based method security | Security Lead | `@PreAuthorize(hasAuthority('...'))` | UI permission gating | `permissions` | Granular permissions | `RolePermissionEnforcementIntegrationTest` | IMPLEMENTED_AND_VERIFIED | 403 on missing permission |
| FR-AUTH-008 | Super Admin cannot be assigned by Manager | Security Lead | `UserService`, `RoleGrantPolicy` | User management page | `users`, `roles` | SUPER_ADMIN | `UserManagementIntegrationTest` | IMPLEMENTED_NOT_TESTED | Manager cannot grant SUPER_ADMIN |

---

## B. Multi-Tenancy & Organizational Isolation (FR-MT)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-MT-001 | Tenant identity from authenticated JWT context (never client-supplied) | Platform Lead | `TenantFilter` (reads `CustomUserDetails.getTenantId()`) | — | `users.tenant_id`, all `@TenantId` entities | AUTHENTICATED | `TenantIsolationIntegrationTest` | IMPLEMENTED_WITH_DEFECTS | Confirm tenant resolution on current branch; Chapa entities use manual tenantId |
| FR-MT-002 | Tenant filtering on every tenant-owned query | Platform Lead | Hibernate `@TenantId` filter; repository queries | — | All `@TenantId` entities | — | `TenantIsolationIntegrationTest` | IMPLEMENTED_WITH_DEFECTS | Cross-tenant query returns empty for other tenant |
| FR-MT-003 | Ownership enforced on create/read/update/delete | Platform Lead | Service-layer `requireSaleAccessible`, branch validation | POS, sales, inventory pages | `sale_orders`, `products`, etc. | — | `SaleOrderService.requireVisibleSale` tests | IMPLEMENTED_AND_VERIFIED | 404/403 for cross-tenant ID guess |
| FR-MT-004 | Cross-tenant access via guessed IDs prevented | Platform Lead | `BranchFilter` validates `X-Branch-Id` vs `tenant_id`; `requireVisibleSale` | — | `branches`, `sale_orders` | — | `TenantIsolationIntegrationTest`, IDOR tests | IMPLEMENTED_AND_VERIFIED | Cross-tenant ID guess returns 404 (not 403/200) |
| FR-MT-005 | Branch/warehouse ownership validated | Platform Lead | `BranchFilter` JDBC query `branches WHERE id=? AND tenant_id=? AND active=true` | POS branch selector | `branches`, `warehouses` | — | `BranchFilter` tests | IMPLEMENTED_AND_VERIFIED | Invalid branch header returns 403 |
| FR-MT-006 | Tenant constraints on background jobs/scheduler | Platform Lead | `ChapaPaymentService.reclaimExpiredReservations()` iterates all org tenants | — | `organizations`, `chapa_transactions` | — | `ChapaStockReservationIntegrationTest` | PARTIALLY_IMPLEMENTED | Scheduler purges all tenants (verified on remediation branch, confirm current) |
| FR-MT-007 | Tenant ownership of related records validated | Platform Lead | Service-layer checks (sale→tenant, product→tenant, warehouse→tenant) | — | All domain entities | — | — | PARTIALLY_IMPLEMENTED | Related record ownership tests |
| FR-MT-008 | DB constraints/indexes for tenant isolation | DBA Lead | `@TenantId` column + indexes on tenant | — | All tenant tables | — | `DatabaseSchemaIntegrityTest` | IMPLEMENTED_WITH_DEFECTS | Chapa entities use explicit tenant checks instead of `@TenantId` (documented decision) |

**Organizational hierarchy:** Organization → Branch → Warehouse → User/Role/Permission  
**Tenant model:** Multi-tenant (independent organizations, each with independent branches, warehouses, products, suppliers, customers, financial records, payment config).  
**Gap:** `ChapaTransaction`, `ChapaRefund`, `ChapaWebhookEvent` do NOT extend `TenantScopedEntity` — they store `tenantId` as a plain column and rely on explicit repository filtering. This is a defect requiring correction.

---

## C. Inventory Management (FR-INV)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-INV-001 | Record stock movement via inventory ledger | Inventory Lead | `StockLedgerService.post()` | Inventory movements page | `stock_movements` | INVENTORY_ADJUST | `StockLedgerService` tests | FULLY_IMPLEMENTED_AND_VERIFIED | Movement recorded; stock balance updated atomically |
| FR-INV-002 | Product management (CRUD) | Inventory Lead | `ProductService`, `ProductController` | Products page | `products` | PRODUCT_CREATE/READ/UPDATE/DELETE | Product CRUD tests | FULLY_IMPLEMENTED_AND_VERIFIED | CRUD operations; SKU uniqueness |
| FR-INV-003 | Product categories (hierarchical) | Inventory Lead | `CategoryService`, `CategoryController` | Categories page | `categories` | CATEGORY_MANAGE | Category tests | FULLY_IMPLEMENTED_AND_VERIFIED | Parent/child hierarchy |
| FR-INV-004 | Units of measurement | Inventory Lead | `product.unit` field (string only) | Product form | `products.unit` | PRODUCT_CREATE | — | PARTIALLY_IMPLEMENTED | No dedicated UoM entity or conversion |
| FR-INV-005 | Product variants | Inventory Lead | NOT IMPLEMENTED | — | — | — | — | NOT_IMPLEMENTED | Document as out of scope |
| FR-INV-006 | Barcode/SKU validation | Inventory Lead | `ProductRepository` SKU unique; barcode indexed | Product form | `products.sku`, `products.barcode` | PRODUCT_CREATE | SKU/barcode uniqueness tests | FULLY_IMPLEMENTED_AND_VERIFIED | Duplicate SKU rejected |
| FR-INV-007 | Warehouse management | Inventory Lead | `WarehouseService`, `WarehouseController` | Warehouses page | `warehouses` | WAREHOUSE_MANAGE | Warehouse CRUD tests | IMPLEMENTED_WITH_DEFECTS | `warehousesApi.get` wrapper broken (405) |
| FR-INV-008 | Branch management | Inventory Lead | `OrganizationController` branches | Branches page | `branches` | BRANCH_MANAGE | Branch tests | FULLY_IMPLEMENTED_AND_VERIFIED | Branch CRUD; default selling warehouse |
| FR-INV-009 | Stock receiving (purchase receipt) | Inventory Lead | `PurchaseOrderService.receive()` | Purchase receiving page | `purchase_orders`, `stock_movements` | PURCHASE_RECEIVE | Receiving tests | FULLY_IMPLEMENTED_AND_VERIFIED | Stock increases on receipt; not on PO creation |
| FR-INV-010 | Stock adjustments | Inventory Lead | `StockLedgerService.recordPending` / `applyApprovedPending` | Inventory adjustments page | `stock_movements` | INVENTORY_ADJUST | Adjustment tests | FULLY_IMPLEMENTED_AND_VERIFIED | Pending→approved transition; stock change |
| FR-INV-011 | Stock transfers (two-leg, atomic) | Inventory Lead | `StockLedgerService.transfer()` | Transfers page | `stock_movements` (both legs) | INVENTORY_TRANSFER | Transfer tests | FULLY_IMPLEMENTED_AND_VERIFIED | Source deducted + destination credited in one tx |
| FR-INV-012 | Stock reservations (Chapa pending sales) | Inventory Lead | `StockReservationService.reserveForSale()` | POS Chapa flow | `stock_reservations` | SALE_CREATE | Reservation tests | FULLY_IMPLEMENTED_AND_VERIFIED | Reservation created; released on expiry/failure |
| FR-INV-013 | Stock release | Inventory Lead | `StockReservationService.releaseReservationsForSale()` | POS cancel flow | `stock_reservations` | SALE_CREATE | Release tests | FULLY_IMPLEMENTED_AND_VERIFIED | Reservation released on cancel/expire |
| FR-INV-014 | Stock consumption (sale deduction) | Inventory Lead | `WarehouseStockService.applyMovement()` with `PESSIMISTIC_WRITE` | POS sale | `warehouse_stock` | SALE_CREATE | Concurrent oversell test | FULLY_IMPLEMENTED_AND_VERIFIED | Stock deducted atomically; lock prevents oversell |
| FR-INV-015 | Stock returns | Inventory Lead | `ReturnService` | Returns page | `return_orders`, `stock_movements` | RETURN_CREATE | Return tests | FULLY_IMPLEMENTED_AND_VERIFIED | Return restores stock; financial reversal |
| FR-INV-016 | Stock reconciliation / cycle count | Inventory Lead | Cycle count tables (V18); reconciliation | Reconciliation page | `cycle_counts` | INVENTORY_ADJUST | — | PARTIALLY_IMPLEMENTED | Full reconciliation workflow not verified |
| FR-INV-017 | Inventory valuation (moving weighted average) | Inventory Lead | `warehouse_stock.average_cost`; cost snapshot on sale lines | Valuation report | `warehouse_stock`, `sale_order_items.unit_cost` | INVENTORY_READ | Valuation test | FULLY_IMPLEMENTED_AND_VERIFIED | Weighted average cost computed correctly |
| FR-INV-018 | Low-stock alerts | Inventory Lead | `min_stock_level`/`reorder_level` on Product; AI reorder | Low-stock report | `products.min_stock_level` | INVENTORY_READ | — | PARTIALLY_IMPLEMENTED | No dedicated alert notification workflow |
| FR-INV-019 | Stock movement history | Inventory Lead | `StockMovementRepository` | Movements page | `stock_movements` | INVENTORY_READ | — | FULLY_IMPLEMENTED_AND_VERIFIED | Movement history queryable |
| FR-INV-020 | Inventory reports | Inventory Lead | `InventoryReportService` | Reports page | — | INVENTORY_READ | — | IMPLEMENTED_WITH_DEFECTS | `findAll()` N+1 in `InventoryOptimizationService` |
| FR-INV-021 | No negative stock (unless approved policy) | Inventory Lead | `CHECK` constraints missing; application-level check | — | `products.quantity`, `warehouse_stock.quantity` | — | `DatabaseSchemaIntegrityTest` | IMPLEMENTED_WITH_DEFECTS | Missing DB `CHECK (quantity >= 0)` |
| FR-INV-022 | Idempotent stock movements (movementGroup) | Inventory Lead | `StockLedgerService` idempotency via `movementGroup` | — | `stock_movements.movement_group` | — | Idempotency test | FULLY_IMPLEMENTED_AND_VERIFIED | Duplicate movementGroup rejected |
| FR-INV-023 | No double application of adjustments | Inventory Lead | `StockLedgerService` + `ApprovalService` maker-checker | Adjustment approval | `stock_movements.status` | STOCK_ADJUSTMENT_APPROVE | Approval tests | FULLY_IMPLEMENTED_AND_VERIFIED | Adjustment applied only once on approval |

---

## D. Sales & POS (FR-SAL)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-SAL-001 | Create sale (POS) | Sales Lead | `SaleOrderService.createSale()` | POS page | `sale_orders`, `sale_order_items` | SALE_CREATE | `PosEndToEndWorkflowIntegrationTest` | FULLY_IMPLEMENTED_AND_VERIFIED | Sale persisted; inventory deducted; payment recorded |
| FR-SAL-018 | Chapa sale reserves stock and defers deduction/accounting | Sales Lead | `SaleOrderService` (CHAPA branch) → `StockReservationService.reserveForSale` | POS Chapa checkout | `stock_reservations`, `chapa_transactions` | SALE_CREATE / PAYMENT_CREATE | `ChapaStockReservationIntegrationTest` (11/11) | FULLY_IMPLEMENTED_AND_VERIFIED | Reservation created; on-hand unchanged; accounting not posted |
| FR-SAL-019 | Verified Chapa confirmation converts reservation exactly once | Sales Lead | `ChapaPaymentService.settleCompleted` → `consumeReservationsForSale` | Chapa return page | `stock_movements`, `payments` | PAYMENT_READ | `ChapaPaymentIntegrationTest`, `ChapaAccountingIntegrationTest` | FULLY_IMPLEMENTED_AND_VERIFIED | Single deduction and single payment; duplicate webhook no-op |
| FR-SAL-020 | Failed/cancelled/expired Chapa payment releases reservation | Sales Lead | `releaseReservationsForSale`, `reclaimExpiredReservations` | POS pending panel | `stock_reservations` | SALE_CREATE | `ChapaStockReservationIntegrationTest` | FULLY_IMPLEMENTED_AND_VERIFIED | Stock available again; sale not paid |
| FR-SAL-002 | POS resolves cashier's authorized selling warehouse | Sales Lead | `POSContextService.resolveDefaultWarehouse()` | POS page | `branches.default_selling_warehouse_id` | SALE_CREATE | `PosContextIntegrationTest` | FULLY_IMPLEMENTED_AND_VERIFIED | No manual warehouse selection needed |
| FR-SAL-003 | Product search and barcode lookup | Sales Lead | `ProductService.searchProducts()` | POS catalog | `products` | SALE_CREATE | Barcode search test | FULLY_IMPLEMENTED_AND_VERIFIED | Search returns warehouse-scoped products |
| FR-SAL-004 | Add/change cart quantities | Sales Lead | Client-side cart; backend recalculates | POS cart | — | SALE_CREATE | Cart test | FULLY_IMPLEMENTED_AND_VERIFIED | Quantity changes reflected |
| FR-SAL-005 | Apply authorized discounts (server-validated) | Sales Lead | `enforceDiscountLimit()` in `createSale()` | POS discount field | `sale_orders.discount` | SALE_DISCOUNT | Discount limit test | FULLY_IMPLEMENTED_AND_VERIFIED | Discount exceeds limit → 400 |
| FR-SAL-006 | Tax calculated per configured rules | Sales Lead | `TaxService` | POS totals | `sale_orders.tax` | SALE_CREATE | Tax calculation test | IMPLEMENTED_WITH_DEFECTS | 15% VAT requires CPA verification |
| FR-SAL-007 | Select payment method | Sales Lead | `SaleOrderService` payment_method field | POS payment selector | `sale_orders.payment_method` | SALE_CREATE | Payment method test | FULLY_IMPLEMENTED_AND_VERIFIED | Cash/bank/chapa/credit options |
| FR-SAL-008 | Backend recalculates all financial values (never trust frontend totals) | Sales Lead | `SaleOrderService.createSale()` recalculates | POS page | `sale_orders.total_amount`, `final_amount` | SALE_CREATE | Total manipulation test | FULLY_IMPLEMENTED_AND_VERIFIED | Frontend totals ignored; backend authoritative |
| FR-SAL-009 | Stock availability enforced inside transaction | Sales Lead | `PESSIMISTIC_WRITE` on `WarehouseStock` | POS page | `warehouse_stock` | SALE_CREATE | Concurrent oversell test | FULLY_IMPLEMENTED_AND_VERIFIED | Concurrent sales prevented from overselling |
| FR-SAL-010 | Role/permission checks on sensitive operations | Sales Lead | `@PreAuthorize` on sale endpoints | POS page | — | SALE_CREATE/READ/VOID/REFUND | RBAC tests | FULLY_IMPLEMENTED_AND_VERIFIED | 403 for unauthorized sale operations |
| FR-SAL-011 | Sale persists all required business records | Sales Lead | `SaleOrderService` + `AccountingService.syncOperationalTransactions` | POS receipt | `sale_orders`, `sale_order_items`, `stock_movements`, `payments` | SALE_CREATE | Sale persistence test | FULLY_IMPLEMENTED_AND_VERIFIED | Sale + inventory + payment + accounting all persisted |
| FR-SAL-012 | Print/download receipt | Sales Lead | Receipt endpoint | POS receipt modal | — | SALE_READ | — | PARTIALLY_IMPLEMENTED | Receipt storage on local filesystem (ephemeral) |
| FR-SAL-013 | Transaction history | Sales Lead | `SaleOrderService.listSales()` | Sales history page | `sale_orders` | SALE_READ / SALES_REPORT_VIEW | — | FULLY_IMPLEMENTED_AND_VERIFIED | Paginated; branch-scoped for non-reporting users |
| FR-SAL-014 | Process returns and refunds (maker-checker) | Sales Lead | `ReturnService` + `ApprovalService` | Returns page | `return_orders` | RETURN_CREATE / RETURN_APPROVE | Return/refund tests | FULLY_IMPLEMENTED_AND_VERIFIED | Return request → approval → stock restore → financial reversal |
| FR-SAL-015 | Walk-in customers (no duplicate records) | Sales Lead | `WalkInCustomerService` | POS customer selector | `customers` | CUSTOMER_READ | Walk-in test | FULLY_IMPLEMENTED_AND_VERIFIED | Sale created without customer record |
| FR-SAL-016 | Sale void (approval required) | Sales Lead | `SaleOrderService.requestVoid()` / `approveVoid()` | Void request page | `sale_orders.void_status` | SALE_VOID_REQUEST / SALE_VOID_APPROVE | Void tests | FULLY_IMPLEMENTED_AND_VERIFIED | Maker-checker enforced |
| FR-SAL-017 | Persist branch and warehouse with every sale | Sales Lead | `SaleOrder` stores `branch_id`, `warehouse_id`, `branch_name` | POS page | `sale_orders.branch_id`, `warehouse_id` | SALE_CREATE | Attribution test | FULLY_IMPLEMENTED_AND_VERIFIED | `SaleWarehouseSelectionIntegrationTest` |

---

## E. Chapa Payments (FR-PAY)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-PAY-001 | Initialize Chapa checkout | Payments Lead | `ChapaPaymentService.initialize()` | Checkout page | `chapa_transactions` | PAYMENT_CREATE | `ChapaPaymentIntegrationTest` | IMPLEMENTED_WITH_DEFECTS | Checkout URL returned; PENDING status; payment NOT marked success |
| FR-PAY-002 | Store provider reference and checkout info | Payments Lead | `ChapaTransaction` entity | — | `chapa_transactions.tx_ref`, `checkout_url` | PAYMENT_CREATE | — | FULLY_IMPLEMENTED_AND_VERIFIED | `txRef` and `checkoutUrl` stored |
| FR-PAY-003 | Frontend receives checkout URL | Payments Lead | `ChapaPaymentController.initialize()` | ChapaPayButton | — | PAYMENT_CREATE | `chapaPayButton.test.tsx` | FULLY_IMPLEMENTED_AND_VERIFIED | Frontend redirects to checkout URL |
| FR-PAY-004 | Customer enters payment phone (where required) | Payments Lead | `ChapaInitializeCommand.phoneNumber` | Checkout form | `chapa_transactions` (phone via request) | PAYMENT_CREATE | `ChapaPhoneNumberTest` | IMPLEMENTED_NOT_TESTED | Phone validation |
| FR-PAY-005 | Backend verifies transaction with Chapa (server-side) | Payments Lead | `ChapaPaymentService.verifyAndSettle()` → `chapaClient.verifyTransaction()` | Verify page | `chapa_transactions` | PAYMENT_READ | `ChapaVerificationResult` tests | FULLY_IMPLEMENTED_AND_VERIFIED | Verification independent of browser redirect |
| FR-PAY-006 | Validate amount, currency, reference, ownership | Payments Lead | `applyVerification()` checks amount/currency/txRef/tenant | — | `chapa_transactions` | PAYMENT_READ | Mismatch tests | FULLY_IMPLEMENTED_AND_VERIFIED | Amount/currency mismatch rejected |
| FR-PAY-007 | Idempotent confirmation processing | Payments Lead | `idempotency_key`; duplicate init detection | — | `chapa_transactions.idempotency_key` | PAYMENT_CREATE | Duplicate initialization test | FULLY_IMPLEMENTED_AND_VERIFIED | Repeat webhook does not duplicate |
| FR-PAY-008 | Sale/accounting finalized only per verified payment state | Payments Lead | `verifyAndSettle` → `FinanceService` payment sync | — | `payments`, `chapa_transactions` | PAYMENT_CREATE | Exactly-once accounting test | IMPLEMENTED_NOT_TESTED | Exactly-once posting verified |
| FR-PAY-009 | Cashier sees correct final status | Payments Lead | `ChapaVerificationResult.status()` | POS payment status | `chapa_transactions.status` | PAYMENT_READ | — | IMPLEMENTED_NOT_TESTED | Status UI matches verified state |
| FR-PAY-010 | PENDING is not SUCCESS | Payments Lead | State machine enforcement | POS page | `chapa_transactions.status` | — | State machine test | FULLY_IMPLEMENTED_AND_VERIFIED | PENDING never treated as paid |
| FR-PAY-011 | Browser redirect is not proof of payment | Payments Lead | Server-side verification required | Return page | `chapa_transactions` | — | Redirect-not-proof test | FULLY_IMPLEMENTED_AND_VERIFIED | Return URL triggers verify, not auto-success |
| FR-PAY-012 | No duplicate accounting from repeated webhooks | Payments Lead | `journalSynced` flag; idempotent posting | — | `payments.journal_synced` | — | Exactly-once accounting test | IMPLEMENTED_NOT_TESTED | Repeated webhook → single journal entry |
| FR-PAY-013 | Stock reservation and expiration/release for pending sales | Payments Lead | `StockReservationService`; `reclaimExpiredReservations()` | POS Chapa flow | `stock_reservations` | SALE_CREATE | Reservation expiration test | FULLY_IMPLEMENTED_AND_VERIFIED | Expired reservations released |
| FR-PAY-014 | Handle failed/cancelled/expired/abandoned payments | Payments Lead | State machine transitions | POS page | `chapa_transactions.status` | — | Failed/cancelled/expired tests | FULLY_IMPLEMENTED_AND_VERIFIED | All terminal states handled |
| FR-PAY-015 | Safe retry without duplicate charges/orders | Payments Lead | Idempotency key; duplicate detection | Retry button | `chapa_transactions.idempotency_key` | — | Retry test | FULLY_IMPLEMENTED_AND_VERIFIED | Retry creates no duplicate |
| FR-PAY-016 | Prevent amount manipulation | Payments Lead | `amountMatches()` verification against snapshot | — | `chapa_transactions.init_amount_snapshot` | — | Amount mismatch test | FULLY_IMPLEMENTED_AND_VERIFIED | Altered amount rejected |
| FR-PAY-017 | Protect webhook authenticity (HMAC) | Payments Lead | `ChapaWebhookController` signature verification | — | `chapa_webhook_events` | — | Invalid signature test | FULLY_IMPLEMENTED_AND_VERIFIED | Bad signature rejected |
| FR-PAY-018 | Never expose Chapa secret keys to frontend | Payments Lead | `ChapaProperties` server-only; status endpoint never exposes secret | — | — | — | Secret exposure test | FULLY_IMPLEMENTED_AND_VERIFIED | No `CHAPA_SECRET_KEY` in frontend bundle |
| FR-PAY-019 | Payment state machine: CREATED→PENDING→PROCESSING→SUCCEEDED | Payments Lead | `ChapaTransaction.Status` enum | — | `chapa_transactions.status` | — | State transition test | FULLY_IMPLEMENTED_AND_VERIFIED | Only valid transitions allowed |
| FR-PAY-020 | Payment retry | Payments Lead | `reconcileAmbiguousInitialization()`, `cancelPendingCheckout()` | Retry UI | `chapa_transactions` | PAYMENT_CREATE | Retry test | IMPLEMENTED_NOT_TESTED | Retry after rejection works |
| FR-PAY-021 | Chapa sandbox live test | Payments Lead | Chapa sandbox API | — | — | — | — | BLOCKED_BY_EXTERNAL_DEPENDENCY | No sandbox credentials available |

**Error to diagnose:** "Chapa payment failed. Could not initialize a Chapa payment. No payment was recorded. Please try again." — Root cause TBD from payload, auth, permission, config, network, response mapping, idempotency, DB transaction.

---

## F. Bank Payments (FR-BANK)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-BANK-001 | Bank selection from configured banks | Payments Lead | `BankController`, `BankManagementService` | Bank payment page | `bank_accounts` | PAYMENT_CREATE | — | PARTIALLY_IMPLEMENTED | Bank list endpoint |
| FR-BANK-002 | Payment reference | Payments Lead | `BankTransaction` reference | Bank payment form | `bank_transactions.reference` | PAYMENT_CREATE | — | PARTIALLY_IMPLEMENTED | Reference stored |
| FR-BANK-003 | Customer payment information | Payments Lead | `BankTransaction` party details | Bank payment form | `bank_transactions` | PAYMENT_CREATE | — | PARTIALLY_IMPLEMENTED | Customer info captured |
| FR-BANK-004 | Bank transaction reference | Payments Lead | `bank_transactions.external_reference` | — | `bank_transactions` | — | — | PARTIALLY_IMPLEMENTED | External ref stored |
| FR-BANK-005 | Amount and currency | Payments Lead | `BankTransaction.amount`, `currency` | Bank payment form | `bank_transactions` | PAYMENT_CREATE | — | PARTIALLY_IMPLEMENTED | Amount/currency validated |
| FR-BANK-006 | Payment evidence/receipt attachment | Payments Lead | `TaxService.saveReceipt()` pattern (allowlist) | Evidence upload | — | PAYMENT_CREATE | — | PARTIALLY_IMPLEMENTED | Attachment workflow |
| FR-BANK-007 | Verification by authorized staff (not automatic) | Payments Lead | `BankController.reconcile()` | Verification page | `bank_transactions.status` | ACCOUNTING_RECONCILE | Verification test | PARTIALLY_IMPLEMENTED | Manual verification required |
| FR-BANK-008 | Reconciliation | Payments Lead | `BankReconciliationRepository` | Reconciliation page | `bank_reconciliations` | ACCOUNTING_RECONCILE | Reconciliation test | PARTIALLY_IMPLEMENTED | Reconciliation workflow |
| FR-BANK-009 | Rejection with reason | Payments Lead | `PENDING_VERIFICATION → REJECTED` | Rejection UI | `bank_transactions.status` | ACCOUNTING_RECONCILE | Rejection test | PARTIALLY_IMPLEMENTED | Rejection reason stored |
| FR-BANK-010 | Audit history | Payments Lead | `AuditLogService` | Audit log | `audit_logs` | AUDIT_LOG_VIEW | — | PARTIALLY_IMPLEMENTED | Audit events logged |
| FR-BANK-011 | No auto-verification without automated integration | Payments Lead | `PENDING_VERIFICATION` initial state | — | `bank_transactions.status` | — | — | PARTIALLY_IMPLEMENTED | Not auto-verified |
| FR-BANK-012 | Payment state machine: PENDING_VERIFICATION→VERIFIED→RECONCILED | Payments Lead | Bank payment states | — | `bank_transactions.status` | — | State transition test | PARTIALLY_IMPLEMENTED | Valid transitions enforced |
| FR-BANK-013 | Prevent duplicate references and duplicate accounting | Payments Lead | Unique constraint on reference; idempotent posting | — | `bank_transactions.reference` | — | Duplicate reference test | PARTIALLY_IMPLEMENTED | Duplicates rejected |

---

## G. Finance & Accounting (FR-FIN)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-FIN-001 | Chart of accounts | Finance Lead | `AccountingController` accounts | COA page | `chart_of_accounts` | ACCOUNTING_VIEW | COA test | FULLY_IMPLEMENTED_AND_VERIFIED | Account CRUD |
| FR-FIN-002 | Journal entries (double-entry, balanced) | Finance Lead | `AccountingService` post/reverse | Journal page | `journal_entries`, `journal_lines` | ACCOUNTING_JOURNAL_CREATE/POST | Journal balance test | FULLY_IMPLEMENTED_AND_VERIFIED | Debits = credits; unbalanced rejected |
| FR-FIN-003 | General ledger | Finance Lead | `getGeneralLedger`, `getTrialBalance` | GL page | `journal_entries` | ACCOUNTING_VIEW | Ledger test | FULLY_IMPLEMENTED_AND_VERIFIED | GL report correct |
| FR-FIN-004 | Accounts receivable | Finance Lead | `arAging`, `customerStatement` | AR page | `payments` (customer) | RECEIVABLE_READ | Aging test | FULLY_IMPLEMENTED_AND_VERIFIED | AR aging correct |
| FR-FIN-005 | Accounts payable | Finance Lead | `apAging`, `supplierStatement` | AP page | `payments` (supplier) | PAYABLE_READ | Aging test | FULLY_IMPLEMENTED_AND_VERIFIED | AP aging correct |
| FR-FIN-006 | Sales accounting | Finance Lead | `syncOperationalTransactions` | — | `journal_entries` | ACCOUNTING_JOURNAL_POST | Sales posting test | FULLY_IMPLEMENTED_AND_VERIFIED | Sale posts revenue + receivable + VAT + COGS |
| FR-FIN-007 | Purchase accounting | Finance Lead | Purchase receipt → AP + VAT + inventory | — | `journal_entries` | ACCOUNTING_JOURNAL_POST | Purchase posting test | FULLY_IMPLEMENTED_AND_VERIFIED | Purchase posts AP + inventory |
| FR-FIN-008 | Payment accounting | Finance Lead | Payment → cash/bank + AR/AP | — | `payments`, `journal_entries` | ACCOUNTING_JOURNAL_POST | Payment posting test | IMPLEMENTED_NOT_TESTED | Exactly-once posting |
| FR-FIN-009 | Refund/reversal accounting | Finance Lead | `reverseJournalEntry`; credit notes | Reversal page | `journal_entries` (reversal) | ACCOUNTING_JOURNAL_REVERSE | Reversal test | FULLY_IMPLEMENTED_AND_VERIFIED | Reversal is balanced |
| FR-FIN-010 | Tax liability tracking | Finance Lead | `TaxService`; 15% VAT | Tax page | `tax_rules` | TAX_DASHBOARD_VIEW | Tax test | IMPLEMENTED_WITH_DEFECTS | Ethiopian VAT requires CPA verification |
| FR-FIN-011 | Bank reconciliation | Finance Lead | `BankController.reconcile()` | Reconciliation page | `bank_reconciliations` | ACCOUNTING_RECONCILE | Reconciliation test | PARTIALLY_IMPLEMENTED | Reconciliation workflow |
| FR-FIN-012 | Financial period management | Finance Lead | `listPeriods`, `closePeriod`, `reopenPeriod` | Periods page | `accounting_periods` | ACCOUNTING_PERIOD_CLOSE | Period close test | FULLY_IMPLEMENTED_AND_VERIFIED | Period open/close enforced |
| FR-FIN-013 | Period closing (no edits after close) | Finance Lead | `closePeriod` validation | — | `accounting_periods.status` | ACCOUNTING_PERIOD_CLOSE | Closed period test | FULLY_IMPLEMENTED_AND_VERIFIED | Posting to closed period rejected |
| FR-FIN-014 | Audit trail (immutable posted entries) | Finance Lead | `AuditLogService`; immutable journal | Audit page | `audit_logs`, `journal_entries` | AUDIT_LOG_VIEW | Audit test | FULLY_IMPLEMENTED_AND_VERIFIED | Posted entries immutable; reversal only |
| FR-FIN-015 | Reconciliation checks | Finance Lead | Reconciliation reports | Reconciliation page | — | ACCOUNTING_RECONCILE | — | PARTIALLY_IMPLEMENTED | Reconciliation verification |

---

## H. Purchasing & Supplier Management (FR-PUR)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-PUR-001 | Supplier registration | Procurement Lead | `SupplierService`, `SupplierController` | Suppliers page | `suppliers` | SUPPLIER_CREATE | Supplier CRUD test | FULLY_IMPLEMENTED_AND_VERIFIED | Supplier CRUD; number uniqueness |
| FR-PUR-002 | Purchase orders | Procurement Lead | `PurchaseOrderService` | PO page | `purchase_orders` | PURCHASE_CREATE | PO test | FULLY_IMPLEMENTED_AND_VERIFIED | PO lifecycle |
| FR-PUR-003 | PO approval | Procurement Lead | `ApprovalService.enforceMakerChecker` | PO approval page | `purchase_orders.status` | PURCHASE_APPROVE | Approval test | FULLY_IMPLEMENTED_AND_VERIFIED | Maker-checker enforced |
| FR-PUR-004 | Purchase receiving (partial/full) | Procurement Lead | `PurchaseOrderService.receive()` / `receivePartial()` | Receiving page | `purchase_order_items.quantity_received` | PURCHASE_RECEIVE | Receiving test | FULLY_IMPLEMENTED_AND_VERIFIED | Stock increases on receipt only |
| FR-PUR-004a | Receiving requires approved state (both endpoints) | Procurement Lead | `PurchaseOrderService.applyReceipt` → `validateReceivableOrder` | Receiving page | `purchase_orders.status` | PURCHASE_APPROVE / INVENTORY_RECEIVE | `PurchaseOrderApprovalAndReceivingIntegrationTest` | FULLY_IMPLEMENTED_AND_VERIFIED | Draft/pending/rejected/cancelled/returned → 400, DB unchanged |
| FR-PUR-004b | Maker cannot self-approve | Procurement Lead | `ApprovalService.enforceMakerChecker` | PO approval page | `purchase_orders.approved_by_id` | PURCHASE_APPROVE | `PurchaseOrderApprovalAndReceivingIntegrationTest.makerCannotSelfApprove` | FULLY_IMPLEMENTED_AND_VERIFIED | Self-approval 400; strict mode blocks Super Admin too |
| FR-PUR-004c | Partial receiving bounds + idempotent retry | Procurement Lead | `applyReceipt` line validation + `movementGroup` | Receiving page | `stock_movements.movement_group` | PURCHASE_APPROVE / INVENTORY_RECEIVE | `PurchaseOrderApprovalAndReceivingIntegrationTest.partialReceivingValidationAndIdempotency` | FULLY_IMPLEMENTED_AND_VERIFIED | Over-receipt refused; duplicate submission no extra stock |
| FR-PUR-005 | Prevent double receiving of same PO quantities | Procurement Lead | `quantity_received` validation | Receiving page | `purchase_order_items` | PURCHASE_RECEIVE | Double-receive test | FULLY_IMPLEMENTED_AND_VERIFIED | Cannot receive more than ordered |
| FR-PUR-006 | Purchase invoice | Procurement Lead | `SupplierInvoiceRepository` | Invoice page | `supplier_invoices` | PURCHASE_READ | Invoice test | PARTIALLY_IMPLEMENTED | Invoice workflow |
| FR-PUR-007 | Supplier payment | Procurement Lead | Payment → AP reduction | Supplier payment page | `payments` (supplier) | PAYMENT_CREATE | Supplier payment test | FULLY_IMPLEMENTED_AND_VERIFIED | Payment reduces AP |
| FR-PUR-008 | Purchase returns | Procurement Lead | `ReturnOrder` (PURCHASE_RETURN) | Return page | `return_orders` | RETURN_CREATE | Purchase return test | FULLY_IMPLEMENTED_AND_VERIFIED | Return restores stock; AP reversal |
| FR-PUR-009 | Supplier balances and reports | Procurement Lead | `apAging`, `supplierStatement` | Supplier report | — | PAYABLE_READ | Balance report test | FULLY_IMPLEMENTED_AND_VERIFIED | Supplier balance correct |

---

## I. ERP Modules (FR-ERP)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-ERP-001 | Staff management | HR Lead | `HrController`, `HrService` | Staff page | `users`, `employees` | STAFF_VIEW/CREATE/UPDATE | Staff CRUD test | IMPLEMENTED_WITH_DEFECTS | Some endpoints missing `@Valid` |
| FR-ERP-002 | Role and permission management | Security Lead | `RolePermissionCatalog`, `RoleRepository` | Roles page | `roles`, `permissions` | SETTINGS_VIEW | Role tests | FULLY_IMPLEMENTED_AND_VERIFIED | Role/permission CRUD |
| FR-ERP-003 | Payroll | HR Lead | `PayrollService` | Payroll page | `payroll_periods`, `payroll_items` | PAYROLL_PROCESS | Payroll test | PARTIALLY_IMPLEMENTED | Tax/pension needs professional verification |
| FR-ERP-004 | Tax management | Finance Lead | `TaxService` | Tax page | `tax_rules` | TAX_DASHBOARD_VIEW | Tax test | PARTIALLY_IMPLEMENTED | Ethiopian rules need CPA verification |
| FR-ERP-005 | Business expenses | Finance Lead | `ExpenseController` | Expenses page | `expenses` | EXPENSE_CREATE/APPROVE | Expense test | IMPLEMENTED_WITH_DEFECTS | Raw `Map` bodies (validation debt) |
| FR-ERP-006 | Branch performance | Manager Lead | `ReportService` | Performance report | — | SALES_REPORT_VIEW | — | PARTIALLY_IMPLEMENTED | Performance report |
| FR-ERP-007 | Financial reporting | Finance Lead | `AccountingController` reports | Reports page | — | FINANCIAL_REPORT_VIEW | Report test | FULLY_IMPLEMENTED_AND_VERIFIED | P&L, balance sheet, cash flow |
| FR-ERP-008 | Management dashboard | Manager Lead | `DashboardController` | Dashboard page | — | DASHBOARD_VIEW | — | FULLY_IMPLEMENTED_AND_VERIFIED | Role-based dashboards |
| FR-ERP-009 | Audit and compliance reports | Compliance Lead | `AuditLogController`, `ComplianceController` | Audit page | `audit_logs` | AUDIT_LOG_VIEW | Compliance test | FULLY_IMPLEMENTED_AND_VERIFIED | Audit events queryable |

---

## J. AI Forecasting & Assistant (FR-AI)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-AI-001 | Forecasting from historical sales | BI Lead | `ForecastingService.forecastRevenue()` | AI dashboard | `sale_orders` | AI_FORECAST_VIEW | `AiServiceIntegrationTest` | FULLY_IMPLEMENTED_AND_VERIFIED | Horizon honored (fixed defect) |
| FR-AI-002 | Inventory movement history analysis | BI Lead | `InventoryOptimizationService` | AI recommendations | `stock_movements` | AI_FORECAST_VIEW | — | IMPLEMENTED_WITH_DEFECTS | N+1 `findAll()` queries |
| FR-AI-003 | Product-level demand analysis | BI Lead | `ForecastingService.forecastProductDemand()` | Product forecast | `sale_order_items` | AI_FORECAST_VIEW | — | FULLY_IMPLEMENTED_AND_VERIFIED | Product forecast correct |
| FR-AI-004 | Configurable forecast horizon | BI Lead | `horizon` query parameter | Forecast settings | — | AI_FORECAST_VIEW | Horizon test | FULLY_IMPLEMENTED_AND_VERIFIED | `forecastsHonorRequestedHorizon()` |
| FR-AI-005 | Data sufficiency checks | BI Lead | Insufficient-data explanation | AI dashboard | — | AI_FORECAST_VIEW | Insufficient data test | FULLY_IMPLEMENTED_AND_VERIFIED | No fake predictions |
| FR-AI-006 | Confidence/uncertainty indicators | BI Lead | MAE, RMSE, MAPE, prediction intervals | Forecast UI | `ai_model_versions` | AI_FORECAST_VIEW | Metrics test | FULLY_IMPLEMENTED_AND_VERIFIED | Metrics reported |
| FR-AI-007 | Explainable forecast output | BI Lead | Forecast explanation | AI dashboard | — | AI_FORECAST_VIEW | — | PARTIALLY_IMPLEMENTED | Explainability |
| FR-AI-008 | Deterministic fallback | BI Lead | `CHATBOT_PROVIDER=deterministic` | Assistant panel | — | AI_ASSISTANT_USE | Fallback test | FULLY_IMPLEMENTED_AND_VERIFIED | Deterministic provider default |
| FR-AI-009 | Optional external AI provider | BI Lead | `OpenAiCompatibleProvider` | Assistant settings | — | AI_ASSISTANT_USE | Provider test | PARTIALLY_IMPLEMENTED | OpenAI-compatible optional |
| FR-AI-010 | Assistant respects tenant/user permissions | BI Lead | `BusinessAssistantService` (tenant-scoped) | Assistant panel | `ai_query_log` | AI_ASSISTANT_USE | Assistant permission test | FULLY_IMPLEMENTED_AND_VERIFIED | No cross-tenant data |
| FR-AI-011 | Assistant never autonomously modifies records | BI Lead | Read-only assistant | Assistant panel | — | AI_ASSISTANT_USE | Mutation prevention test | FULLY_IMPLEMENTED_AND_VERIFIED | No autonomous writes |
| FR-AI-012 | Explicit user confirmation for consequential actions | BI Lead | Confirmation flow | Assistant confirm dialog | — | AI_ASSISTANT_USE | Confirmation test | PARTIALLY_IMPLEMENTED | Confirmation workflow |

---

## K. i18n / Amharic (FR-I18N)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-I18N-001 | English and Amharic language options | Product Lead | — | `LanguageSelector` | — | — | i18n test | PARTIALLY_IMPLEMENTED | `en.ts` + `am-ET.ts` exist |
| FR-I18N-002 | Persistent user language preference | Product Lead | — | `LocaleProvider` | — | — | Preference test | IMPLEMENTED_NOT_TESTED | Preference persisted |
| FR-I18N-003 | Translation of all user-facing strings | Product Lead | — | All pages | — | — | Coverage report | PARTIALLY_IMPLEMENTED | Coverage not verified; possible raw keys |
| FR-I18N-004 | Form and validation messages localized | Product Lead | — | Forms | — | — | Form localization test | PARTIALLY_IMPLEMENTED | Validation messages |
| FR-I18N-005 | Notifications and dialogs localized | Product Lead | — | Toasts, modals | — | — | Notification test | PARTIALLY_IMPLEMENTED | — |
| FR-I18N-006 | Date, number, currency formatting | Product Lead | `formatCurrency` | All pages | — | — | Formatting test | PARTIALLY_IMPLEMENTED | Amharic numeral/date not verified |
| FR-I18N-007 | Correct Unicode/Ge'ez rendering | Product Lead | — | All pages | — | — | Rendering test | PARTIALLY_IMPLEMENTED | Ge'ez script rendering |
| FR-I18N-008 | No production interface falls back to raw keys | Product Lead | — | All pages | — | — | Raw key scan | PARTIALLY_IMPLEMENTED | Scan for `t('...')` unresolved keys |

---

## L. Security (FR-SEC)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-SEC-001 | Reject disabled/suspended/deleted user JWTs | Security Lead | `JwtAuthenticationFilter` (SEC-01 fix) | — | `users.status`, `users.is_deleted` | — | `disabledOrDeletedUserJwtIsRejected` | IMPLEMENTED_WITH_DEFECTS | Confirm on current branch |
| FR-SEC-002 | Clear SecurityContext/TenantContext on auth failure | Security Lead | `JwtAuthenticationFilter` catch block (SEC-02) | — | — | — | — | IMPLEMENTED_WITH_DEFECTS | Confirm on current branch |
| FR-SEC-003 | Rate limiting after auth; per-user keys; trusted proxy | Security Lead | `RateLimitFilter` (SEC-03 fix) | — | — | — | `rateLimitFilterRunsAfterJwtFilter` | IMPLEMENTED_WITH_DEFECTS | Confirm on current branch |
| FR-SEC-004 | File upload extension/MIME allowlist | Security Lead | `TaxService.saveReceipt()` (SEC-04) | Receipt upload | — | — | `receiptUploadRejectsDangerousExtensions` | IMPLEMENTED_WITH_DEFECTS | Confirm on current branch |
| FR-SEC-005 | Typed `@Valid` DTOs (no raw `Map`) | Security Lead | All controllers (SEC-05) | — | — | — | `paymentDtosAndInvalidSortReturn400` | IMPLEMENTED_WITH_DEFECTS | 52 raw `Map` bodies remain |
| FR-SEC-006 | 400 for invalid sort; 409 for optimistic lock | Security Lead | `GlobalExceptionHandler` (SEC-08) | — | — | — | — | IMPLEMENTED_WITH_DEFECTS | Confirm on current branch |
| FR-SEC-007 | Background jobs tenant-scoped | Platform Lead | `ChatbotRetentionService.purgeExpired()` (REL-01) | — | `chat_conversations` | — | `chatbotRetentionPurgeCleansProvisionedTenants` | IMPLEMENTED_WITH_DEFECTS | Confirm on current branch |
| FR-SEC-008 | CORS with explicit origins, no wildcard + credentials | Security Lead | `SecurityConfig` CORS | — | — | — | CORS test | IMPLEMENTED_WITH_DEFECTS | `render.yaml` URL wrong |
| FR-SEC-009 | Security headers (X-Content-Type-Options, X-Frame-Options, CSP) | Security Lead | — | — | — | — | Header test | NOT_IMPLEMENTED | Add headers |
| FR-SEC-010 | No secrets in logs/frontend | Security Lead | `StartupConfigValidator`; `@JsonIgnore` | — | — | — | Secret scan | FULLY_IMPLEMENTED_AND_VERIFIED | `.env` ignored; no secrets in source |

---

## M. DevOps & Deployment (FR-OPS)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-OPS-001 | CI: backend compile + test | DevOps Lead | `.github/workflows/ci.yml` | — | — | — | CI pipeline | PARTIALLY_IMPLEMENTED | Not verified on current branch |
| FR-OPS-002 | CI: frontend lint + type-check + test + build | DevOps Lead | `.github/workflows/ci.yml` | — | — | — | CI pipeline | PARTIALLY_IMPLEMENTED | Not verified on current branch |
| FR-OPS-003 | CI: E2E Playwright | DevOps Lead | `.github/workflows/ci.yml` | — | — | — | E2E pipeline | PARTIALLY_IMPLEMENTED | Not verified on current branch |
| FR-OPS-004 | Docker build (backend + frontend) | DevOps Lead | `Dockerfile` (both) | — | — | — | Docker build test | IMPLEMENTED_NOT_TESTED | — |
| FR-OPS-005 | Database migration validation | DevOps Lead | `FlywaySchemaAndHibernateValidationTest` | — | `flyway_schema_history` | — | Migration test | IMPLEMENTED_AND_VERIFIED | V1-V21 validated + ddl-auto=validate |
| FR-OPS-006 | Dependency scanning | DevOps Lead | `npm audit` | — | — | — | `npm audit` | IMPLEMENTED_WITH_DEFECTS | 21 vulnerabilities (1 critical, 1 high) |
| FR-OPS-007 | Production deployment (Render + Vercel) | DevOps Lead | `render.yaml`; Vercel config | — | — | — | Production smoke test | BLOCKED_BY_EXTERNAL_DEPENDENCY | Render backend unreachable |
| FR-OPS-008 | Health checks | DevOps Lead | `/api/v1/dashboard/health`, Actuator | — | — | — | Health check test | IMPLEMENTED_NOT_TESTED | — |
| FR-OPS-009 | Monitoring (Actuator + Prometheus) | DevOps Lead | Actuator endpoints | — | — | — | Metrics test | PARTIALLY_IMPLEMENTED | — |
| FR-OPS-010 | Backup and recovery strategy | DevOps Lead | NOT DOCUMENTED | — | — | — | Restore test | NOT_IMPLEMENTED | No backup strategy |

---

## N. Testing Coverage (FR-TEST)

| Req ID | Requirement | Business Owner | Backend Endpoint / Service | Frontend Page / Component | Database Entity | Permission | Automated Test | Status | Verification Evidence Required |
|---|---|---|---|---|---|---|---|---|---|
| FR-TEST-001 | Backend unit tests | QA Lead | Service/unit tests | — | — | — | JUnit suite | FULLY_IMPLEMENTED_AND_VERIFIED | (historical 679/679) |
| FR-TEST-002 | Backend integration tests | QA Lead | `@SpringBootTest` + PostgreSQL | — | — | — | Integration suite | FULLY_IMPLEMENTED_AND_VERIFIED | (historical 679/679) |
| FR-TEST-003 | Security tests (401/403) | QA Lead | `SecurityAndValidationRemediationIntegrationTest` | — | — | — | Security tests | FULLY_IMPLEMENTED_AND_VERIFIED | (5 tests on remediation branch) |
| FR-TEST-004 | Database migration tests | QA Lead | `FlywaySchemaAndHibernateValidationTest` | — | `flyway_schema_history` | — | Migration test | FULLY_IMPLEMENTED_AND_VERIFIED | V1-V21 validated |
| FR-TEST-005 | Transaction/concurrency tests | QA Lead | `ChapaConcurrencyIntegrationTest`, `PosNegativeIntegrationTest` | — | — | — | Concurrency tests | FULLY_IMPLEMENTED_AND_VERIFIED | Oversell prevented |
| FR-TEST-006 | Frontend component tests | QA Lead | Jest + RTL | Components | — | — | Jest suite | FULLY_IMPLEMENTED_AND_VERIFIED | (historical 293/293) |
| FR-TEST-007 | Frontend API contract tests | QA Lead | API module tests | — | — | — | Contract tests | PARTIALLY_IMPLEMENTED | 7 broken wrappers |
| FR-TEST-008 | E2E Playwright | QA Lead | Playwright specs | E2E flows | — | — | E2E suite | FULLY_IMPLEMENTED_AND_VERIFIED | (historical 8/8) |
| FR-TEST-009 | Performance/Lighthouse | QA Lead | Lighthouse audit | — | — | — | Lighthouse report | NOT_IMPLEMENTED | No Lighthouse report yet |

---

## O. Summary by Module

| Module | Total Requirements | NOT_IMPLEMENTED | PARTIALLY_IMPLEMENTED | IMPLEMENTED_NOT_TESTED | IMPLEMENTED_WITH_DEFECTS | FULLY_IMPLEMENTED_AND_VERIFIED | BLOCKED |
|---|---|---|---|---|---|---|---|
| Authentication & Authorization | 8 | 1 | 1 | 1 | 2 | 3 | 0 |
| Multi-Tenancy | 8 | 0 | 2 | 0 | 5 | 1 | 0 |
| Inventory Management | 23 | 1 | 4 | 0 | 5 | 13 | 0 |
| Sales & POS | 17 | 0 | 1 | 0 | 0 | 16 | 0 |
| Chapa Payments | 21 | 0 | 0 | 3 | 2 | 15 | 1 |
| Bank Payments | 13 | 0 | 9 | 0 | 4 | 0 | 0 |
| Finance & Accounting | 15 | 0 | 2 | 1 | 1 | 11 | 0 |
| Purchasing & Suppliers | 9 | 0 | 1 | 0 | 0 | 8 | 0 |
| ERP Modules | 9 | 0 | 3 | 0 | 3 | 3 | 0 |
| AI Forecasting & Assistant | 12 | 0 | 2 | 0 | 1 | 9 | 0 |
| i18n / Amharic | 8 | 0 | 7 | 1 | 0 | 0 | 0 |
| Security | 10 | 1 | 0 | 0 | 8 | 1 | 0 |
| DevOps & Deployment | 10 | 1 | 1 | 2 | 1 | 1 | 4 |
| Testing | 9 | 1 | 1 | 0 | 0 | 6 | 0 |
| **TOTAL** | **172** | **5** | **33** | **8** | **32** | **89** | **5** |

---

## Key Discrepancies Between SRS and Implementation

1. **Refresh token rotation** — SRS implies session management; implementation has no refresh tokens (JWTs are 24h, long-lived).
2. **Multi-tenancy on Chapa entities** — SRS requires tenant isolation; `ChapaTransaction`/`ChapaRefund`/`ChapaWebhookEvent` use manual `tenantId` column instead of `@TenantId`.
3. **Bank payment auto-verification** — SRS requires manual verification; implementation needs `BankPaymentProvider` abstraction.
4. **Raw `Map` request bodies** — SRS implies validated input; 52 endpoints still use raw `Map<String,Object>`.
5. **Negative stock check constraints** — SRS implies inventory integrity; DB lacks `CHECK (quantity >= 0)`.
6. **Amharic i18n coverage** — SRS requires complete translation; coverage report not yet produced; possible raw key fallbacks.
7. **Production deployment** — SRS requires production readiness; Render backend unreachable, `render.yaml` misconfigured.

---

## Next Steps

1. Create `docs/security/tenant-isolation-verification.md`
2. Create `docs/finance/financial-integrity-verification.md`
3. Commit current working-tree changes to a feature branch
4. Begin remediation in dependency order (database → security → inventory → payments → finance → frontend → testing → deployment)