# System architecture

StockFlow is a modular web application: a Next.js frontend calls a Spring Boot
REST API, which owns business rules and persists operational records to
PostgreSQL. The application is deployed as frontend and backend processes, not
as independently versioned domain microservices.

## Runtime shape

```text
Browser
  └── Next.js App Router
        └── JSON / REST requests with bearer JWT
              └── Spring Boot API
                    ├── PostgreSQL: ERP records and Flyway-managed schema
                    ├── Redis: cache and rate-limit support
                    ├── Chapa: optional hosted checkout and payment callbacks
                    └── Compatible LLM provider: optional assistant phrasing
```

The browser-facing API URL is configured with `NEXT_PUBLIC_API_BASE_URL`.
Server-side Next.js requests can use `API_INTERNAL_BASE_URL` for an address
reachable inside the container network. The browser must use the public URL,
not a Compose-only hostname. Local Compose ports and startup instructions are
listed in the [project README](../README.md); deployment-specific settings are
in the [deployment guide](deployment.md).

Redis, Chapa, and the language-model provider are integrations, not sources of
truth for ERP records. Chapa is only used when enabled and configured. Assistant
phrasing through an external provider is optional; deterministic application
logic remains responsible for financial figures and business decisions.

## Request and data flow

1. A page in `frontend/src/app/` loads or mutates data through a domain API
   module in `frontend/src/lib/api/`, commonly called by a React Query hook.
2. The shared Axios client adds the stored bearer token and, when selected,
   `X-Branch-Id`. It handles API errors, session expiration, and safe retries
   for read-only requests.
3. Spring controllers bind HTTP requests and return API DTOs. Services validate
   and coordinate business operations; repositories query and persist JPA
   entities.
4. Flyway SQL migrations under
   `backend/src/main/resources/db/migration/` evolve the PostgreSQL schema.
   Database entities and repositories are not the public API contract.

The shared response type is `ApiResponse`, but authentication and integration
callbacks have endpoint-specific response shapes. For endpoints, inspect the
controller and DTO rather than assuming every response has an identical
envelope. The endpoint audit is a point-in-time reference, not a generated
OpenAPI contract.

## Business data flows

- **Sales and inventory:** sales workflows validate and persist orders. Stock
  mutations are coordinated through the stock-ledger and warehouse-stock
  services; those services track warehouse deltas, movement groups, stock
  availability, and moving weighted-average cost. Transfers record paired
  warehouse legs within a transaction.
- **Purchasing and payables:** purchase workflows distinguish an order from
  received goods. Receipt and payment status affect stock and outstanding
  balances through separate business operations.
- **Finance and accounting:** `FinancialCalculationService` assembles a
  period-based operational summary using `FinancialCalculations` for its
  arithmetic. `AccountingService` separately manages journal entries, periods,
  reconciliations, and accounting synchronization. The operational summary is
  not a substitute for validating the complete double-entry posting lifecycle.
- **Tax and payroll:** dedicated services calculate summaries and process
  payroll states. Their configured rules and statutory treatment require
  qualified local review; see the [tax and payroll rule register](ethiopian-tax-payroll-rule-register.md).
- **Decision support:** forecasting, anomaly detection, inventory advice,
  compliance analysis, and chatbot tools are separate from transactional
  commands. Their output must not be treated as an approval or a posted record.

For package-level responsibilities and implementation details, see the
[backend architecture](backend-architecture.md) and
[frontend architecture](frontend-architecture.md).

## Security and organization boundaries

The backend uses stateless JWT authentication, BCrypt password hashing, and
method-level permission checks. `X-Branch-Id` is an untrusted selector: the
branch filter verifies that a selected branch is active in the authenticated
user's tenant and enforces branch assignment for non-super-admin users before
setting the request's branch context. The frontend's route guards and
permission-aware navigation are usability controls, not security boundaries.

Tenant handling is implemented through a request tenant context and Hibernate
tenant identifiers on entities that use `TenantScopedEntity` (with tenant
identity also present on `User`). Not every entity uses the shared base class,
and branch filtering does not automatically prove that every repository query
is correctly scoped. Verify tenant and branch isolation for each sensitive
record type and role before production use.

## Persistence and consistency

The model is stored in PostgreSQL and represented by JPA entities and Spring
Data repositories. Flyway migrations are the schema-change history; add new
versioned migrations rather than editing migrations that have already been
applied. Constraints and indexes are defined across the migration set.

Transactional boundaries and concurrency controls are selective. For example,
stock operations lock warehouse-stock rows and some aggregate entities use
optimistic versions. Do not assume every write path has the same lock strategy:
preserve the existing service and repository workflow when changing a domain.

The warehouse-stock quantity is the per-warehouse operational balance. The
stock service also synchronizes the legacy product-wide quantity field for
existing consumers. Stock movements retain transaction context and cost
snapshots; a return, adjustment, or transfer must follow the corresponding
domain workflow rather than directly editing a product quantity.

## Verification and limitations

- Local and automated test commands are documented in
  [automated testing](testing.md). The test suite includes unit, PostgreSQL-backed
  integration, and Playwright browser coverage; a passing local run is not
  evidence of an unrun remote workflow or a live deployment.
- Tax receipt files currently use application-host local storage. Durable,
  access-controlled storage, backup, and recovery must be established for
  replaceable or multi-instance deployments.
- Tax, payroll, accounting, and financial outputs require reconciliation with
  business policy and source records. This application does not claim
  statutory certification or independent financial audit.
- Forecasts depend on the quality and volume of recorded history; they are
  estimates, not guarantees.
- The [database guide](database-design.md), [permissions guide](roles-and-permissions.md),
  [financial calculations](financial-calculations.md), and
  [business intelligence guide](intelligence.md) provide domain detail.
