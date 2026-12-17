# Chapa sandbox payments (official Chapa API)

StockFlow integrates **Chapa** (https://chapa.co) hosted checkout as a real payment
gateway, in **TEST/SANDBOX mode by default**, **alongside** the existing manual
payment methods (`CASH`, `BANK_TRANSFER`, `MOBILE_MONEY`, `CARD`, `CHEQUE`, `CREDIT`,
supplier payments, refunds). Nothing about Chapa replaces or weakens the existing
payment ledger; it extends it.

This document covers configuration, the payment lifecycle, sandbox testing, webhooks,
security, troubleshooting, and live-mode rollout. **No real secret keys appear here.**

## What "real" means here

- StockFlow calls **Chapa's official API**: `POST {CHAPA_BASE_URL}/transaction/initialize`
  and `GET {CHAPA_BASE_URL}/transaction/verify/{tx_ref}` with
  `Authorization: Bearer <CHAPA_SECRET_KEY or CHAPA_PRIVATE_KEY>`.
- The customer is **redirected to Chapa's real hosted checkout** (`data.checkout_url`).
  StockFlow does **not** build a fake checkout page and does **not** simulate success.
- **Nothing is marked paid after initialization.** A transaction is `PENDING` until
  StockFlow **server-side verifies** it against Chapa's verification API and matches
  transaction reference, amount, currency and status.
- Sandbox/test mode uses a **Chapa TEST key**; no real money moves. If valid sandbox
  credentials are unavailable, **external sandbox verification is blocked** — it is
  never claimed as passed.

The cashier flow uses Chapa hosted checkout. StockFlow does not send a bank name,
bank account number, mobile-money PIN, OTP, or channel selector to the initialize
endpoint. Chapa presents the payment methods enabled for the merchant account at
its checkout page. Chapa documents `phone_number` as optional; when supplied it
must use 10-digit local `09XXXXXXXX` or `07XXXXXXXX` form. The POS asks for a valid
phone and normalizes accepted `+251` input to that format. Email and name are sent
when available but are not invented or required by StockFlow when absent.

Official docs (read before changing anything): https://developer.chapa.co/docs ,
quick start https://developer.chapa.co/dashboard/quick-start , webhooks
https://developer.chapa.co/integrations/webhooks , verify
https://developer.chapa.co/integrations/verify-payments , testing
https://developer.chapa.co/test/testing-cards , test mobile
https://developer.chapa.co/test/testing-mobile , test vs live
https://developer.chapa.co/integrations/test-mode-vs-live-mode .

## 1. Create a Chapa developer account

1. Sign up / log in at **https://dashboard.chapa.co** (Chapa dashboard).
2. Complete merchant onboarding as instructed by Chapa.

## 2. Enable Test Mode / Sandbox

1. In the dashboard, toggle **Test Mode** (top-right) on.
2. In **Test mode**, only Chapa's documented test cards / mobile numbers work; no real money moves.
3. Test keys are different from live keys; they are shown when Test Mode is on.

## 3. Obtain test API keys

1. Dashboard → **Settings** → **API Keys** tab.
2. Copy the **Secret key** for **test mode**. Chapa test secret keys are prefixed
   `CHASECK_TEST-`. (The public key `CHAPUBK_TEST-...` is for client-side Chapa JS;
   StockFlow uses the **secret** key server-side only.)
3. If a key is ever exposed, use **Generate new keys** in Settings → API.
4. **Never** put any key in source code, docs, commits, frontend env, or logs.

## 4. Configure webhooks in Chapa

Dashboard → **Settings → Webhooks**:

- Add webhook URL: `{CHAPA_CALLBACK_BASE}/api/v1/payments/chapa/webhook`
  e.g. `https://your-backend.example.com/api/v1/payments/chapa/webhook`
  (must be publicly reachable in production; for local testing use a tunnel).
- Set a **secret hash**; store the same value as `CHAPA_WEBHOOK_SECRET`.
- Callback URL (server-to-server `GET`, sent `trx_ref`, `ref_id`, `status`):
  `{CHAPA_CALLBACK_BASE}/api/v1/payments/chapa/callback`. **query params are not trusted.**

## 5. Environment variables

Set in the backend environment (never in the repo). See `.env-example`.

| Variable | Required | Default | Purpose |
|---|---|---|---|
| `CHAPA_ENABLED` | yes | `true` (dev) / `false` (tests) | Master switch. `false` disables Chapa; manual methods unaffected. |
| `CHAPA_MODE` | no | `sandbox` | `sandbox` or `live`. `live` requires a production profile + live key. |
| `CHAPA_SECRET_KEY` / `CHAPA_PRIVATE_KEY` | when enabled | — | Server-side Chapa private/secret bearer key from Settings → API. `CHAPA_SECRET_KEY` takes precedence; `CHAPA_PRIVATE_KEY` is accepted for the dashboard's “Private Key” label. Test mode must use the active test credential; never expose either variable. |
| `CHAPA_BASE_URL` | no | `https://api.chapa.co/v1` | Official Chapa API base URL (https). |
| `CHAPA_CALLBACK_URL` | when enabled | — | Absolute URL Chapa calls server-side after payment. |
| `CHAPA_RETURN_URL` | when enabled | — | Absolute URL the customer returns to (StockFlow return page). |
| `CHAPA_WEBHOOK_SECRET` | when enabled | — | Secret hash for webhook **HMAC-SHA256** verification. |
| `CHAPA_CONNECT_TIMEOUT_MS` | no | `5000` | HTTP connect timeout. |
| `CHAPA_READ_TIMEOUT_MS` | no | `15000` | HTTP read timeout. |
| `CHAPA_VERIFY_MAX_ATTEMPTS` | no | `2` | Bounded retries for **verification only** (never initialization). |
| `CHAPA_STOCK_RESERVATION_MINUTES` | no | `15` | Authoritative temporary stock reservation TTL (minutes) for pending Chapa checkouts. |
| `CHAPA_RESERVATION_RECLAIM_DELAY_MS` | no | `60000` | Scheduler sweep interval (ms) for expired reservations. |
| `SPRING_PROFILES_ACTIVE` | no | — | e.g. `chapa-sandbox` (default sandbox) or `prod,chapa-live`. |

**Fail-safe startup:** when `CHAPA_ENABLED=true`, missing `CHAPA_SECRET_KEY` and `CHAPA_PRIVATE_KEY`,
`CHAPA_CALLBACK_URL`, `CHAPA_RETURN_URL`, `CHAPA_WEBHOOK_SECRET`, a non-https base URL,
an invalid mode, accidental **live mode in dev/test**, or a **live key in sandbox** all
refuse startup. Nothing secret is logged. Safe config logging prints presence flags only.
**Sandbox is the default development configuration.** Live mode is never implicit.

**Frontend:** `NEXT_PUBLIC_CHAPA_ENABLED=false` optional hint; the authoritative source
is backend `GET /api/v1/payments/chapa/status`. **No Chapa secret ever goes to the frontend.**

## 6. Run locally

```bash
# backend (test key only; do not commit it)
export CHAPA_ENABLED=true
export CHAPA_MODE=sandbox
export CHAPA_PRIVATE_KEY=your-test-private-key             # from Chapa Settings > API
export CHAPA_BASE_URL=https://api.chapa.co/v1
export CHAPA_CALLBACK_URL=https://your-public-backend.example/api/v1/payments/chapa/callback
export CHAPA_RETURN_URL=https://your-public-frontend.example/payments/chapa/return
export CHAPA_WEBHOOK_SECRET=your-webhook-secret-hash      # match Chapa dashboard
./mvnw spring-boot:run        # backend on :8081 (needs JWT_SECRET, SUPER_ADMIN_PASSWORD, PostgreSQL)
```

```bash
cd frontend && npm run dev    # :3000
```

## 7. Payment lifecycle

```
PENDING -> COMPLETED
       or
PENDING -> FAILED | CANCELLED | EXPIRED
       (UNKNOWN holding state; verification-unavailable keeps PENDING; safe retry)
```

1. **Initialize** `POST /api/v1/payments/chapa/initialize` (auth + `PAYMENT_CREATE`).
   Body: `{saleOrderId, amount, currency:"ETB", customerEmail?, firstName?, lastName?, phoneNumber?, idempotencyKey?}`.
   Backend verifies sale exists, **tenant + permitted branch**, sale not cancelled/refunded,
   positive amount with ≤2dp precision, **currency ETB**, **amount ≤ outstanding**
   (recomputed from completed ledger, minus pending reservations, **under a row lock**),
   optional email/name are validated if supplied; a supplied phone must be a valid
   Ethiopian mobile number. It **generates a unique unpredictable `tx_ref`**,
   persists a local `chapa_transactions` row **PENDING**, calls Chapa, validates the
   response, stores `checkout_url`, returns it. **Sale is NOT marked paid.**
2. **Checkout** browser redirects to Chapa `checkout_url`. The customer chooses a
   payment method actually available to the merchant on Chapa. The POS says
   “Continue to Chapa to select your available bank or payment method.” (No fake
   local bank picker or direct debit.)
3. **Return** Chapa redirects to `CHAPA_RETURN_URL?tx_ref=...`. Frontend
   `/payments/chapa/return` reads `tx_ref` safely, calls authenticated
   `GET /api/v1/payments/chapa/verify/{txRef}` (`PAYMENT_READ`), shows
   loading/verified/pending/failed, never trusts a `status` query param, no auto-loop.
4. **Callback** `GET /api/v1/payments/chapa/callback` (public, but only triggers
   server-side re-verification; query params ignored; nothing leaked).
5. **Webhook** `POST /api/v1/payments/chapa/webhook` (public, **signature-verified**;
   then re-verifies with Chapa; idempotent).
6. **Verify** server calls Chapa `GET /transaction/verify/{tx_ref}`; requires:
   outer success; `data.tx_ref` match; `data.amount` == expected; `data.currency`==ETB;
   `data.status`==success; (sandbox: `data.mode`==test when present); transaction not
   already processed; sale tenant/branch; outstanding not exceeded. Unknown status
   strings -> `UNKNOWN`, never credited. Temporary verification failure keeps
   `PENDING` + sanitized reason + safe retry.
7. **Settle (exactly once)** atomic `PENDING/UNKNOWN -> COMPLETED` under DB row lock +
   uniqueness; creates **one** `Payment` `direction=IN`, `party=CUSTOMER`,
   **`paymentMethod=CHAPA`**, `externalReference=tx_ref`, internal `reference=PAY-...`,
   linked sale + customer, `transactionDate`, actor/system settlement, audit-log
   `CHAPA_PAYMENT_COMPLETED`; sale `amountPaid` recomputed from completed ledger;
   `paymentStatus` `PARTIAL`/`PAID`. Only `COMPLETED` counts in cash/finance/accounting.

**Concurrency:** pessimistic locks on sale + transaction rows; atomic state transition;
unique `tx_ref`; unique payment link; pending-reservation accounting; outstanding
recomputed under lock; concurrent payments cannot exceed outstanding; duplicate
webhooks/verifications cannot double-credit. DB transaction wraps payment + sale +
chapa update; failure rolls back. Pending/failed/cancelled/expired never increase
collected revenue or cash.

## 7a. Explicit retry / idempotency policy

- **Per-attempt key.** The frontend generates a fresh idempotency key per deliberate payment attempt (`newAttemptKey()`). Double-clicks within one attempt share that key; a subsequent, deliberate retry gets a new key.
- **Duplicate delivery.** Repeating the *same* initialize request (same key, sale, amount, currency) while a `PENDING` checkout exists returns that existing checkout (no second provider call). The backend **re-authorizes** (tenant + branch + sale ownership) and **verifies saleId/amount/currency match** before returning anything; the key is never authorization.
- **Key misuse.** Reusing a key with a different sale, amount or currency is rejected. Cross-tenant/cross-branch callers get `403` with no transaction/checkout disclosure.
- **Explicit rejection.** A Chapa `4xx` (bad key/validation) marks the transaction `FAILED`, releases the reservation, and a fresh attempt (new key) is allowed.
- **Ambiguous timeout.** A network timeout, dropped connection, `5xx`, or unreadable/unsafe response is recorded as an ambiguous `PENDING` transaction (`initialization_ambiguous=true`). The reservation is **kept** (provider may have created it), nothing is marked completed, and initialization is **not** auto-retried. The error returns a request ID and, when available, the StockFlow transaction reference. POS can safely replay the identical idempotency key to recover an existing checkout URL; it never sends a fresh key while the result is unresolved. Reconcile by transaction reference before starting a new attempt.
- **Expired / terminal.** `FAILED`/`CANCELLED`/`EXPIRED` transactions are never reused as an active checkout; a new attempt uses a new key.
- **Reservation recovery.** Pending reservations expire after 30 minutes (`ChapaPaymentService.RESERVATION_TTL_MINUTES`); `reclaimExpiredReservations()` marks abandoned, non-ambiguous pending records `EXPIRED` so the outstanding balance is released. Ambiguous reservations are never reclaimed until reconciled.
- **Concurrency.** Sale-row locks, scoped unique index `(tenant_id, idempotency_key) WHERE status='PENDING'`, row-level locks and atomic state transitions prevent duplicate transactions and duplicate ledger entries.

## 8. API endpoints

| Method | Path | Auth |
|---|---|---|
| POST | `/api/v1/payments/chapa/initialize` | JWT + `PAYMENT_CREATE` |
| GET | `/api/v1/payments/chapa/verify/{txRef}` | JWT + `PAYMENT_READ` |
| POST | `/api/v1/payments/chapa/cancel/{txRef}` | JWT + `PAYMENT_CREATE` or `SALE_CREATE` |
| POST | `/api/v1/payments/chapa/reconcile/{txRef}` | JWT + `PAYMENT_CREATE` or `PAYMENT_READ` |
| GET | `/api/v1/payments/chapa/transactions/{txRef}` | JWT + `PAYMENT_READ` |
| GET | `/api/v1/payments/chapa/transactions/by-sale/{saleOrderId}` | JWT + `PAYMENT_READ` |
| GET | `/api/v1/payments/chapa/status` | JWT + `PAYMENT_READ`/`PAYMENT_CREATE` |
| POST | `/api/v1/payments/chapa/webhook` | public + HMAC-SHA256 signature |
| GET | `/api/v1/payments/chapa/callback` | public + server-side re-verification |

Manual payment endpoints are unchanged. No CSRF/auth/JWT is globally disabled; only the
two exact webhook/callback paths have a minimal public exception.

## 9. Webhook signature verification (exact documented mechanism)

Per Chapa docs ("Verify webhook origin"), **HMAC-SHA256 hex** keyed with your secret
(`CHAPA_WEBHOOK_SECRET`; Chapa's example uses the Chapa secret key — StockFlow accepts
either; set dashboard secret == `CHAPA_WEBHOOK_SECRET`):

- **`chapa-signature`** header == `hex(HMAC_SHA256(secret, secret))`.
- **`x-chapa-signature`** header == `hex(HMAC_SHA256(secret, payload))` (raw body; also
  accepted over Chapa's documented `JSON.stringify(body)` form).
- **If either header is present and valid, that is sufficient.** Missing/invalid → `401`.
- **Constant-time** comparison; raw request body preserved; nothing logged about secrets.

Even with a valid signature, **nothing in the payload is trusted**: `tx_ref` only locates
the local transaction; the transaction is **re-verified via Chapa's verification API**
before any credit; reference/amount/currency/sale are matched. Payout events (`type=Payout`)
and non-transaction events are ignored. **Idempotent:** DB `chapa_webhook_events` unique
event key; duplicate deliveries acknowledged `200` without reprocessing. Respond `200`
to acknowledge; `503` when Chapa verification is temporarily unavailable so Chapa retries;
Chapa retries non-200 every 10 min up to 10 attempts / 72h. Webhook processing status +
timestamps + sanitized error are recorded. No customer/transaction secrets are exposed.

**Webhook event id:** Chapa's standard transaction payload has no explicit event id; a
deterministic key is derived from `event|type|tx_ref|reference|status|updated_at|amount|
currency|mode`, unique in the DB.

## 10. Testing in sandbox

Automated tests **never** call real Chapa; Chapa HTTP is mocked.

```bash
cd backend && ./mvnw test        # includes Chapa unit + integration + Flyway tests
cd ../frontend && npm test -- --runInBand
```

**Real sandbox testing requires your Chapa TEST private key and public callback/return URLs.** The repository's local
`.env` currently points callback/return traffic at localhost, which Chapa cannot reach; use your deployed HTTPS URLs
or a secure development tunnel before attempting an external checkout.

1. `CHAPA_ENABLED=true CHAPA_MODE=sandbox CHAPA_PRIVATE_KEY=...` (or `CHAPA_SECRET_KEY=...`) + public HTTPS callback, return and webhook.
2. Select an existing customer (or enter walk-in details), enter a valid Ethiopian mobile number, choose **Chapa**, and confirm amount. Email is optional unless your merchant setup requires it.
3. You're redirected to **real Chapa hosted checkout**.
4. **Successful payment** — use a current official Chapa test card from
   https://developer.chapa.co/test/testing-cards (e.g. Visa `4200 0000 0000 0000`, CVV `123`,
   expiry `12/34`) or official test mobile money from
   https://developer.chapa.co/test/testing-mobile (e.g. `0900123456`, OTP `12345` where
   documented for that provider) **— always take current values from Chapa's docs/dashboard;
   StockFlow invents none.**
5. **Failed payment** — use a non-listed test number / a test method Chapa documents as
   failing, or the Chapa dashboard's failed-transaction test flow; confirm `FAILED`, no payment.
6. **Cancelled payment** — cancel on Chapa checkout (and/or `PUT /v1/transaction/cancel/{tx_ref}`);
   confirm `CANCELLED`, no payment.
7. **Pending** — where Chapa shows pending; confirm `PENDING`, no payment, then retry verification.
8. Return to `/payments/chapa/return`; confirm backend-verified result; confirm **one**
   `CHAPA` payment in `/finance/payments`, sale `amountPaid` + `paymentStatus`, finance totals.

**Inspect status:** `GET /api/v1/payments/chapa/transactions/{txRef}` (PAYMENT_READ) or
`GET /api/v1/payments/chapa/verify/{txRef}`; `GET /api/v1/payments?...`. DB `chapa_transactions`.
Webhook bookkeeping in `chapa_webhook_events`. Audit logs `CHAPA_PAYMENT_INITIALIZED`,
`CHAPA_PAYMENT_INITIALIZATION_FAILED`, `CHAPA_PAYMENT_COMPLETED`, `PAYMENT_RECEIVED`.

## 11. Troubleshooting

Every API error includes `requestId` (also `X-Request-ID`). Backend
`chapa.initialize` logs this ID with transaction reference, sale number, amount,
currency, mode, phase, duration, provider HTTP status when available, and exception
category. Phone/email, authorization headers, and secrets are never logged. Search
the backend logs using the request ID; the API's HTTP 502 alone does not prove that
Chapa itself returned 502.

| Symptom | Cause / fix |
|---|---|
| Startup refuses to boot `Chapa configuration invalid` | `CHAPA_ENABLED=true` + missing `CHAPA_SECRET_KEY`/`CHAPA_PRIVATE_KEY`/`CHAPA_CALLBACK_URL`/`CHAPA_RETURN_URL`/`CHAPA_WEBHOOK_SECRET`, non-https base, invalid mode, live-in-dev, live key in sandbox. Fix env. |
| `CHAPA_NOT_CONFIGURED` (503) | Chapa disabled or private/secret key missing. Set `CHAPA_ENABLED=false` to use manual methods, or configure `CHAPA_PRIVATE_KEY` / `CHAPA_SECRET_KEY`. |
| `CHAPA_INITIALIZATION_REJECTED` (422) | Chapa explicitly rejected checkout. Check customer/payment details. This attempt is failed; a deliberate retry uses a new key. |
| `CHAPA_PROVIDER_CONFIGURATION` (503) | Chapa returned an auth/merchant/API availability rejection. Check test/live key mode and whether API payments are enabled for the merchant. |
| `CHAPA_RECONCILIATION_REQUIRED` (503) | Timeout, provider 5xx, or unreadable response means the provider may have created checkout. Do not start a new payment; reconcile the returned transaction reference or replay only the same idempotency key. |
| `CHAPA_INITIALIZATION_FAILED` (502) | No usable provider initialization response. Use the request ID and backend logs to distinguish connectivity/TLS, malformed provider response, or another upstream fault. An ambiguous transaction remains pending and must not be retried with a new key. |
| `CHAPA_VERIFICATION_UNAVAILABLE` (503) | Chapa verify unreachable/timeout. Pending preserved; **retry**. |
| `CHAPA_TRANSACTION_NOT_FOUND` (404) | Unknown `tx_ref`, or not your transaction. |
| `CHAPA_ACCESS_DENIED` (403) | Tenant/branch mismatch. |
| `CHAPA_PAYMENT_ERROR` (400) | Invalid amount/currency, amount exceeds outstanding, invalid supplied phone/email, cancelled/refunded sale, or another sale validation issue. |
| Webhook `401` | Missing/invalid `chapa-signature`/`x-chapa-signature`, or `CHAPA_WEBHOOK_SECRET` mismatch. Match dashboard secret; verify HMAC-SHA256 over secret / raw payload. |
| Webhook `503` | Chapa verification temporarily down; it will retry. |
| `CONFLICT` (409) | Duplicate; existing transaction returned / no double credit. |
| Chapa `invalid key`/auth (400/401 from Chapa) | Wrong key, or test key in live / live key in sandbox. Use a test key in sandbox. Explicit provider status is retained in backend logs and safely classified for the UI. |
| Callback or return does not arrive | A callback/return URL at `localhost`, `127.0.0.1`, or a private LAN address is not reachable by Chapa. Configure a public HTTPS URL or secure development tunnel. |
| `Amount mismatch` / `Currency mismatch` / `Transaction reference mismatch` | Chapa verify didn't match; no credit; investigate; safe retry. |

**Chapa error codes:** https://developer.chapa.co/integrations/responses . **Logs** contain
transaction references only; secrets are redacted; nothing sensitive returned.

## 12. Switching sandbox → live safely

1. Finish all sandbox testing (success/fail/cancel/pending/webhook/duplicate + reconciliation).
2. Run full quality gates (`./mvnw test`, `mvn package`, `npm test`, `type-check`, `lint`, `build`).
3. In Chapa dashboard, switch **Test Mode → Live**; obtain **live** secret key + live webhook secret.
4. Use a **production profile** (`SPRING_PROFILES_ACTIVE=prod,chapa-live`, `application-chapa-live`).
5. `CHAPA_MODE=live` (blocked in dev/test), **live** `CHAPA_SECRET_KEY`, distinct
   `CHAPA_WEBHOOK_SECRET`, **public https** `CHAPA_CALLBACK_URL`/`CHAPA_RETURN_URL`, live
   dashboard webhook URL, `CORS_ALLOWED_ORIGINS`. **Keep live keys separate**; rotate test keys.
6. Verify `GET /api/v1/payments/chapa/status` shows `mode=live`; run a small live smoke test.
7. Pending payments still not counted; verify reconciliation vs Chapa dashboard.

**Account permissions note:** Chapa sandbox works for integration testing; production
features depend on your Chapa account tier/onboarding.

## 13. Refunds and supplier payouts

**Customer checkout is incoming money. Gateway refunds are outgoing money and are a
separate workflow.** The existing manual refund process (request -> approve -> restock ->
accounting reversal) is unchanged and remains authoritative for authorization.

### 13.1 Chapa gateway refund (implemented)

Per the current official Chapa documentation (https://developer.chapa.co/refund):

- `POST https://api.chapa.co/v1/refund/{chapa_reference}` with `Authorization: Bearer
  <secret key>` and form-encoded `reason`, `amount`, `reference`, `meta[reference]`.
  The path parameter is the **Chapa-issued reference of the original payment**
  (`data.reference`, e.g. `APezQ1KKswbb`) stored in `chapa_transactions.chapa_reference`
  - NOT our `tx_ref`.
- `GET https://api.chapa.co/v1/refund/{ref_id}/verify` returns `data.status` of
  `initiated`, `processing`, `refunded` or `reversed`.
- Chapa charges are non-refundable; the refund is deducted from the available Chapa
  balance; account permissions and balance are prerequisites (NOT verifiable without
  real credentials).

StockFlow implements this in `ChapaRefundService` / `ChapaRefundController`:

| Method | Path | Auth |
|---|---|---|
| POST | `/api/v1/payments/chapa/refunds` | JWT + `PAYMENT_CREATE` **and** `SALE_REFUND_APPROVE` |
| GET | `/api/v1/payments/chapa/refunds/{id}` | JWT + `PAYMENT_READ` |
| POST | `/api/v1/payments/chapa/refunds/{id}/verify` | JWT + `PAYMENT_CREATE` |

Controls:

1. Only a **verified COMPLETED Chapa payment** (`paymentId != null`, Chapa reference
   known) can be refunded.
2. The sale must already have `refundStatus = APPROVED` (existing approval workflow) and
   the actor must pass tenant + branch + sale ownership checks plus
   `SALE_REFUND_APPROVE`.
3. Amount must be positive, 2dp, ETB, and must not exceed captured amount minus
   already-completed refunds. Partial and full refunds are supported.
4. `idempotencyKey` is mandatory, scoped to `(tenant_id, idempotency_key)` with a DB
   unique index; reuse with different tx/amount/currency is rejected; a duplicate
   returns the existing refund without a second gateway call.
5. Phased transactions: short DB tx to authorize/reserve -> Chapa HTTP with **no DB
   lock** -> short DB tx to record outcome. Explicit 4xx rejection marks `FAILED`;
   timeout/5xx marks `AMBIGUOUS` and keeps the reservation (no auto-retry).
6. Reconciliation via the documented verify endpoint. Only `refunded` creates a
   ledger entry; `reversed` marks `REVERSED`; `initiated`/`processing`/unknown create
   no financial effect and remain safely retryable.
7. Exactly one outgoing `Payment` (`direction=OUT`, `party=CUSTOMER`, `method=CHAPA`)
   is created via the existing `FinanceService.recordRefund` when Chapa confirms,
   guarded by `uq_chapa_refund_completed_payment`. The original incoming payment is
   never modified. Full audit trail in `chapa_refunds` + audit logs
   (`CHAPA_REFUND_INITIATED`, `CHAPA_REFUND_FAILED`, `CHAPA_REFUND_COMPLETED`).
8. Frontend: on an approved sale detail page, `ChapaRefundButton` initiates a refund
   with a fresh per-attempt key and reconciles status through the backend only.

**Real gateway refund execution is NOT VERIFIED** - no Chapa TEST credentials are
available. Automated tests use a mocked `ChapaClient`; account-level refund support,
balances and live outcomes must be confirmed in sandbox before production use.

### 13.2 Manual refunds and supplier payouts

Manual refunds remain available at `POST /api/v1/payments/refunds` and the sale
approval endpoints; they are outgoing CUSTOMER payments and are never conflated with
incoming CHAPA receipts. **Supplier payouts remain on the existing supplier payment
workflow** (`POST /api/v1/payments/purchases/{id}`, `direction=OUT`, `party=SUPPLIER`).
Chapa transfer/payout APIs are not used; no fake payout endpoint was added.

## 14. Database (Flyway)

- **V7__chapa_sandbox_payments.sql**: `chapa_transactions` + `chapa_webhook_events`.
- **V8__chapa_retry_idempotency.sql**: scoped active idempotency index, ambiguity and expiry columns.
- **V9__chapa_refunds.sql**: `chapa_refunds` table and exactly-once refund constraints.
- **V22__chapa_stock_reservation_lifecycle.sql**: extends `stock_reservations` with `sale_order_item_id`, `expires_at`, `consumed_at`, `released_at`, `release_reason`, `release_source`, `updated_at`, `version`, CHECK constraints (`status IN ('ACTIVE','CONSUMED','RELEASED','EXPIRED')`, `quantity > 0`), partial unique index `uq_stock_res_active_order_item`, and active/expiry indexes; adds `reconciliation_required` and `reconciliation_note` to `chapa_transactions`.

```
sale_orders (1) ──< (N) sale_order_items (1) ──< (0..1 active) stock_reservations >── (1) warehouse_stock
     │                                                                                     │
     ├──< (N) payments (PENDING -> COMPLETED / FAILED)                                     └── product + warehouse
     └──< (N) chapa_transactions (PENDING -> COMPLETED / FAILED / CANCELLED / EXPIRED)
```

## 15. Temporary Stock Reservation & Sequence Architecture

### 15.1 Inventory Calculation Rule

```
availableStock = physicalOnHand - activeReservedQuantity
```

- `WarehouseStock.quantity` (`Product.quantity`) always represents **physical on-hand stock**.
- `StockReservation` (`status = 'ACTIVE'`) represents **temporarily reserved stock** for in-flight Chapa checkouts.
- `WarehouseStockService.quantityIn(...)` and `GET /api/v1/products?warehouseId=...` return `availableQuantity` (`quantity`), alongside `physicalQuantity` and `reservedQuantity`.
- `WarehouseStockService.applyMovement(..., REFUSE)` prevents any concurrent cash sale or transfer from consuming reserved units.

### 15.2 POS Cash vs Chapa Sequence Diagrams

#### Cash / Immediate Sale Sequence

```mermaid
sequenceDiagram
    actor Cashier
    participant POS as Next.js POS
    participant Sec as API Security
    participant SaleSvc as SaleOrderService
    participant Ctx as POSContextService
    participant Ledger as StockLedgerService
    participant DB as PostgreSQL
    participant Acc as AccountingService

    Cashier->>POS: Select products + Cash + Complete Sale
    POS->>Sec: POST /api/v1/sales (JWT, idempotencyKey)
    Sec->>SaleSvc: Authorize SALE_CREATE
    SaleSvc->>Ctx: Resolve org, branch, selling warehouse, tax
    SaleSvc->>DB: Lock Product & WarehouseStock (sorted productId)
    SaleSvc->>DB: Save SaleOrder (PAID) + SaleOrderItems
    SaleSvc->>Ledger: Post TYPE_SALE (-qty, APPROVED)
    Ledger->>DB: Deduct WarehouseStock.quantity + sync Product.quantity
    SaleSvc->>DB: Save Payment (COMPLETED)
    SaleSvc->>Acc: postSaleJournal (Cash/Bank, Sales, VAT, COGS, Inventory)
    SaleSvc-->>POS: 201 SaleOrderDTO (Receipt)
```

#### Chapa Pending-Payment Sequence

```mermaid
sequenceDiagram
    actor Cashier
    participant POS as Next.js POS
    participant Sec as API Security
    participant SaleSvc as SaleOrderService
    participant Ctx as POSContextService
    participant ResSvc as StockReservationService
    participant DB as PostgreSQL
    participant ChapaSvc as ChapaPaymentService
    participant ChapaAPI as Chapa API

    Cashier->>POS: Select products + Chapa + Complete Sale
    POS->>Sec: POST /api/v1/sales (CHAPA, UNPAID, idempotencyKey)
    Sec->>SaleSvc: Authorize SALE_CREATE
    SaleSvc->>Ctx: Resolve org, branch, selling warehouse, tax
    SaleSvc->>DB: Lock Product & WarehouseStock (sorted productId)
    SaleSvc->>ResSvc: reserveForSale(order, warehouse, branch)
    ResSvc->>DB: Check available = physical - activeReserved >= qty
    ResSvc->>DB: Insert StockReservation (ACTIVE, expiresAt = now + TTL)
    SaleSvc->>DB: Save SaleOrder (PENDING/UNPAID) + Payment (PENDING)
    Note over DB: Physical stock UNCHANGED (e.g. 10 physical / 3 reserved / 7 available).<br/>No StockMovement, no revenue/COGS journal yet.
    SaleSvc-->>POS: 201 SaleOrderDTO (PENDING)

    POS->>Sec: POST /api/v1/payments/chapa/initialize (JWT, saleOrderId, idempotencyKey)
    Sec->>ChapaSvc: Authorize PAYMENT_CREATE
    ChapaSvc->>DB: Phase 1 short tx: lock SaleOrder, attach tx_ref to PENDING Payment, save ChapaTransaction (PENDING), commit
    ChapaSvc->>ChapaAPI: Phase 2 (NO DB lock): POST /transaction/initialize
    ChapaAPI-->>ChapaSvc: checkout_url
    ChapaSvc->>DB: Phase 3 short tx: store checkout_url & initializedAt, commit
    ChapaSvc-->>POS: checkoutUrl + txRef + reservationExpiresAt
    POS->>POS: Persist pending Chapa state in sessionStorage & redirect to checkoutUrl
```

#### Chapa Successful-Payment Sequence

```mermaid
sequenceDiagram
    participant Chapa as Chapa
    participant Hook as ChapaWebhookController
    participant Verif as ChapaWebhookSignatureVerifier
    participant PaySvc as ChapaPaymentService
    participant ResSvc as StockReservationService
    participant Ledger as StockLedgerService
    participant Acc as AccountingService
    participant DB as PostgreSQL

    Chapa->>Hook: POST /api/v1/payments/chapa/webhook (signature + payload)
    Hook->>Verif: Verify HMAC-SHA256 (chapa-signature / x-chapa-signature)
    Hook->>PaySvc: processWebhook(payload, eventKey)
    PaySvc->>DB: Insert ChapaWebhookEvent (unique eventKey idempotency)
    PaySvc->>DB: Phase A short tx: lock SaleOrder -> ChapaTransaction, snapshot
    PaySvc->>Chapa: Phase B (NO DB lock): GET /transaction/verify/{tx_ref}
    Chapa-->>PaySvc: status=success, tx_ref, amount, currency, mode
    PaySvc->>DB: Phase C short tx: lock SaleOrder -> ChapaTransaction
    PaySvc->>PaySvc: Validate tx_ref, amount, currency, mode & outstanding
    PaySvc->>ResSvc: consumeReservationsForSale(sale, actor, "webhook")
    ResSvc->>DB: Lock StockReservation -> Product -> WarehouseStock
    ResSvc->>DB: Mark StockReservation CONSUMED (consumedAt)
    ResSvc->>Ledger: Post TYPE_SALE (-qty, group=SALE-{id})
    Ledger->>DB: Deduct physical WarehouseStock.quantity + sync Product.quantity
    PaySvc->>DB: Transition Payment PENDING -> COMPLETED, SaleOrder -> PAID, ChapaTransaction -> COMPLETED
    PaySvc->>Acc: postSaleJournal + postPaymentJournal (1020 Bank DR / 1100 AR CR)
    PaySvc-->>Hook: PROCESSED (200 OK)
```

#### Chapa Failed / Expired-Payment Sequence

```mermaid
sequenceDiagram
    participant Trigger as Chapa or StockReservationExpirationScheduler
    participant PaySvc as ChapaPaymentService
    participant ResSvc as StockReservationService
    participant DB as PostgreSQL

    Trigger->>PaySvc: verifyAndSettle (failed/cancelled) OR reclaimExpiredReservations()
    PaySvc->>DB: Lock SaleOrder -> ChapaTransaction (sorted)
    PaySvc->>DB: Verify zero completed payments & not initializationAmbiguous
    PaySvc->>ResSvc: releaseReservationsForSale(saleId, RELEASED or EXPIRED, reason, source)
    ResSvc->>DB: Lock ACTIVE StockReservations -> set RELEASED/EXPIRED, releasedAt, reason, source
    PaySvc->>DB: Mark ChapaTransaction FAILED/CANCELLED/EXPIRED, Payment -> FAILED, SaleOrder -> CANCELLED
    PaySvc->>DB: Write AuditLog (STOCK_RESERVATION_RELEASED / CHAPA_RESERVATION_EXPIRED)
    Note over DB: Physical stock UNCHANGED (10 physical / 0 reserved / 10 available).<br/>No StockMovement, no completed Payment, no settlement journal.
```

### 15.3 Stock Reservation & Entity State Transitions

```mermaid
stateDiagram-v2
    [*] --> ACTIVE: POS Chapa sale created
    ACTIVE --> CONSUMED: Server-verified Chapa success
    ACTIVE --> RELEASED: Explicit failure / init rejection / verified cancel
    ACTIVE --> EXPIRED: TTL elapsed (Scheduler)
    EXPIRED --> CONSUMED: Late verified payment & stock available (re-reserve)
```

| Entity | States | Rules |
| --- | --- | --- |
| `SaleOrder.status` | `PENDING`, `PAID`, `CANCELLED` | Chapa POS starts `PENDING`/`UNPAID`; transitions to `PAID`/`PAID` only on verified payment; transitions to `CANCELLED`/`UNPAID` on verified failure/cancellation/expiry. |
| `Payment.status` | `PENDING`, `COMPLETED`, `FAILED`, `REVERSED` | Chapa starts `PENDING`; only verified success sets `COMPLETED`; failure/cancel/expiry sets `FAILED`. Only `COMPLETED` counts in cash flow and accounting. |
| `StockReservation.status` | `ACTIVE`, `CONSUMED`, `RELEASED`, `EXPIRED` | Only `ACTIVE` reduces `availableStock`. `CONSUMED` cannot be released; `RELEASED`/`EXPIRED` cannot be consumed unless safely re-reserved. |
| `ChapaTransaction.status` | `PENDING`, `COMPLETED`, `FAILED`, `CANCELLED`, `EXPIRED`, `UNKNOWN` | `reconciliationRequired=true` flags late `COMPLETED` payments whose expired reservation lacked stock on recovery. |

### 15.4 Failure, Recovery & Concurrency Policy

- **Locking Hierarchy**: Every concurrent transaction acquires row locks in the strict order `SaleOrder (id) -> ChapaTransaction (id) -> StockReservation (id) -> Product (id ASC) -> WarehouseStock (product_id, warehouse_id)` to prevent deadlocks.
- **Explicit 4xx Initialization Rejection**: Marks `ChapaTransaction` & linked `Payment` `FAILED` and releases `StockReservation`s (`RELEASED`) while keeping `SaleOrder` `PENDING` so retrying on the same `SaleOrder` re-reserves without creating a duplicate sale.
- **Ambiguous Init Timeout**: Keeps `ChapaTransaction` `PENDING` (`initializationAmbiguous=true`), keeps `StockReservation` `ACTIVE`, never auto-retries; reconciled via `POST /api/v1/payments/chapa/reconcile/{txRef}`.
- **Customer Cancel (`POST /api/v1/payments/chapa/cancel/{txRef}`)**: Always reconciles with Chapa verify API first; settles if Chapa succeeded, releases only if Chapa confirms failure/cancellation or checkout was never initialized / already expired.
- **Late Payment After Expiry (Scenario 7E)**:
  - If required stock is still available in the warehouse: re-reserves and consumes atomically in the settlement transaction.
  - If stock was sold to another customer: never creates negative inventory and never marks the unfulfilled sale `PAID`; records the captured `COMPLETED` `Payment` for finance visibility, flags `reconciliationRequired = true`, and logs `CHAPA_LATE_PAYMENT_RECONCILIATION_REQUIRED` for refund/manual resolution.

### 15.5 Accounting Implications

- **Pending Chapa Sale**: Neither `postSaleJournal` nor `postPaymentJournal` posts while `paymentMethod=CHAPA` and `status=PENDING` (and `FinancialCalculationService` / `SalesReportService` exclude pending Chapa checkouts from revenue, COGS, and receivables).
- **Verified Settlement**: Once verified, `SaleOrder` moves to `PAID`, `StockReservation` is consumed (`StockMovement.TYPE_SALE`), `postSaleJournal` posts revenue (`4010`), output VAT (`2020`), COGS (`5010`), and inventory reduction (`1200`) against `1100 AR`, and `postPaymentJournal` posts `1020 Bank` Debit / `1100 AR` Credit (exactly once).
- **Refunds**: Financial refunds via `ChapaRefundService` / `FinanceService.recordRefund` do not automatically restock physical goods; physical returns require the separate approved return workflow.

### 15.6 Inspecting Reservation & Payment State (Sandbox Verification)

- Pending/completed Chapa transactions: `SELECT tx_ref, status, amount, reconciliation_required, reservation_expires_at FROM chapa_transactions ORDER BY id DESC;`
- Stock reservations: `SELECT id, sale_order_id, product_id, warehouse_id, quantity, status, expires_at, consumed_at, released_at, release_reason FROM stock_reservations ORDER BY id DESC;`
- Warehouse physical stock vs movements: `SELECT product_id, warehouse_id, quantity FROM warehouse_stock;` and `SELECT type, quantity, reference, status, movement_group FROM stock_movements ORDER BY id DESC;`
- Accounting journals: `SELECT entry_number, source_type, source_id, status, total_debit, total_credit FROM journal_entries ORDER BY id DESC;`

### 15.7 Customer Contact (Phone / Email) & Merchant Settlement

- Cashiers may enter a customer mobile phone (`09XXXXXXXX`, `07XXXXXXXX`, or `+251...`), a customer email, or both on POS (`/sales/pos`) and sale detail checkout (`ChapaPayButton`).
- `ChapaPaymentService` normalizes Ethiopian mobile formats to 10-digit local form for Chapa's `phone_number` field. When a walk-in checkout omits an email address but supplies a valid mobile number, `ChapaPaymentService` populates `email` with `pos.<normalizedPhone>@receipt.stockflow.et` so Chapa's mandatory `email` field validates cleanly.
- Verified payments automatically settle into the Chapa merchant account configured by the backend `CHAPA_SECRET_KEY` / `CHAPA_PRIVATE_KEY` (`Authorization: Bearer ...` on `/transaction/initialize`). No client-supplied destination merchant account is ever accepted.
- In local/sandbox diagnostics (`2026-12-17`), `.env`'s `CHAPA_PRIVATE_KEY` returned `HTTP 401 ("Invalid API Key or the business can't accept payments at the moment...")` from `https://api.chapa.co/v1/transaction/initialize`; `ChapaRestClient` logs the sanitized `providerMessage` on 4xx responses while `GlobalExceptionHandler` classifies 401/403 as `503 CHAPA_PROVIDER_CONFIGURATION` instead of `502 Bad Gateway`.
