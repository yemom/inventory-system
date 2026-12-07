# StockFlow

**An ERP-style inventory and operations application for sales, purchasing,
finance, and business workflows.**

StockFlow brings inventory, point of sale, purchasing, payments, accounting,
CRM, manufacturing, workforce, and reporting workflows together through a
Next.js web application and Spring Boot REST API. This README describes
capabilities represented in the current code; it does not claim that every
workflow is fully verified for production use.

[Repository](https://github.com/yemom/inventory-system) |
[Web application](https://yemom-inventory-system.vercel.app/)

> The repository is the source of truth for implementation. A configured
> deployment or historical report is not, by itself, evidence that a production
> environment is healthy or ready for business use.

## ERP modules and how they connect

The backend is the source of truth for business records and calculations. The
following workflows are represented in the current controllers and services;
see the linked guides for details and known limits.

| Module | What is implemented | How it connects |
|---|---|---|
| Organization and access | Organization provisioning, branches, users, roles, permissions, and branch settings. | Server-side authorization controls access to the other modules; verify the intended tenant and branch boundaries for each deployment. |
| CRM and sales pipeline | Leads, lead status, opportunities, quotations, conversion of a quotation to a sale, and manually recorded commission payouts. | A converted quotation becomes a sales transaction and follows the sales, inventory, and payment rules. |
| Products and inventory | Product and category records, warehouses, per-warehouse stock, stock movements, transfers, adjustments, and production stock movements. | Receipts add stock; sales and manufacturing consume it; transfers record both sides. Adjustments and counts can require a separate approval. |
| Purchasing and suppliers | Purchase orders, approval, full or partial receiving, outstanding-order views, and purchase returns. | Receiving posts stock movements and updates received-order balances; an order is not treated as received stock before goods arrive. |
| Sales and returns | Point-of-sale and sales orders, sale-time cost snapshots, customer returns, void/refund requests, and approval flows. | Sales affect inventory and receivables; returns change stock and financial records only after approval. |
| Payments and finance | Payments recorded against sales or purchase orders, customer refunds, expenses with approval, receivables, payables, and cash-flow summaries. | Completed payments feed cash reporting. Document-linked payments update the related balance instead of trusting a client-supplied payment status. |
| Accounting | Accounts, journal creation/posting/reversal, operational transaction synchronization, ledger and financial statements, reconciliation, and period close/reopen. | Sales, receipts, payments, returns, payroll, and tax settlements can feed accounting entries; review mappings and reconciliation results before relying on the ledger. |
| Tax | Period summaries and transaction drill-downs, configurable tax rules, receipt estimates/uploads, and tax settlements. | Summaries use tax data recorded on transactions; missing or ambiguous tax snapshots remain unclassified. Settlements create payment records and can post accounting entries. |
| HR and payroll | Attendance, leave, contracts, payroll profiles and periods, finalization, payslips, and payroll payment. | Finalization requires applicable employment-tax and pension rules to be verified and records the rule version used. |
| Compliance | Compliance summaries and permission-gated analysis/assistant endpoints. | Analysis reads business summaries and is decision support, not a substitute for professional review or statutory filing. |
| Manufacturing | Bills of material and production orders with planned, in-progress, completed, and cancelled states. | Completion consumes component quantities and records finished goods through the stock ledger. |
| Reporting and analytics | Operational and financial reports, forecasts, anomaly signals, and inventory recommendations. | Financial figures are computed by backend services. Analytics are decision support and do not authorize or execute business transactions. |
| Integrations | Chapa hosted checkout and optional OpenAI-compatible assistant phrasing. | Chapa availability depends on environment credentials and callback configuration. Optional language-model phrasing is not the source of financial calculations. |

Typical record flows:

```text
CRM quotation ──convert──> sales order ──> stock ledger + customer balance
Purchase order ──receive──> warehouse stock + supplier balance
Sales / purchase return ──approve──> stock and financial reversal
Document payment ──> payment ledger ──> cash-flow and accounting reports
Tax settlement ──> payment + accounting; payroll finalize/pay ──> accrual/disbursement entries
```

For detailed formulas, stock rules, architecture, and access boundaries, see
[financial calculations](docs/financial-calculations.md),
[system architecture](docs/architecture.md),
[backend architecture](docs/backend-architecture.md),
[frontend architecture](docs/frontend-architecture.md), and
[roles and permissions](docs/roles-and-permissions.md).

## Architecture

```text
Browser
  |
  v
Next.js frontend
  |  REST /api/v1, JWT bearer authentication
  v
Spring Boot API
  |-- PostgreSQL: business records and Flyway-managed schema
  |-- Redis: cache and rate-limiting support
  |-- Chapa: optional hosted-payment integration
  `-- Optional LLM: phrasing layer for already-computed assistant results
```

The backend applies business validation, financial calculations, and inventory
mutations. Protected controller endpoints use server-side permission checks;
frontend navigation is not an authorization boundary. Organization and branch
records exist, but isolation must be validated for the exact roles, data paths,
and deployment configuration before production use. Statistical forecasting
and operational analytics run in the application; an external language model
is optional and is not the source of financial calculations.

### Technology

| Component | Current project configuration |
|---|---|
| Backend | Java 17, Spring Boot 3.5.x, Maven Wrapper |
| Frontend | Next.js 16, React 18, TypeScript |
| Runtime database | PostgreSQL 15 in the main Docker Compose stack |
| Test database | PostgreSQL 16 for disposable integration and E2E runs |
| Cache | Redis 7 |
| Browser testing | Playwright with the Google Chrome channel |
| CI/CD | GitHub Actions, Docker, and GitHub Container Registry |

See the package manifests and deployment configuration for exact dependency
versions and service settings.

## Repository layout

The tree below highlights the main source and delivery boundaries; it is not
an exhaustive listing of every file.

```text
.
├── backend/
│   ├── pom.xml                 Maven build and dependency configuration
│   ├── Dockerfile              Backend image build
│   └── src/
│       ├── main/
│       │   ├── java/com/inventory/backend/
│       │   │   ├── controller/   REST endpoints
│       │   │   ├── dto/          API request and response types
│       │   │   ├── model/        JPA entities
│       │   │   ├── repository/   Spring Data persistence queries
│       │   │   ├── service/      ERP workflows and business operations
│       │   │   ├── finance/      Financial calculations and summaries
│       │   │   ├── security/     JWT authentication and permissions
│       │   │   ├── tenant/       Tenant and branch request contexts
│       │   │   ├── ai/           Forecasting and business insights
│       │   │   ├── chatbot/      Assistant tools and provider adapters
│       │   │   ├── chapa/        Hosted payment integration
│       │   │   ├── compliance/   Compliance analysis
│       │   │   └── config/       Application and infrastructure config
│       │   └── resources/db/migration/  Versioned Flyway SQL
│       └── test/java/            Unit and integration tests
├── frontend/
│   ├── package.json            Frontend scripts and dependencies
│   ├── Dockerfile              Standalone Next.js image build
│   ├── next.config.js          Next.js build and runtime configuration
│   ├── playwright.config.ts    Chrome E2E configuration
│   ├── src/
│   │   ├── app/                  Next.js App Router pages and layouts
│   │   │   ├── (auth)/           Login and signup routes
│   │   │   ├── (dashboard)/      ERP workspace routes
│   │   │   └── (public)/         Public support route
│   │   ├── components/           Shared UI and domain components
│   │   ├── hooks/                Query and mutation hooks
│   │   ├── lib/api/              HTTP client and domain API modules
│   │   ├── providers/            Query and theme providers
│   │   ├── types/                Shared TypeScript declarations
│   │   └── __tests__/            Jest and Testing Library tests
│   └── e2e/                      Playwright browser journeys
├── docs/                         Architecture, operations, domain guides, reports
├── scripts/                      Disposable-database test runners
├── .github/workflows/             CI and image/release workflows
├── docker-compose.yml             Local PostgreSQL, Redis, API, and web stack
├── docker-compose.test.yml        Isolated PostgreSQL test service
├── render.yaml                    Render deployment blueprint
└── .env-example                   Local environment-variable template
```

The architecture guides explain how these folders work together:
[system architecture](docs/architecture.md),
[backend architecture](docs/backend-architecture.md), and
[frontend architecture](docs/frontend-architecture.md). The full guide and
report catalogue is in [docs/README.md](docs/README.md).

## Run locally with Docker Compose

### Prerequisites

- Docker Desktop or Docker Engine with Docker Compose v2.
- Git.
- For development outside containers: Java 17 and Node.js 20.9 or later.

### 1. Get the code and configure the environment

```powershell
git clone https://github.com/yemom/inventory-system.git
Set-Location inventory-system
Copy-Item .env-example .env
```

Edit `.env` and replace the `CHANGE_ME` values. At minimum, configure:

- `POSTGRES_PASSWORD` and the matching `DATABASE_PASSWORD`.
- `REDIS_PASSWORD`.
- A randomly generated `JWT_SECRET`.
- `SUPER_ADMIN_USERNAME`, `SUPER_ADMIN_EMAIL`, and
  `SUPER_ADMIN_PASSWORD`.

The example enables Chapa. If you do not have sandbox credentials, set
`CHAPA_ENABLED=false` in `.env`; otherwise configure the required Chapa sandbox
values described in [docs/payments-chapa.md](docs/payments-chapa.md).

Never commit `.env` or put secrets in `NEXT_PUBLIC_*` variables. Check the
resolved configuration before starting:

```powershell
docker compose config
```

### 2. Start the stack

```powershell
docker compose up --build -d
docker compose ps
```

The local services are exposed at:

| Service | Address |
|---|---|
| Web application | <http://localhost:3005> |
| REST API | <http://localhost:8081/api/v1> |
| Backend health | <http://localhost:8081/actuator/health> |
| PostgreSQL | `localhost:5434` |
| Redis | `localhost:6380` |

Inside the Compose network, services use the names `db` and `redis`; their
container ports are PostgreSQL `5432` and Redis `6379`.

Follow service logs with `docker compose logs -f backend` or
`docker compose logs -f frontend`. Stop the stack with `docker compose down`.
Use `docker compose down -v` only when you intend to delete local database and
Redis volumes.

## Run components independently

Docker Compose is the simplest way to supply the required services. To run the
frontend directly:

```powershell
Set-Location frontend
npm ci
```

Create `frontend/.env.local` with the public local API URL:

```dotenv
NEXT_PUBLIC_API_BASE_URL=http://localhost:8081/api/v1
NEXT_PUBLIC_APP_NAME=StockFlow
NEXT_PUBLIC_APP_URL=http://localhost:3000
```

Then start Next.js:

```powershell
npm run dev
```

For the backend, use the Maven Wrapper from `backend/`:

```powershell
.\mvnw.cmd spring-boot:run
```

The backend needs PostgreSQL, the appropriate environment variables, and any
required supporting services. See [docs/deployment.md](docs/deployment.md)
before running a component outside Docker Compose.

## Tests and quality checks

### Frontend

```powershell
Set-Location frontend
npm ci
npm run type-check
npm run lint
npm test -- --ci
npm run build
```

### Backend

From the repository root, the helper provisions and removes a disposable
PostgreSQL 16 database:

```powershell
.\scripts\test-backend.ps1
```

It also accepts Maven arguments, for example:

```powershell
.\scripts\test-backend.ps1 clean verify
```

### Chrome end-to-end tests

The root-level runner provisions a disposable test database and runs the
authenticated browser journeys:

```powershell
.\scripts\test-e2e.ps1
```

Docker and Google Chrome are required. The runner cleans up its own test
database container and volume. For headed, debug, and report workflows, see
[docs/testing.md](docs/testing.md).

## CI and release workflow

The GitHub Actions CI workflow checks the backend against PostgreSQL, type-checks
and tests the frontend, builds both Docker images, and runs Chrome E2E journeys.
The CD workflow builds and publishes backend and frontend images to GHCR; Docker
Hub publication and SSH deployment are conditional on repository configuration.

These workflows validate the code in the commit being processed. A successful
local run does not confirm the status of an unrun remote workflow or a live
deployment.

## Security and financial controls

The backend API is versioned under `/api/v1`. Protected endpoints use
server-side permission checks, and sensitive workflows have explicit approval
or state transitions. The controls represented in code include:

- Role/permission checks on API operations; the frontend hides unavailable
  navigation but is not the security boundary.
- Approval/rejection flows for stock adjustments, returns, expenses, and sale
  void/refund requests, plus purchase-order approval.
- A stock movement ledger for sales, receiving, transfers, returns, and
  production; sale lines retain their cost at the time of sale.
- Payments associated with a sale or purchase document, with completed
  payments distinguished from pending/unpaid balances.
- Backend financial calculations that separate sales, tax, inventory cost,
  receivables, payables, and cash movement.
- Accounting journal posting/reversal and period close/reopen permissions.
- Payroll finalization checks for verified effective tax/pension rules and a
  stored rule version.
- Audit events for selected administrative and financial actions. Audit
  coverage should be tested for each critical workflow.

For the exact role matrix and tested boundaries, see
[roles and permissions](docs/roles-and-permissions.md). The implementation
contract is defined by backend controllers, DTOs, validation, and authorization
rules. The endpoint audit and machine-readable route inventory are useful
cross-references, but are not a generated OpenAPI specification:

- [API endpoint audit](docs/API_ENDPOINT_AUDIT.md)
- [Route/API inventory](docs/route-api-inventory.json)
- [Roles and permissions](docs/roles-and-permissions.md)
- [Security audit](docs/SECURITY_AUDIT.md)

The backend must enforce every permission and tenant/branch boundary. Frontend
navigation controls are user experience, not a security boundary. Keep
credentials in environment or secret-management systems and rotate any
credential that may have been exposed.

## Verify before production use

These are implementation capabilities, not a declaration of operational
readiness. Before a business relies on StockFlow, verify:

- **Access and organization boundaries:** test each intended role against
  direct API requests and confirm organization/branch isolation for every
  sensitive record type. UI visibility alone is not a security test.
- **Financial accuracy:** reconcile representative sales, returns, receipts,
  partial payments, expenses, payroll, and journal entries against the
  business's source records and accounting policy. Accounting output is not an
  independently audited financial statement.
- **Tax and payroll rules:** have qualified local professionals verify rates,
  effective dates, product/supplier classifications, pension eligibility, and
  statutory treatment. Tax summaries use recorded transaction tax snapshots;
  they are not tax filings. The
  [rule register](docs/ethiopian-tax-payroll-rule-register.md) identifies
  important missing classifications and legal-review requirements.
- **Tax receipt storage:** the current tax-receipt service writes files to the
  application host's local filesystem. Before multi-instance or replaceable
  deployments, provide and verify durable, access-controlled storage, backup,
  retention, and recovery.
- **Payments:** validate live Chapa credentials, callbacks/webhooks,
  reconciliation, and failure/idempotency behavior. Sandbox success does not
  establish readiness for live payments.
- **Operations:** test migrations, backup/restore, monitoring, alerting,
  capacity, and incident recovery in the actual target environment. Forecasts
  depend on the quality and amount of recorded history and are not guarantees.
- **Release evidence:** run the required checks and confirm the remote
  GitHub Actions result for the exact commit; local success does not confirm a
  remote workflow or deployment.

Known scope limits include no multi-currency conversion and no lot/batch
traceability. Load-test scripts and a scheduled load-test workflow are not
currently tracked; see [the load-testing guide](docs/load-testing.md).
Historical reports are indexed in [docs/README.md](docs/README.md) and should
not be treated as current verification.

## Contributing

Before submitting a change, update directly affected documentation and tests.
Run the relevant checks above and describe the behavior changed, verification
performed, and any remaining limitations in the pull request.

## License

No `LICENSE` file is currently present in the repository. Reuse and
redistribution terms have therefore not been declared.
