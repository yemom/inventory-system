# StockFlow — Intelligent Inventory & Enterprise Resource Planning System

**An integrated, multi-tenant business management platform for inventory, sales, purchasing, finance, workforce operations, and data-driven business intelligence.**

<p align="center">
  <a href="https://github.com/yemom/inventory-system">GitHub Repository</a> ·
  <a href="https://yemom-inventory-system.vercel.app/">Web Application</a> ·
  <a href="https://esrom12-portfolio.vercel.app/">Developer Portfolio</a>
</p>

---

## Table of Contents

- [Overview](#overview)
- [Product Objectives](#product-objectives)
- [Core ERP Modules](#core-erp-modules)
- [System Architecture](#system-architecture)
- [Technology Stack](#technology-stack)
- [Business Workflows](#business-workflows)
- [POS and Inventory Integrity](#pos-and-inventory-integrity)
- [AI and Business Intelligence](#ai-and-business-intelligence)
- [Accounting and Financial Management](#accounting-and-financial-management)
- [Payments](#payments)
- [Security and Access Control](#security-and-access-control)
- [Database and Data Integrity](#database-and-data-integrity)
- [REST API](#rest-api)
- [Repository Structure](#repository-structure)
- [Getting Started](#getting-started)
- [Environment Configuration](#environment-configuration)
- [Running the Application](#running-the-application)
- [Testing and Quality Assurance](#testing-and-quality-assurance)
- [Deployment](#deployment)
- [Production Readiness](#production-readiness)
- [Known Limitations and Future Development](#known-limitations-and-future-development)
- [Project Documentation](#project-documentation)
- [Development Guidelines](#development-guidelines)
- [Security Guidelines](#security-guidelines)
- [Contributing](#contributing)
- [Author](#author)
- [License](#license)

---

## Overview

StockFlow is a full-stack inventory management and Enterprise Resource Planning (ERP) application designed to connect the essential operational activities of a business through one integrated platform.

Traditional inventory applications often focus on product registration and stock quantities while leaving sales, purchasing, warehouse operations, financial records, and business reporting disconnected.

StockFlow addresses this problem by connecting these business processes through a centralized backend, relational database, permission-controlled REST API, and modern web interface.

The system is designed to support businesses operating across multiple branches and warehouses, with organization-scoped data, controlled employee access, transaction traceability, and analytical capabilities.

It combines:

- Inventory and warehouse management.
- Point-of-sale (POS) and sales order management.
- Purchasing and supplier management.
- Customer and payment management.
- Financial management and accounting.
- Expense management.
- Payroll and tax-rule configuration.
- Business reports and operational dashboards.
- Statistical forecasting and inventory optimization.
- AI-assisted business insights.
- Chapa hosted checkout integration.
- Multi-tenant organization and branch management.

StockFlow is built around the principle that operational transactions should produce consistent, traceable business records—not simply update numbers displayed in a user interface.

**Repository:** https://github.com/yemom/inventory-system

**Application:** https://yemom-inventory-system.vercel.app/

---

## Product Objectives

StockFlow aims to provide a connected business-management environment that helps organizations:

1. Maintain accurate inventory quantities across warehouses.
2. Track purchases, sales, returns, and stock movements.
3. Control which employees can perform sensitive business operations.
4. Reduce manual work through connected business workflows.
5. Maintain traceable financial and operational records.
6. Understand sales performance and inventory demand.
7. Identify low-stock products and potential operational problems.
8. Generate reports for business decision-making.
9. Support branch-level and organization-level operations.
10. Improve operational visibility through statistical forecasting and business intelligence.

### Design principles

| Principle | Implementation direction |
|---|---|
| Data integrity | Transactions, constraints, validation, and controlled stock mutations |
| Security | JWT authentication and backend-enforced permissions |
| Traceability | Business records, stock movements, audit information, and historical snapshots |
| Modularity | Separated backend business services and frontend API modules |
| Multi-tenancy | Organization-scoped business data and access boundaries |
| Maintainability | DTOs, service layers, reusable components, and documented contracts |
| Reliability | Integration testing, database migrations, and transaction management |
| Transparency | Explicit forecasting limitations and documented tax-rule verification status |

---

## Core ERP Modules

StockFlow brings together the following business domains.

### 1. Organization and Branch Management

Supports the organizational foundation required for multi-branch operations.

Capabilities include:

- Organization management.
- Branch management.
- Organization-scoped business records.
- Branch association for users and transactions.
- Branch-specific selling warehouse configuration.
- Organization and branch context resolution.
- Tenant and branch isolation.

The organization and branch model is supported by database migrations that establish tenant relationships and branch-scoped business identifiers.

### 2. User and Employee Management

Provides controlled access to the application through user accounts, roles, permissions, and employee-related information.

Capabilities include:

- User registration and authentication.
- Employee account management.
- Role assignment.
- Account activation and deactivation.
- Permission enforcement.
- User-level permission overrides.
- Auditability of sensitive operations.

### 3. Product and Catalog Management

Provides centralized product information for inventory and sales operations.

Capabilities include:

- Product registration and editing.
- SKU and barcode identification.
- Product categories.
- Product pricing.
- Cost information.
- Stock visibility.
- Warehouse-scoped product availability.
- Product search and filtering.
- Inventory valuation inputs.

### 4. Inventory and Warehouse Management

Maintains stock information and records inventory movements.

Capabilities include:

- Warehouse management.
- Warehouse-level stock balances.
- Stock receipts.
- Stock issues.
- Inventory adjustments.
- Stock counts and approval workflows.
- Inter-warehouse transfers.
- Stock movement history.
- Low-stock monitoring.
- Stock valuation.
- Non-negative stock enforcement.
- Concurrency protection for stock updates.

`WarehouseStockService` and the stock-ledger mechanisms centralize important inventory operations.

### 5. Point of Sale and Sales Management

StockFlow includes a POS workflow for cashiers and other authorized sales personnel.

Capabilities include:

- POS context resolution.
- Product search by name, SKU, and barcode.
- Warehouse-specific stock visibility.
- Cart and order calculations.
- Tax configuration.
- Discount policy enforcement.
- Sales order creation.
- Payment recording.
- Receipt information.
- Sales history.
- Sales detail pages.
- Sales void and refund approval workflows.

The POS uses backend-resolved organization, branch, warehouse, cashier, tax, and discount policy information rather than trusting browser-supplied business authority.

### 6. Purchasing and Supplier Management

Supports purchasing operations and supplier-related records.

Capabilities include:

- Supplier management.
- Purchase order creation.
- Purchase order items.
- Purchase receipt processing.
- Inventory increases from receipts.
- Supplier payment records.
- Purchase history.
- Purchase returns and related workflows.

Purchasing operations connect inventory and financial records through the backend business services.

### 7. Customer Management

Provides customer records and customer-related business transaction information.

Capabilities include:

- Customer registration and management.
- Customer information.
- Customer-associated sales.
- Customer payment records.
- Receivable-related information.

### 8. Payments and Cash Management

Supports payment records associated with business transactions.

Payment capabilities include:

- Cash payments.
- Bank transfers.
- Supported mobile-money payment methods.
- Customer payments.
- Supplier payments.
- Payment history.
- Payment status tracking.
- Chapa hosted checkout integration.
- Payment reconciliation information.

### 9. Expense Management

Supports business expense recording and approval.

Capabilities include:

- Expense creation.
- Expense records.
- Expense approval.
- Expense rejection.
- Expense reporting.
- Permission-controlled approval operations.
- Financial synchronization for approved expenses.

### 10. Accounting and Financial Management

StockFlow includes financial and accounting capabilities intended to connect operational transactions with financial records.

Documented functionality includes:

- Chart of accounts.
- Journal entries.
- Journal entry lines.
- Double-entry balance validation.
- Journal reversals.
- Revenue and cost tracking.
- Accounts receivable.
- Accounts payable.
- Profit and loss reporting.
- Balance sheet reporting.
- Trial balance.
- General ledger.
- Financial reconciliation.
- AI-assisted financial insights.

The accounting integration documentation describes synchronization for sales, purchases, supplier payments, customer payments, returns, approved expenses, and payroll.

However, not every accounting scenario should be considered independently audited or fully production-validated. Review the financial audit and reconciliation documents before relying on the system for statutory accounting.

### 11. Payroll and Tax Management

The repository includes payroll and tax-rule functionality.

Documented capabilities include:

- Payroll profiles.
- Payroll periods.
- Payroll items.
- Gross salary calculations.
- Employee deductions.
- Employee and employer pension fields.
- Employment tax configuration.
- VAT calculations.
- Withholding tax configuration.
- Tax receipts.
- Tax summaries.
- Configurable tax rules.
- Rule verification status.

**Important:** The system must not be represented as fully certified for Ethiopian tax or payroll compliance. Configured rates and calculation assumptions require review and approval by a qualified Ethiopian tax and payroll professional.

See [TAX_RULE_VALIDATION.md](TAX_RULE_VALIDATION.md) and [docs/ethiopian-tax-payroll-rule-register.md](docs/ethiopian-tax-payroll-rule-register.md).

### 12. Reports and Business Analytics

Provides operational and financial reporting capabilities.

Documented report areas include:

- Sales.
- Purchases.
- Inventory.
- Stock movements.
- Warehouse operations.
- Low-stock products.
- Inventory valuation.
- Expenses.
- Financial performance.
- Profit and loss.
- Receivables and payables.
- Business insights.

The reporting implementation includes CSV and PDF export capabilities, with server-side calculations and permission-controlled access.

### 13. AI and Business Intelligence

StockFlow includes a deterministic, data-driven analytics and forecasting engine.

Capabilities documented in the repository include:

- Revenue forecasting.
- Product demand forecasting.
- Time-series analysis.
- Model selection and backtesting.
- Anomaly detection.
- Inventory optimization.
- Reorder recommendations.
- Stock-out projections.
- Financial insights.
- Business assistant functionality.
- Model performance information.
- AI query logging.

The AI subsystem is designed to use business data rather than depend entirely on externally generated responses.

See [docs/intelligence.md](docs/intelligence.md) and [docs/AI_FORECASTING_ENGINEERING_REPORT.md](docs/AI_FORECASTING_ENGINEERING_REPORT.md).

---

## System Architecture

StockFlow follows a full-stack client-server architecture.

```text
                    STOCKFLOW APPLICATION
                             |
              +--------------+--------------+
              |                             |
              v                             v
       Next.js Frontend               External Clients
              |                             |
              +--------------+--------------+
                             |
                             v
                     REST API Layer
                         /api/v1
                             |
                             v
                 Spring Boot Application
                             |
       +---------------------+---------------------+
       |                     |                     |
       v                     v                     v
 Authentication        Business Services       AI Services
 and Authorization     and Domain Logic        and Analytics
       |                     |                     |
       +---------------------+---------------------+
                             |
                             v
                      Repository Layer
                             |
                             v
                       PostgreSQL
                             |
                 +-----------+-----------+
                 |                       |
                 v                       v
            Redis Cache             Flyway
            and Rate Limits         Migrations
                 |
                 v
          Monitoring and Metrics

External Integration:
       |
       +---- Chapa Hosted Checkout
       |
       +---- Optional AI Provider Configuration
```

### Backend architecture

The backend is organized around Spring Boot components.

| Layer | Responsibility |
|---|---|
| Controllers | HTTP endpoints and request handling |
| DTOs | API request and response contracts |
| Services | Business rules and transaction orchestration |
| Repositories | Database access |
| Entities | Persistent business-domain models |
| Security | Authentication, authorization, and access policies |
| Configuration | Application configuration and infrastructure integration |
| AI | Forecasting, anomaly detection, optimization, and assistant logic |
| Chapa | Hosted checkout, callbacks, payment verification, and refunds |

### Frontend architecture

The frontend uses the Next.js App Router and separates pages, reusable components, API modules, hooks, and providers.

| Area | Responsibility |
|---|---|
| `app/` | Application routes and pages |
| `components/` | Reusable user-interface components |
| `contexts/` | Application context and authentication state |
| `hooks/` | Reusable application and data-fetching hooks |
| `lib/api/` | Centralized backend API integration |
| `providers/` | Application-level providers |
| `store/` | Client-side application state |
| `__tests__/` | Frontend test coverage |

### Application communication

The frontend communicates with the backend using REST APIs under:

```text
/api/v1
```

Authentication is based on JWT bearer tokens.

The backend remains responsible for authorization, business validation, financial calculations, and inventory integrity.

---

## Technology Stack

The following versions are based on the repository's current dependency manifests and engineering documentation.

### Backend

| Technology | Purpose |
|---|---|
| Java 17 | Backend programming language |
| Spring Boot 3.5.16 | Application framework |
| Spring Web | REST API development |
| Spring Data JPA | Persistence and ORM |
| Spring Security | Authentication and authorization |
| Hibernate | ORM implementation |
| PostgreSQL JDBC | Database connectivity |
| Flyway | Database schema migrations |
| Redis | Caching and distributed rate limiting |
| JWT / JJWT | Token-based authentication |
| Jakarta Validation | Request validation |
| Micrometer | Metrics and observability |
| Prometheus Registry | Metrics integration |
| OpenPDF | PDF report generation |
| Lombok | Boilerplate reduction |
| Maven | Build and dependency management |

### Frontend

| Technology | Purpose |
|---|---|
| Next.js 16.3.6 | React application framework |
| React 18.3.1 | UI library |
| TypeScript | Static typing |
| Tailwind CSS | Styling |
| TanStack React Query | Server-state management |
| Zustand | Client-side state management |
| React Hook Form | Form handling |
| Zod | Schema validation |
| Axios | HTTP client |
| Recharts | Data visualization |
| Radix UI | UI primitives |
| Lucide React | Icons |

### Testing and Quality

| Technology | Purpose |
|---|---|
| JUnit | Backend testing |
| Mockito | Unit testing and mocking |
| Spring Boot Test | Application and integration tests |
| Spring Security Test | Security testing |
| Jest | Frontend unit testing |
| React Testing Library | Component testing |
| Playwright | Browser end-to-end testing |
| ESLint | Frontend code quality |
| TypeScript Compiler | Static type checking |

### Infrastructure

| Technology | Purpose |
|---|---|
| Docker | Containerization |
| Docker Compose | Local multi-service orchestration |
| PostgreSQL | Relational database |
| Redis | Cache and rate limiting |
| Render | Backend deployment configuration |
| Vercel | Frontend deployment |
| GitHub Actions | CI/CD workflows |
| GitHub Container Registry | Container image publishing |

---

## Business Workflows

StockFlow is designed to connect operational transactions with their downstream business effects.

### Sales workflow

```text
Cashier Authentication
         |
         v
Resolve POS Context
         |
         v
Resolve Branch and Selling Warehouse
         |
         v
Search Products and Check Stock
         |
         v
Create Cart
         |
         v
Validate Discounts, Tax and Prices
         |
         v
Submit Sale
         |
         v
Backend Transaction Processing
         |
         +---- Sale Order
         |
         +---- Inventory Deduction
         |
         +---- Stock Movement
         |
         +---- Payment Record
         |
         +---- Accounting Synchronization
         |
         v
Persisted Sale and Receipt
```

### Purchasing workflow

```text
Supplier
   |
   v
Purchase Order
   |
   v
Purchase Items
   |
   v
Receive Goods
   |
   +---- Inventory Increase
   |
   +---- Stock Movement
   |
   +---- Purchase Financial Records
   |
   v
Supplier Payment
   |
   v
Accounts Payable Update
```

### Stock adjustment approval workflow

```text
Stock Count or Adjustment
           |
           v
     Submit Request
           |
           v
       PENDING
           |
       +---+---+
       |       |
       v       v
    Approve   Reject
       |       |
       v       v
Update Stock  No Stock Change
       |
       v
Record Approver and Audit Information
```

### Sales void and refund workflow

The permission model supports request-and-approval workflows so that a cashier cannot automatically approve their own sensitive transaction reversal.

```text
Cashier Requests Void or Refund
              |
              v
          PENDING
              |
              v
     Authorized Supervisor
              |
         +----+----+
         |         |
         v         v
       Approve   Reject
         |
         v
 Restore or Reverse the Relevant
 Inventory and Financial Effects
```

---

## POS and Inventory Integrity

The POS implementation has several important server-side safeguards.

### Backend-owned POS context

The POS context endpoint is:

```http
GET /api/v1/sales/pos-context
```

It resolves the authenticated user's business context.

The documented response information includes:

- Organization.
- Branch.
- Selling warehouse.
- Cashier.
- Currency.
- Tax rate.
- Tax-enabled state.
- Maximum discount percentage.
- Selling permission.

### Warehouse resolution

The selling warehouse is resolved from the configured branch context.

The backend validates:

- Branch availability.
- Organization relationship.
- Default selling warehouse configuration.
- Warehouse activity.
- Warehouse selling eligibility.
- Client-supplied warehouse consistency.

The client cannot override the authoritative selling warehouse by submitting an arbitrary warehouse ID.

### Stock integrity

Stock operations are centralized through warehouse stock and ledger services.

Important protections include:

- Warehouse-specific stock balances.
- Pessimistic stock-row locking.
- Non-negative stock policy.
- Movement history.
- Transactional stock updates.
- Historical sale-line cost information.
- Branch and tenant validation.

### Discount policy

Discount limits are enforced on the backend for both line-item and order-level discounts.

A user without the appropriate approval permission cannot bypass the configured policy by modifying a browser request.

For implementation details, see [docs/POS_ENGINEERING_REPORT.md](docs/POS_ENGINEERING_REPORT.md).

---

## AI and Business Intelligence

StockFlow's AI subsystem combines statistical forecasting and operational analytics.

It is important to distinguish deterministic statistical models from generative AI.

### Demand and revenue forecasting

The forecasting implementation uses time-series techniques documented in:

- `TimeSeries.java`
- `ForecastingService.java`
- `AiModelRegistry.java`

Documented candidate algorithms include:

1. Naive forecasting.
2. Moving average.
3. Holt's linear exponential smoothing.

Model selection uses rolling-origin validation and records evaluation information such as:

- MAE.
- RMSE.
- MAPE.
- Sample size.
- Selected algorithm.
- Hyperparameters.
- Training window.

### Insufficient historical data

The forecasting engine is designed to report when insufficient historical observations are available instead of inventing confident-looking forecasts.

The documented default minimum demand observation threshold is 28, configurable through application properties.

### Inventory optimization

The inventory optimization module supports operational recommendations such as:

- Reorder suggestions.
- Stock-out projections.
- Inventory demand analysis.
- Slow-moving stock insights.
- Warehouse turnover analysis.

### Anomaly detection

The anomaly detection subsystem analyzes business data to identify unusual operational patterns.

### Financial insights and assistant

The application also includes financial insight and business assistant services.

These capabilities are subject to permission checks. AI assistant access does not automatically grant permission to access confidential financial information.

### AI limitations

- Forecast quality depends on historical data quality and availability.
- New products may not have sufficient demand history.
- Statistical forecasts should support, not replace, business judgment.
- Forecasting is not a guarantee of future demand.
- Generative AI output, where configured, must not be treated as an authoritative accounting or tax decision.
- Production AI functionality must be independently verified against the deployed backend.

See [docs/intelligence.md](docs/intelligence.md), [docs/chatbot.md](docs/chatbot.md), and [docs/AI_FORECASTING_ENGINEERING_REPORT.md](docs/AI_FORECASTING_ENGINEERING_REPORT.md).

---

## Accounting and Financial Management

The accounting domain includes a chart of accounts, journal entries, journal lines, reporting, and operational transaction synchronization.

### Double-entry principles

Journal entries are expected to maintain:

```text
Total Debits = Total Credits
```

The documented implementation includes validation of balanced journal entries and traceable reversal records.

### Documented synchronization areas

| Source transaction | Documented accounting treatment |
|---|---|
| Sales | Revenue, receivables, VAT, and cost of goods sold |
| Purchases | Inventory, accounts payable, and input VAT treatment |
| Customer payments | Cash and receivable reduction |
| Supplier payments | Payable reduction and cash outflow |
| Sales returns | Revenue and VAT reversal with inventory restoration |
| Purchase returns | Purchase and payable reversal |
| Approved expenses | Expense posting |
| Payroll | Payroll-related accounting entries |

### Financial calculations

The financial calculation documentation describes:

- Revenue net of returns and excluding sales tax.
- Cost of goods sold based on historical sale-line cost.
- Cash flow based on actual payment records.
- Moving weighted-average inventory costing.
- Historical cost preservation.

### Important limitations

The repository's financial and accounting audit documents identify areas requiring additional verification, including inventory adjustments, write-offs, transfers, tax settlements, and reconciliation completeness.

Accounting reports should not be treated as independently audited financial statements without appropriate validation.

See [docs/financial-calculations.md](docs/financial-calculations.md), [docs/existing-system-financial-audit-2026-10.md](docs/existing-system-financial-audit-2026-10.md), and [docs/data-reconciliation-report.md](docs/data-reconciliation-report.md).

---

## Payments

### Supported payment categories

The system's payment domain includes manual payment methods and an integration with Chapa hosted checkout.

### Chapa integration

The repository documents a Chapa sandbox payment implementation.

The documented integration includes:

- Checkout initialization.
- Hosted checkout URL validation.
- Callback handling.
- Webhook processing.
- Server-side payment verification.
- HMAC-SHA256 webhook signature verification.
- Idempotency and retry handling.
- Tenant isolation.
- Concurrency-safe payment recording.
- Refund-related persistence and workflows.

The application must not mark a payment as successful solely because the browser returns from a hosted checkout page.

The backend must verify the payment through the appropriate server-side verification process.

**Sandbox implementation is not proof of live payment-provider approval or production transaction verification.**

For complete configuration and testing instructions, see [docs/payments-chapa.md](docs/payments-chapa.md) and [docs/ENGINEERING-REPORT-chapa.md](docs/ENGINEERING-REPORT-chapa.md).

---

## Security and Access Control

StockFlow uses stateless JWT authentication and backend-enforced role and permission checks.

### Authentication

The backend uses:

- JWT bearer tokens.
- Spring Security.
- Password hashing.
- Authentication filters.
- Permission-based endpoint protection.

Example authenticated request:

```http
Authorization: Bearer YOUR_JWT_TOKEN
```

### Documented business roles

| Role | General responsibility |
|---|---|
| `SUPER_ADMIN` | Full system administration |
| `MANAGER` | Business and staff management |
| `SUPERVISOR` | Operational oversight and approvals |
| `CASHIER` | Authorized sales operations |
| `INVENTORY_STAFF` | Inventory operations |

Legacy role compatibility is documented in the permission guide.

The actual permission catalogue in:

```text
backend/src/main/java/com/inventory/backend/security/RolePermissionCatalog.java
```

is the source of truth for the documented role matrix.

### Important permission boundaries

- Managers cannot assign Super Admin privileges.
- Supervisors do not automatically receive sensitive financial reporting permissions.
- Cashiers are restricted to their permitted sales visibility.
- Inventory staff cannot automatically perform sales operations.
- Sensitive void, refund, and stock-adjustment operations have approval boundaries.
- AI permissions are distinct from financial reporting permissions.

### Tenant and branch isolation

The security architecture includes tenant and branch filters and service-level access validation.

Frontend visibility is not the security boundary. The backend must enforce authorization on every protected operation.

See [docs/roles-and-permissions.md](docs/roles-and-permissions.md) and [docs/SECURITY_AUDIT.md](docs/SECURITY_AUDIT.md).

---

## Database and Data Integrity

StockFlow uses PostgreSQL as its relational database.

### Important data domains

| Domain | Example records |
|---|---|
| Identity | Users, roles, permissions |
| Organization | Organizations and branches |
| Catalog | Products and categories |
| Inventory | Warehouses, warehouse stock, stock movements |
| Sales | Sale orders and sale items |
| Purchasing | Purchase orders and purchase items |
| Relationships | Suppliers and customers |
| Finance | Payments, expenses, accounts, journals |
| Payroll | Payroll profiles, periods, and items |
| Tax | Tax rules and tax receipts |
| AI | Model versions and query logs |
| Payments | Chapa transactions and refund records |

### Database migrations

Flyway manages versioned schema migrations.

The database engineering report documents migrations `V1` through `V15`, covering:

- Initial business schema.
- Performance indexes.
- Integrity constraints.
- Tax and payroll tables.
- Accounting ledger tables.
- User permission overrides.
- Chapa payments.
- Chapa retry and idempotency.
- Chapa refunds.
- Sales branch snapshots.
- Tenant and organization foundations.
- Tenant-scoped business identifiers.
- Branch and tenant relationships.
- POS branch and warehouse resolution.
- Version column defaults.

The report records a successful clean migration verification against a disposable PostgreSQL database. This is historical local verification, not a guarantee that every production database has the same schema.

### Concurrency and integrity

The repository documents:

- Non-negative product quantity constraints.
- Warehouse stock row locking.
- Optimistic version fields on selected business entities.
- Transactional stock movements.
- Database-level constraints.
- Idempotency protections in relevant payment and accounting flows.

See [docs/database-design.md](docs/database-design.md), [docs/database-operations.md](docs/database-operations.md), and [docs/DATABASE_AND_MIGRATION_REPORT.md](docs/DATABASE_AND_MIGRATION_REPORT.md).

---

## REST API

The backend exposes REST endpoints under:

```text
/api/v1
```

Local development base URL:

```text
http://localhost:8081/api/v1
```

### Main API domains

The API endpoint audit dated December 1, 2026, documents 27 backend controllers and 22 frontend API modules.

The main API domains include:

| Domain | Example route | Purpose |
|---|---|---|
| Authentication | `/auth/login` | User login |
| Organizations | `/organizations` | Organization management |
| Products | `/products` | Product management |
| Categories | `/categories` | Category management |
| Warehouses | `/warehouses` | Warehouse operations |
| Inventory | `/inventory` | Stock and movement operations |
| Suppliers | `/suppliers` | Supplier management |
| Customers | `/customers` | Customer management |
| Sales | `/sales` | Sales orders and POS |
| Purchasing | `/purchase-orders` | Purchasing workflows |
| Payments | `/payments` | Payment records |
| Expenses | `/expenses` | Expense management |
| Finance | `/finance` | Financial operations |
| Reports | `/reports` | Business reports |
| AI | `/ai` | Forecasting and intelligence |
| Dashboard | `/dashboard` | Operational summaries |
| Chapa | `/chapa` | Payment gateway operations |

This table is an overview, not a complete OpenAPI contract. The exact implemented routes and frontend integration should be checked in:

- [docs/API_ENDPOINT_AUDIT.md](docs/API_ENDPOINT_AUDIT.md)
- [docs/route-api-inventory.json](docs/route-api-inventory.json)

### Authentication example

```http
POST /api/v1/auth/login
Content-Type: application/json
```

```json
{
  "identifier": "username-or-email",
  "password": "your-password"
}
```

The actual request and response DTOs in the backend define the API contract.

### POS context example

```http
GET /api/v1/sales/pos-context
Authorization: Bearer YOUR_JWT_TOKEN
```

The authenticated backend resolves the user's selling context.

### Product listing example

```http
GET /api/v1/products?warehouseId=1
Authorization: Bearer YOUR_JWT_TOKEN
```

The optional warehouse scope is used for warehouse-specific stock visibility. Authorization and organization ownership must still be enforced by the backend.

---

## Repository Structure

The following is a high-level representation of the repository. It is intended to explain the main application boundaries, not to replace the actual repository tree.

```text
inventory-system/
│
├── .github/
│   └── workflows/
│       ├── ci.yml
│       └── cd.yml
│
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/inventory/backend/
│   │   │   │   ├── ai/
│   │   │   │   ├── cache/
│   │   │   │   ├── chapa/
│   │   │   │   ├── config/
│   │   │   │   ├── controller/
│   │   │   │   ├── dto/
│   │   │   │   ├── entity/
│   │   │   │   ├── repository/
│   │   │   │   ├── security/
│   │   │   │   └── service/
│   │   │   └── resources/
│   │   │       └── db/migration/
│   │   └── test/
│   ├── Dockerfile
│   ├── mvnw
│   ├── mvnw.cmd
│   └── pom.xml
│
├── frontend/
│   ├── public/
│   ├── src/
│   │   ├── app/
│   │   ├── components/
│   │   ├── contexts/
│   │   ├── hooks/
│   │   ├── lib/
│   │   ├── providers/
│   │   ├── store/
│   │   └── __tests__/
│   ├── package.json
│   ├── package-lock.json
│   └── Dockerfile
│
├── docs/
│   ├── architecture.md
│   ├── database-design.md
│   ├── deployment.md
│   ├── intelligence.md
│   ├── roles-and-permissions.md
│   └── ...
│
├── scripts/
├── Dockerfile
├── docker-compose.yml
├── docker-compose.test.yml
├── render.yaml
├── .env-example
├── INITIAL_ASSESSMENT.md
├── PROJECT_STATUS.md
├── TAX_RULE_VALIDATION.md
└── README.md
```

---

## Getting Started

### Prerequisites

Install the following tools before running StockFlow locally.

| Tool | Requirement |
|---|---|
| Git | Current stable release |
| Java | 17 |
| Maven | Use the included Maven Wrapper |
| Node.js | 20.9 or later |
| npm | Version compatible with Node.js |
| PostgreSQL | PostgreSQL 16 is used in the documented local verification |
| Redis | Required for the configured cache and rate-limiting infrastructure |
| Docker Desktop | Recommended |
| Docker Compose | Compose v2 |

Verify your environment:

```bash
git --version
java -version
node --version
npm --version
docker --version
docker compose version
```

### 1. Clone the repository

```bash
git clone https://github.com/yemom/inventory-system.git

cd inventory-system
```

### 2. Configure environment variables

The repository provides:

```text
.env-example
```

Create a local environment file:

```bash
cp .env-example .env
```

On Windows PowerShell:

```powershell
Copy-Item .env-example .env
```

Review the example file and configure the required database, Redis, JWT, administrator, and application settings.

Generate a strong random JWT secret rather than using a sample value.

For example:

```bash
openssl rand -hex 32
```

Never commit a real `.env` file or production credentials.

### 3. Start the application

From the repository root:

```bash
docker compose up --build
```

To start in the background:

```bash
docker compose up -d --build
```

Check the service status:

```bash
docker compose ps
```

View logs:

```bash
docker compose logs -f
```

Stop the application:

```bash
docker compose down
```

**Warning:** `docker compose down -v` removes Docker volumes and can delete local database data. Only use it when you intentionally want to reset the local environment.

### 4. Access the application

The documented local application ports are:

| Service | Address |
|---|---|
| Frontend | http://localhost:3005 |
| Backend | http://localhost:8081 |
| REST API | http://localhost:8081/api/v1 |
| PostgreSQL | localhost:5434 |
| Redis | localhost:6379 |

The actual container and port mappings are defined in `docker-compose.yml`.

---

## Running the Application

### Backend independently

Open a terminal:

```bash
cd backend
```

Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Linux or macOS:

```bash
./mvnw spring-boot:run
```

The backend requires its configured PostgreSQL and Redis infrastructure.

### Frontend independently

Open another terminal:

```bash
cd frontend
npm ci
```

Create `frontend/.env.local` with the local public application configuration:

```env
NEXT_PUBLIC_API_BASE_URL=http://localhost:8081/api/v1
NEXT_PUBLIC_APP_NAME=StockFlow
NEXT_PUBLIC_APP_URL=http://localhost:3005
```

Start the development server:

```bash
npm run dev
```

Open:

```text
http://localhost:3005
```

### Important frontend configuration note

`NEXT_PUBLIC_*` environment variables are public browser configuration and are embedded during the frontend build.

They must never contain passwords, private API keys, database credentials, or other secrets.

After changing a production frontend environment variable, rebuild and redeploy the frontend.

---

## Environment Configuration

The root `.env-example` is the primary starting point for local infrastructure and backend environment configuration.

Important configuration categories include:

| Category | Purpose |
|---|---|
| Database | PostgreSQL URL and credentials |
| JWT | Token signing and authentication |
| Bootstrap administrator | Initial administrator configuration |
| CORS | Allowed frontend origins |
| Redis | Cache and rate-limiting connectivity |
| Performance | Database pool and cache configuration |
| Chapa | Payment gateway configuration |
| AI | Forecasting and optional provider settings |
| Application | Runtime and application settings |

### Database

Example variable names:

```env
DATABASE_URL=
DATABASE_USERNAME=
DATABASE_PASSWORD=
```

Use the correct connection URL for the environment in which the backend runs.

### Authentication

```env
JWT_SECRET=
```

Use a cryptographically strong secret and keep it outside version control.

### Frontend

```env
NEXT_PUBLIC_API_BASE_URL=
NEXT_PUBLIC_APP_URL=
NEXT_PUBLIC_APP_NAME=StockFlow
```

### Chapa

Chapa configuration is documented in:

[docs/payments-chapa.md](docs/payments-chapa.md)

Use sandbox credentials for sandbox testing. Do not publish real payment credentials.

The exact supported variable names and validation rules are defined in `.env-example` and the backend configuration classes.

---

## Testing and Quality Assurance

StockFlow includes backend, frontend, integration, and browser-based test infrastructure.

### Backend tests

From the repository root:

```bash
cd backend
```

Windows:

```powershell
.\mvnw.cmd test
```

Linux or macOS:

```bash
./mvnw test
```

Full Maven verification:

```bash
./mvnw clean verify
```

The repository's CI configuration provisions a PostgreSQL service for backend verification. Local test configuration must use a dedicated disposable test database, not production data.

### Frontend tests

```bash
cd frontend
npm ci
npm test -- --ci
```

### TypeScript verification

```bash
npm run type-check
```

### Linting

```bash
npm run lint
```

### Production build

```bash
npm run build
```

### Playwright end-to-end tests

Install the required browser if it is not already installed:

```bash
npx playwright install chromium
```

Run the Chrome project:

```bash
npm run test:e2e:chrome
```

Run tests with a visible browser:

```bash
npm run test:e2e:headed
```

Open Playwright UI:

```bash
npm run test:e2e:ui
```

Debug browser tests:

```bash
npm run test:e2e:debug
```

Show the HTML report:

```bash
npm run test:e2e:report
```

### Test coverage priorities

The test suite should cover:

- Authentication and authorization.
- Organization and tenant isolation.
- Branch and warehouse resolution.
- Product and catalog operations.
- Stock movements.
- Concurrent inventory operations.
- Sales and POS.
- Discounts and tax calculations.
- Returns and approvals.
- Purchases and receipts.
- Payments and idempotency.
- Expense approvals.
- Accounting synchronization.
- AI forecasting and model selection.
- Frontend permissions and route protection.
- API error handling.
- Browser-based business workflows.

### Verification status

The repository contains historical engineering reports documenting local test results, including a December 1 report that records:

| Verification | Result reported in the engineering report |
|---|---|
| Backend Maven suite | 655 tests, 0 failures, 0 errors, 0 skipped |
| Frontend Jest | 31 suites, 283 tests passed |
| TypeScript | 0 errors |
| ESLint | 0 errors, 140 warnings |
| Frontend production build | 63 static routes and 1 dynamic route |
| Chrome Playwright | 6 tests passed |
| Flyway clean migration | 15 migrations passed |

These are historical, commit-specific local verification claims, not a guarantee of the current checkout's status.

A later local test attempt may produce different results. Always run the test commands against the exact commit being evaluated and record the commit SHA with the results.

---

## Deployment

StockFlow contains Docker, Render, Vercel, and GitHub Actions deployment configuration.

### Deployment architecture

| Component | Deployment target |
|---|---|
| Backend | Render configuration |
| Frontend | Vercel |
| Database | Managed PostgreSQL |
| Cache and rate limiting | Redis |
| CI/CD | GitHub Actions |

The actual deployment environment and service settings must be confirmed in the hosting dashboards.

### Backend deployment

The backend requires:

- A reachable PostgreSQL database.
- Correct database credentials.
- A strong JWT secret.
- Correct CORS origins.
- Redis configuration appropriate to the deployment.
- Correct application environment variables.
- Successful database migrations.
- Working health checks.

The repository includes `render.yaml` and backend Docker configuration.

Do not assume that a deployment manifest alone proves the live hosting service is configured correctly.

### Frontend deployment

Configure the Vercel environment variables:

```env
NEXT_PUBLIC_API_BASE_URL=https://YOUR-BACKEND-DOMAIN/api/v1
NEXT_PUBLIC_APP_URL=https://YOUR-FRONTEND-DOMAIN
```

The exact URLs must match the deployed services.

Rebuild and redeploy the frontend after changing build-time public variables.

### Health verification

The backend exposes the documented Spring Boot health endpoint:

```http
GET /actuator/health
```

The application also documents:

```http
GET /api/v1/dashboard/health
```

Check service logs and database connectivity if the health endpoint reports an error or times out.

### Production deployment checklist

- [ ] Correct backend service is deployed.
- [ ] Database provider and connection URL are verified.
- [ ] Database credentials are stored securely.
- [ ] Database migrations complete successfully.
- [ ] JWT secret is strong and private.
- [ ] CORS allows only the intended frontend origin.
- [ ] Redis configuration is verified.
- [ ] Frontend API URL points to the correct backend.
- [ ] Production build contains no unintended localhost API URL.
- [ ] Login works with a real test account.
- [ ] Permission enforcement is verified.
- [ ] POS context resolves correctly.
- [ ] Sales and stock changes are verified in staging.
- [ ] AI forecast endpoints return appropriate data or honest unavailable states.
- [ ] Payment sandbox is verified.
- [ ] Database backups and restoration are tested.
- [ ] Monitoring and error logging are configured.

See [docs/deployment.md](docs/deployment.md) and [docs/PRODUCTION_CONNECTIVITY.md](docs/PRODUCTION_CONNECTIVITY.md).

---

## Production Readiness

Production readiness must be established through reproducible testing and live environment verification.

The repository's December 1, 2026 production-readiness report classified the project as:

**NOT PRODUCTION-READY — local engineering verification documented; live infrastructure and deployment verification blocked.**

The report identified:

| Area | Reported status |
|---|---|
| Backend local tests | Locally verified in that report |
| Frontend unit tests | Locally verified in that report |
| TypeScript and lint | Locally verified in that report |
| Frontend production build | Locally verified in that report |
| Chrome E2E | Locally verified in that report |
| Flyway migrations | Locally verified in that report |
| Vercel frontend | Partially verified |
| Render backend | Blocked by timeouts |
| Production database connectivity | Not verified |
| Live production POS and AI workflows | Not verified |
| Git push and deployment access | Blocked at the time of the report |

The report identified Render connectivity, database configuration, live CORS verification, and deployment access as important remaining work.

**Do not interpret the existence of a live URL, successful local tests, or a successful frontend build as proof of production readiness.**

The latest production verification should be recorded in an updated engineering report after the live environment has been tested.

See [docs/FINAL_PRODUCTION_READINESS_REPORT.md](docs/FINAL_PRODUCTION_READINESS_REPORT.md).

---

## Known Limitations and Future Development

The following items are documented areas for validation, improvement, or further development. Their status should be rechecked before each release.

### Accounting and financial integrity

- Complete accounting coverage for all inventory adjustments, write-offs, and transfers requires verification.
- Tax settlement accounting requires further validation.
- Reconciliation coverage should be expanded and verified.
- Financial reports need review against real business accounting cases.

### Ethiopian tax and payroll

- Configured VAT rules require professional verification.
- Employment income tax rates and thresholds require confirmation.
- Pension contribution rules require confirmation.
- Withholding tax applicability requires confirmation.
- Effective dates, exemptions, rounding, and reporting requirements require professional validation.

StockFlow must not claim complete Ethiopian statutory compliance until qualified professionals verify the relevant rules.

### Inventory and warehouse operations

- Complete batch and lot-level traceability is not documented as implemented.
- Expiry-aware stock allocation requires additional development.
- Multi-warehouse concurrency should continue to be tested under realistic load.
- Historical stock valuation and reconciliation require ongoing validation.

### Forecasting and analytics

- Forecast accuracy depends on available historical data.
- Seasonal analysis is limited by the history available.
- Sparse product data requires explicit handling.
- Forecast quality should be evaluated using actual business outcomes.
- Forecasts must not be presented as guaranteed results.

### Production operations

- Live Render connectivity must be verified.
- Production database backups and restoration must be tested.
- Production monitoring and alerting require operational configuration.
- Payment provider live-mode approval and testing must be completed separately from sandbox testing.

These limitations are not hidden: they are documented so that future engineering work can be prioritized transparently.

---

## Project Documentation

The repository includes a dedicated documentation directory covering architecture, ERP implementation, financial calculations, security, database operations, deployment, AI, API contracts, payment integration, and engineering audits.

Use the following documents as the technical reference library.

### A. Architecture and product design

| Document | Description |
|---|---|
| [Architecture](docs/architecture.md) | Overall application architecture and major design decisions |
| [ERP Implementation Ledger](docs/erp-implementation-ledger.md) | ERP implementation tracking and implementation details |
| [ERP Transformation Roadmap](docs/erp-transformation-roadmap.md) | ERP transformation direction and planned development |
| [Performance Architecture](docs/performance-architecture.md) | Performance design and optimization considerations |

### B. API and integration

| Document | Description |
|---|---|
| [API Endpoint Audit](docs/API_ENDPOINT_AUDIT.md) | Backend controller and frontend API integration audit |
| [Route API Inventory](docs/route-api-inventory.json) | Machine-readable route and API inventory |
| [Chapa Payments](docs/payments-chapa.md) | Chapa configuration, checkout, callbacks, webhooks, and testing |
| [Chapa Engineering Report](docs/ENGINEERING-REPORT-chapa.md) | Chapa implementation and engineering verification |

### C. POS, permissions, and security

| Document | Description |
|---|---|
| [POS Engineering Report](docs/POS_ENGINEERING_REPORT.md) | POS context, warehouse resolution, discount rules, and POS verification |
| [Roles and Permissions](docs/roles-and-permissions.md) | Role matrix, permission catalogue, and approval workflows |
| [Security Audit](docs/SECURITY_AUDIT.md) | Authentication, authorization, isolation, and security findings |
| [Rate Limiting](docs/rate-limiting.md) | Rate-limiting configuration and behavior |

### D. AI and business intelligence

| Document | Description |
|---|---|
| [Intelligence](docs/intelligence.md) | Forecasting, anomaly detection, optimization, and business intelligence |
| [Chatbot](docs/chatbot.md) | Assistant architecture, configuration, and fallback behavior |
| [AI Forecasting Engineering Report](docs/AI_FORECASTING_ENGINEERING_REPORT.md) | Forecasting implementation and reported verification |

### E. Accounting, finance, tax, and payroll

| Document | Description |
|---|---|
| [Financial Calculations](docs/financial-calculations.md) | Financial formulas and calculation rules |
| [Existing System Financial Audit](docs/existing-system-financial-audit-2026-10.md) | Financial implementation audit and findings |
| [Data Reconciliation Report](docs/data-reconciliation-report.md) | Business and financial reconciliation findings |
| [Ethiopian Tax and Payroll Rule Register](docs/ethiopian-tax-payroll-rule-register.md) | Tax and payroll assumptions and review status |
| [Tax Rule Validation](TAX_RULE_VALIDATION.md) | Ethiopian tax-rule validation and professional review requirements |

### F. Database engineering and operations

| Document | Description |
|---|---|
| [Database Design](docs/database-design.md) | Data model and database design |
| [Database Audit](docs/database-audit.md) | Database integrity and engineering audit |
| [Database Operations](docs/database-operations.md) | Database configuration and operational guidance |
| [Database Scaling](docs/database-scaling.md) | Database scaling, backup, and operational considerations |
| [Database and Migration Report](docs/DATABASE_AND_MIGRATION_REPORT.md) | Flyway migrations and database remediation report |

### G. Deployment, performance, and testing

| Document | Description |
|---|---|
| [Deployment Guide](docs/deployment.md) | Local, container, and production deployment |
| [Production Connectivity](docs/PRODUCTION_CONNECTIVITY.md) | Production database and service connectivity troubleshooting |
| [Load Testing](docs/load-testing.md) | Load testing and performance verification |
| [Testing Guide](docs/testing.md) | Test setup and execution guidance |

### H. Engineering audits and project status

| Document | Description |
|---|---|
| [Initial Assessment](INITIAL_ASSESSMENT.md) | Initial engineering and system assessment |
| [Project Status](PROJECT_STATUS.md) | Project status snapshot; check its last-updated date |
| [Comprehensive Audit](docs/STOCKFLOW_COMPREHENSIVE_AUDIT.md) | Broad system audit and engineering findings |
| [Final Engineering Report](docs/FINAL_ENGINEERING_REPORT.md) | Consolidated engineering report |
| [Final Production Readiness Report](docs/FINAL_PRODUCTION_READINESS_REPORT.md) | Production-readiness classification and blockers |

**Documentation maintenance:** These reports are historical snapshots unless explicitly updated. When implementation changes, update the relevant document and its verification date rather than treating an old audit as proof of current behavior.

---

## Development Guidelines

StockFlow uses a layered backend architecture and modular frontend structure.

### Backend development

A typical backend feature should follow:

```text
Business Requirement
        |
        v
Domain Entity / Model
        |
        v
DTO and Validation
        |
        v
Repository
        |
        v
Service and Business Rules
        |
        v
Authorization and Tenant Validation
        |
        v
REST Controller
        |
        v
Unit and Integration Tests
```

Important guidelines:

- Keep business logic in services rather than controllers.
- Validate requests at the API boundary.
- Enforce permissions on the backend.
- Scope data to the authenticated organization and branch.
- Use transactions for multi-step business operations.
- Use centralized inventory mutation services.
- Preserve historical transaction values.
- Add database migrations for schema changes.
- Add regression tests for defects.
- Avoid exposing entity graphs or sensitive properties in API responses.

### Frontend development

A typical frontend feature should follow:

```text
Page / Route
     |
     v
Reusable UI Components
     |
     v
Hooks and State Management
     |
     v
Centralized API Module
     |
     v
Backend REST API
```

Important guidelines:

- Keep components focused and reusable.
- Use typed request and response contracts.
- Centralize API communication.
- Handle loading, empty, and error states.
- Enforce user experience permissions without relying on them for security.
- Clear cached user data when the session expires or the user logs out.
- Avoid duplicating backend business calculations.

### Git workflow

Create a feature branch:

```bash
git switch -c feature/your-feature-name
```

Commit meaningful changes:

```bash
git add .
git commit -m "feat: describe the implemented feature"
```

Push the feature branch:

```bash
git push -u origin feature/your-feature-name
```

Use pull requests and verification before merging into `main`.

Suggested commit prefixes:

| Prefix | Purpose |
|---|---|
| `feat:` | New functionality |
| `fix:` | Bug fixes |
| `refactor:` | Code restructuring |
| `test:` | Test additions or improvements |
| `docs:` | Documentation changes |
| `chore:` | Maintenance and tooling |

---

## Security Guidelines

StockFlow handles business, employee, inventory, and financial information.

Follow these rules:

1. Never commit `.env` files or real credentials.
2. Never expose JWT secrets or payment-provider keys in frontend code.
3. Use strong passwords and secure JWT signing secrets.
4. Use HTTPS for production traffic.
5. Restrict CORS to trusted origins.
6. Use least-privilege database credentials.
7. Protect sensitive financial and payroll endpoints.
8. Enforce tenant and branch ownership on the backend.
9. Verify payment notifications server-side.
10. Preserve audit trails for sensitive operations.
11. Back up the database and test restoration.
12. Review dependencies and security findings before releases.

If a credential has ever been committed to Git history, rotating it is necessary; removing it from the current file alone does not invalidate the exposed credential.

---

## Contributing

Contributions and constructive feedback are welcome.

To contribute:

1. Fork the repository or create an authorized feature branch.
2. Understand the relevant business workflow and documentation.
3. Implement the change following the existing architecture.
4. Add or update tests.
5. Run backend and frontend verification.
6. Update affected documentation.
7. Submit a pull request with a clear description.

A useful pull request should explain:

- The problem being solved.
- The implementation approach.
- The affected modules.
- Database migration changes, if any.
- Security and permission implications.
- Tests performed.
- Remaining limitations.

---

## Author

**Esrom Basazinaw**

Software Engineering — Addis Ababa Institute of Technology (AAiT)

- GitHub: [@yemom](https://github.com/yemom)
- LinkedIn: [Esrom Basazinaw](https://www.linkedin.com/in/esrom-basazinew-65102a339/)
- Portfolio: [https://esrom12-portfolio.vercel.app/](https://esrom12-portfolio.vercel.app/)

---

## Repository

[https://github.com/yemom/inventory-system](https://github.com/yemom/inventory-system)

## License

No license file was identified in the repository root during this review. Until an explicit license is added, do not imply that the project is released under an open-source license or that unrestricted reuse is permitted.

---

<p align="center">
  <strong>StockFlow</strong>
  <br />
  Connected Operations. Reliable Inventory. Informed Business Decisions.
</p>
