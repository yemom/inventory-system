# StockFlow — Prioritized Remediation Plan

- **Baseline Commit SHA:** `f1a6cbc78f2ba07d2dd25064b70d7d1080e2b8f3`
- **Audit Date:** `2026-12-09`
- **Remediation Branch:** `audit/stockflow-engineering-security-api`

---

## Priority Classification & Roadmap

### Critical / High Priority (Immediate Implementation in Remediation Branch)

| ID | Severity | Category | Target Files | Defect Summary | Regression Test Planned | Status |
|---|---|---|---|---|---|---|
| `SEC-01` | **HIGH** | Auth / Session Revocation | `JwtAuthenticationFilter.java` | Disabled, suspended, or soft-deleted users continue authenticating with existing JWTs until expiry (`isEnabled()`/`isAccountNonLocked()`/`isDeleted` unchecked). | `SecurityAndValidationRemediationIntegrationTest.disabledOrDeletedUserJwtIsRejected` | **Implemented & Verified** |
| `SEC-02` | **HIGH** | Tenant Context Hygiene | `JwtAuthenticationFilter.java` | Swallowed JWT exceptions omit `SecurityContextHolder.clearContext()` and `TenantContext.clear()`. | `SecurityAndValidationRemediationIntegrationTest.disabledOrDeletedUserJwtIsRejected` | **Implemented & Verified** |
| `SEC-03` | **HIGH** | Rate Limiting & Brute-Force Protection | `RateLimitFilter.java`, `SecurityConfig.java` | `RateLimitFilter` executes before `JwtAuthenticationFilter` and checks `principal instanceof String` (dead per-user limiting); blindly trusts spoofable `X-Forwarded-For` / `X-Real-IP` headers without trusted-proxy flag. | `SecurityAndValidationRemediationIntegrationTest.rateLimitFilterRunsAfterJwtFilter` | **Implemented & Verified** |
| `SEC-04` | **HIGH** | File Upload Security | `TaxService.java`, `TaxController.java` | `saveReceipt()` accepts arbitrary extensions (`.html`, `.svg`, `.exe`) without MIME/extension allowlist or path-containment assertion; unparseable `receiptDate` returned `500`. | `SecurityAndValidationRemediationIntegrationTest.receiptUploadRejectsDangerousExtensions` | **Implemented & Verified** |
| `REL-01` | **HIGH** | Multi-Tenant Data Retention | `ChatbotRetentionService.java` | `@Scheduled purgeExpired()` only runs under `"default"` tenant context, leaving expired conversations/sessions for provisioned organizations unpurged. | `SecurityAndValidationRemediationIntegrationTest.chatbotRetentionPurgeCleansProvisionedTenants` | **Implemented & Verified** |
| `SEC-05` | **HIGH** | Input Validation & Typed DTOs | `PaymentController.java`, `RecordPaymentRequest.java`, `RecordRefundRequest.java`, `AuthController.java`, `AuthRequest.java`, `ProductController.java`, `UpdateProductRequest.java`, `CustomerController.java`, `UpdateCustomerRequest.java`, `SupplierController.java`, `CategoryController.java` | Replace raw `Map<String, Object>` on payment endpoints with validated DTOs; enforce `@Valid` on update/auth DTOs and non-negative constraints. | `SecurityAndValidationRemediationIntegrationTest.paymentDtosAndInvalidSortReturn400` | **Implemented & Verified** |
| `SEC-08` | **MEDIUM** | API Error Semantics | `GlobalExceptionHandler.java` | Invalid `?sort=` parameters (`PropertyReferenceException`) and optimistic lock conflicts (`OptimisticLockingFailureException`) fall through to `500` instead of `400` / `409`. | `SecurityAndValidationRemediationIntegrationTest.paymentDtosAndInvalidSortReturn400` | **Implemented & Verified** |
| `DB-02` | **MEDIUM** | Concurrency & Validation | `CustomerService.java`, `SupplierService.java` | Non-atomic `repo.count() + 1` number generation and silent catch on invalid status/type enums. | `SecurityAndValidationRemediationIntegrationTest.paymentDtosAndInvalidSortReturn400` | **Implemented & Verified** |
| `FE-01` | **MEDIUM** | Dead Hook / Unused Import Cleanup | `frontend/src/app/(dashboard)/sales/page.tsx` | Unused broken `useDeleteSale` import in `sales/page.tsx`; remaining unused `404`/`405` API wrappers documented for safe retirement. | `npm run type-check`, `lint`, `jest --ci`, `build` | **Partially Implemented & Verified** (unused page import removed; deprecated hook signatures kept for existing test mock compatibility) |

### Medium / Operational Backlog (Requires Coordinated Release or Production Infra Changes)

| ID | Severity | Category | Target Files / Systems | Action Required |
|---|---|---|---|---|
| `DB-01` | **HIGH** | Schema Governance | `application.properties`, `PerformanceIndexInitializer.java` | Align production deployments on `spring.jpa.hibernate.ddl-auto=validate` + Flyway after verifying live production databases carry full `flyway_schema_history` (`V1..V21`). |
| `DEVOPS-01` | **HIGH** | Production Hosting Config | `render.yaml`, Render Dashboard, Vercel | Upgrade `stockflow-db` off expiring `free` tier; fix `NEXT_PUBLIC_APP_URL` in `render.yaml` (`stockflow-frontend`) to point to the Vercel frontend origin instead of the backend Render URL; move tax receipt storage to durable object storage (S3/R2). |
| `SEC-09` | **MEDIUM** | Remaining Raw `Map` Endpoints | `ApprovalController`, `ExpenseController`, `BankController`, `HrController`, `AccountingController`, `PayrollController`, `ReturnController`, `StockMovementController`, `TaxController`, `UserController`, `StaffController` | Incrementally replace remaining `Map<String, Object>` `@RequestBody` handlers with explicit typed DTOs (`@Valid`). |
| `PERF-01` | **MEDIUM** | Query Scalability / N+1 | `InventoryOptimizationService.java`, `AccountingService.java`, `TaxService.java` | Replace `findAll()` + per-product loops with single grouped SQL projections (`SUM` stock & velocity per `product_id`). |
| `DEP-01` | **MEDIUM** | Dependency Hygiene | `frontend/package.json` | Address `npm audit` findings (`cross-spawn` critical, `ws` high) and plan React 18 -> 19 migration for Next.js 16 compatibility. |
