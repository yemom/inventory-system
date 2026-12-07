# Backend architecture

The backend is a Spring Boot application rooted at
`com.inventory.backend`. Its packages are organized mainly by technical
responsibility, with selected cross-cutting domains (finance, AI, Chapa,
chatbot, and compliance) in their own packages.

## Source layout

```text
backend/src/main/java/com/inventory/backend/
├── BackendApplication.java
├── DataInitializer.java
├── controller/     REST controllers and endpoint authorization
├── dto/            Request, response, and projection types
├── model/          JPA entities
├── repository/     Spring Data repositories and locking queries
├── service/        ERP workflows and domain operations
├── finance/        Financial arithmetic and period-summary assembly
├── security/       JWT, user details, role/permission catalog
├── tenant/         Tenant and branch contexts and request filters
├── config/         Database, Redis, startup, and web configuration
├── exception/      Business exceptions and API exception mapping
├── filter/         Request correlation identifiers
├── ratelimit/      API rate-limiting filter and service
├── cache/          Cache service
├── ai/             Forecasting, anomaly, insight, and model services
├── chatbot/        Deterministic tools and optional provider adapters
├── compliance/     Compliance summaries and analysis
└── chapa/          Checkout, callback, webhook, and refund integration

backend/src/main/resources/
├── application.properties
├── application-chapa-sandbox.properties
├── application-chapa-live.properties
└── db/migration/   Versioned Flyway migrations and SQL support files

backend/src/test/java/com/inventory/backend/
├── integration/    PostgreSQL-backed API and workflow tests
├── security/       Authentication and authorization tests
├── service/        Domain-service tests
├── chapa/          Payment integration and lifecycle tests
└── ...             Focused tests for finance, AI, tenant, cache, and config
```

The source tree is not a strict one-package-per-ERP-module design. For example,
sales, purchasing, inventory, finance, HR, payroll, and reports each have
controllers and services in shared technical packages. The package names above
reflect the repository rather than a proposed future structure.

## HTTP and application layers

- **Controllers** map routes, bind inputs, and return DTOs. Protected
  operations declare endpoint permissions with method security.
  `ApiResponse` is the common response wrapper for many endpoints, while some
  authentication and gateway endpoints use their own response shapes.
- **DTOs** isolate API request/response data from the persistence model.
- **Services** implement business rules and coordinate multi-record updates.
  Transaction boundaries are applied to workflow methods where required.
- **Repositories** use Spring Data JPA and custom queries. Several repositories
  expose explicit row locks for concurrency-sensitive operations.
- **Models** represent organizations, branches, users, stock, trading
  documents, finance, HR, payroll, CRM, manufacturing, compliance, and AI
  metadata.

`GlobalExceptionHandler` maps validation and business failures to API errors
and avoids returning unexpected database or infrastructure details to clients.
Request IDs connect selected API responses with server-side logs.

## Authentication and authorization

`SecurityConfig` configures a stateless Spring Security chain. The JWT filter
loads the authenticated principal; passwords are verified with BCrypt, and
method security is enabled. Controllers use `@PreAuthorize` and some services
also make explicit checks for sensitive state transitions. `RolePermissionCatalog`
is the permission/role catalogue; it is not itself an authorization gate.

The tenant filter resolves a tenant identifier from the authenticated user and
sets `TenantContext` for the request. Hibernate uses that context for entities
with `@TenantId`, including `TenantScopedEntity` descendants. `BranchFilter`
validates the optional `X-Branch-Id` against an active branch in the tenant and
enforces assignment for non-super-admin users. Legacy records without a
resolved branch can follow different code paths, so the presence of these
filters is not proof of end-to-end isolation for every entity or query.

Unauthenticated routes are deliberately limited to authentication, selected
customer-chat endpoints, Chapa callback/webhook endpoints, and health probes.
Webhook authenticity is handled separately by the Chapa signature-verification
code. Review the current `SecurityConfig` and controller annotations when
adding an endpoint.

## Transactional workflows

### Inventory

`StockLedgerService` records stock movements and delegates quantity changes to
`WarehouseStockService`. Ledger posting requires an enclosing transaction;
the transfer workflow writes both warehouse legs together. Warehouse-stock
rows are locked for update, and the product-wide quantity is synchronized from
warehouse balances for existing consumers.

Receipts update weighted-average cost. Outbound movements use the current
warehouse cost, and sale lines/movement records can retain cost snapshots.
Operational shortfalls are refused; approved count/adjustment paths can clamp
the applied correction at zero and record the difference. Keep changes inside
these services so stock and its ledger remain consistent.

### Payments and finance

`FinanceService` records document-linked customer and supplier payments,
recomputes paid balances from completed payment rows, applies overpayment
checks, and can request accounting posting. The frontend does not choose the
authoritative direction, party, or completion state for these document payment
flows.

`FinancialCalculations` contains reusable arithmetic used by
`FinancialCalculationService`, which selects records and assembles period
summaries. `AccountingService` is a separate double-entry workflow with journal
entries, periods, reconciliation, and outbox-related entities. Do not infer
that every operational transaction automatically posts a complete journal
without verifying its specific service path and tests.

### Domain packages and optional integrations

- `ai/` contains statistical forecasts, anomaly detection, inventory
  recommendations, financial insights, and model/query traceability.
- `chatbot/` contains deterministic tools and provider implementations. An
  OpenAI-compatible provider is optional and is not the calculator for
  financial results.
- `compliance/` provides compliance summaries and analysis; it is decision
  support, not statutory filing or professional advice.
- `chapa/` contains hosted checkout, verification, webhook, retry/idempotency,
  and refund components. Live behavior depends on explicit environment
  configuration and must be validated against the gateway.

## Database and tests

The database schema is evolved with Flyway SQL in
`src/main/resources/db/migration/`. Migrations cover the initial schema,
constraints/indexes, tenant and branch foundations, accounting, procurement,
HR/CRM/manufacturing, and later corrective changes. Follow the established
versioned naming scheme and do not rewrite an already-applied migration.

The test tree contains unit tests and PostgreSQL-backed integration tests.
`scripts/test-backend.ps1` provisions an isolated database for local runs; see
the [testing guide](testing.md) for prerequisites and commands. The tests
provide evidence for covered paths only, not a blanket claim that every
controller, role, or accounting integration is fully verified.
