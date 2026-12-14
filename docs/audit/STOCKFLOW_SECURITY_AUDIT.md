# StockFlow — Application Security Audit

- **Audited Commit SHA:** `f1a6cbc78f2ba07d2dd25064b70d7d1080e2b8f3`
- **Audit Date:** `2026-12-09`
- **Scope:** Authentication, JWT lifecycle, RBAC & privilege escalation, multi-tenant & branch isolation, input validation, file uploads, CORS/browser security, secret hygiene, and OWASP Top 10 mapping.

---

## 1. Authentication & JWT Security Analysis

### 1.1 Findings

#### `SEC-01` (HIGH) — Disabled, Suspended, or Soft-Deleted Users Can Continue Using Previously Issued JWTs
- **Location:** `backend/src/main/java/com/inventory/backend/security/JwtAuthenticationFilter.java:61-79`
- **Observed Code Behavior:**
  ```java
  UserDetails userDetails = userDetailsService.loadUserByUsername(userEmail);
  if (jwtUtil.validateToken(jwt, userDetails)) {
      UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
              userDetails, null, userDetails.getAuthorities());
      ...
      SecurityContextHolder.getContext().setAuthentication(authentication);
  }
  ```
- **Root Cause & Impact:** `CustomUserDetails` (`CustomUserDetails.java:46-55`) implements `isEnabled()` (`status == UserStatus.ACTIVE`) and `isAccountNonLocked()` (`status != UserStatus.SUSPENDED`), which `DaoAuthenticationProvider` checks during `/api/v1/auth/login`. However, `JwtAuthenticationFilter` only calls `jwtUtil.validateToken(jwt, userDetails)` (which verifies HMAC signature, expiration, and username). It never checks `userDetails.isEnabled()`, `userDetails.isAccountNonLocked()`, or `!Boolean.TRUE.equals(user.getIsDeleted())`.
- **Exploit Scenario:** An employee is terminated, deactivated (`PATCH /api/v1/users/{id}/deactivate`), suspended, or soft-deleted. Any JWT issued prior to deactivation remains accepted across all protected endpoints until `jwt.expiration` expires (24 hours = `86400000` ms).
- **Recommended Fix:** In `JwtAuthenticationFilter`, verify `userDetails.isEnabled() && userDetails.isAccountNonLocked() && !Boolean.TRUE.equals(user.getIsDeleted())` before setting `SecurityContextHolder`; otherwise call `SecurityContextHolder.clearContext()`.
- **Regression Test Required:** Integration test deactivating/suspending an authenticated user and verifying subsequent requests with their previously issued Bearer token return `401 Unauthorized`.

#### `SEC-02` (HIGH) — `TenantContext` Leaked in `JwtAuthenticationFilter` + Swallowed Exceptions without Clearing Context
- **Location:** `backend/src/main/java/com/inventory/backend/security/JwtAuthenticationFilter.java:51-85`
- **Observed Code Behavior:** Line 55 calls `TenantContext.setCurrentTenantId(tenantId)` before user authentication succeeds, and line 82 catches `Exception` and silently continues without clearing `SecurityContextHolder`. While `TenantFilter` clears `TenantContext` in `finally`, if any filter executes or short-circuits between `JwtAuthenticationFilter` and `TenantFilter` (notably `RateLimitFilter` throwing or short-circuiting), `TenantContext` could persist on the Tomcat worker thread until `TenantFilter.finally`. Also setting `TenantContext` from unverified claim order or after loading `CustomUserDetails` in `TenantFilter` duplicates responsibility cleanly owned by `TenantFilter`.
- **Recommended Fix:** Remove premature `TenantContext.setCurrentTenantId` from `JwtAuthenticationFilter` (or only rely on `TenantFilter`, which already reads `userDetails.getTenantId()` from authenticated `CustomUserDetails` and runs in `try/finally`) and call `SecurityContextHolder.clearContext()` in the catch block.

#### `SEC-03` (HIGH) — Rate-Limit Bypass via Untrusted `X-Forwarded-For` & Dead Per-User Limiting
- **Location:** `backend/src/main/java/com/inventory/backend/ratelimit/RateLimitFilter.java:119-145` & `backend/src/main/java/com/inventory/backend/security/SecurityConfig.java:176-197`
- **Observed Code Behavior:**
  1. In `SecurityConfig`, both `rateLimitFilter` and `jwtAuthFilter` are registered via `addFilterBefore(..., UsernamePasswordAuthenticationFilter.class)` in that order (`rateLimitFilter` executes **before** `jwtAuthFilter`). When `RateLimitFilter.buildKey` inspects `SecurityContextHolder.getContext().getAuthentication()`, authentication has not yet been populated.
  2. Even if populated, `RateLimitFilter.java:126` checks `auth.getPrincipal() instanceof String username`, whereas `JwtAuthenticationFilter:66` sets the principal to `CustomUserDetails` (not `String`). Thus per-user `API` and `REPORTS` rate keys (`rate:api:user:...`) are dead code and always fall back to IP.
  3. `RateLimitFilter.getClientIp()` (`135-145`) unconditionally trusts `X-Forwarded-For` / `X-Real-IP` HTTP request headers from any client without proxy trust checks (`server.forward-headers-strategy` / trusted proxy configuration), allowing an attacker to spoof `X-Forwarded-For: 1.2.3.4` on every request to bypass login (`5 req/60s`) and signup (`3 req/3600s`) brute-force limits.
- **Recommended Fix:** Extract principal identity via `CustomUserDetails` / `auth.getName()` after authentication (register `RateLimitFilter` after `JwtAuthenticationFilter` or keep pre-auth only for `/auth/**`), and gate `X-Forwarded-For` / `X-Real-IP` consumption behind an explicit trusted-proxy configuration property or Spring's `ForwardedHeaderFilter` (`server.forward-headers-strategy=framework`).

#### `SEC-04` (HIGH) — Unrestricted File Upload Extension / MIME Type & Ephemeral Disk Storage
- **Location:** `backend/src/main/java/com/inventory/backend/service/TaxService.java:370-420`
- **Observed Code Behavior:** `saveReceipt()` sanitizes `..` and `/` from filenames (preventing path traversal), and `GlobalExceptionHandler` enforces `MaxUploadSizeExceededException`, but `saveReceipt()` performs **no** MIME-type or file-extension allowlist check and **no** magic-byte validation. Any file extension (`.html`, `.svg`, `.exe`, `.sh`) can be uploaded. Furthermore, storage writes to `System.getProperty("user.home") + "/stockflow-uploads/receipts"`, which is ephemeral across container restarts/redeploys on Render/Docker.
- **Recommended Fix:** Enforce an explicit extension + MIME allowlist (`pdf`, `png`, `jpg`, `jpeg`, `webp`) and validate non-empty files in `TaxService.saveReceipt()`, and plan object-storage backing (S3/R2) for production persistence.

#### `SEC-05` (HIGH) — 52 Unconstrained `Map<String, Object>` Request Bodies & 23 DTOs Missing `@Valid`
- **Location:** `PaymentController.java:67,83,103`, `ExpenseController.java:66`, `BankController.java:30,52,77`, `ApprovalController.java`, `ReturnController.java`, `SaleOrderController.java`, `PurchaseOrderController.java`, `UserController.java`, `StaffController.java`, `TaxController.java:55,84`, `ProductController.java:62`, `CustomerController.java:44`, `SupplierController.java:44`, `CategoryController.java:49`, `AuthController.java:41`, `CrmController.java`, `HrController.java`, `ManufacturingController.java`.
- **Impact:** Raw `Map<String, Object>` payloads bypass Bean Validation (`@NotNull`, `@Positive`, `@Size`), permit undocumented keys / mass-assignment style surprises, and cause `NumberFormatException`/`NullPointerException` or `500` errors on malformed input. Additionally `TaxController.save` binds a JPA `@Entity` (`TaxRule`) directly as `@RequestBody`.

---

## 2. Authorization, RBAC & Multi-Tenancy Verification

- **Positive Controls Verified:**
  - All 36 HTTP controllers enforce `@PreAuthorize` at method level on every protected route (254/266 endpoints; the 12 unannotated mappings are intentionally public: `/api/v1/auth/login`, `/api/v1/auth/register`, `/api/v1/payments/chapa/webhook`, `/api/v1/payments/chapa/callback`, customer chatbot endpoints authenticated via `X-Chatbot-Token`, `/api/v1/dashboard/health`, and `/error`).
  - `SaleOrderService.requireVisibleSale` (`330-347`) prevents IDOR where Cashiers attempt to view or void/refund colleagues' sales (returns 404 to prevent order-ID enumeration).
  - Maker-checker controls exist via `ApprovalService.enforceMakerChecker` on voids, refunds, purchase approvals, expenses, returns, and stock adjustments.
  - Multi-tenancy uses Hibernate 6 `@TenantId` (`TenantScopedEntity` extended by 64/70 entities), configured via `HibernateTenantConfiguration` and `TenantFilter` (clears `TenantContext` in `finally`).
  - `BranchFilter` validates client-supplied `X-Branch-Id` headers against PostgreSQL (`branches.id` + `tenant_id` ownership), preventing cross-tenant branch header spoofing.
- **Gaps Found:**
  - **`SEC-06` (HIGH) — Background Retention Job Operates Only on `"default"` Tenant:** `ChatbotRetentionService.purgeExpired()` (`ChatbotRetentionService.java:71-94`) runs `@Scheduled` without establishing `TenantContext`, so expired conversations/sessions for provisioned organizations are never purged.
  - **`SEC-07` (MEDIUM) — Chatbot Customer `sessionId` Lookup Risk & Data Exposure:** Requires verifying `customerSession` tenant scoping under non-default tenant execution; `PromptSanitiser` and `NumberGuard` mitigate prompt injection/hallucinated numbers, which is a strong positive pattern.
  - **`SEC-08` (MEDIUM) — Missing Handlers for `PropertyReferenceException` & `OptimisticLockingFailureException`:** Invalid `?sort=foo` parameter or concurrent optimistic lock conflicts fall through to `GlobalExceptionHandler.handleGeneral` and return `500` instead of `400` / `409`.

---

## 3. Secret Hygiene, CORS & Browser Security

- **Git & Env Hygiene:** Verified `git log --all --oneline -- .env backend.zip` returns zero commits. `.env` is ignored in `.gitignore:3`. Redacted inspection of `.env` found 55 environment variable keys present locally (`JWT_SECRET`, `DATABASE_*`, `CHAPA_*`, `CHATBOT_*`); none appear in tracked source code.
- **CORS (`SecurityConfig.java:69-82,317-370`):** Explicit `CORS_ALLOWED_ORIGINS` is read from `app.cors.allowed-origins` (`allowCredentials(true)`). Local development patterns allow RFC-1918 LAN IPs and localhost wildcard ports (`http://localhost:*`), while production Render blueprint pins `https://yemom-inventory-system.vercel.app` (without wildcard Vercel origins).
- **CSRF & Token Storage:** Stateless JWT bearer auth (`SessionCreationPolicy.STATELESS`); frontend stores JWT in browser storage/headers (not cookie-based sessions, so CSRF is mitigated). No `X-Content-Type-Options`, `X-Frame-Options`, or explicit CSP headers are customized in Next.js or Spring beyond Spring Security defaults.

---

## 4. OWASP Top 10 Summary Matrix

| OWASP Category | Status | Evidence |
|---|---|---|
| **A01 Broken Access Control** | Partial / Medium-High | Method `@PreAuthorize`, `BranchFilter`, `requireVisibleSale` & Chapa ownership checks present; **gap**: `SEC-01` revoked/disabled JWT still valid until TTL expiry. |
| **A02 Cryptographic Failures** | Good | BCrypt passwords, HMAC-SHA256 JWT (`jjwt` 0.11.5) & Chapa webhook verification; `StartupConfigValidator` enforces non-default JWT secret outside dev/test. |
| **A03 Injection** | Good (Minor Debt) | Parameterized JPA/JPQL queries across repositories; `ExportService` neutralizes CSV formula injection (`=`, `+`, `-`, `@`); **gap**: invalid sort fields cause 500 instead of 400 (`SEC-08`). |
| **A04 Insecure Design** | Medium-High | **Gaps**: 52 unvalidated `Map<String,Object>` payloads (`SEC-05`), dead user rate limit + spoofable proxy headers (`SEC-03`). |
| **A05 Security Misconfiguration** | High | **Gaps**: `application.properties` Flyway/Hibernate ownership contradiction; `render.yaml` sets `NEXT_PUBLIC_APP_URL` to backend URL and uses expiring free PostgreSQL. |
| **A06 Vulnerable & Outdated Components** | Medium-High | `npm audit` reports **21 vulnerabilities** (1 Critical `cross-spawn`, 1 High `ws`, 18 Moderate, 1 Low) + Next 16 deprecating React 18. |
| **A07 Identification & Authentication Failures** | High | **Gaps**: `SEC-01` (disabled user JWT replay) and `SEC-03` (IP spoofing bypasses 5/min login limit). |
| **A08 Software & Data Integrity Failures** | Medium | Strong transactional stock ledger + `PESSIMISTIC_WRITE` + Chapa HMAC signature verification; **gap**: `TaxService.saveReceipt()` allows arbitrary file extensions (`SEC-04`). |
| **A09 Security Logging & Monitoring Failures** | Good | `RequestIdFilter` MDC correlation, structured `AuditLogService` (`AUTH_LOGIN_SUCCESS`, `AUTH_LOGIN_FAILED`, financial approvals), Actuator Prometheus + Redis health. |
| **A10 Server-Side Request Forgery (SSRF)** | Low Risk / Good | `ChapaCheckoutUrlValidator` validates checkout URLs (`chapaCheckoutUrl.test.ts`); AI chatbot URL configurable via server properties only. |
