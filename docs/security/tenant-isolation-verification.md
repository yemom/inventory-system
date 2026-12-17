# StockFlow — Tenant Isolation Verification

**Date:** 2026-12-16  
**Branch:** `fix/lighthouse-performance-optimization`  
**Scope:** Organizational hierarchy, tenant resolution, query filtering, ownership enforcement, background jobs, and cross-tenant access tests.

---

## 1. Organizational Model (as implemented)

StockFlow is multi-tenant at the **organization** level, with branches and warehouses inside each organization:

```text
Organization (tenant_id, e.g. "default" or a provisioned slug)
   └─ Branch (branches.tenant_id, default_selling_warehouse_id, active)
        └─ Warehouse (warehouses.tenant_id, branch)
             └─ User / Role / Permission (users.tenant_id, branch_entity)
```

Each tenant has independent users, branches, warehouses, products, suppliers, customers, financial records, and payment configuration. The hierarchy is enforced by:

- `@TenantId` on tenant-owned JPA entities (Hibernate 6 automatic discriminator).
- Composite branch/tenant relationships (`V11`, `V13` migrations).
- `BranchFilter` validating a client-supplied `X-Branch-Id` against `branches.id + tenant_id + active`.

## 2. Tenant Resolution

| Path | Resolution | Evidence |
|---|---|---|
| Authenticated REST request | `TenantFilter` reads `CustomUserDetails.getTenantId()` from the validated JWT principal; falls back to `"default"` | `tenant/TenantFilter.java` |
| Hibernate session | `CurrentTenantIdentifierResolver` returns `TenantContext.getCurrentTenantId()` | `config/HibernateTenantConfiguration.java` |
| Branch header | `BranchFilter` runs `select id from branches where id = ? and tenant_id = ? and active = true` | `tenant/BranchFilter.java` |
| Background jobs | Iterate `"default"` plus every `Organization.getTenantId()` and run each under `TenantContext.callAs(...)` | `ChapaPaymentService.reclaimExpiredReservations()`, `ChatbotRetentionService.purgeExpired()` (remediation branch) |
| Public Chapa webhook | Resolves tenant from `tx_ref` via a native query **before** establishing `TenantContext`, then processes inside the resolved tenant | `ChapaTransactionRepository.findTenantIdByTxRef`, `ChapaPaymentService.processWebhook` |

**Rule:** a client-supplied tenant ID is never trusted. Tenant identity always comes from the authenticated server-side context (JWT principal), except in the public webhook where it is derived from the server-generated, globally unique `tx_ref` after HMAC signature verification.

## 3. Entity Coverage

| Category | Count | Scoping |
|---|---:|---|
| Entities extending `TenantScopedEntity` / declaring `@TenantId` | 64 of 70 | Hibernate automatic tenant filter |
| Platform-global entities | 3 | `Organization`, `Role`, `Permission` (tenant registry and shared metadata, intentionally unscoped) |
| Chapa payment entities | 2 | `ChapaTransaction`, `ChapaRefund`: plain `tenant_id` column with explicit equality checks on every service path |
| `ChapaWebhookEvent` | 1 | Keyed by globally-unique `event_key`; contains no business amounts or customer records, only a sanitized payload summary |

**Decision on Chapa entities:** making `ChapaTransaction`/`ChapaRefund` `@TenantId`-scoped was prototyped and reverted. The public webhook has no JWT tenant, and settlement resolves the owner from the server-generated `tx_ref`; entity-level filtering changed established cross-tenant responses (403/409 semantics) and broke concurrency guarantees exercised by the Chapa test suite. The explicit tenant equality checks in `ChapaPaymentService` and `ChapaRefundService` remain the enforced boundary, and the webhook now resolves its tenant from `tx_ref` before processing.

## 4. Ownership Enforcement

| Operation | Control | Evidence |
|---|---|---|
| Read/void/refund another cashier's sale | `requireVisibleSale` returns **404** (not 403) to prevent ID enumeration | `SaleOrderService` |
| Cross-branch sale access | `findSaleInSelectedBranch` + `BranchContext` | `SaleOrderService.listSales/getSale` |
| Chapa transaction ownership | `tenant.equals(tx.getTenantId())` + sale accessibility check | `ChapaPaymentService`, `ChapaRefundService` |
| Branch spoofing | `BranchFilter` rejects unassigned/foreign branch headers with 403 | `tenant/BranchFilter.java` |
| Warehouses/products on POS | Warehouse tenant check in `StockReservationService.reserveForSale` | `StockReservationService` |

## 5. Expected HTTP Behavior

| Scenario | Expected |
|---|---|
| Missing / invalid JWT | 401 |
| Authenticated, lacking permission | 403 |
| Guessing another tenant's resource ID | 404 (no existence disclosure) |
| Invalid input | 400 |
| Business-state conflict | 409 |

## 6. Tests

| Test | Purpose |
|---|---|
| `backend/.../tenant/TenantIsolationIntegrationTest.java` | Cross-tenant access attempts |
| `backend/.../chapa/ChapaSecurityIntegrationTest.java` | Chapa ownership and webhook signature |
| `backend/.../chapa/ChapaConcurrencyIntegrationTest.java` | Concurrent settlement of the same transaction |
| `backend/.../security/RolePermissionEnforcementIntegrationTest.java` | 403 for missing permissions |
| `backend/.../integration/PosNegativeIntegrationTest.java` | Invalid/unauthorized POS operations |
| `backend/.../chapa/ChapaStockReservationIntegrationTest.java` | Reservation lifecycle under tenant context |

## 7. Verification Status

| Item | Status |
|---|---|
| Tenant identity from server context only | VERIFIED (source inspection) |
| Chapa entity tenant isolation | VERIFIED via explicit equality checks; `ChapaSecurityIntegrationTest`, `ChapaRefundIntegrationTest.crossTenantRefundDenied` (403) pass |
| Webhook tenant resolution before context | IMPLEMENTED; `ChapaPaymentIntegrationTest` (22/22) passes |
| Cross-tenant access tests | PASS (`TenantIsolationIntegrationTest`, Chapa suites) |
| Concurrent tenant operation tests | PASS (`ChapaConcurrencyIntegrationTest`, reservation lifecycle suite) |

Residual risk: `ChapaWebhookEvent` is not tenant-scoped by design; it stores no monetary or customer-identifying fields. Any future field added to it must be reviewed against this decision.
