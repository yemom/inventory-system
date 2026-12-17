# StockFlow

### Inventory, Sales, Finance & Business Operations Platform

**StockFlow** is an ERP-style business management platform that brings inventory management, point of sale, purchasing, finance, accounting, workforce operations, manufacturing, CRM, and business intelligence into one integrated application.

Built with **Spring Boot, Java, Next.js, TypeScript, and PostgreSQL**, StockFlow is designed around a central principle: business records, inventory movements, financial calculations, and operational decisions should be managed through consistent backend workflows rather than disconnected spreadsheets and client-side calculations.

[![Repository](https://img.shields.io/badge/GitHub-yemom%2Finventory--system-181717?logo=github)](https://github.com/yemom/inventory-system)
[![Java](https://img.shields.io/badge/Java-17-orange?logo=openjdk)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.x-6DB33F?logo=springboot)](https://spring.io/projects/spring-boot)
[![Next.js](https://img.shields.io/badge/Next.js-16-black?logo=next.js)](https://nextjs.org/)
[![TypeScript](https://img.shields.io/badge/TypeScript-6-blue?logo=typescript)](https://www.typescriptlang.org/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15%2B-4169E1?logo=postgresql)](https://www.postgresql.org/)

**Live application:** https://yemom-inventory-system.vercel.app/

**Source code:** https://github.com/yemom/inventory-system

> **Project status:** The repository contains substantial ERP functionality, automated tests, database migrations, deployment configuration, and engineering documentation. The presence of these components does not independently establish that every workflow or hosted deployment is production-ready. Review the verification and operational requirements below before using the system for real business transactions.

---

## Table of Contents

- [Overview](#overview)
- [Core Features](#core-features)
- [ERP Modules](#erp-modules)
- [Business Workflows](#business-workflows)
- [Technology Stack](#technology-stack)
- [System Architecture](#system-architecture)
- [Repository Structure](#repository-structure)
- [User Roles and Permissions](#user-roles-and-permissions)
- [AI and Business Intelligence](#ai-and-business-intelligence)
- [Financial and Inventory Integrity](#financial-and-inventory-integrity)
- [Payment Integration](#payment-integration)
- [Getting Started](#getting-started)
- [Environment Configuration](#environment-configuration)
- [Running the Application](#running-the-application)
- [Testing and Quality Assurance](#testing-and-quality-assurance)
- [Deployment](#deployment)
- [Security](#security)
- [Known Limitations and Production Requirements](#known-limitations-and-production-requirements)
- [Documentation](#documentation)
- [Contributing](#contributing)
- [License](#license)

---

## Overview

Many businesses manage sales, stock, purchasing, expenses, employee operations, and financial records using separate tools. This creates fragmented information, inconsistent calculations, and limited visibility into day-to-day operations.

StockFlow addresses this problem through an integrated business management platform.

It connects operational workflows so that a business event can update the relevant records through the backend:

- A sale records a sales transaction and its associated inventory movement.
- A purchase order becomes stock when goods are received.
- A customer return follows an approval workflow before stock and financial records are reversed.
- A payment updates the outstanding balance of its associated business document.
- Approved expenses contribute to financial reporting.
- Accounting services manage journal entries, reconciliation, and financial periods.
- Forecasting analyzes recorded business history to support inventory and operational decisions.

The application uses a modular architecture rather than independently deployed microservices. The frontend provides the business interface, while the Spring Boot backend owns business rules, authorization, persistence, and transactional operations.

### Product goals

1. Centralize business operations in one platform.
2. Maintain consistent inventory records across warehouses.
3. Improve sales and purchasing workflows.
4. Provide meaningful financial and operational visibility.
5. Apply role-based access and approval controls.
6. Use historical business data for forecasting and recommendations.
7. Provide a foundation for extending the platform into broader ERP workflows.

---

## Core Features

| Area | Capabilities |
|---|---|
| Inventory management | Products, categories, warehouses, stock balances, movements, adjustments, and transfers |
| Point of sale | POS context, product search, barcode workflows, sales orders, and transaction history |
| Purchasing | Purchase orders, supplier management, approval, receiving, and purchase returns |
| Sales management | Sales orders, customer records, quotations, returns, void requests, and approval |
| Financial management | Payments, expenses, receivables, payables, and cash-flow summaries |
| Accounting | Accounts, journals, ledger, reconciliation, and financial periods |
| Tax management | Tax configuration, transaction summaries, receipt workflows, and settlements |
| HR and payroll | Employees, attendance, leave, contracts, payroll periods, payslips, and payment |
| CRM | Leads, opportunities, quotations, and sales pipeline workflows |
| Manufacturing | Bills of materials, production orders, and stock consumption |
| Business intelligence | Revenue forecasting, demand prediction, anomaly detection, and reorder recommendations |
| Integrations | Chapa hosted checkout and optional OpenAI-compatible assistant phrasing |

---

## ERP Modules

### 1. Organization and Access Management

Manage the organizational structure and user access.

Capabilities include:

- Organization provisioning.
- Branch management.
- User management.
- Role and permission assignment.
- Branch settings.
- Permission-controlled administrative operations.

The backend uses authenticated request context and permission checks to control access to protected operations.

### 2. Product and Inventory Management

Manage product information and stock across warehouses.

Capabilities include:

- Product creation and management.
- Product categories.
- Product pricing and cost information.
- Barcode-oriented product lookup.
- Warehouse management.
- Per-warehouse stock balances.
- Stock movement history.
- Stock transfers.
- Stock adjustments.
- Stock counts and approval workflows.
- Inventory valuation.

Stock movements are coordinated through backend inventory services and a stock ledger.

The application uses moving weighted-average costing for inventory valuation. Sale lines preserve their cost at the time of sale so that subsequent product cost changes do not silently rewrite historical sales costs.

### 3. Point of Sale and Sales Management

StockFlow provides a POS workflow for recording sales and managing sales orders.

Capabilities include:

- POS selling context.
- Product search and barcode lookup.
- Sales order creation.
- Discount validation.
- Tax-aware sales calculations.
- Payment recording.
- Sales history.
- Sale detail views.
- Return requests.
- Void and refund approval workflows.
- Sales analytics and reporting.

The intended POS workflow connects the cashier, selling branch, warehouse, product availability, sales order, inventory ledger, and payment records.

The backend must remain authoritative for sales totals, permissions, discount limits, and stock mutations.

### 4. Purchasing and Supplier Management

Manage procurement and incoming stock.

Capabilities include:

- Supplier records.
- Purchase order creation.
- Purchase approval.
- Partial receiving.
- Full receiving.
- Outstanding purchase order tracking.
- Supplier balances.
- Purchase returns.

A purchase order does not automatically increase inventory. Stock is recorded through the goods-receiving workflow.

### 5. Customer and CRM Management

Manage customer relationships and sales opportunities.

Capabilities include:

- Customer records.
- Lead management.
- Lead status tracking.
- Sales opportunities.
- Quotations.
- Quotation conversion into sales.
- Commission payout records.

Customer and CRM records support sales operations without replacing the sales transaction as the financial record.

### 6. Finance and Expense Management

Manage business payments and operating expenses.

Capabilities include:

- Sales payments.
- Purchase payments.
- Customer refunds.
- Expense creation.
- Expense approval and rejection.
- Accounts receivable.
- Accounts payable.
- Cash-flow reporting.
- Outstanding balance tracking.

Payments are associated with their business documents. The backend derives the relevant direction, party, and document status instead of trusting arbitrary payment status supplied by the frontend.

### 7. Accounting

The accounting module provides accounting records and financial reporting workflows.

Capabilities include:

- Chart of accounts.
- Journal entries.
- Journal posting.
- Journal reversal.
- General ledger.
- Accounting synchronization.
- Account reconciliation.
- Financial periods.
- Period close and reopen workflows.
- Financial statements.

Operational financial summaries and accounting journal records are related but distinct. Financial and accounting outputs should be reconciled against the organization's accounting policy before being relied upon.

### 8. Tax Management

Capabilities include:

- Tax configuration.
- Tax period summaries.
- Transaction-level tax drill-downs.
- Tax receipt workflows.
- Tax settlements.
- Accounting integration for settlements.

Tax calculations depend on the tax information recorded against transactions. Missing or ambiguous classifications must be reviewed rather than silently assumed.

Tax summaries are not a substitute for statutory filing or professional tax advice.

### 9. Human Resources and Payroll

Capabilities include:

- Employee contracts.
- Attendance.
- Leave management.
- Payroll profiles.
- Payroll periods.
- Payroll finalization.
- Payslips.
- Payroll payment.

Payroll finalization depends on applicable tax and pension rules. Those rules require verification by qualified local professionals before real payroll use.

### 10. Manufacturing

Capabilities include:

- Bills of materials.
- Production orders.
- Planned production.
- In-progress production.
- Completed production.
- Cancelled production.
- Component stock consumption.
- Finished-goods stock movements.

Production completion coordinates component consumption and finished-goods inventory through the stock workflow.

### 11. Reporting and Analytics

Capabilities include:

- Operational dashboards.
- Sales reports.
- Inventory reports.
- Low-stock reporting.
- Inventory valuation.
- Financial summaries.
- Profit and loss reporting.
- Receivables and payables.
- Revenue forecasting.
- Demand forecasting.
- Anomaly detection.
- Inventory recommendations.

Sensitive financial reporting is controlled through backend permissions.

---

## Business Workflows

StockFlow connects business records through defined workflows.

### Sales workflow

```text
Cashier / Salesperson
        |
        v
POS Context
        |
        v
Product Search and Stock Validation
        |
        v
Sales Order Creation
        |
        v
Payment Recording
        |
        v
Inventory Stock Ledger
        |
        v
Customer Balance and Sales Reports
```

### Purchasing workflow

```text
Purchase Order
      |
      v
Approval
      |
      v
Goods Receiving
      |
      v
Warehouse Stock Update
      |
      v
Supplier Balance
      |
      v
Purchase Payment
```

### Return workflow

```text
Return Request
      |
      v
Pending Approval
      |
      v
Authorized Approval
      |
      v
Stock Reversal
      |
      v
Financial Reversal
```

### Financial workflow

```text
Sales / Purchases / Expenses / Returns
                  |
                  v
            Payment Ledger
                  |
                  v
         Financial Calculations
                  |
                  v
       Accounting Synchronization
                  |
                  v
       Financial Reports and Ledger
```

These workflows describe the intended and documented application behavior. Their exact authorization, accounting, and transaction guarantees must be verified for the relevant deployment and user roles.

---

## Technology Stack

### Backend

| Technology | Purpose |
|---|---|
| Java 17 | Backend programming language |
| Spring Boot 3.5.x | Application framework |
| Spring Security | Authentication and authorization |
| Spring Data JPA | Database access and persistence |
| Hibernate | ORM and entity management |
| PostgreSQL | Relational database |
| Flyway | Versioned database migrations |
| JWT | Stateless authentication |
| BCrypt | Password hashing |
| Redis | Caching and rate-limit support |
| Maven | Dependency management and builds |
| Spring Actuator | Health and operational endpoints |
| Micrometer Prometheus | Metrics integration |

### Frontend

| Technology | Purpose |
|---|---|
| Next.js 16 | React application framework |
| React 18 | User interface |
| TypeScript | Static typing |
| Tailwind CSS | Styling |
| TanStack Query | Server-state management |
| Axios | HTTP communication |
| React Hook Form | Form management |
| Zod | Schema validation |
| Zustand | Client-side state management |
| Recharts | Data visualization |
| Lucide React | Interface icons |

### Testing and Delivery

| Technology | Purpose |
|---|---|
| JUnit 5 | Backend testing |
| Spring Boot Test | Application and integration testing |
| Spring Security Test | Security testing |
| PostgreSQL test service | Database-backed integration tests |
| Jest | Frontend unit tests |
| React Testing Library | Component tests |
| Playwright | Browser end-to-end testing |
| Google Chrome | Browser E2E execution |
| Docker | Containerization |
| GitHub Actions | Continuous integration and delivery |
| GitHub Container Registry | Container image publishing |
| Render | Backend and infrastructure deployment configuration |
| Vercel | Frontend hosting |

---

## System Architecture

StockFlow uses a modular full-stack architecture.

```text
                    USERS
                      |
                      v
              NEXT.JS FRONTEND
               React / TypeScript
                      |
                HTTPS / REST
                JWT Authentication
                      |
                      v
              SPRING BOOT API
                 /api/v1
                      |
       +--------------+---------------+
       |              |               |
       v              v               v
   SECURITY       BUSINESS         VALIDATION
   AND JWT        SERVICES         AND DTOs
       |              |               |
       +--------------+---------------+
                      |
                      v
                DATA ACCESS
               Spring Data JPA
                      |
          +-----------+-----------+
          |           |           |
          v           v           v
      PostgreSQL    Redis      Flyway
      ERP Data      Cache      Migrations
          |
          v
   BUSINESS RECORDS
   Sales / Inventory / Finance
   Accounting / HR / Manufacturing
          |
          v
   REPORTING AND INTELLIGENCE
```

### Architectural principles

- Backend-owned business rules.
- REST API communication.
- DTO-based request and response boundaries.
- Service-oriented business operations.
- Repository-based persistence.
- JWT authentication.
- Permission-based authorization.
- Database migrations.
- Transactional business workflows.
- Centralized financial calculations.
- Shared stock-ledger operations.

### Backend request flow

1. A frontend page requests or mutates data through a domain API module.
2. The shared HTTP client attaches the authentication token and applicable branch context.
3. Spring Security authenticates the request.
4. Controllers validate request data and permissions.
5. Services enforce business rules and coordinate operations.
6. Repositories persist or retrieve records.
7. The API returns the appropriate response.

The frontend is not an authorization boundary. Protected operations must be enforced by the backend.

### API base path

```text
/api/v1
```

The API contract is defined by the backend controllers, DTOs, validation rules, and authorization behavior.

The repository includes an API endpoint audit and a frontend route/API inventory. These are engineering references, not generated OpenAPI specifications.

---

## Repository Structure

```text
inventory-system/
│
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/inventory/backend/
│   │   │   │   ├── controller/
│   │   │   │   ├── dto/
│   │   │   │   ├── model/
│   │   │   │   ├── repository/
│   │   │   │   ├── service/
│   │   │   │   ├── finance/
│   │   │   │   ├── security/
│   │   │   │   ├── tenant/
│   │   │   │   ├── ai/
│   │   │   │   ├── chatbot/
│   │   │   │   ├── chapa/
│   │   │   │   ├── compliance/
│   │   │   │   └── config/
│   │   │   └── resources/
│   │   │       └── db/migration/
│   │   └── test/
│   ├── Dockerfile
│   ├── pom.xml
│   └── mvnw
│
├── frontend/
│   ├── src/
│   │   ├── app/
│   │   │   ├── (auth)/
│   │   │   ├── (dashboard)/
│   │   │   └── (public)/
│   │   ├── components/
│   │   ├── hooks/
│   │   ├── lib/
│   │   │   └── api/
│   │   ├── providers/
│   │   ├── types/
│   │   └── __tests__/
│   ├── e2e/
│   ├── Dockerfile
│   ├── package.json
│   ├── next.config.js
│   └── playwright.config.ts
│
├── docs/
│   ├── architecture.md
│   ├── backend-architecture.md
│   ├── frontend-architecture.md
│   ├── deployment.md
│   ├── testing.md
│   ├── database-design.md
│   ├── financial-calculations.md
│   ├── roles-and-permissions.md
│   ├── intelligence.md
│   ├── chatbot.md
│   ├── payments-chapa.md
│   ├── API_ENDPOINT_AUDIT.md
│   └── README.md
│
├── scripts/
│   ├── test-backend.ps1
│   └── test-e2e.ps1
│
├── .github/
│   └── workflows/
│
├── docker-compose.yml
├── docker-compose.test.yml
├── render.yaml
├── .env-example
└── README.md
```

The structure above highlights the principal project boundaries rather than every tracked file.

---

## User Roles and Permissions

StockFlow uses a permission catalogue to control access to business operations.

| Role | Main responsibilities |
|---|---|
| SUPER_ADMIN | Full administrative access |
| Manager | Business operations, staff management, and financial visibility |
| Supervisor | Operational oversight and approval workflows |
| Cashier | POS sales and permitted cashier operations |
| Inventory Staff | Stock receiving, transfers, and inventory operations |
| HR | Workforce records and payroll preparation |
| Manufacturing | Production orders and bills of materials |

Additional legacy role identifiers are retained for compatibility but are not necessarily assignable through normal staff management.

### Permission principles

- Permissions are enforced by the backend.
- Frontend navigation reflects permissions but does not replace API authorization.
- Managers cannot assign Super Admin privileges.
- Supervisors have restricted access to sensitive financial information.
- Cashiers have restrictions on viewing other employees' sales.
- Inventory Staff cannot perform sales or access protected financial reports.
- Sensitive workflows can require a second authorized person.

For the detailed permission matrix, see [Roles and Permissions](docs/roles-and-permissions.md).

---

## AI and Business Intelligence

StockFlow includes an application-level intelligence service implemented in Java.

**Important:** The forecasting engine is not an external generative AI model. It uses statistical forecasting and inventory-analysis methods against the application's recorded business data.

### Forecasting

The documented forecasting candidates include:

| Model | Intended use |
|---|---|
| Naive forecast | Limited historical observations |
| Moving average | Relatively stable demand |
| Holt exponential smoothing | Trend-based demand |
| Holt with weekly seasonality | Demand with recurring weekly patterns |

Model selection uses chronological backtesting rather than randomly shuffling time-series observations.

### Forecast evaluation

The intelligence service reports:

- MAE — Mean Absolute Error.
- RMSE — Root Mean Squared Error.
- MAPE — Mean Absolute Percentage Error, where valid.
- Prediction intervals.
- Confidence-related information.

Forecasting should return an insufficient-data explanation when the available historical information cannot support a meaningful prediction.

### Inventory intelligence

Documented capabilities include:

- Demand prediction.
- Revenue forecasting.
- Reorder recommendations.
- Safety-stock calculations.
- Inventory turnover.
- Slow-moving stock identification.
- Anomaly detection.
- Seasonal trend analysis.

### Business assistant

The business assistant uses application services and reporting calculations to answer business questions.

Its documented default provider is deterministic. An optional OpenAI-compatible provider can rephrase already-computed and validated results.

The external language model is not the source of financial calculations and must not be allowed to approve payments, mutate inventory, or independently post business transactions.

### AI configuration

Relevant environment variables include:

```dotenv
AI_ENABLED=true
AI_HISTORY_DAYS=540
AI_DEMAND_HISTORY_DAYS=365
AI_CONFIDENCE=0.95
AI_DAILY_HORIZON=14
AI_MAX_DEMAND_MODELS=25
AI_MIN_DEMAND_OBSERVATIONS=28
AI_PERSIST_MODEL_VERSIONS=true

CHATBOT_ENABLED=true
CHATBOT_PROVIDER=deterministic
CHATBOT_LLM_PHRASED=false
```

For details, see [Business Intelligence](docs/intelligence.md) and [Business Assistant](docs/chatbot.md).

Forecasts are estimates, not guarantees. Their usefulness depends on historical data quality, trading volume, and business conditions.

---

## Financial and Inventory Integrity

Financial and inventory calculations should be consistent across the application.

### Financial calculations

The backend uses a centralized financial calculation implementation.

The documented calculations distinguish:

- Gross sales.
- Sales returns.
- Net sales.
- Sales tax.
- Cost of goods sold.
- Gross profit.
- Operating expenses.
- Net profit.
- Cash received.
- Cash paid.
- Accounts receivable.
- Accounts payable.
- Inventory valuation.

### Costing

The documented inventory costing method is moving weighted average.

```text
New average cost =
    (Existing inventory value + Incoming inventory value)
    /
    (Existing quantity + Incoming quantity)
```

Sale lines retain the cost snapshot recorded when the sale occurs.

This prevents later product cost changes from silently changing the historical cost of earlier sales.

### Stock ledger

Stock movements are managed through backend stock services.

The documented movement categories include:

- Sales.
- Goods receiving.
- Transfers.
- Adjustments.
- Stock counts.
- Damage and expiry.
- Returns.
- Production movements.

Transfers record both the outgoing and incoming warehouse movement.

For the exact calculation rules, see [Financial Calculations](docs/financial-calculations.md).

---

## Payment Integration

StockFlow supports manual payment methods and an optional Chapa hosted-checkout integration.

### Supported payment workflows

The documented manual payment methods include:

- CASH
- BANK_TRANSFER
- MOBILE_MONEY
- CARD
- CHEQUE
- CREDIT

Other workflows include supplier payments and customer refunds.

### Chapa integration

The Chapa integration uses hosted checkout and server-side transaction verification.

The documented lifecycle is:

```text
Payment Initialization
        |
        v
     PENDING
        |
        v
Chapa Hosted Checkout
        |
        v
Server-side Verification
        |
        +------> COMPLETED
        |
        +------> FAILED / CANCELLED / EXPIRED
```

A transaction must not be treated as paid merely because checkout was initialized or the browser returned to the application.

The backend verifies the transaction with Chapa and checks the relevant transaction reference, amount, currency, and payment status.

### Sandbox configuration

```dotenv
CHAPA_ENABLED=true
CHAPA_MODE=sandbox
CHAPA_BASE_URL=https://api.chapa.co/v1

CHAPA_SECRET_KEY=YOUR_TEST_SECRET_KEY
CHAPA_CALLBACK_URL=https://your-backend.example.com/api/v1/payments/chapa/callback
CHAPA_RETURN_URL=https://your-frontend.example.com/payments/chapa/return
CHAPA_WEBHOOK_SECRET=YOUR_WEBHOOK_SECRET
```

Use actual test credentials from the Chapa developer dashboard. Never commit payment secrets or expose them through frontend environment variables.

If sandbox credentials are unavailable, disable Chapa until it is configured.

See [Chapa Payments Documentation](docs/payments-chapa.md).

---

## Getting Started

### Prerequisites

For the Docker-based setup:

- Git.
- Docker Desktop or Docker Engine.
- Docker Compose v2.

For development outside Docker:

- Java 17.
- Node.js 20.9 or later.
- npm.
- PostgreSQL.
- Redis.

### 1. Clone the repository

```bash
git clone https://github.com/yemom/inventory-system.git
cd inventory-system
```

### 2. Create the environment file

Windows PowerShell:

```powershell
Copy-Item .env-example .env
```

Git Bash or Linux:

```bash
cp .env-example .env
```

### 3. Configure required secrets

Edit `.env` and replace the example values.

At minimum, configure:

```dotenv
POSTGRES_USER=stockflow
POSTGRES_PASSWORD=CHANGE_ME_DATABASE_PASSWORD
POSTGRES_DB=stockflow_db

DATABASE_URL=jdbc:postgresql://db:5432/stockflow_db
DATABASE_USERNAME=stockflow
DATABASE_PASSWORD=CHANGE_ME_DATABASE_PASSWORD

REDIS_HOST=redis
REDIS_PORT=6379
REDIS_PASSWORD=CHANGE_ME_REDIS_PASSWORD

JWT_SECRET=CHANGE_ME_TO_A_LONG_RANDOM_SECRET

SUPER_ADMIN_USERNAME=superadmin
SUPER_ADMIN_EMAIL=admin@example.com
SUPER_ADMIN_PASSWORD=CHANGE_ME_ADMIN_PASSWORD
```

Generate a JWT signing secret:

```bash
openssl rand -hex 32
```

Use strong, unique passwords.

The example values above are placeholders. Replace them before starting the application.

### 4. Validate configuration

```bash
docker compose config
```

Review the resolved configuration and ensure that no placeholder or unintended secret is being used.

### 5. Start the application

```bash
docker compose up --build -d
```

Check the containers:

```bash
docker compose ps
```

---

## Running the Application

The main Docker Compose configuration exposes the following local services:

| Service | Address |
|---|---|
| Frontend | http://localhost:3005 |
| Backend API | http://localhost:8081/api/v1 |
| Backend health | http://localhost:8081/actuator/health |
| PostgreSQL | localhost:5434 |
| Redis | localhost:6380 |

### View logs

Backend:

```bash
docker compose logs -f backend
```

Frontend:

```bash
docker compose logs -f frontend
```

All services:

```bash
docker compose logs -f
```

### Stop the application

```bash
docker compose down
```

To remove the local database and Redis volumes:

```bash
docker compose down -v
```

**Warning:** `docker compose down -v` deletes the associated local persistent volumes and their data. Do not use it unless you intentionally want to reset the local environment.

---

## Running Frontend Independently

```bash
cd frontend
npm ci
```

Create `frontend/.env.local`:

```dotenv
NEXT_PUBLIC_API_BASE_URL=http://localhost:8081/api/v1
NEXT_PUBLIC_APP_NAME=StockFlow
NEXT_PUBLIC_APP_URL=http://localhost:3000
```

Start the development server:

```bash
npm run dev
```

The frontend development server runs on:

```text
http://localhost:3000
```

Available frontend scripts:

```bash
npm run dev
npm run build
npm run start
npm run lint
npm run type-check
npm test
npm run test:e2e
npm run test:e2e:chrome
npm run test:e2e:headed
npm run test:e2e:ui
npm run test:e2e:debug
npm run test:e2e:report
```

---

## Running Backend Independently

From the backend directory:

Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Git Bash or Linux:

```bash
./mvnw spring-boot:run
```

The backend requires a reachable PostgreSQL database and valid required environment variables.

The application listens on port `8080` inside its container. The main Docker Compose configuration maps it to host port `8081`.

See [Deployment Guide](docs/deployment.md) for additional configuration details.

---

## Testing and Quality Assurance

StockFlow includes backend, frontend, database-backed integration, and browser end-to-end tests.

### Backend tests

The repository provides a PowerShell helper that provisions an isolated PostgreSQL 16 test database and cleans it up afterward.

From the repository root:

```powershell
.\scripts\test-backend.ps1
```

For a clean verification run:

```powershell
.\scripts\test-backend.ps1 clean verify
```

The test profile uses:

```text
TEST_DATABASE_URL
TEST_DATABASE_USERNAME
TEST_DATABASE_PASSWORD
```

These variables must point to a disposable test database, never to development, staging, or production business data.

### Frontend tests

From `frontend/`:

```bash
npm ci
npm run type-check
npm run lint
npm test -- --ci
npm run build
```

### Chrome end-to-end tests

Install the required browser:

```bash
cd frontend
npm ci
npx playwright install chrome
cd ..
```

Run the repository-level E2E workflow:

```powershell
.\scripts\test-e2e.ps1
```

The test runner provisions an isolated PostgreSQL database and executes browser workflows against the application.

Available browser commands from `frontend/`:

```bash
npm run test:e2e:chrome
npm run test:e2e:headed
npm run test:e2e:ui
npm run test:e2e:debug
npm run test:e2e:report
```

The browser test configuration and reports are described in [Automated Testing](docs/testing.md).

### Testing principles

- Do not use production business data in automated tests.
- Keep database-backed integration tests isolated.
- Preserve meaningful assertions.
- Test authorization through direct API requests.
- Test inventory and payment state transitions.
- Verify frontend-to-backend API contracts.
- Test migrations against a clean database.
- Do not treat a successful build as proof of business correctness.

---

## Deployment

The repository contains Dockerfiles, Docker Compose configurations, GitHub Actions workflows, and a Render deployment blueprint.

### Frontend

The configured frontend deployment is:

https://yemom-inventory-system.vercel.app/

The browser-facing API base URL is configured through:

```dotenv
NEXT_PUBLIC_API_BASE_URL=https://your-backend.example.com/api/v1
```

Because `NEXT_PUBLIC_*` variables are included in the frontend build, configure the correct public API URL before building and deploying.

### Backend

The configured backend service URL documented for the project is:

https://inventory-system-vxcz.onrender.com

The backend requires valid database, JWT, CORS, and supporting service configuration.

### Database

The repository contains a Render-managed PostgreSQL configuration and also documents a Supabase Session Pooler deployment option in its environment template.

Choose the actual database provider used by the target deployment. Do not mix connection settings from different providers or replace a live database without a verified backup and migration plan.

### Required production configuration

At minimum, review:

- `DATABASE_URL`
- `DATABASE_USERNAME`
- `DATABASE_PASSWORD`
- `JWT_SECRET`
- `CORS_ALLOWED_ORIGINS`
- Redis connection settings
- Super-admin bootstrap credentials
- Chapa credentials, if enabled
- Public frontend and backend URLs

Use exact allowed browser origins. Do not use broad wildcard CORS rules with credentialed authentication.

A successful Vercel deployment does not prove that the backend is reachable, and a successful backend health response does not prove that every business workflow is functioning.

---

## Security

Security controls are enforced primarily in the backend.

Documented controls include:

- JWT-based stateless authentication.
- BCrypt password hashing.
- Role-based permissions.
- Method-level authorization.
- Branch request-context validation.
- Tenant-aware data handling.
- Input validation.
- Protected administrative operations.
- Approval workflows for sensitive operations.
- Payment verification.
- Environment-based secret configuration.
- Rate-limit support.
- Audit events for selected administrative and financial operations.

### Important security principles

1. Never trust frontend navigation as an authorization control.
2. Never expose JWT signing secrets, database passwords, or payment secrets.
3. Validate organization and branch access for sensitive records.
4. Verify payment status on the backend.
5. Preserve stock and financial transaction consistency.
6. Restrict administrative operations to authorized users.
7. Rotate any credential that may have been exposed.
8. Test direct API authorization, not only UI visibility.

Tenant and branch isolation must be verified across all sensitive data paths before production use.

---

## Known Limitations and Production Requirements

StockFlow has substantial implemented functionality, but several areas require further validation before a business relies on it.

| Area | Requirement or limitation |
|---|---|
| Tenant isolation | Verify every sensitive repository query and operation across organizations and branches |
| Accounting | Reconcile posting, reversal, and financial statements against the organization's accounting policy |
| Ethiopian tax | Obtain qualified professional validation of rates, classifications, and statutory treatment |
| Payroll | Validate pension and employment-tax rules before real payroll processing |
| Tax receipts | Current receipt storage uses the application host's local filesystem; durable storage is needed for replaceable or multi-instance deployments |
| Chapa | Validate real sandbox credentials, callbacks, webhooks, idempotency, and reconciliation before live payments |
| Database operations | Establish and test backups, restoration, migration recovery, and monitoring |
| Forecasting | Forecast quality depends on sufficient and accurate historical data |
| Inventory traceability | Full lot/batch traceability is not currently supported |
| Currency | Multi-currency conversion is not currently supported |
| Performance | Validate capacity and database behavior under the intended production workload |
| Release verification | Confirm automated CI results and live deployment health for the exact release commit |

Historical engineering reports are useful for understanding previous work, but their results should not be treated as current verification. Re-run the relevant checks against the commit and environment being deployed.

---

## Documentation

The repository contains detailed engineering and domain documentation.

| Document | Description |
|---|---|
| [Documentation Index](docs/README.md) | Complete documentation catalogue |
| [System Architecture](docs/architecture.md) | Runtime architecture and business data flows |
| [Backend Architecture](docs/backend-architecture.md) | Backend structure and service responsibilities |
| [Frontend Architecture](docs/frontend-architecture.md) | Frontend routes, providers, state, and API communication |
| [Deployment Guide](docs/deployment.md) | Environment and deployment procedures |
| [Automated Testing](docs/testing.md) | Backend, frontend, and browser testing |
| [Database Design](docs/database-design.md) | Database relationships and structure |
| [Database Operations](docs/database-operations.md) | Migration, backup, and recovery procedures |
| [Financial Calculations](docs/financial-calculations.md) | Financial formulas and costing assumptions |
| [Roles and Permissions](docs/roles-and-permissions.md) | User roles and authorization matrix |
| [Business Intelligence](docs/intelligence.md) | Forecasting, anomaly detection, and recommendations |
| [Business Assistant](docs/chatbot.md) | Assistant behavior and optional provider integration |
| [Chapa Payments](docs/payments-chapa.md) | Hosted checkout and payment verification |
| [Tax and Payroll Rules](docs/ethiopian-tax-payroll-rule-register.md) | Tax and payroll assumptions requiring professional review |
| [API Endpoint Audit](docs/API_ENDPOINT_AUDIT.md) | Point-in-time endpoint audit |
| [Security Audit](docs/SECURITY_AUDIT.md) | Security review and findings |
| [POS Engineering Report](docs/POS_ENGINEERING_REPORT.md) | POS implementation and verification notes |
| [AI Forecasting Report](docs/AI_FORECASTING_ENGINEERING_REPORT.md) | Forecasting implementation and verification notes |

Engineering reports are historical records. Refer to their dates and commit references before relying on reported results.

---

## Contributing

Contributions and engineering improvements should preserve StockFlow's business rules and architectural boundaries.

### Contribution workflow

1. Fork the repository or create a feature branch.
2. Review the relevant architecture and domain documentation.
3. Make changes within the appropriate module.
4. Add or update tests.
5. Run relevant backend and frontend verification.
6. Update documentation when behavior or configuration changes.
7. Submit a pull request with implementation details and verification results.

### Engineering expectations

- Keep business rules in backend services.
- Avoid duplicating financial calculations in the frontend.
- Use DTOs rather than exposing persistence entities as API contracts.
- Preserve authorization and tenant boundaries.
- Use Flyway migrations for versioned schema changes.
- Preserve stock-ledger consistency.
- Make payment operations safe against duplicate processing.
- Avoid committing secrets or local database files.
- Document known limitations honestly.
- Do not report unverified tests or deployments as successful.

---

## License

No `LICENSE` file is currently present in this repository. Therefore, the project's reuse, modification, and redistribution terms have not been formally declared.

---

**StockFlow — One platform for connected business operations.**

Repository: https://github.com/yemom/inventory-system

Application: https://yemom-inventory-system.vercel.app/
