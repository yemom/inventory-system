# StockFlow production API, POS and accounting remediation — engineering report

Branch: `fix/stockflow-production-pos-and-api-remediation`
Commit history (HEAD): `d529ab392b1511a59083188c73de70b1197ca1c9`; initial remediation commit `4d73a4a5865010fa175d58ac1a251e1b16b37bee`

## 1. Root cause of production backend unavailability
The deployed frontend was not guaranteed to use the Render API. In production
builds without a correctly configured `NEXT_PUBLIC_API_BASE_URL`, the browser
client derived an address from its own page origin on port 8081, which produces
a localhost/origin-local URL instead of the Render service. The production
backend itself was unreachable from this environment (health request timed
out), so deployment health could not be confirmed here.

## 2. Root cause of Supabase connectivity
Two distinct failures were observed:
- `UnknownHostException: db` — `db` is a Docker Compose service name. A stale
  production `DATABASE_URL` used it, and Render cannot resolve it.
- `SocketException: Network unreachable` against the Supabase **direct** endpoint
  (`db.<ref>.supabase.co:5432`) — that endpoint can expose only IPv6, which the
  host cannot reach. The fix is the Supabase **Session Pooler** hostname/port
  with `sslmode=require`, using the exact pooler username and a protected
  `DATABASE_PASSWORD`. No credential is committed.

`DataSourceReadinessVerifier` now classifies DNS, IPv4/IPv6, timeout, auth,
availability and TLS failures and never prints credentials or a credential-bearing URL.

## 3. Production API configuration
`frontend/src/lib/api/apiClient.ts` is the only client/base URL. Production uses
`NEXT_PUBLIC_API_BASE_URL`; a missing or local value throws a clear
`ApiConfigurationError`. Development derives the local API host from the page
origin. Server-side requests use `API_INTERNAL_BASE_URL` when set. The built
bundle was verified to contain the Render URL and no localhost API URL.
`render.yaml`, `frontend/Dockerfile`, `frontend/.env.example` and CI were updated.

## 4. CORS
`SecurityConfig` accepts the exact Vercel origin via `CORS_ALLOWED_ORIGINS`,
permits OPTIONS preflight, the required methods and headers (including
Authorization, Content-Type and X-Chatbot-Token), keeps localhost patterns for
development only, and never combines wildcard origins with credentials.
Authentication/authorization were not weakened.

## 5. Authentication
Local integration tests: login succeeds and issues a JWT; the POS context
reads the identity from the validated `SecurityContext`, re-loads the user from
the database, validates active status/tenant/permissions and returns only
non-sensitive identity fields. Unsuccessful login is covered by the existing
auth E2E test.

## 6. Localhost references found and disposition
- `frontend/src/lib/api/apiClient.ts` — development-only fallback (kept).
- `frontend/src/__tests__/*` — test fixtures asserting local/dev behavior (kept).
- `frontend/Dockerfile`, `docker-compose.yml`, `.env-example`, root `README.md`
  — local Docker Compose development values (kept, documented).
- `frontend/playwright.config.ts` — isolated loopback E2E (kept).
- Production build/bundle — no localhost API URL remains (verified).

## 7. Previous HTTP 400/409 POS failure
A direct reproduction against the running backend with the real POS payload
returned `409 WAREHOUSE_REQUIRED`: the business had two active warehouses, the
browser did not supply one, the old resolver refused to guess, and the
`CreateSaleOrderRequest` had no backend-owned branch context. Field validation
errors are returned as structured `VALIDATION_ERROR` bodies; nothing is converted
into a fake success. The new flow resolves branch/warehouse server-side.

## 8–9. Branch and warehouse resolution
`POSContextService` resolves: authenticated user → active tenant organization →
active, sales-permitted assigned branch (`User.branchEntity`, with a guarded
legacy name fallback) → that branch's configured `defaultSellingWarehouse`.
It rejects inactive/disabled/deleted/cross-organization/cross-branch warehouses
and returns `NO_ASSIGNED_BRANCH`, `BRANCH_DISABLED`, `BRANCH_NOT_SELLING`,
`NO_DEFAULT_SELLING_WAREHOUSE`, `WAREHOUSE_BRANCH_MISMATCH`, `WAREHOUSE_DISABLED`
or `WAREHOUSE_NOT_SELLING`. Caller-supplied branch/warehouse/organization/cashier
fields are validated against the resolved context and rejected on mismatch.
V14 migration adds the columns and backfills only unambiguous cases.

## 10–11. POS selectors removed
Customer selection and manual warehouse selection were removed from the POS
screen. POS sales use one explicitly defined `WALK-IN` customer per organization
(`WalkInCustomerService`), never a new customer per transaction. Customer
management, customer records, receivables and non-POS sales are unchanged.
Warehouse administration, transfers, adjustments and procurement keep their
selectors.

## 12–14. Sales order persistence, inventory, payments and accounting
`SaleOrder` now persists the resolved branch, warehouse, organization, amount
received, change, currency, walk-in flag and transaction date. The DTO returns
these exact persisted values for historical orders. `createSale` is transactional,
locks products, validates product/org/active/sellable/stock/price/discount/tax,
deducts stock through the single ledger service, writes one completed payment
(or none for Chapa until server-side verification), and posts a balanced,
idempotent double-entry journal through `AccountingService.postSaleJournal`.
Cash tender/change are validated server-side.

## 15–16. Tests
- Backend: focused suites `SalesPersistenceIntegrationTest` (9),
  `SaleWarehouseSelectionIntegrationTest` (3),
  `SaleOrderAttributionIntegrationTest` (10), `PosContextIntegrationTest` (4)
  — all pass locally against an isolated loopback PostgreSQL.
- Frontend: 30 suites / 279 Jest tests pass; type-check passes; lint has 0
  errors; a production build with the Render API URL succeeds and the bundle
  contains no localhost API URL.
- Chrome Playwright E2E: 5/5 pass against an isolated loopback PostgreSQL (auth flows + create inventory, sell through POS, verify persisted branch, warehouse, order number and stock deduction, then clean up). Never production.
- No test was disabled or weakened to hide a failure; tests whose contract was
  intentionally changed were updated to assert the new, stricter behavior.

## 17–18. Deployment verification
Render backend could not be reached from this environment (timed out) and no
Render/Vercel credentials were available. Production health, migration
execution, Supabase Session Pooler connectivity and the deployed CORS origin
remain to be verified by an operator with dashboard access. Vercel frontend is
reachable (HTTP 200); the API URL must be set in its build environment and the
frontend redeployed because `NEXT_PUBLIC_*` is inlined at build time.

## 19–20. Delivery and blockers
- Branch: `fix/stockflow-production-pos-and-api-remediation`
- Commit history (HEAD): `d529ab392b1511a59083188c73de70b1197ca1c9`; initial remediation commit `4d73a4a5865010fa175d58ac1a251e1b16b37bee`
- Push: blocked — SSH remote denied (`Permission denied (publickey)`).
- Blocked until credentials/deployment access are available: production Render
  health + Supabase pooler verification, Vercel env/redeploy, real production
  smoke tests. No real production sale or Chapa transaction was created.
