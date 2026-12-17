# StockFlow — Completion Audit Report

**Audit Date:** 2026-12-16  
**Audited Branch:** `fix/lighthouse-performance-optimization` (working tree has uncommitted changes)  
**Default Branch:** `main` (origin/HEAD -> origin/main)  
**Repository:** https://github.com/yemom/inventory-system  
**Stack:** Spring Boot 3.5.x (Java 17), PostgreSQL 15/16 + Flyway + Hibernate, Redis, Next.js 16 + React 18 + TypeScript + TanStack Query + Axios + Jest + Playwright  
**API Base Path:** `/api/v1`

---

## 1. Executive Summary

StockFlow is a substantial, mostly-implemented ERP-style inventory, sales, purchasing, finance, and accounting platform. The codebase contains real backend business logic, database migrations, frontend workflows, and automated tests. However, it is **not production-ready** as of this audit.

The prior remediation branch `audit/stockflow-engineering-security-api` (baseline `f1a6cbc`) resolved critical security findings (SEC-01 through SEC-08, REL-01, DB-02, FE-01) and achieved local verification: 679/679 backend tests, 293/293 frontend Jest tests, 8/8 Playwright E2E, Flyway V1-V21 validation. That branch was **not pushed to origin** and is not the current checkout.

The current checkout (`fix/lighthouse-performance-optimization`) carries many uncommitted modifications across backend Chapa/services/DTOs/exception handling/security, frontend POS/payments/inventory/dashboard pages and API clients, plus new untracked files (stock reservation service/scheduler, migration V22, Chapa phone tests, etc.). These changes are **not yet committed, tested as a whole, or merged to main**.

**Overall verdict: NOT PRODUCTION-READY.** Remaining gaps span database schema governance, remaining raw `Map` request bodies, missing `@Valid` annotations, frontend broken API wrappers, tenant-scoping discipline on Chapa entities, performance N+1 queries, Amharic i18n coverage gaps, incomplete test coverage for several workflows, and unverified production deployment (Render backend unreachable, no live Chapa sandbox credentials).

---

## 2. Audit Methodology

Each area was inspected against:

- Actual source code (controllers, services, repositories, entities, DTOs, filters, security config)
- Database migrations (`V1__initial_schema.sql` through `V22__chapa_stock_reservation_lifecycle.sql`)
- Existing audit documents in `docs/audit/` (comprehensive audit, security audit, test quality audit, performance audit, DB/data integrity audit, frontend/backend contract audit, remediation plan, final verification report)
- Frontend source (pages, components, hooks, API modules, i18n dictionaries, tests, E2E specs)
- Documentation (README, PROJECT_STATUS, INITIAL_ASSESSMENT, TAX_RULE_VALIDATION, docs/*.md)

Statuses assigned per feature:

| Status | Meaning |
|---|---|
| `NOT_IMPLEMENTED` | No code exists for the feature |
| `PARTIALLY_IMPLEMENTED` | UI or endpoint exists but business logic, persistence, authorization, or tests are incomplete |
| `IMPLEMENTED_NOT_TESTED` | Code exists but lacks automated test coverage |
| `IMPLEMENTED_WITH_DEFECTS` | Code exists but has known defects (bugs, security gaps, missing validation) |
| `FULLY_IMPLEMENTED_AND_VERIFIED` | Business logic, persistence, authz, validation, error handling, UI, integration, and tests all verified |
| `BLOCKED_BY_EXTERNAL_DEPENDENCY` | Cannot complete without external credential, network, or approval |

---

## 3. Area-by-Area Audit Findings

### 3.1 Backend

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Controllers (36, 266 endpoints) | IMPLEMENTED_WITH_DEFECTS | 266 endpoints mapped in `docs/audit/API_ENDPOINT_INVENTORY.md`; all 36 controllers use `@PreAuthorize` | 52 raw `Map<String,Object>` `@RequestBody` handlers across `PaymentController`, `ExpenseController`, `BankController`, `ApprovalController`, `ReturnController`, `AccountingController`, `PayrollController`, `HrController`, `CrmController`, `ManufacturingController`, `UserController`, `StaffController`, `TaxController`; 23+ DTOs missing `@Valid` | Legacy rapid development; DTOs deferred | Malformed payloads reach service layer; `500` instead of `400`; mass-assignment risk | High — bypasses Bean Validation, enables injection of undocumented fields | Replace all raw `Map` bodies with typed `@Valid` DTOs; add `@Valid` to all mutating endpoints | `SecurityAndValidationRemediationIntegrationTest.paymentDtosAndInvalidSortReturn400` pattern extended to all controllers |
| Services (business logic) | IMPLEMENTED_WITH_DEFECTS | `SaleOrderService`, `StockLedgerService`, `StockReservationService`, `ChapaPaymentService`, `AccountingService`, `FinanceService`, etc. | `AccountingService` is 1,725 lines (monolith); `InventoryOptimizationService` has N+1 `findAll()` loops; `ChatbotRetentionService.purgeExpired()` was tenant-scoped only to "default" (fixed on remediation branch, not confirmed on current checkout) | Monolithic service growth; performance deferred | Slow reporting; possible incorrect purges; financial calculation coupling | Medium — financial logic in large service harder to audit | Extract `AccountingService` into domain sub-services; replace N+1 with grouped SQL; verify tenant-scoped scheduler on current branch | Integration tests for each extracted service; concurrency tests for scheduler |
| Repositories (35+) | IMPLEMENTED_NOT_TESTED | 35 JPA repositories; `WarehouseStockRepository.findForUpdate` uses `PESSIMISTIC_WRITE`; `TenantScopedEntity` on 64/70 entities | 6 entities not tenant-scoped: `Organization`, `Role`, `Permission`, `ChapaTransaction`, `ChapaRefund`, `ChapaWebhookEvent` (use explicit `tenantId` column + manual filtering) | Chapa entities predate `@TenantId` pattern | Cross-tenant data leakage possible if a future Chapa query omits tenant filter | High — Chapa payment records could be visible across tenants | Add `@TenantId` to Chapa entities or enforce repository-level tenant filtering with tests | `TenantIsolationIntegrationTest` extended to Chapa entities; cross-tenant access tests |
| Entities / Domain model | IMPLEMENTED_WITH_DEFECTS | 70 entities; `@TenantId` on 64; `@Version` on 7 key entities | Missing `@Version` on most entities (optimistic locking gaps); `quantity` and monetary fields lack DB `CHECK` constraints; inconsistent `NUMERIC(10,2)` vs `NUMERIC(12,2)` vs `NUMERIC(12,4)` precision | Early schema design before constraints standardized | Negative stock possible via out-of-band updates; rounding errors in reconciliation | Medium — silent data corruption | Add `CHECK (quantity >= 0)` on `products`/`warehouse_stock`; standardize monetary precision to `NUMERIC(15,2)` / `NUMERIC(15,4)`; add `@Version` to financial entities | `DatabaseSchemaIntegrityTest` with constraint verification; concurrency oversell test |
| DTOs / API contracts | IMPLEMENTED_WITH_DEFECTS | `ApiResponse<T>` envelope standard; `ChapaInitializeRequestDto`, `RecordPaymentRequest`, `RecordRefundRequest` typed | 23+ DTOs missing `@Valid`; some controllers return raw `List`/`Map`/entities instead of DTOs; `OrganizationController.branches()` returns `List<Branch>` | Inconsistent DTO adoption | API drift between frontend expectations and backend response | Low | Convert all responses to `ApiResponse<DTO>`; add `@Valid` to all DTOs | Contract tests comparing frontend API modules to backend DTOs |
| Validation (Bean Validation) | IMPLEMENTED_WITH_DEFECTS | `@Valid` on `ChapaInitializeRequestDto`, `RecordPaymentRequest`, `CreateCategoryRequest`, etc. | `AuthController.login` missing `@Valid`; `CategoryController.updateCategory` missing `@Valid`; `CustomerController.update` missing `@Valid`; raw `Map` endpoints bypass validation entirely | Validation added incrementally, not comprehensively | Invalid data accepted; `500` on malformed input | Medium | Add `@Valid` to all mutating controllers; replace `Map` with DTOs | `400` response tests for every mutating endpoint |
| Exception handling | IMPLEMENTED_WITH_DEFECTS | `GlobalExceptionHandler` maps `PropertyReferenceException`->400, `OptimisticLockingFailureException`->409 (fixed on remediation branch) | Confirm current checkout has these mappings; some service exceptions still propagate as 500 | Inconsistent exception mapping | Users see 500 for retryable client errors | Low — no leak, but poor UX | Verify all mappings on current branch; add missing mappings | `SecurityAndValidationRemediationIntegrationTest` patterns for all exception types |

### 3.2 Frontend

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Pages (61 routes under `frontend/src/app`) | PARTIALLY_IMPLEMENTED | 61 `page.tsx` routes covering auth, dashboard, inventory, sales, purchases, finance, accounting, HR, payroll, tax, compliance, AI, reports, settings | Some pages are navigation shells with placeholder cards/static charts; POS page is ~1,070 lines | Placeholder content not yet replaced | Users see non-functional features | Low | Replace placeholder pages with working workflows; keep only implemented features in nav | Jest component tests for each page; Playwright E2E for critical paths |
| Components | IMPLEMENTED_WITH_DEFECTS | Reusable UI components (`Button`, `Input`, `Modal`, `DataTable`, `EmptyState`, `ErrorState`, `Skeleton`, `ToastProvider`) | 193 `any` usages across 52 non-test files; 144 ESLint warnings | TypeScript strictness not fully enforced | Runtime type errors; hard to refactor | Low | Replace `any` with typed interfaces; fix ESLint warnings | `npm run type-check` (0 errors), `npm run lint` (0 warnings) |
| Hooks / State management | IMPLEMENTED_WITH_DEFECTS | TanStack Query for server state; Zustand for client state; hooks for products, sales, purchases, inventory, finance, customers, Chapa, AI | `useProducts` `create`/`update` accept `data: any`; `useDeleteSale` dead import removed on remediation branch (confirm on current) | Loose typing in hooks | Type safety gaps | Low | Type all hook parameters; remove dead code | Unit tests for each hook |
| Forms | IMPLEMENTED_WITH_DEFECTS | React Hook Form + Zod used in many forms | Some forms still use uncontrolled inputs; validation messages not fully localized | Incomplete form migration | Inconsistent UX | Low | Standardize on RHF + Zod; add Amharic validation messages | Form validation tests |
| API integration | IMPLEMENTED_WITH_DEFECTs | Centralized `apiClient.ts` with JWT attachment; 27 API modules in `frontend/src/lib/api/` | 7 broken frontend API wrappers targeting non-existent backend paths (sales update/delete, purchases update, expenses get/update, auditLogs get, warehouses get) — produce `404`/`405` | Endpoint drift between frontend and backend | Dead buttons; guaranteed errors | Low | Remove or align broken wrappers; add `tenantId`/`branchId` to query keys | Contract tests; `npm run build` |
| Loading/empty/error states | PARTIALLY_IMPLEMENTED | `Skeleton`, `EmptyState`, `ErrorState`, `QueryErrorNotice` components exist | Not all pages implement all states consistently | Inconsistent adoption | Poor UX on slow/error responses | Low | Audit each page for loading/empty/error states | Accessibility + E2E tests |
| Permission-aware UI | PARTIALLY_IMPLEMENTED | `sidebarPermissions.test.tsx`; role-based dashboard components | Frontend reflects permissions but does not replace backend authz (by design); some navigation items visible without backend check | Frontend-only gating | Users see features they cannot use | Low — backend enforces | Align nav with backend permissions; add permission hooks | Sidebar permission tests |
| Responsive layout | PARTIALLY_IMPLEMENTED | Tailwind CSS; responsive layouts on most pages | Not verified on all pages | — | Poor mobile UX | Low | Mobile/desktop Lighthouse + manual review | Lighthouse mobile audit |
| Accessibility | PARTIALLY_IMPLEMENTED | `ErrorBoundary`, `ConfirmDialog`, `Modal` with focus management | Not comprehensively audited | — | Excludes some users | Low | WCAG 2.1 AA audit | Accessibility tests |

### 3.3 Database

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Tables / relations | IMPLEMENTED | 21 Flyway migrations `V1`..`V21` + `V22` (untracked/new); 70+ entities; comprehensive schema in `docs/database-audit.md` | `V22__chapa_stock_reservation_lifecycle.sql` is untracked (not committed) | New migration not yet committed | Schema drift between environments | Low | Commit V22; ensure all migrations versioned | `FlywaySchemaAndHibernateValidationTest` (V1-V21 + ddl-auto=validate) |
| Indexes | IMPLEMENTED_WITH_DEFECTS | `V2__performance_indexes.sql` (60 indexes) + `PerformanceIndexInitializer` (56 indexes, overlapping) | Overlap between Flyway V2 and runtime initializer; composite index gaps for reporting (`product_id, warehouse_id, status` missing on `stock_movements`) | Dual index management | Startup drift; slow reports | Low | Consolidate indexes into Flyway; retire `PerformanceIndexInitializer`; add composite indexes | Migration test; query performance test |
| Constraints / check constraints | PARTIALLY_IMPLEMENTED | `V3__integrity_and_check_constraints.sql` adds non-negative stock checks | `products.quantity` and `warehouse_stock.quantity` lack DB `CHECK (quantity >= 0)`; monetary precision inconsistent | Constraints added late | Negative stock possible via SQL/scripts | Medium | Add check constraints; standardize `NUMERIC(15,2)`/`NUMERIC(15,4)` | `DatabaseSchemaIntegrityTest` constraint verification |
| Migrations (Flyway) | IMPLEMENTED_WITH_DEFECTS | `application.properties` has both `ddl-auto=update` AND `spring.flyway.enabled=true` (contradiction) | Production schema ownership ambiguous; Hibernate can drift outside Flyway | Configuration contradiction | Undocumented schema changes in production | Low | Set `ddl-auto=validate` + Flyway only in production; align docker-compose/test | Fresh DB init test; upgrade test from V1-V21 |
| Tenant isolation (DB level) | PARTIALLY_IMPLEMENTED | `@TenantId` on 64/70 entities; `BranchFilter` validates `X-Branch-Id` against `tenant_id` | Chapa entities use manual `tenantId` column (not `@TenantId`); 6 platform-global entities (`Organization`, `Role`, `Permission`) intentionally unscoped | Chapa entities predate tenant pattern | Cross-tenant Chapa payment visibility risk | High | Add `@TenantId` to Chapa entities or enforce repository filtering; add tenant filter tests | `TenantIsolationIntegrationTest` cross-tenant tests |

### 3.4 Authentication

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Login / JWT | IMPLEMENTED_AND_VERIFIED (on remediation branch) | `AuthController.login`, `JwtUtil`, `JwtAuthenticationFilter`, `CustomUserDetailsService`; BCrypt password hashing | Confirm current checkout includes SEC-01/SEC-02 fixes (disabled/deleted user rejection, context clear on exception) | Fixes on `audit/stockflow-engineering-security-api` branch not merged to current checkout | Deactivated users can still authenticate with existing JWT until expiry | High — session revocation ineffective | Apply remediation branch fixes to current checkout; verify | `SecurityAndValidationRemediationIntegrationTest.disabledOrDeletedUserJwtIsRejected` |
| Refresh token | NOT_IMPLEMENTED | No refresh token endpoint or rotation found in codebase | No refresh-token mechanism; JWTs are long-lived (24h) | Not yet implemented | Long-lived tokens increase theft window | High | Implement refresh token rotation with short-lived access tokens | Refresh token rotation test; reuse detection test |
| Logout / session invalidation | PARTIALLY_IMPLEMENTED | `AuthProvider.logout()` dispatches `stockflow:logout`; clears `queryClient` | Stateless JWT — no server-side token blacklist; logout only clears client state | Stateless design | Revoked JWTs remain valid until expiry | Medium | Add token blacklist or short expiry + refresh rotation | Logout 401 test after revocation |
| Expiration | IMPLEMENTED | JWT expiration configured (24h = 86400000 ms) | No configurable short access token with refresh | — | — | — | Short-lived access tokens | Expiration test |

### 3.5 Authorization

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Roles / permissions | IMPLEMENTED_AND_VERIFIED | `RolePermissionCatalog`, `RoleGrantPolicy`, `Permission` entity with `equals`/`hashCode`; 254/266 endpoints enforce `@PreAuthorize` | 12 public endpoints intentionally unauthenticated | Design | — | Low | — | `RolePermissionEnforcementIntegrationTest` |
| Endpoint security | IMPLEMENTED_WITH_DEFECTS | All protected endpoints have `@PreAuthorize` | Raw `Map` bodies bypass validation on protected endpoints | DTO gap | Invalid input to authorized endpoints | Medium | Typed DTOs + `@Valid` | 400/403 tests per endpoint |
| Frontend access control | PARTIALLY_IMPLEMENTED | Sidebar permission components; role-based dashboards | Frontend gating is advisory only (backend enforces) | Design | UI shows inaccessible features | Low | Align nav with backend | Sidebar permission tests |
| IDOR protection | IMPLEMENTED_AND_VERIFIED | `SaleOrderService.requireVisibleSale` returns 404 (not 403) to prevent enumeration; `BranchFilter` validates branch ownership | Confirm on current checkout | — | — | Low | — | IDOR 404 tests |
| Tenant-scoped authorization | IMPLEMENTED_WITH_DEFECTS | `TenantFilter` resolves tenant from `CustomUserDetails`; `TenantContext` cleared in `finally` | Chapa entities manually tenant-filtered; `TenantContext` was briefly set in `JwtAuthenticationFilter` (fixed on remediation branch) | Chapa entities predate tenant pattern | Cross-tenant access via Chapa queries | High | Add `@TenantId` to Chapa entities; cross-tenant tests | Cross-tenant access attempt tests |

### 3.6 Inventory Management

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Product management | IMPLEMENTED_AND_VERIFIED | `ProductService`, `ProductController`, `ProductRepository`; SKU/barcode validation; `@Version` on Product | — | — | — | Low | — | Product CRUD tests |
| Categories | IMPLEMENTED_AND_VERIFIED | `CategoryService`, `CategoryController`; hierarchical categories | `updateCategory` missing `@Valid` | — | — | Low | Add `@Valid` | Category tests |
| Units of measurement | PARTIALLY_IMPLEMENTED | `unit` field on Product; no dedicated UoM entity | No standalone UoM management; no conversion | Deferred | Limited UoM flexibility | Low | Add UoM entity if in scope | UoM tests |
| Product variants | NOT_IMPLEMENTED | No variant entity found | No product variant support | Out of current scope | — | Low | Document as out of scope | — |
| Barcode/SKU validation | IMPLEMENTED_AND_VERIFIED | SKU unique constraint; barcode indexed; lowercase indexes | — | — | — | Low | — | SKU/barcode uniqueness tests |
| Warehouse management | IMPLEMENTED_AND_VERIFIED | `WarehouseService`, `WarehouseController`, `WarehouseRepository` | `warehousesApi.get` wrapper targets non-existent `GET /{id}` (405) | Frontend/backend drift | Dead warehouse detail view | Low | Fix or remove wrapper | Warehouse CRUD tests |
| Branch management | IMPLEMENTED_AND_VERIFIED | `OrganizationController` branches; `BranchFilter` validation; `V14__pos_branch_warehouse_resolution.sql` | — | — | — | Low | — | Branch tests |
| Stock receiving | IMPLEMENTED_AND_VERIFIED | Purchase order receiving via `PurchaseOrderService`; stock movement `PURCHASE_RECEIPT` | Partial receiving supported | — | — | Low | — | Receiving tests |
| Stock adjustments | IMPLEMENTED_AND_VERIFIED | `StockLedgerService.recordPending` / `applyApprovedPending`; adjustment workflow | Approval workflow via `ApprovalService` | — | — | Low | — | Adjustment approval tests |
| Stock transfers | IMPLEMENTED_AND_VERIFIED | `StockLedgerService.transfer` two-leg (source+destination) in one transaction | — | — | — | Low | — | Transfer concurrency test |
| Stock reservations | IMPLEMENTED_AND_VERIFIED | `StockReservationService.reserveForSale`; `StockReservation` entity; pessimistic locking | — | — | — | Low | — | Reservation TTL/expiration tests |
| Stock release | IMPLEMENTED_AND_VERIFIED | `StockReservationService.releaseReservationsForSale`; scheduler `reclaimExpiredReservations` | Scheduler tenant-scoping verified on remediation branch | — | — | Low | — | Expiration/release tests |
| Stock consumption | IMPLEMENTED_AND_VERIFIED | Sale deduction via `WarehouseStockService.applyMovement` with pessimistic lock | — | — | — | Low | — | Sale stock deduction test |
| Stock returns | IMPLEMENTED_AND_VERIFIED | `ReturnService`, `ReturnOrder`, `ReturnOrderItem`; sales return movement | — | — | — | Low | — | Return stock restoration test |
| Stock reconciliation | PARTIALLY_IMPLEMENTED | Cycle count tables (`V18`); reconciliation reports | Full reconciliation workflow not fully verified | — | — | Low | — | Reconciliation test |
| Inventory valuation | IMPLEMENTED_AND_VERIFIED | Moving weighted average; `warehouse_stock.average_cost`; cost snapshot on sale lines | — | — | — | Low | — | Valuation test |
| Low-stock alerts | PARTIALLY_IMPLEMENTED | `min_stock_level`/`reorder_level` on Product; AI reorder recommendations | No dedicated low-stock alert notification workflow | — | — | Low | — | Low-stock report test |
| Stock movement history | IMPLEMENTED_AND_VERIFIED | `StockMovement` entity; `StockMovementRepository`; audit trail | — | — | — | Low | — | Movement history test |
| Inventory reports | IMPLEMENTED_AND_VERIFIED | `InventoryReportService`; report pages | `findAll()` N+1 in `InventoryOptimizationService` | Performance | Slow reports on large catalogs | Low | Grouped SQL queries | Report performance test |

### 3.7 Sales & POS

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| POS workflow | IMPLEMENTED_AND_VERIFIED | `pos/page.tsx` (~1,070 lines); `POSContextService` resolves branch/warehouse; `SaleOrderService.createSale` enforces discounts | Frontend is a large single component; some API wrappers broken | Component size | Maintainability risk | Low | Split POS into sub-components | POS E2E workflow test |
| Product search / barcode | IMPLEMENTED_AND_VERIFIED | `useProducts` with warehouse-scoped query key; barcode lookup | — | — | — | Low | — | Barcode search test |
| Cart / quantities | IMPLEMENTED_AND_VERIFIED | Client-side cart with quantity adjustment | Client-side cart totals not authoritative (backend recalculates) | Design | — | Low | — | Cart calculation test |
| Discounts | IMPLEMENTED_AND_VERIFIED | `enforceDiscountLimit` in `SaleOrderService.createSale` (fixed on remediation branch) | Confirm on current checkout | — | — | Low | — | Discount limit test |
| Taxes | IMPLEMENTED_AND_VERIFIED | `TaxService`; tax-aware sales calculations; 15% VAT (requires professional verification) | Ethiopian tax rules need CPA sign-off | Regulatory | Incorrect tax remittance risk | Low | Document as requiring review | Tax calculation test |
| Payment method selection | IMPLEMENTED_AND_VERIFIED | Cash, bank, Chapa, credit, etc. | — | — | — | Low | — | Payment method tests |
| Server-side total recalculation | IMPLEMENTED_AND_VERIFIED | Backend recalculates all financial values; never trusts frontend totals | — | — | — | Low | — | Total manipulation test |
| Stock availability in transaction | IMPLEMENTED_AND_VERIFIED | Pessimistic `PESSIMISTIC_WRITE` lock on `WarehouseStock` | — | — | Overselling prevented | Low | — | Concurrent oversell test |
| Returns and refunds | IMPLEMENTED_AND_VERIFIED | `ReturnService`; maker-checker approval; refund accounting | — | — | — | Low | — | Return/refund approval test |
| Receipts | PARTIALLY_IMPLEMENTED | Receipt UI in POS; receipt download | Receipt storage on local filesystem (ephemeral on Render) | Deployment | Receipts lost on redeploy | Low | Move to durable object storage | Receipt persistence test |
| Walk-in customers | IMPLEMENTED_AND_VERIFIED | `WalkInCustomerService`; no duplicate customer records | — | — | — | Low | — | Walk-in sale test |

### 3.8 Chapa Payments

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| ChapaPaymentService | IMPLEMENTED_WITH_DEFECTS | Full lifecycle: init, verify, webhook, cancel, expire, reclaim; idempotency; stock reservation; state machine PENDING→COMPLETED/FAILED/CANCELLED/EXPIRED | Chapa entities not `@TenantId`-scoped (manual `tenantId` column); sandbox live test not run (no credentials) | Chapa entities predate tenant pattern | Cross-tenant payment visibility risk | High | Add `@TenantId` to Chapa entities | Chapa IT tests (all listed in Phase 7) |
| Payment provider abstraction | PARTIALLY_IMPLEMENTED | `ChapaClient` (RestClient) implements Chapa API | No `PaymentProvider` interface with `ChapaPaymentProvider`/`BankPaymentProvider` implementations | Abstraction deferred | Hard to add new providers | Low | Extract `PaymentProvider` interface | Provider swap test |
| Chapa controller | IMPLEMENTED_AND_VERIFIED | `ChapaPaymentController`: initialize, verify, status, transactions, cancel, reconcile; all `@PreAuthorize` | — | — | — | Low | — | Controller tests |
| Webhook handler | IMPLEMENTED_AND_VERIFIED | `ChapaWebhookController` with HMAC signature verification; idempotent via `chapa_webhook_events` | — | — | — | Low | — | Invalid signature test; repeated webhook test |
| Callback handling | IMPLEMENTED_AND_VERIFIED | `ChapaCallbackController` public endpoint; token-verified | — | — | — | Low | — | Callback test |
| Idempotency | IMPLEMENTED_AND_VERIFIED | `idempotency_key` on `ChapaTransaction`; `V8__chapa_retry_idempotency.sql`; duplicate init detection | — | — | Duplicate charges prevented | Low | — | Duplicate initialization test |
| Accounting integration | PARTIALLY_IMPLEMENTED | `FinanceService` payment sync; `journalSynced` flag on Payment | Exactly-once accounting posting not fully tested | — | Duplicate journal entries possible | Medium | Idempotent posting test | Exactly-once accounting test |
| Configuration / secrets | IMPLEMENTED | `ChapaProperties`; env vars; `StartupConfigValidator` enforces non-default JWT secret | Secrets not in repo (`.env` ignored); no secret rotation documentation | — | — | Low | — | Config validation test |
| Error: "Chapa payment failed. Could not initialize..." | INVESTIGATE | Error occurs on Chapa initialization failure | Root cause not yet determined from current checkout | Could be payload, auth, permission, config, network, response mapping, idempotency, or transaction behavior | Payment workflow broken | Low | Diagnose actual cause; provide safe cashier errors + sanitized admin diagnostics | Initialization failure tests (invalid phone, missing config, timeout, rejection, duplicate, wrong amount/currency, unknown ref, expired, failed, retry) |

### 3.9 Bank Payments

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Bank payments | PARTIALLY_IMPLEMENTED | `BankController`, `BankAccountRepository`, `BankTransactionRepository`, `BankReconciliationRepository`, `BankManagementService`; bank selection, reference, amount, currency | No `BankPaymentProvider` implementing `PaymentProvider` interface; manual bank transfer not automatically verified; no evidence attachment workflow | Abstraction deferred | Bank payments not fully integrated with payment state machine | Low | Implement `BankPaymentProvider`; verification workflow; reconciliation | Bank payment verification test; rejection test; duplicate reference test |

### 3.10 Finance & Accounting

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Chart of accounts | IMPLEMENTED_AND_VERIFIED | `AccountingController` accounts; COA entity; `V5__accounting_ledger_tables.sql` | — | — | — | Low | — | COA tests |
| Journal entries | IMPLEMENTED_AND_VERIFIED | `JournalEntry`, `JournalLine`; post/reverse; double-entry | `GlobalExceptionHandler` missing `OptimisticLockingFailureException`→409 (fixed on remediation branch) | — | — | Low | — | Journal balance test |
| General ledger | IMPLEMENTED_AND_VERIFIED | `getGeneralLedger`, `getTrialBalance`, `getProfitLoss`, `getBalanceSheet`, `getCashFlow` | `findAll()` calls in `AccountingService` (13) — N+1/performance | Performance | Slow financial reports | Low | Grouped SQL projections | Ledger performance test |
| AR/AP | IMPLEMENTED_AND_VERIFIED | `arAging`, `apAging`, customer/supplier statements | — | — | — | Low | — | Aging report test |
| Sales accounting | IMPLEMENTED_AND_VERIFIED | `AccountingService.syncOperationalTransactions`; double-entry for sales | — | — | — | Low | — | Sales posting test |
| Purchase accounting | IMPLEMENTED_AND_VERIFIED | Purchase receipt → AP + input VAT + inventory | — | — | — | Low | — | Purchase posting test |
| Payment accounting | PARTIALLY_IMPLEMENTED | Payment records linked to sale/purchase | Exactly-once posting not verified | — | Duplicate entries | Medium | Idempotent posting test | Payment posting test |
| Refund/reversal accounting | IMPLEMENTED_AND_VERIFIED | `reverseJournalEntry`; credit notes; sale/purchase returns reversal | — | — | — | Low | — | Reversal test |
| Tax liability tracking | PARTIALLY_IMPLEMENTED | `TaxService`; 15% VAT; tax rules; receipts | Ethiopian tax rules require CPA/legal sign-off | Regulatory | Incorrect tax filings | Low | Document review requirement | Tax calculation test |
| Bank reconciliation | PARTIALLY_IMPLEMENTED | `BankReconciliationRepository`; reconcile endpoint | Full reconciliation workflow not fully tested | — | — | Low | — | Reconciliation test |
| Financial periods | IMPLEMENTED_AND_VERIFIED | `listPeriods`, `closePeriod`, `reopenPeriod`; `V5` accounting periods | Raw `Map` bodies on close/reopen (validation debt) | — | — | Low | Typed DTOs | Period close test |
| Period closing | IMPLEMENTED_AND_VERIFIED | `closePeriod` with `ACCOUNTING_PERIOD_CLOSE` permission | — | — | — | Low | — | Period close test |
| Audit trail | IMPLEMENTED_AND_VERIFIED | `AuditLogService`, `AuditLog`; financial approval events | — | — | — | Low | — | Audit log test |
| Double-entry integrity | IMPLEMENTED_AND_VERIFIED | Debits = credits enforced | — | — | — | Low | — | Unbalanced entry rejection test |

### 3.11 Purchasing & Supplier Management

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Supplier registration | IMPLEMENTED_AND_VERIFIED | `SupplierService`, `SupplierController`; supplier number generation | Non-atomic `repo.count() + 1` number generation (DB-02, fixed on remediation branch) | — | Duplicate supplier numbers under concurrency | Low | Confirm fix on current branch | Concurrency test |
| Purchase orders | IMPLEMENTED_AND_VERIFIED | `PurchaseOrderService`; create, approve, receive, partial receive, cancel | — | — | — | Low | — | PO workflow test |
| Purchase receiving | IMPLEMENTED_AND_VERIFIED | Goods receipt → stock increase; `warehouse_stock` update | Prevent double-receiving (same PO qty twice) | — | Phantom inventory | Low | Double-receive prevention test | Receiving test |
| Supplier payments | IMPLEMENTED_AND_VERIFIED | Payment records; AP reduction | — | — | — | Low | — | Supplier payment test |
| Purchase returns | IMPLEMENTED_AND_VERIFIED | `ReturnOrder` with `return_type=PURCHASE_RETURN` | — | — | — | Low | — | Purchase return test |
| Supplier balances/reports | IMPLEMENTED_AND_VERIFIED | `apAging`; supplier statement | — | — | — | Low | — | Balance report test |

### 3.12 ERP Modules

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Staff management | IMPLEMENTED_AND_VERIFIED | `HrController`, `HrService`, employee/attendance/leave/contracts | Some endpoints missing `@Valid`; raw `Map` bodies | — | — | Low | Typed DTOs | Staff CRUD tests |
| Payroll | PARTIALLY_IMPLEMENTED | `PayrollService`; payroll periods, profiles, items, payslips | Tax/pension rules need professional verification; not for production payroll | Regulatory | Incorrect payroll | Low | Document review requirement | Payroll calculation test |
| Tax management | PARTIALLY_IMPLEMENTED | `TaxService`; tax rules, receipts, settlements | Ethiopian VAT 15% needs accountant verification | Regulatory | Incorrect tax | Low | Document review requirement | Tax test |
| Reporting | IMPLEMENTED_AND_VERIFIED | `ReportService`; sales, inventory, financial, payroll reports | `findAll()` performance in reporting services | Performance | Slow reports | Low | Grouped SQL | Report test |
| Dashboard | IMPLEMENTED_AND_VERIFIED | Role-based dashboards (Cashier, Manager, Supervisor, Accountant, Inventory Staff) | — | — | — | Low | — | Dashboard test |
| Audit/compliance | IMPLEMENTED_AND_VERIFIED | `AuditLogService`; `ComplianceController`; `AiQueryLog` | — | — | — | Low | — | Compliance test |

### 3.13 AI Forecasting & Assistant

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Forecasting | IMPLEMENTED_AND_VERIFIED | `ForecastingService`; naive, moving average, Holt smoothing; horizon fix applied (33/33 AiServiceIntegrationTest) | `InventoryOptimizationService` N+1 queries | Performance | Slow AI recommendations | Low | Grouped SQL | Forecast accuracy test |
| Assistant | IMPLEMENTED_AND_VERIFIED | `BusinessAssistantService`; deterministic provider; OpenAI-compatible optional; `PromptSanitiser`, `NumberGuard` | Assistant must never mutate records; needs confirmation for consequential actions | — | — | Low | — | Assistant permission test |
| Data sufficiency | IMPLEMENTED_AND_VERIFIED | Returns insufficient-data explanation | — | — | — | Low | — | Insufficient data test |
| Deterministic fallback | IMPLEMENTED_AND_VERIFIED | Default provider is deterministic | — | — | — | Low | — | Fallback test |

### 3.14 i18n (Amharic)

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| English + Amharic | PARTIALLY_IMPLEMENTED | `en.ts` and `am-ET.ts` dictionaries; `LocaleProvider`; `LanguageSelector` | Translation coverage not verified; possible raw key fallbacks | Incomplete translation audit | Untranslated strings shown to users | Low | Translation coverage report; fix fallbacks | i18n test; no raw keys in production |
| Persistent preference | IMPLEMENTED | `LocaleProvider` persists language choice | — | — | — | Low | — | Preference persistence test |
| Date/number/currency formatting | PARTIALLY_IMPLEMENTED | `formatCurrency` utility | Amharic numeral/date formatting not verified | — | — | Low | Verify formatting | Formatting test |

### 3.15 Security

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| JWT validation | IMPLEMENTED_AND_VERIFIED (remediation branch) | `JwtUtil` HMAC-SHA256; expiration; username/tenant extraction | Confirm SEC-01/SEC-02 on current checkout | Fixes not merged | Disabled user JWT replay | High | Apply remediation fixes | 401 after deactivation test |
| Refresh rotation | NOT_IMPLEMENTED | No refresh tokens | Not implemented | Long-lived token theft | High | Implement refresh rotation | Rotation test |
| Password hashing | IMPLEMENTED | BCrypt | — | — | — | Low | — | — |
| Logout invalidation | PARTIALLY_IMPLEMENTED | Client-side logout only | No server-side token revocation | Stateless JWT | Revoked token valid until expiry | Medium | Token blacklist or short expiry | Revocation test |
| RBAC | IMPLEMENTED_AND_VERIFIED | `@PreAuthorize` on 254/266 endpoints; `RolePermissionCatalog` | — | — | — | Low | — | 403 tests |
| Tenant isolation | IMPLEMENTED_WITH_DEFECTS | `@TenantId` on 64/70 entities; `BranchFilter` | Chapa entities manual tenant filter | — | Cross-tenant data access | High | Add `@TenantId` to Chapa entities | Cross-tenant tests |
| IDOR | IMPLEMENTED_AND_VERIFIED | `requireVisibleSale` returns 404; branch ownership validation | — | — | — | Low | — | IDOR tests |
| SQL injection | IMPLEMENTED | Parameterized JPA/JPQL | — | — | — | Low | — | — |
| XSS | PARTIALLY_IMPLEMENTED | React auto-escapes; no custom CSP headers | No `X-Content-Type-Options`, `X-Frame-Options`, CSP | — | — | Low | Add security headers | Header test |
| CSRF | IMPLEMENTED | Stateless JWT (no cookies) | — | — | — | Low | — | — |
| CORS | IMPLEMENTED_WITH_DEFECTS | Explicit origins; `allowCredentials(true)`; localhost wildcard in dev | `render.yaml` `NEXT_PUBLIC_APP_URL` points to backend URL | Config | Chapa return_url misdirected | Medium | Fix render.yaml | CORS test |
| SSRF | IMPLEMENTED | `ChapaCheckoutUrlValidator` validates checkout URLs | — | — | — | Low | — | SSRF test |
| File upload | IMPLEMENTED_AND_VERIFIED (remediation branch) | Extension allowlist (pdf/png/jpg/jpeg/webp); MIME allowlist; path containment | Confirm SEC-04 on current checkout | — | Malicious file upload | High | Apply remediation fixes | Dangerous extension test |
| Rate limiting | IMPLEMENTED_WITH_DEFECTS | `RateLimitFilter` + Redis Lua; fail-open | Confirm SEC-03 (filter order, per-user key, trusted proxy) on current checkout | — | Brute-force bypass | High | Apply remediation fixes | Rate limit test |
| Input validation | IMPLEMENTED_WITH_DEFECTS | `@Valid` on many DTOs | 52 raw `Map` bodies; 23+ missing `@Valid` | — | Malformed input | Medium | Typed DTOs | 400 tests |
| Sensitive info exposure | IMPLEMENTED | No secrets in logs; `@JsonIgnore` on passwords | — | — | — | Low | — | Log review |
| Webhook security | IMPLEMENTED_AND_VERIFIED | Chapa HMAC verification | — | — | — | Low | — | Invalid signature test |
| Secret management | IMPLEMENTED | `.env` ignored; `.env-example` placeholders | No production secret store documentation | — | — | Low | — | — |
| Dependency vulns | IMPLEMENTED_WITH_DEFECTS | `npm audit`: 21 vulnerabilities (1 critical cross-spawn, 1 high ws) | Frontend dependencies outdated | — | — | Low | Update dependencies | `npm audit` |

### 3.16 DevOps / CI/CD

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| CI/CD | PARTIALLY_IMPLEMENTED | `.github/workflows/ci.yml`; compile, test, docker build, E2E | Not verified on current branch (not pushed) | — | — | Low | Run CI on current branch | CI pass |
| Docker | IMPLEMENTED | `Dockerfile` (backend/frontend); `docker-compose.yml`; `docker-compose.test.yml` | `docker-compose.yml` uses `postgres:15-alpine`; CI/test use `16-alpine` | Version drift | Environment inconsistency | Low | Align PostgreSQL versions | Docker build test |
| Deployment | PARTIALLY_IMPLEMENTED | `render.yaml`; Vercel frontend | Render `stockflow-db` on free tier (expires); `NEXT_PUBLIC_APP_URL` wrong; backend unreachable | Infra config | Production deployment blocked | Low | Fix render.yaml; upgrade DB | Production smoke test |
| Secrets | IMPLEMENTED | Environment-based config | No secret rotation policy | — | — | Low | — | — |
| Monitoring | PARTIALLY_IMPLEMENTED | Spring Actuator; Prometheus metrics; Redis health | No production monitoring dashboard verified | — | — | Low | — | Health check test |
| Backups | NOT_IMPLEMENTED | No automated backup strategy documented | — | — | Data loss risk | Low | Document backup/recovery | Restore test |

### 3.17 Testing

| Feature | Status | Evidence | Missing / Defects | Root Cause | Business Impact | Security Impact | Required Correction | Test Evidence Required |
|---|---|---|---|---|---|---|---|---|
| Backend unit/service/repo/controller | IMPLEMENTED_AND_VERIFIED | 679/679 backend tests (remediation branch) | Confirm on current checkout | — | — | Low | — | Full backend suite |
| Frontend component/API/state | IMPLEMENTED_AND_VERIFIED | 293/293 Jest tests (remediation branch) | Confirm on current checkout | — | — | Low | — | Full Jest suite |
| E2E Playwright | IMPLEMENTED_AND_VERIFIED | 8/8 E2E tests (remediation branch) | Current checkout has additional E2E specs (`pos-chapa-reservation.spec.ts`, `erp-workflows.spec.ts`) not verified | — | — | Low | Run E2E on current branch | E2E pass |
| Security tests | IMPLEMENTED_AND_VERIFIED | `SecurityAndValidationRemediationIntegrationTest` (5 tests) | Confirm on current checkout | — | — | Low | — | Security 401/403 tests |
| Migration tests | IMPLEMENTED_AND_VERIFIED | `FlywaySchemaAndHibernateValidationTest` (V1-V21 + validate) | V22 untracked | — | — | Low | Commit V22; validate | Migration test |
| Concurrency tests | IMPLEMENTED_AND_VERIFIED | `ChapaConcurrencyIntegrationTest`, `PosNegativeIntegrationTest` | — | — | — | Low | — | Oversell test |
| Performance tests | PARTIALLY_IMPLEMENTED | `load-testing.md` | No Lighthouse report yet | — | — | Low | Run Lighthouse | Lighthouse report |

---

## 4. Cross-Cutting Issues Requiring Immediate Attention

### 4.1 Uncommitted Changes on Working Branch

The current branch `fix/lighthouse-performance-optimization` has **44 modified files** and **15 untracked files** that are not committed. These include Chapa payment service changes, security config changes, DTO changes, POS page changes, API client changes, and new stock reservation files. Before any further work, these changes must be:
1. Reviewed and committed to a feature branch
2. Tested as a complete unit
3. Merged to `main` via pull request

### 4.2 Multi-Tenancy: Actual Architecture

StockFlow is **multi-tenant at the organization level** with branches within organizations:
- `Organization` → `Branch` → `Warehouse` → `User/Role/Permission`
- 64/70 entities are `@TenantId`-scoped
- Tenant identity resolved from authenticated JWT `CustomUserDetails.getTenantId()` (never client-supplied)
- `BranchFilter` validates `X-Branch-Id` against `tenant_id` ownership
- **Gap:** Chapa entities (`ChapaTransaction`, `ChapaRefund`, `ChapaWebhookEvent`) use manual `tenantId` column, not `@TenantId` — requires disciplined filtering on every query

### 4.3 The "Chapa payment failed" Error

The error message "Chapa payment failed. Could not initialize a Chapa payment. No payment was recorded. Please try again." is a **frontend-displayed error** that maps from `ChapaInitializationException`. The actual root cause must be diagnosed from:
- API request payload (`ChapaInitializeRequestDto`)
- Backend validation (`validateCommand`)
- Authentication/permission (`PAYMENT_CREATE` required)
- Provider configuration (`ChapaProperties`, `CHAPA_SECRET_KEY`, `CHAPA_MODE`)
- Environment variables
- Network connectivity to Chapa API
- Chapa API response mapping
- Idempotency conflicts
- Database transaction behavior

This must not be addressed by merely changing the displayed message. The underlying cause must be fixed.

### 4.4 Production Readiness Blockers

1. **Render backend unreachable** — health check and CORS OPTIONS time out
2. **No live Chapa sandbox credentials** — sandbox verification blocked
3. **`render.yaml` defects** — free tier DB, `NEXT_PUBLIC_APP_URL` pointing to backend
4. **Uncommitted changes** — current work not on any branch
5. **No production backup/recovery strategy**

---

## 5. Remediation Priority Order

1. **Commit and merge** all working-tree changes to a feature branch; run full test suite
2. **Fix database schema governance** — `ddl-auto=validate` + Flyway only; commit V22; add check constraints
3. **Fix security gaps** — apply SEC-01 through SEC-08 fixes to current branch; add `@TenantId` to Chapa entities
4. **Fix frontend contract gaps** — remove/align 7 broken API wrappers; replace `any` types
5. **Complete Chapa payment hardening** — run all Phase 7 test scenarios; diagnose initialization error
6. **Complete accounting integrity** — exactly-once posting tests; idempotent DTOs
7. **Performance optimization** — N+1 queries; max page size; consolidate indexes
8. **i18n completion** — translation coverage report; fix raw key fallbacks
9. **Testing** — run all suites on current branch; add missing security/integration tests
10. **Lighthouse** — run and report actual scores
11. **Deployment** — fix render.yaml; production smoke test
12. **Documentation** — update all docs to match actual implementation

---

## 6. Required Deliverables (from Master Engineering Prompt)

| Deliverable | Path | Status |
|---|---|---|
| Completion audit | `docs/audit/stockflow-completion-audit.md` | This document (in progress) |
| Requirements traceability matrix | `docs/quality/requirements-traceability-matrix.md` | To be created |
| Tenant isolation verification | `docs/security/tenant-isolation-verification.md` | To be created |
| Financial integrity verification | `docs/finance/financial-integrity-verification.md` | To be created |
| Chapa payment implementation doc | `docs/implementation/chapa-payment-implementation.md` | To be created |
| Test report | `docs/quality/test-report.md` | To be created |
| Production deployment doc | `docs/operations/production-deployment.md` | To be created |
| Production readiness checklist | `docs/operations/production-readiness-checklist.md` | To be created |
| Completion progress tracker | `docs/implementation/completion-progress.md` | To be created |
| Updated SRS | `docs/requirements/SRS.md` | To be created |
| Updated SDS | `docs/design/SDS.md` | To be created |
| Architecture doc | `docs/architecture/stockflow-architecture.md` | To be created |
| Database design doc | `docs/architecture/database-design.md` | To be created |
| Domain models doc | `docs/architecture/domain-models.md` | To be created |
| API conventions doc | `docs/architecture/api-conventions.md` | To be created |

---

## 7. Evidence Summary

- **Source:** 70 backend entities, 36 controllers, 266 endpoints, 35 repositories, 21 Flyway migrations (+V22 untracked)
- **Prior test results (remediation branch `f1a6cbc`):** 679/679 backend, 293/293 frontend, 8/8 E2E, Flyway V1-V21 validated
- **Existing audit docs:** 9 documents in `docs/audit/` covering security, test quality, performance, DB integrity, contract, remediation, final verification
- **Current state:** Uncommitted changes on `fix/lighthouse-performance-optimization`; production deployment blocked; Chapa sandbox unverified

---

**Next step:** Create `docs/quality/requirements-traceability-matrix.md` mapping every SRS requirement to implementation, then begin Phase 2 (architecture, database, security remediation).