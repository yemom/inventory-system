# Roles and permissions

Who may do what, and why the answers are where they are.

## The source of truth is one class

`backend/src/main/java/com/inventory/backend/security/RolePermissionCatalog.java`

Nothing else defines the matrix. `DataInitializer` seeds `role_permissions` from it on every boot, and `RoleGrantPolicy` reads it to decide which roles a caller may hand out. Enforcement itself stays where it has always been — `@PreAuthorize` on the controller, or an explicit check inside a service — so the catalogue is data, never a gate.

**The catalogue replaces each role's permissions on boot rather than merging.** That is deliberate: merging would mean a permission removed from the matrix kept existing in the database forever, and the seed could never be trusted to undo a mistake.

`SUPER_ADMIN` is not in the matrix at all. It resolves to `ALL_PERMISSIONS` at the moment it is asked, so a permission added tomorrow is included automatically and the role cannot drift.

## The matrix

| | Super Admin | Manager | Supervisor | Cashier | Inventory Staff |
|---|---|---|---|---|---|
| Dashboard | all | yes | yes | yes | yes |
| Products | all | CRUD | **read only** | **read only** | **read only** |
| Change prices / delete products | yes | yes | **no** | **no** | **no** |
| Categories, warehouses | all | manage | read | read | read |
| Receive stock / transfers | yes | yes | — | — | yes |
| Adjust stock | yes | yes | — | **no** | yes (pending) |
| Approve adjustments & counts | yes | yes | yes | — | — |
| Record a sale | yes | yes | — | yes | **no** |
| **Request** a void / refund | yes | yes | — | yes | — |
| **Approve** a void / refund | yes | yes | yes | **no** | — |
| Read sales | yes | yes | yes | own only | **no** |
| Sales report | yes | yes | yes | **no** | **no** |
| Low-stock report | yes | yes | yes | **no** | yes |
| Inventory valuation | yes | yes | **no** | **no** | **no** |
| Profit & loss | yes | yes | **no** | **no** | **no** |
| Create / edit staff | yes | Supervisors, Cashiers, Inventory Staff | **no** | **no** | **no** |
| Delete staff | yes | yes | **no** | **no** | **no** |
| System settings | yes | **no** | **no** | **no** | **no** |
| Audit logs | yes | yes | **no** | **no** | **no** |

The full, exact list is `RolePermissionCatalog.ALL_PERMISSIONS` and the per-role sets in that file. This table is a summary — the code is the contract, and `RolePermissionCatalogTest` pins it.

### HR and Manufacturing roles

Two operational roles cover the remaining sidebar areas:

- **HR** (`HR`) — workforce records and payroll preparation: `STAFF_VIEW/CREATE/UPDATE`, `USER_READ`, `PAYROLL_*`, `PAYSLIP_VIEW`, tax dashboard read, AI assistant. It cannot sell, post journals or change system settings.
- **MANUFACTURING** (`MANUFACTURING`) — bills of materials and production orders through the stock ledger: inventory read/receive/adjust/transfer, stock-movement read, warehouse read, low-stock and forecast views. It cannot sell or read profit.

Both are assignable by a Super Admin and a Manager (their permissions are a subset of what a Manager already holds).

**The Cashier now has `AI_ASSISTANT_USE`.** The in-app assistant is read-only and checks the permission of each resolved question, so the till can ask about products and its own sales but still receives `403` for profit or other reports it may not read.

### Decisions worth knowing about

**A Manager cannot create a Manager or a Super Admin.** `SUPER_ADMIN` is absent from every assignable set, so the rule lives in data rather than in a check someone might forget. A Manager's assignable set is Supervisors, Cashiers and Inventory Staff.

**A Supervisor cannot see profit or inventory valuation.** Those are the two most commercially sensitive figures in the system. A Supervisor can see the sales report and what needs reordering, because they act on that; the balance sheet is not theirs.

**A Cashier can see their own sales but not everyone's.** `SALE_READ` is scoped to sales they recorded; `SALES_REPORT_VIEW` is what widens it to the whole ledger. This is enforced in `SaleOrderService` across the list, the count, the single fetch and the void/refund request endpoints — all four returned a colleague's order before it was fixed, and a valid Cashier token could call any of them directly.

**Inventory Staff cannot sell, re-price, delete products, or read any sales or financial report.** Their adjustments are the only thing held pending, because a stock count is a claim by whoever counted, not proof of what is on the shelf.

**`ACCOUNTANT` is retained and is assignable by a Super Admin only.** It predates this matrix and real accounts use it. Managers cannot hand it out (it carries financial powers above their own assignable set), but a Super Admin can create one from staff management.

**`HR` and `MANUFACTURING` are assignable operational roles** covering the Human Resources and Manufacturing areas of the sidebar (see above).

**`STOREKEEPER` is a deprecated alias of `INVENTORY_STAFF`.** Rows created before the rename keep working because the two resolve to the same permission set, so they cannot disagree. It is not assignable.

## Workflows that need two people

### Stock adjustments and counts

```
IN / RECEIPT / TRANSFER  -> applied immediately
ADJUSTMENT / STOCK_COUNT -> recorded PENDING, quantity unchanged
                            -> approve: quantity moves, approver + timestamp recorded
                            -> reject:  quantity unchanged, reason recorded
```

A submitter who already holds `STOCK_ADJUSTMENT_APPROVE` is not made to queue their own work — their entry applies at once. Anyone else submits a claim and waits.

A movement cannot be approved twice; the second attempt is refused rather than applied again, because a double-click would otherwise deduct (or credit) the quantity a second time.

Quantities stop at zero rather than going negative, and when they do the movement's own note records that it was clamped — otherwise the product row and the ledger would silently disagree.

Approving an adjustment that the caller recorded themselves is refused when they lack the approve permission. Without that, "submit, then approve" would be a two-step bypass of the whole workflow.

### Sale voids and refunds

```
Cashier: POST /sales/{id}/void-request    -> PENDING, stock stays out
Supervisor: POST /sales/{id}/void-approve -> CANCELLED, stock returned, approver recorded
Supervisor: POST /sales/{id}/void-reject  -> sale stands, reason recorded
```

Same shape for refunds. The person at the till asks; someone else decides. Approving returns the sold items to stock under the same lock a sale uses, so a void cannot race a concurrent sale into a negative quantity.

Queues: `GET /inventory/movements/pending` and `GET /sales/approvals`. Both require the matching `*_APPROVE` permission — being able to *ask* does not entitle anyone to *review*.

## Financial reporting was moved off `DASHBOARD_VIEW`

`FINANCIAL_REPORT_VIEW`, `PROFIT_LOSS_READ`, `RECEIVABLE_READ` and
`PAYABLE_READ` are **not** part of the baseline every role holds.

The dashboard previously served net sales, gross profit and balances to anyone
who could see the dashboard at all — which is every authenticated user, because
`DASHBOARD_VIEW` is granted universally so the operational tiles render. The
figures were split onto their own permissions, and the endpoint moved:

| Endpoint | Permission |
|---|---|
| `GET /dashboard/stats` | `DASHBOARD_VIEW` — counts and stock alerts, no money |
| `GET /dashboard/financial` | `FINANCIAL_REPORT_VIEW` |
| `GET /finance/profit-loss-detail` | `PROFIT_LOSS_READ` |
| `GET /finance/receivables` | `RECEIVABLE_READ` |
| `GET /reports/payables` | `PAYABLE_READ` |

A Cashier still sees the operational dashboard; the financial panel is replaced
by a note explaining which permission is required. Hiding a card is ergonomics —
the 403 on the endpoint is the control.

## AI permissions are read-only, and there are no others

| Permission | Grants |
|---|---|
| `AI_INSIGHT_VIEW` | Financial explanations and anomaly alerts |
| `AI_FORECAST_VIEW` | Forecasts, reorder recommendations, stock-out projection |
| `AI_ASSISTANT_USE` | The business assistant |
| `AI_MODEL_VIEW` | Trained model versions and their measured accuracy |
| `AI_QUERY_LOG_VIEW` | The log of questions asked of the assistant |

**There is deliberately no `AI_*_APPROVE` or `AI_*_EXECUTE` permission.** The
`ai` package contains no write method, so there is nothing for such a permission
to gate. Granting one would imply a capability that does not exist.

`SUPERVISOR` holds `AI_INSIGHT_VIEW`, `AI_FORECAST_VIEW` and `AI_ASSISTANT_USE`
but **not** `PROFIT_LOSS_READ`, and **not** `AI_QUERY_LOG_VIEW`. That combination
is deliberate and is what the boundary test exercises: the assistant checks the
permission of the *resolved question*, not the permission of the caller, so
holding `AI_ASSISTANT_USE` cannot be used to extract a profit figure. The check
fails closed when there is no authenticated caller at all.

## Privilege escalation is blocked in the service, not the UI

Hiding `SUPER_ADMIN` in a dropdown is presentation. `RoleGrantPolicy` is the control:

- every user mutation in `UserService` requires an **actor**; the unguarded overloads (`createUser(request)`, `updateUser(id, request)`, `changeRole`, `activateUser`, `deactivateUser`) were removed rather than left as a trap
- `canAssignRole(actorRole, targetRole)` is checked on create, on update, and on role change
- self-registration goes through `registerSelfServiceUser`, which hardcodes `CASHIER` and cannot be steered by the request body
- a null actor grants nothing rather than throwing — `Map.of` rejects a null key, so the defensive check turns a 500 into the 403 that actually describes the problem

Prices are gated the same way: `PRICE_CHANGE_APPROVE` is checked inside `ProductService.updateProduct`, not only on the endpoint, so a second caller path cannot slip past it. Every grant, change, void and refund is written to the audit log.

## Tests

| File | What it proves |
|---|---|
| `security/RolePermissionCatalogTest` | the matrix itself — 44 assertions pinning every role's permissions and assignability |
| `security/RolePermissionEnforcementIntegrationTest` | HTTP 403s for each role against real endpoints with real tokens |
| `service/StockAdjustmentApprovalIntegrationTest` | quantity does not move until approved; rejection changes nothing; approvals happen exactly once |
| `service/SaleApprovalWorkflowIntegrationTest` | a Cashier cannot approve their own void or refund; approving restocks once |
| `service/CashierSaleVisibilityIntegrationTest` | a Cashier's sale list, count, single fetch and void-request all exclude other people's sales |
| `service/OpeningStockIntegrationTest` | an opening quantity of 50 is 50 on hand, with a matching movement |
| `frontend/src/__tests__/sidebarPermissions.test.tsx` | the UI offers only what the API would allow |
| `frontend/src/__tests__/openingStock.test.tsx` | the product form sends the opening quantity |
| `integration/AiServiceIntegrationTest` | the AI endpoints are closed without the AI permissions; a Supervisor may use the assistant but is refused profit figures; a caller with no authorities is refused with nothing computed |

The sidebar hides links the user cannot use, but that is ergonomics. `RolePermissionEnforcementIntegrationTest` is what proves the request is refused.

## Changing the matrix

Edit `RolePermissionCatalog`, then run `mvn clean verify`. `RolePermissionCatalogTest` will fail if a permission in `ALL_PERMISSIONS` is granted to no role, or if a role gains a permission the tests assert it does not have — which is the point. Use `clean`: an incremental build can silently skip recompiling and let a broken change through.
