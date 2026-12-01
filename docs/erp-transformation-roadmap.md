# StockFlow ERP Transformation Roadmap

**Audit snapshot:** 2026-11-30  
**Repository state inspected:** `main` at `b77aced`  
**Scope:** phased transformation of the existing product; preserve existing records and working APIs while closing the foundation gaps first.

This document records observed code capabilities and the recommended implementation order. A route, controller, or entity is evidence that a feature exists; it is not by itself evidence that the feature is complete or safe for enterprise use.

## Executive assessment

StockFlow already has a substantial inventory and transaction application. It includes permission-checked REST APIs, product and warehouse stock ledgers, purchase and sales flows, approvals for selected sensitive operations, accounting entities and reports, payroll periods, tax rules, and read-only business intelligence. These are useful foundations for an ERP.

The highest-risk gap is **real organizational isolation**. A `TenantContext` and `TenantFilter` exist, and `User` has a nullable string `tenantId`, but the ordinary business entities and repositories do not consistently store or constrain organization ownership. `TenantContext` silently resolves missing ownership to `default`. `Warehouse` is not related to an organization or branch; users have free-text branch and warehouse fields. This is not yet a safe multi-tenant, multi-branch data model.

The schema also has mixed ownership: application configuration enables Hibernate `ddl-auto=update`, while Flyway migrations are present for selected features. Before adding organization foreign keys or accounting dimensions, make the migration strategy consistent and rehearse a populated-database upgrade and rollback/restore.

## Capability matrix

| Area | What exists in code | Gap before ERP-grade use | Dependency / risk | Priority |
|---|---|---|---|---|
| Identity, roles, permissions | JWT, BCrypt, permission catalog and method-level checks; see `security/RolePermissionCatalog.java`, `docs/roles-and-permissions.md` | Establish organization membership and branch-scoped grants; audit every resource query and mutation for scope enforcement. | Organization model; **critical** data-isolation risk | 1 |
| Tenant and organization | `TenantContext`, `TenantFilter`, and `User.tenantId` | Tenant ownership is not consistently present on business records; default tenant fallback can conceal unassigned data. The filter-order defect found in this audit is corrected and pinned by a regression test; that wiring fix does not provide record-level tenant isolation. | Organization/membership model, migration/backfill; **critical** | 1 |
| Branches and warehouses | `Warehouse`, warehouse stock, user free-text `branch`/`warehouse`; `SaleOrder.branchName` snapshot | No first-class organization-to-branch-to-warehouse relationship or branch-level permission boundary. Names are not stable identifiers. | Organization schema; **high** | 1 |
| Audit trail | `AuditLog` and `AuditLogService` | Logging is asynchronous and coverage is selective; record has scalar user identifiers but no tenant/branch, correlation, or durable before/after contract. Define which events must be captured and ensure failures cannot silently erase required audit records. | Actor and organization identity; **high** | 1 |
| Approvals | Separate states/transitions exist for stock movements, purchase orders, expenses, returns, sale voids and refunds | No common policy/configuration engine, delegation/escalation, approval history contract, or consistent maker-checker rule across modules. | Identity, organization, audit; **high** | 1 |
| Database stability | PostgreSQL/JPA, Flyway migration directory, integration tests | `application.properties` uses `ddl-auto=update`; schema evolution is split between Hibernate and Flyway. Existing data needs a verified migration and restore procedure. | Inventory of deployed schema + verified backup restore; **critical** | 1 |
| General ledger | `Account`, `JournalEntry`, `JournalLine`, `AccountingService`, accounting APIs and statements | Validate every source integration, posting-period locks, account dimensions, correction paths, and source idempotency under concurrency. The separate financial audit document is a backlog, not proof of completion. | Stable org/branch/accounting periods; **high** | 2 |
| AR and AP | Customers, suppliers, payments, sales/purchase balances and reports | Confirm invoice/credit-note lifecycle, aging, allocation, partial settlement, disputes, and reconciliation against posted control accounts. | Ledger and customer/supplier transaction model; **high** | 2 |
| Cash, bank, reconciliation | Payment records and accounting reconciliation/report services | Bank accounts, statement import/matching, transfer controls, close/reopen controls, and evidence-backed reconciliation require a complete workflow. | GL, audit, approval engine; **high** | 2 |
| Financial statements and tax | P&L, balance sheet, trial balance, tax rules/receipts and payroll/tax pages | Validate period boundaries, accounting bases, tax snapshots, effective dates, statutory assumptions, and reporting against accountant-approved cases. | GL and professionally verified rule register; **high** | 2 |
| Inventory | Products, warehouse stock, movement ledger, valuation/cost fields, stock approvals and reports | Define organization/branch ownership, period-end valuation controls, count reconciliation, costing policy, and accounting postings for every stock movement type. | Organization/warehouse model and GL; **high** | 3 |
| Procurement | Suppliers, purchase orders, receiving, returns, supplier payments | Requisitions, competitive quotes, order/receipt/invoice matching, tolerances and supplier invoice lifecycle are not a complete procurement chain. | Approval engine, inventory, AP; **high** | 3 |
| HR and payroll | Users carry some employee fields; payroll profiles, periods, items, service and reports exist | Separate employee identity from login account; attendance, leave, contracts, salary history and employee lifecycle are missing or incomplete. Validate Ethiopian tax/pension rules with qualified sources before statutory use. | Foundation, confidential-data controls; **high** | 4 |
| CRM and advanced sales | Customer profiles, sales, returns, POS and reports | No full lead/opportunity/quotation pipeline, customer lifecycle, or commission ledger. Preserve existing POS/customer flows. | Organization, sales and AR; **medium** | 5 |
| Fixed assets | No fixed-asset register was found in current entity/service inventory | Acquisition, capitalization, depreciation, transfer, impairment, disposal, and GL posting. | GL and approvals; **medium** | 6 |
| Budgets and projects | No budget or project-cost domain was found in current entity/service inventory | Versioned budgets, cost centers/projects, commitments, actuals, variance controls and approvals. | GL dimensions, procurement; **medium** | 6 |
| Manufacturing | No BOM, routing, work-order, production, or quality domain was found in current entity/service inventory | Add only after inventory, procurement, costing and GL integrations are reliable. | Inventory valuation and procurement; **high** | 7 |
| AI and BI | Read-only reports, forecast/anomaly/assistant services and permission checks exist | Keep AI read-only until source data is tenant-safe and reconciled. Measure forecast quality and make explanations traceable to source records. | Trusted tenant-scoped data; **medium** | 7 |

## Phase 1 — Foundation and security (start here)

### Implemented in the current workspace

- Added an organization registry and branch records, with a controlled `default` organization and Main Branch for existing installations.
- Added additive Flyway migrations V11–V12 to backfill existing business rows to the default organization, attach default warehouses/users to the Main Branch where possible, and make operational identifiers tenant-scoped. Login usernames and emails remain globally unique because user membership switching is not implemented yet.
- Added Hibernate discriminator scoping for tenant-owned ORM entities and signed tenant claims in JWTs. Authentication resolves the tenant from the globally unique login identity before loading that tenant's user record.
- Added organization provisioning and branch list/create endpoints with permission checks, plus an integration test covering provisioning, admin login, and branch operations.
- Added migration coverage for upgrading a populated legacy schema and tenant isolation coverage for reading rows and reusing an SKU in separate organizations.
- Added authenticated `X-Branch-Id` selection: a user defaults to their assigned branch; selecting a different branch requires super-admin access and the branch must belong to the active organization. Warehouse management and warehouse stock lookups now honor the selected branch; a composite tenant/branch foreign key prevents cross-organization assignments.
- Propagated the validated branch into sales list paging, cashiers' own-sale results, approval queues, sale detail reads, and void/refund approval actions. A caller-supplied `branchId` query parameter cannot override the selected branch. Regression coverage seeds sales in two branches and verifies the endpoint returns only the selected branch's sale.
- Applied the branch boundary to procurement: new purchase orders resolve to a warehouse in the selected branch; purchase and outstanding lists are branch-filtered; receive, partial-receive, and cancel operations load the order through its branch warehouse. The cross-branch integration test now also verifies the purchase list only returns the selected branch's order.

These changes are an initial foundation, not the Phase 1 exit gate. Remaining work includes tenant-aware constraints on all referenced foreign-key pairs, branch authorization and propagation through every operation, non-ORM query/cache/background-job audits, durable audit coverage, an approval engine with maker-checker enforcement, populated production-database rehearsal/restore, and comprehensive access tests for mutation, aggregates, reports, exports and payment callbacks. Do not enable multi-tenant production onboarding until those controls pass.

### Work sequence

1. **Choose the tenant boundary and organization model.** Define Organization, Branch, Warehouse, membership, and role scope. Decide whether a user can belong to multiple organizations and how a request selects one. Derive that selection from a validated membership and authenticated context; never trust an arbitrary tenant ID supplied by a client.
2. **Inventory all tenant-owned records and query paths.** Include sales, purchase, inventory, finance, payroll, tax, customer/supplier, audit, chatbot and AI records, background jobs, exports, caches, and idempotency keys. Identify legacy rows and orphaned records before adding constraints.
3. **Plan a reversible data migration.** Create a controlled default organization for existing records, map free-text branch/warehouse values to stable IDs, report ambiguous mappings, and provide a dry-run plus backup/restore rehearsal. Do not guess when the same name maps to multiple branches.
4. **Enforce scope centrally and in services.** Scope repository reads, updates, deletes, counts, reports, exports, approvals, caches and async jobs. Add database constraints and indexes. Consider PostgreSQL row-level security only as defense in depth, with connection-pool context reset tests.
5. **Harden authorization and audit.** Add organization/branch scope to permission decisions, maker-checker rules, audit events, and correlation IDs. Verify sensitive data cannot leak through DTOs, logs, dashboards or AI prompts.
6. **Make schema ownership explicit.** Use Flyway for production schema changes, stop relying on implicit Hibernate updates in production, and add migration tests for both fresh and populated schemas. Keep Hibernate validation aligned with the migration result.

### Acceptance criteria

- Every tenant-owned record has a stable organization key; branch-scoped records refer to a branch and, where applicable, a warehouse by foreign key.
- Requests cannot choose another tenant by changing a path, query, body, header, JWT claim, cache key, or object ID.
- Automated tests use two organizations and prove list, detail, mutation, counts, reports, exports, approvals and payment lookups are isolated.
- Missing tenant context fails closed on tenant-owned operations; any single-tenant compatibility mode is explicit and observable.
- Every sensitive mutation records actor, organization, branch, action, object, timestamp, outcome, correlation ID and appropriate before/after values.
- Approval tests prove separation of duties and exactly-once transitions, including concurrent requests and replays.
- A clean database and a copy of a populated legacy database both migrate successfully; the post-migration record counts and financial/stock control totals reconcile.
- Restore from the migration rehearsal backup is demonstrated before enabling the schema change in production.

## Subsequent phases and gates

### Phase 2 — Accounting and finance

Prove source-to-journal integration for sales, returns, purchases, receipts, supplier/customer payments, expenses, payroll, stock adjustments, write-offs, transfers, tax settlements, assets, and projects. Use balanced entries, idempotency, reversal history, controlled posting periods, accountant-approved examples, and reconciliation tests. Do not treat calculated reports as a substitute for a posted ledger.

**Exit gate:** accountant-approved trial balance, P&L, balance sheet, AR/AP aging and cash/bank reconciliation all tie to their source subledgers for a representative historical period.

### Phase 3 — Procurement and inventory integration

Add requisition → approval → quote/order → receiving → supplier invoice matching → AP payment. Link every inventory quantity/value change to a movement and accounting source. Test concurrency, partial receipts, returns, landed costs and inventory valuation.

**Exit gate:** physical quantity, inventory valuation, purchase receipt, supplier liability and GL agree for the same cut-off.

### Phase 4 — HR and payroll

Create employee records separate from accounts; add effective-dated salary structures, attendance, leave, payroll runs, approval, payment and statutory reports. Keep tax/pension schedules versioned by effective date, with named source and professional approval.

**Exit gate:** approved sample payslips and statutory summaries reconcile to payroll journals and payment records; access is limited and audited.

### Phase 5 — CRM and advanced sales

Add leads, opportunities, quotations, conversion history, customer lifecycle and commissions without breaking POS. Scope pipelines, pricing and customer data by organization and permissions.

**Exit gate:** quote-to-order, order-to-invoice and commission calculations have end-to-end and authorization tests.

### Phase 6 — Assets, budgets and projects

Add fixed-asset lifecycle and depreciation; versioned budgets and project/cost-center actuals. Post approved events to the GL and reconcile commitments, actuals and balances.

**Exit gate:** asset register reconciles to fixed-asset accounts and accumulated depreciation; budget actuals tie to ledger transactions.

### Phase 7 — Manufacturing and advanced intelligence

After stock, procurement and costing controls are stable, add BOMs, routings, work orders, material planning, production postings and quality holds. Expand forecasts using tenant-scoped, reconciled data with measurable accuracy and human review.

**Exit gate:** work-order material/labor/overhead postings reconcile to inventory and GL; AI outputs are permission-scoped, measured and explainable.

## Delivery controls

- Deliver one phase as small, reviewable migrations and API changes; preserve existing records and contracts with explicit compatibility tests.
- For each change, run focused backend and frontend tests, full CI, migration checks, Chrome end-to-end journeys, dependency/security checks and deployable image builds.
- Treat the existing financial audit and Ethiopian tax/payroll rule register as findings and assumptions to verify. Do not present unverified tax or payroll calculations as statutory advice.
- Stage data changes through dry-run reports and a tested restore. Never run destructive test profiles against shared or production databases.
- Do not merge or deploy a phase until its acceptance gate and organization-isolation tests pass.

## Evidence reviewed

- `backend/src/main/java/com/inventory/backend/tenant/TenantContext.java`, `TenantFilter.java`
- `backend/src/main/java/com/inventory/backend/security/SecurityConfig.java`, `RolePermissionCatalog.java`
- `backend/src/main/java/com/inventory/backend/model/User.java`, `Warehouse.java`, `AuditLog.java`
- `backend/src/main/java/com/inventory/backend/model/Account.java`, `JournalEntry.java`, `PayrollProfile.java`, `PayrollPeriod.java`, `PurchaseOrder.java`, `SaleOrder.java`
- `backend/src/main/java/com/inventory/backend/service/AccountingService.java`, `AuditLogService.java`, `PayrollService.java`, `PurchaseOrderService.java`, `TaxService.java`, `WarehouseStockService.java`
- `backend/src/main/resources/application.properties` and `backend/src/main/resources/db/migration/`
- `docs/roles-and-permissions.md`, `docs/database-design.md`, `docs/database-audit.md`, `docs/existing-system-financial-audit-2026-10.md`, `docs/ethiopian-tax-payroll-rule-register.md`, `docs/testing.md`, `docs/deployment.md`

