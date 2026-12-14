# StockFlow Production Roadmap Plan

## Summary

This plan converts the eight-phase production roadmap into an executable,
dependency-ordered backlog. Existing records and API contracts must remain
compatible. The plan begins with reproducible builds and isolation, then
advances through database, inventory, finance, payments, ERP modules and
production verification.

## Technical Context

- Backend: Spring Boot 3.5, Java 17, Maven, PostgreSQL, Flyway, JPA.
- Frontend: Next.js 16, React, TypeScript.
- Existing CI: `.github/workflows/ci.yml`.
- Existing test database: disposable PostgreSQL 16.
- Existing verification reports:
  `docs/erp-transformation-roadmap.md`,
  `docs/existing-system-financial-audit-2026-10.md`,
  `docs/ethiopian-tax-payroll-rule-register.md`,
  `docs/FINAL_PRODUCTION_READINESS_REPORT.md`.

## Constitution Check

- Preserve existing authentication and authorization behavior.
- Tenant and branch isolation is mandatory and fails closed.
- Financial and stock mutations remain transactional and idempotent.
- Existing enum values and API contracts remain unchanged.
- Production schema changes use Flyway, never implicit `ddl-auto=update`.
- Tax and payroll remain gated until professionally verified.
- No live credentials or payment transactions are used in tests.
- No merge, push, deployment or destructive migration occurs without approval.

## Applied Guidelines

- Spring Boot: use existing services/controllers/repositories and transaction boundaries.
- PostgreSQL: use migration-backed constraints, indexed foreign keys and
  rollback/rehearse populated data.
- Frontend: preserve App Router, permission gates and runtime locale behavior.

## Implementation Steps

### 1.1 [Cross-cutting] Stabilize CI and builds
Map: REQ-001

- Remove duplicate Maven clean/compile/test work.
- Remove Maven 429 risk and make repository resolution reproducible.
- Pin JDK and Maven compatibility.
- Separate compile, unit, integration and reporting stages.
- Require migration, backend, frontend and Docker evidence from one commit.

### 2.1 [G1] Complete tenant isolation
Map: REQ-002

- Audit every tenant-owned entity and repository query.
- Fail closed for missing organization/tenant context.
- Extend JWT and request context verification.
- Remove unsafe default tenant compatibility paths.
- Add two-organization positive and negative access tests.

### 2.2 [G1] Complete branch and warehouse authorization
Map: REQ-002

- Use stable organization/branch/warehouse foreign keys.
- Validate every branch and warehouse mutation against membership and permissions.
- Prevent cross-branch detail, aggregate, export, approval and callback access.

### 2.3 [G1] Harden secrets and audit logging
Map: REQ-002

- Inventory tracked and runtime secrets.
- Add actor, tenant, branch, action, object, correlation ID and outcome to audit events.
- Define a fail-safe strategy for required audit records.

### 3.1 [G2] Establish one migration owner
Map: REQ-003

- Set production Hibernate mode to validation.
- Add migration policy and a single Flyway owner.
- Extend migration tests for clean and populated databases.

### 3.2 [G2] Backfill and constrain production data
Map: REQ-003

- Dry-run ambiguous organization, branch and warehouse mappings.
- Reconcile pre/post migration control totals.
- Add safe constraints and rollback/restore evidence.

### 4.1 [G3] Complete inventory receiving and reservations
Map: REQ-004

- Preserve receiving, partial receiving and return workflows.
- Add atomic stock reservations and exact release/cancel behavior.
- Reject duplicate mutations and stale concurrent updates.

### 4.2 [G3] Complete transfers and adjustments
Map: REQ-004

- Add end-to-end transfer in-transit, receive and cancel states.
- Add adjustment approval, reversal and audit history.
- Reconcile on-hand, movements and valuation.

### 5.1 [G4] Complete source-to-ledger postings
Map: REQ-005

- Integrate sales, returns, purchases, receipts, payments, expenses,
  payroll, stock adjustments and approved reversals.
- Require balanced source-linked journal entries and idempotency keys.
- Enforce posting-period locks and reversal history.

### 5.2 [G4] Complete reconciliation
Map: REQ-005

- Reconcile sales, AR, purchases, AP, cash, bank, inventory and tax subledgers.
- Add accountant-verifiable trial balance, P&L, balance sheet and aging.

### 6.1 [G5] Complete Chapa lifecycle
Map: REQ-006

- Verify sandbox checkout and callback behavior.
- Replay callbacks safely and enforce webhook and payment idempotency.
- Reconcile settlements and add refund/reversal evidence.

### 7.1 [G6] Complete payroll and HR
Map: REQ-007

- Separate employee identity from login account.
- Add effective-dated contracts, salary history, attendance and leave.
- Keep statutory calculations gated by professional verification.

### 7.2 [G6] Complete approvals and reporting
Map: REQ-007

- Apply common maker-checker policy and escalation rules.
- Add approval history and separation-of-duties checks.
- Complete tax, CRM, manufacturing and reporting authorization and lifecycle tests.

### 8.1 [Cross-cutting] Production verification
Map: REQ-008

- Run backend, frontend, migration, integration, security, Chrome E2E,
  performance and deployment checks.
- Verify backups and restore.
- Verify live configuration and hosted services only with approval and credentials.

## Project Structure

- Backend CI: `.github/workflows/ci.yml`
- Backend Maven: `backend/pom.xml`
- Backend migrations: `backend/src/main/resources/db/migration/`
- Backend security: `backend/src/main/java/com/inventory/backend/security/`
- Backend tenant: `backend/src/main/java/com/inventory/backend/tenant/`
- Inventory: `backend/src/main/java/com/inventory/backend/service/`
- Frontend: `frontend/src/`
- Test data: `docker-compose.test.yml`
- Documentation: `docs/`

## Task Breakdown

### Phase 1: Setup

- [ ] T001 [Cross-cutting] [Plan:1.1] Pin Maven Wrapper and JDK version in `backend/pom.xml`, `backend/mvnw` and `.github/workflows/ci.yml`.
- [ ] T002 [Cross-cutting] [Plan:1.1] Replace duplicate backend compile and test clean phases with one reproducible Maven lifecycle in `.github/workflows/ci.yml`.
- [ ] T003 [Cross-cutting] [Plan:1.1] Add Maven dependency and HTTP retry configuration to `backend/.mvn/` for reproducible resolution and 429 handling.
- [ ] T004 [Cross-cutting] [Plan:1.1] Verify CI backend tests and frontend build use only disposable test configuration.

### Phase 2: Tenant and security foundation

- [ ] T005 [G1] [P] [Plan:2.1] Inventory organization-owned entities and repository queries under `backend/src/main/java/com/inventory/backend/model/` and repositories.
- [ ] T006 [G1] [P] [Plan:2.1] Verify JWT organization/tenant claims in `backend/src/main/java/com/inventory/backend/security/`.
- [ ] T007 [G1] [Plan:2.1,2.2] Replace missing tenant fallback behavior in `backend/src/main/java/com/inventory/backend/tenant/TenantContext.java`.
- [ ] T008 [G1] [Plan:2.1] Add two-organization list, detail, mutation and report isolation tests under `backend/src/test/java/`.
- [ ] T009 [G1] [Plan:2.2] Audit branch-scoped controllers and services for caller-supplied branch/warehouse overrides.
- [ ] T010 [G1] [Plan:2.2] Add negative branch and warehouse access tests for list, detail, approval and export operations.
- [ ] T011 [G1] [Plan:2.3] Search tracked files and CI configuration for secrets and remove credential-bearing material under repository-owner policy.
- [ ] T012 [G1] [Plan:2.3] Extend audit events in `backend/src/main/java/com/inventory/backend/service/AuditLogService.java` with tenant, branch and correlation metadata.

### Phase 3: Database integrity

- [ ] T013 [G2] [P] [Plan:3.1] Set production JPA schema mode to validation in `backend/src/main/resources/application.properties`.
- [ ] T014 [G2] [Plan:3.1] Document Flyway as the only production schema owner in `docs/database-operations.md`.
- [ ] T015 [G2] [Plan:3.1] Add clean and populated Flyway migration verification to CI.
- [ ] T016 [G2] [Plan:3.2] Add a dry-run organization/branch/warehouse backfill report migration or verification test.
- [ ] T017 [G2] [Plan:3.2] Add tenant/branch/warehouse constraints and indexes in a reviewed additive Flyway migration.
- [ ] T018 [G2] [Plan:3.2] Verify stock, financial and record counts reconcile after migration rehearsal and restore.

### Phase 4: Inventory workflows

- [ ] T019 [G3] [P] [Plan:4.1] Audit purchase receiving and partial receiving services for reservation and concurrency gaps.
- [ ] T020 [G3] [Plan:4.1] Implement stock reservation, release and expiry in `backend/src/main/java/com/inventory/backend/service/`.
- [ ] T021 [G3] [Plan:4.1] Add duplicate and stale-reservation mutation tests under `backend/src/test/java/`.
- [ ] T022 [G3] [P] [Plan:4.2] Complete transfer in-transit, receive, cancel and reversal state transitions.
- [ ] T023 [G3] [Plan:4.2] Complete adjustment approval, reversal and before/after audit history.
- [ ] T024 [G3] [Plan:4.2] Reconcile movement ledger, warehouse stock and inventory valuation under concurrent test cases.

### Phase 5: Financial correctness

- [ ] T025 [G4] [P] [Plan:5.1] Add idempotent sales and sales-return journal postings in `backend/src/main/java/com/inventory/backend/service/AccountingService.java`.
- [ ] T026 [G4] [P] [Plan:5.1] Add idempotent purchase receipt and supplier payment journal postings.
- [ ] T027 [G4] [P] [Plan:5.1] Add idempotent expense, payroll, tax settlement and inventory adjustment postings.
- [ ] T028 [G4] [Plan:5.1] Enforce controlled posting periods and reversal history in accounting services and migrations.
- [ ] T029 [G4] [Plan:5.2] Reconcile AR/AP, cash/bank and inventory subledgers against the general ledger.
- [ ] T030 [G4] [Plan:5.2] Add representative historical-period trial balance, P&L, balance sheet and aging verification.

### Phase 6: Payments

- [ ] T031 [G5] [P] [Plan:6.1] Verify Chapa sandbox checkout and callback configuration in `backend/src/main/java/com/inventory/backend/service/`.
- [ ] T032 [G5] [Plan:6.1] Add signed/replayed callback handling and exactly-once payment state transitions.
- [ ] T033 [G5] [Plan:6.1] Add settlement reconciliation and refund/reversal ledger tests.
- [ ] T034 [G5] [Plan:6.1] Add two-organization and cross-branch Chapa callback isolation tests.

### Phase 7: ERP modules

- [ ] T035 [G6] [P] [Plan:7.1] Separate employee records from login users and effective-dated salary history.
- [ ] T036 [G6] [P] [Plan:7.1] Complete attendance and leave workflows and permission checks.
- [ ] T037 [G6] [Plan:7.1] Keep payroll finalization blocked until tax and pension rules are explicitly verified.
- [ ] T038 [G6] [P] [Plan:7.2] Implement a shared approval policy and maker-checker history for sensitive operations.
- [ ] T039 [G6] [Plan:7.2] Complete tax, CRM, manufacturing and reporting permission and lifecycle tests.
- [ ] T040 [G6] [Plan:7.2] Translate remaining ERP page labels only after API and permission behavior is verified.

### Final phase: Cross-cutting verification

- [ ] T041 [Cross-cutting] [P] [Plan:8.1] Run backend unit and integration suites against disposable PostgreSQL.
- [ ] T042 [Cross-cutting] [P] [Plan:8.1] Run frontend type-check, lint, Jest and production build.
- [ ] T043 [Cross-cutting] [P] [Plan:8.1] Run clean and populated migration, backup and restore verification.
- [ ] T044 [Cross-cutting] [P] [Plan:8.1] Run Chrome end-to-end role and branch isolation journeys.
- [ ] T045 [Cross-cutting] [Plan:8.1] Run security dependency checks, authorization tests and secret scans.
- [ ] T046 [Cross-cutting] [Plan:8.1] Run performance/load tests and document deployment rollback evidence.

## Requirement Mapping

| REQ ID | Description | Plan Items | Implementation Evidence |
|---|---|---|---|
| REQ-001 | Maven 429 handling, reproducible JDK/Maven builds and non-redundant CI | P1.1 | `.github/workflows/ci.yml`, `backend/pom.xml`, `backend/.mvn/` |
| REQ-002 | Tenant, branch, warehouse, JWT, secrets and audit isolation | P2.1-P2.3 | Tenant/security classes, audit service, two-tenant integration tests |
| REQ-003 | Single Flyway owner and safe migrated production data | P3.1-P3.2 | Flyway migrations, migration tests, backup/restore evidence |
| REQ-004 | Complete receiving, reservations, transfers, adjustments and returns | P4.1-P4.2 | Inventory services, repositories, stock ledger and concurrency tests |
| REQ-005 | Correct postings, reversals, periods and reconciliations | P5.1-P5.2 | `AccountingService.java`, accounting migrations and reconciliation reports |
| REQ-006 | Verified Chapa lifecycle, replay protection and refunds | P6.1 | Chapa service/controller tests, payment and accounting reconciliation |
| REQ-007 | Complete HR, payroll, approvals, tax, CRM and reporting | P7.1-P7.2 | HR/payroll/CRM/manufacturing services, approval engine and permission tests |
| REQ-008 | Complete local, browser, migration, security and deployment verification | P8.1 | CI logs, reports, Playwright evidence, restore and rollback evidence |
