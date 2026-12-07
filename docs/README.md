# Documentation index

This index covers the project guides, domain references, and engineering
reports in this repository. Start with the [project README](../README.md) for
setup, architecture, test commands, and operational caveats.

## Current engineering guides

| Document | Scope |
|---|---|
| [System architecture](architecture.md) | Runtime components, business data flow, security boundaries, and operational limitations |
| [Backend architecture](backend-architecture.md) | Java packages, request pipeline, transactional workflows, and persistence |
| [Frontend architecture](frontend-architecture.md) | App Router structure, providers, API client, state, and browser tests |
| [ERP implementation ledger](erp-implementation-ledger.md) | ERP implementation traceability and delivery notes |
| [ERP transformation roadmap](erp-transformation-roadmap.md) | Capability areas, sequencing, and delivery gates |
| [Performance architecture](performance-architecture.md) | Caching, rate limits, database access, observability, and scaling considerations |
| [Deployment guide](deployment.md) | Local and hosted deployment configuration and operational procedures |
| [Automated testing](testing.md) | Backend, frontend, and Chrome E2E test setup |
| [Load testing](load-testing.md) | Load-test scenarios, execution, and interpretation |
| [Database design](database-design.md) | Relational model and domain relationships |
| [Database operations](database-operations.md) | Migration, backup, restore, and operational procedures |
| [Database scaling](database-scaling.md) | Database capacity, replication, availability, and monitoring |
| [Financial calculations](financial-calculations.md) | Financial formulas, costing assumptions, and limitations |
| [Roles and permissions](roles-and-permissions.md) | Permission catalogue, role behavior, and approval boundaries |
| [Rate limiting](rate-limiting.md) | Rate-limit behavior and configuration |
| [Business intelligence](intelligence.md) | Forecasting, anomaly detection, inventory advice, and model traceability |
| [Business assistant](chatbot.md) | Assistant behavior, optional provider configuration, privacy, and fallback rules |
| [Chapa payments](payments-chapa.md) | Sandbox setup, checkout, callbacks, webhooks, and payment lifecycle |
| [Ethiopian tax and payroll rule register](ethiopian-tax-payroll-rule-register.md) | Configured tax/payroll assumptions and required professional review |

## API and implementation references

| Document | Scope |
|---|---|
| [API endpoint audit](API_ENDPOINT_AUDIT.md) | Point-in-time review of backend routes and frontend API usage |
| [Route/API inventory](route-api-inventory.json) | Machine-readable frontend route and API-call inventory |
| [Data reconciliation report](data-reconciliation-report.md) | Reconciliation rules and checks across operational records |
| [Production connectivity notes](PRODUCTION_CONNECTIVITY.md) | Environment connectivity and deployment troubleshooting notes |
| [Tax rule validation](../TAX_RULE_VALIDATION.md) | Tax assumptions and validation status |
| [Backend Maven help](../backend/HELP.md) | Maven-generated reference material; not a StockFlow API or domain guide |

The API audit and route inventory are references, not generated OpenAPI
contracts. Backend controllers, DTOs, validation, and authorization remain the
implementation source of truth.

## Engineering reports and audits

These reports record findings or verification from a particular point in time.
Treat their test counts, migration ranges, deployment observations, and
readiness decisions as historical evidence only; re-run the relevant checks
against the commit and environment being evaluated.

| Document | Scope |
|---|---|
| [Initial assessment](../INITIAL_ASSESSMENT.md) | Sanitized historical assessment and follow-up areas |
| [Project status snapshot](../PROJECT_STATUS.md) | Historical engineering status; consult its update date |
| [Comprehensive engineering audit](STOCKFLOW_COMPREHENSIVE_AUDIT.md) | Broad implementation review and reported findings |
| [Final engineering report](FINAL_ENGINEERING_REPORT.md) | Point-in-time implementation and verification summary |
| [Production-readiness report](FINAL_PRODUCTION_READINESS_REPORT.md) | Historical readiness classification and blockers |
| [Security audit](SECURITY_AUDIT.md) | Point-in-time security-control review |
| [Database audit](database-audit.md) | Relational integrity and database findings |
| [Database and migration report](DATABASE_AND_MIGRATION_REPORT.md) | Migration and schema verification at the report date |
| [POS engineering report](POS_ENGINEERING_REPORT.md) | POS context, warehouse resolution, and related verification |
| [AI forecasting engineering report](AI_FORECASTING_ENGINEERING_REPORT.md) | Forecasting implementation and reported checks |
| [Chapa engineering report](ENGINEERING-REPORT-chapa.md) | Payment integration implementation and reported verification |
| [Financial audit](existing-system-financial-audit-2026-10.md) | Dated financial implementation audit and open questions |

## Documentation maintenance

- Update the relevant guide when behavior, configuration, or operational
  procedures change.
- Record verification dates and commit references in reports; do not copy old
  test counts into current setup documentation.
- Keep secrets, live credentials, private connection strings, and personal
  local paths out of documentation and examples.
- Removing a secret from the current file does not remove it from Git history.
  Rotate any credential that may have been active and follow the repository
  owner's history-remediation process.
- The historical initial assessment has been sanitized. If any value it once
  recorded was a real credential, it should be considered exposed until
  rotated or revoked.
