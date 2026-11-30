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
  `Authorization: Bearer <CHAPA_SECRET_KEY>`.
- The customer is **redirected to Chapa's real hosted checkout** (`data.checkout_url`).
  StockFlow does **not** build a fake checkout page and does **not** simulate success.
- **Nothing is marked paid after initialization.** A transaction is `PENDING` until
  StockFlow **server-side verifies** it against Chapa's verification API and matches
  transaction reference, amount, currency and status.
- Sandbox/test mode uses a **Chapa TEST key**; no real money moves. If valid sandbox
  credentials are unavailable, **external sandbox verification is blocked** — it is
  never claimed as passed.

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
| `CHAPA_SECRET_KEY` | when enabled | — | Chapa secret key. **sandbox requires `CHASECK_TEST-...`.** Server-side only. |
| `CHAPA_BASE_URL` | no | `https://api.chapa.co/v1` | Official Chapa API base URL (https). |
| `CHAPA_CALLBACK_URL` | when enabled | — | Absolute URL Chapa calls server-side after payment. |
| `CHAPA_RETURN_URL` | when enabled | — | Absolute URL the customer returns to (StockFlow return page). |
| `CHAPA_WEBHOOK_SECRET` | when enabled | — | Secret hash for webhook **HMAC-SHA256** verification. |
| `CHAPA_CONNECT_TIMEOUT_MS` | no | `5000` | HTTP connect timeout. |
| `CHAPA_READ_TIMEOUT_MS` | no | `15000` | HTTP read timeout. |
| `CHAPA_VERIFY_MAX_ATTEMPTS` | no | `2` | Bounded retries for **verification only** (never initialization). |
| `SPRING_PROFILES_ACTIVE` | no | — | e.g. `chapa-sandbox` (default sandbox) or `prod,chapa-live`. |

**Fail-safe startup:** when `CHAPA_ENABLED=true`, missing `CHAPA_SECRET_KEY`,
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
export CHAPA_SECRET_KEY=CHASECK_TEST-xxxxxxxxxxxxxxxx      # from Chapa test dashboard
export CHAPA_BASE_URL=https://api.chapa.co/v1
export CHAPA_CALLBACK_URL=http://localhost:8081/api/v1/payments/chapa/callback
export CHAPA_RETURN_URL=http://localhost:3000/payments/chapa/return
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
   customer email/name present. It **generates a unique unpredictable `tx_ref`**,
   persists a local `chapa_transactions` row **PENDING**, calls Chapa, validates the
   response, stores `checkout_url`, returns it. **Sale is NOT marked paid.**
2. **Checkout** browser redirects to Chapa `checkout_url`. Customer pays / cancels on
   Chapa. (No fake checkout.)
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
- **Ambiguous timeout.** A network timeout, dropped connection, `5xx`, or unreadable/unsafe response is recorded as an ambiguous `PENDING` transaction (`initialization_ambiguous=true`). The reservation is **kept** (provider may have created it), nothing is marked completed, and initialization is **not** auto-retried. Reconcile with Chapa's verification API via `reconcileAmbiguousInitialization(txRef)` (system/admin) before starting a new attempt.
- **Expired / terminal.** `FAILED`/`CANCELLED`/`EXPIRED` transactions are never reused as an active checkout; a new attempt uses a new key.
- **Reservation recovery.** Pending reservations expire after 30 minutes (`ChapaPaymentService.RESERVATION_TTL_MINUTES`); `reclaimExpiredReservations()` marks abandoned, non-ambiguous pending records `EXPIRED` so the outstanding balance is released. Ambiguous reservations are never reclaimed until reconciled.
- **Concurrency.** Sale-row locks, scoped unique index `(tenant_id, idempotency_key) WHERE status='PENDING'`, row-level locks and atomic state transitions prevent duplicate transactions and duplicate ledger entries.

## 8. API endpoints

| Method | Path | Auth |
|---|---|---|
| POST | `/api/v1/payments/chapa/initialize` | JWT + `PAYMENT_CREATE` |
| GET | `/api/v1/payments/chapa/verify/{txRef}` | JWT + `PAYMENT_READ` |
| GET | `/api/v1/payments/chapa/transactions/{txRef}` | JWT + `PAYMENT_READ` |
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

**Real sandbox testing requires your own Chapa TEST key** (no keys are provided here;
external sandbox verification is **blocked** without them):

1. `CHAPA_ENABLED=true CHAPA_MODE=sandbox CHAPA_SECRET_KEY=CHASECK_TEST-...` + callback/return/webhook.
2. Create a sale (with a customer email), select **Chapa**, confirm amount.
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

| Symptom | Cause / fix |
|---|---|
| Startup refuses to boot `Chapa configuration invalid` | `CHAPA_ENABLED=true` + missing `CHAPA_SECRET_KEY`/`CHAPA_CALLBACK_URL`/`CHAPA_RETURN_URL`/`CHAPA_WEBHOOK_SECRET`, non-https base, invalid mode, live-in-dev, live key in sandbox. Fix env. |
| `CHAPA_NOT_CONFIGURED` (503) | Chapa disabled or secret missing. Set `CHAPA_ENABLED=false` to use manual methods, or configure. |
| `CHAPA_INITIALIZATION_FAILED` (502) | Chapa rejected / network / invalid response. Nothing credited; no retry storm; start a NEW initialization. Check key, currency ETB, required fields, outstanding. |
| `CHAPA_VERIFICATION_UNAVAILABLE` (503) | Chapa verify unreachable/timeout. Pending preserved; **retry**. |
| `CHAPA_TRANSACTION_NOT_FOUND` (404) | Unknown `tx_ref`, or not your transaction. |
| `CHAPA_ACCESS_DENIED` (403) | Tenant/branch mismatch. |
| `CHAPA_PAYMENT_ERROR` (400) | Amount non-positive/>2dp, > outstanding, currency≠ETB, missing customer email/name, cancelled/refunded sale. |
| Webhook `401` | Missing/invalid `chapa-signature`/`x-chapa-signature`, or `CHAPA_WEBHOOK_SECRET` mismatch. Match dashboard secret; verify HMAC-SHA256 over secret / raw payload. |
| Webhook `503` | Chapa verification temporarily down; it will retry. |
| `CONFLICT` (409) | Duplicate; existing transaction returned / no double credit. |
| Chapa `invalid key`/auth (400/401 from Chapa) | Wrong key, or test key in live / live key in sandbox. Use test key in sandbox. |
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

Migration **V7__chapa_sandbox_payments.sql**: `chapa_transactions` +
`chapa_webhook_events`. Unique `tx_ref`, unique `payment_id`, unique `idempotency_key`,
unique `webhook_event_id`, FK `sale_order_id`, FK `customer_id`, FK `payment_id`,
CHECK `status`, CHECK `amount>0`, CHECK `currency='ETB'`, indexes, non-null where valid.
No secrets or card credentials. Flyway is enabled; existing schemas are baselined;
fresh + existing DBs both work; `flyway validate` passes. Existing payment tables are
extended, not replaced; no parallel payment ledger.
