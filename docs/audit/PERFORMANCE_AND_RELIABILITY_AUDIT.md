# StockFlow — Performance, Scalability & Reliability Audit

- **Audited Commit SHA:** `f1a6cbc78f2ba07d2dd25064b70d7d1080e2b8f3`
- **Audit Date:** `2026-12-09`
- **Scope:** Query scalability, N+1 patterns, pagination bounds, connection pools, Redis caching, scheduled jobs, timeouts, idempotency, and container/Render deployment limits.

---

## 1. Scalability & Database Access Bottlenecks

### 1.1 Unbounded In-Memory `findAll()` Aggregations (`PERF-01` — MEDIUM)
Multiple backend services invoke `JpaRepository.findAll()` (within `@TenantId` scope) and aggregate/filter in JVM memory instead of bounded pagination or SQL `GROUP BY`/`SUM`:
- `AccountingService.java` (13 `findAll()` calls across COA, period listings, reporting).
- `TaxService.java` (6 `findAll()` calls for tax receipts/rules/settlements).
- `ArApCreditNoteService.java` (6 `findAll()` calls).
- `InventoryReportService.java` (3 `findAll()` calls).
- `InventoryOptimizationService.java:76,162,216` (loads all tenant products via `productRepository.findAll()`, then executes **N+1** per-product queries in loops: `forecastingService.averageDailyUnits(product.getId())` and `warehouseStockRepository.totalQuantityForProduct(product.getId())` at lines 99-100, 169-171, 222).
- `PayrollService.java` (2 `findAll()` calls).

**Impact:** While fast on small catalogs (< 500 SKUs), memory consumption and query round-trips grow linearly (`2N + 1` queries in AI inventory optimization). Batching stock sums and sales velocity into grouped SQL queries removes the N+1 bottleneck.

### 1.2 Default Spring `Pageable` Maximum Page Size (`PERF-02` — LOW-MEDIUM)
Controllers (`ProductController`, `SaleOrderController`, `PurchaseOrderController`, `CustomerController`, `SupplierController`, `UserController`, `StaffController`, `AuditLogController`, `ExpenseController`) use `@PageableDefault(size = 20)` without capping `spring.data.web.pageable.max-page-size` in `application.properties` (defaults to `2000`). Combined with unbounded CSV/PDF export memory buffering (capped at `10,000` rows in `ExportService.maxRows`), large requests allocate significant heap on small containers (`JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75.0` inside Render Free 512MB instances).

### 1.3 Dead Redis Cache Abstraction (`PERF-03` — LOW)
- `backend/src/main/java/com/inventory/backend/cache/CacheService.java` (120 lines) defines tenant-scoped Redis JSON caching helpers (`get`, `put`, `evict`), yet **zero** application services inject or call `CacheService` (only `CacheIntegrationTest` tests it).
- Redis *is* actively used in production for distributed token-bucket rate limiting (`RateLimiterService` + Lua script with fail-open fallback).

---

## 2. Background Jobs, External Integrations & Reliability

### 2.1 `ChatbotRetentionService.purgeExpired()` Tenant-Context Defect (`REL-01` — HIGH)
- **Location:** `backend/src/main/java/com/inventory/backend/chatbot/ChatbotRetentionService.java:71-94`
- **Observed Code:** `@Scheduled(cron = "0 40 2 * * *") public void purgeExpired()` runs with `TenantContext` unset (defaulting to `"default"`). Because `ChatConversation` and `ChatCustomerSession` are `@TenantId`-scoped entities, Hibernate appends `WHERE tenant_id = 'default'`, **never purging expired chat history or customer tokens belonging to any provisioned customer organization**.

### 2.2 External Payment & HTTP Timeouts (`REL-02` — GOOD)
- `ChapaProperties` configures bounded HTTP client timeouts (`connectTimeoutMs=5000`, `readTimeoutMs=15000`) and strict separation between initialization (`PENDING`), callback verification (`ChapaVerificationUnavailableException` -> `503` without marking paid), and idempotent `tx_ref` tracking (`V8__chapa_retry_idempotency.sql`).
- `DataSourceReadinessVerifier` surfaces clear network/DNS/TLS diagnostics before Hibernate startup fails on opaque dialect errors.

### 2.3 Deployment & Render Blueprint Configuration Defects (`DEVOPS-01` — HIGH)
- **`render.yaml:13-17`:** `stockflow-db` uses `plan: free` (Render Free PostgreSQL expires/is deleted 30 days after creation, unsuitable for production state).
- **`render.yaml:185-186`:** `stockflow-frontend` sets `NEXT_PUBLIC_APP_URL: https://inventory-system-vxcz.onrender.com`, which is the **backend API URL**, not the frontend Vercel origin (`https://yemom-inventory-system.vercel.app`), corrupting Chapa `return_url` redirects when built via Render's blueprint.
- **`backend/src/main/resources/application-test.properties` vs `application.properties`:** `application.properties` leaves `spring.flyway.enabled=true` and `ddl-auto=update` simultaneously, while `PerformanceIndexInitializer` executes an extra 56 DDL statements asynchronously after startup (`ApplicationReadyEvent`).
