# Chapa Payment Implementation

**Date:** 2026-12-16  
**Status:** Implemented; live sandbox verification **BLOCKED** (no Chapa test credentials in this environment).

---

## 1. Architecture

```text
Frontend (POS / checkout)
    │  POST /api/v1/payments/chapa/initialize
    ▼
ChapaPaymentController  (PAYMENT_CREATE)
    ▼
ChapaPaymentService
    ├─ Phase 1  short DB tx: lock SaleOrder, validate amount/currency/outstanding,
    │            ensure stock reservation, persist ChapaTransaction(PENDING) + Payment(PENDING)
    ├─ Phase 2  NO DB tx/locks: ChapaClient.initializeTransaction (outbound HTTP)
    └─ Phase 3  short DB tx: persist checkout URL OR mark rejected/ambiguous
    ▼
Chapa hosted checkout (customer pays)
    ▼
Webhook (HMAC) / Return URL / Manual verify
    ▼
ChapaPaymentService.verifyAndSettle
    ├─ Phase A  short DB tx: authorize + snapshot + attempt bookkeeping
    ├─ Phase B  NO DB tx: ChapaClient.verifyTransaction (server-to-server)
    └─ Phase C  short DB tx: re-lock, validate reference/amount/currency/mode,
                apply legal state transition, settle exactly once
```

**Locking order everywhere:** `SaleOrder → ChapaTransaction → StockReservation → Product → WarehouseStock`. No database lock is held across an outbound Chapa call.

## 2. Transaction State Machine

`ChapaTransaction.Status`: `PENDING → COMPLETED | FAILED | CANCELLED | EXPIRED | UNKNOWN`

`ChapaStatusMapper.isLegalTransition(from, to)` rejects illegal transitions (e.g. COMPLETED→FAILED). A late verified payment arriving after EXPIRED is handled explicitly: stock is re-reserved and consumed if possible, otherwise the payment is recorded with `reconciliation_required=true` and the sale is never marked PAID with missing stock.

## 3. Endpoints

| Method | Path | Permission | Purpose |
|---|---|---|---|
| GET | `/payments/chapa/status` | PAYMENT_READ / PAYMENT_CREATE | Whether Chapa is enabled, mode, currency (never secrets) |
| POST | `/payments/chapa/initialize` | PAYMENT_CREATE | Create checkout; returns `checkout_url` |
| GET | `/payments/chapa/verify/{txRef}` | PAYMENT_READ | Server-side verification and settlement |
| GET | `/payments/chapa/transactions/{txRef}` | PAYMENT_READ | Read-only status |
| GET | `/payments/chapa/transactions/by-sale/{saleOrderId}` | PAYMENT_READ | Completed transactions for refunds |
| POST | `/payments/chapa/cancel/{txRef}` | PAYMENT_CREATE / SALE_CREATE | Reconciles with Chapa before releasing reservations |
| POST | `/payments/chapa/reconcile/{txRef}` | PAYMENT_CREATE | Reconcile ambiguous initialization |
| POST | `/payments/chapa/webhook` | Public + HMAC | Provider webhook |
| POST | `/payments/chapa/refunds` | PAYMENT_CREATE + `SALE_REFUND_APPROVE` | Gateway refund |
| GET | `/payments/chapa/refunds/{id}` | PAYMENT_READ | Refund status |
| POST | `/payments/chapa/refunds/{id}/verify` | PAYMENT_CREATE | Refund verification |

## 4. Security Properties

- Secrets are read from server-side environment variables (`CHAPA_SECRET_KEY` / `CHAPA_PRIVATE_KEY`) and never exposed to the frontend.
- `tx_ref` is server-generated and unpredictable; it is the only lookup key.
- Checkout URLs are validated against trusted hosts (`ChapaCheckoutUrlValidator`) to prevent redirect/SSRF abuse.
- Webhook bodies are verified with HMAC-SHA256 (`chapa-signature` / `x-chapa-signature`) in constant time.
- Amount, currency, mode (sandbox requires `test`, live requires `live`), and tenant ownership are all re-checked at settlement.
- Idempotency keys with amount/currency/sale match checks prevent duplicate checkouts and duplicate charges.

## 5. Stock Reservation Lifecycle

Pending Chapa sales hold `stock_reservations` (ACTIVE → CONSUMED / RELEASED / EXPIRED) with an expiry (`chapa.stock-reservation-minutes`, default 15). `StockReservationExpirationScheduler` sweeps expired reservations across all tenants every `chapa.reservation-reclaim-delay-ms` (default 60 s), releasing stock or expiring abandoned checkouts. This prevents both overselling and permanently locking inventory for abandoned payments.

## 6. Tenant Isolation (this session)

`ChapaTransaction` and `ChapaRefund` now extend `TenantScopedEntity` (`@TenantId`). Public/system flows resolve the tenant first:

- `processWebhook`: native `findTenantIdByTxRef` → `TenantContext.callAs(tenant)` → process.
- `verifyAndSettleForSystem` / `reconcileAmbiguousInitialization`: same resolution before verifying.
- `ChapaRefundService.initiate/verifyAndSettle/get`: wrapped in `TenantContext.callAs(tenant)`.

## 7. Configuration

```dotenv
CHAPA_ENABLED=true
CHAPA_MODE=sandbox
CHAPA_BASE_URL=https://api.chapa.co/v1
CHAPA_SECRET_KEY=<test secret>       # or CHAPA_PRIVATE_KEY
CHAPA_CALLBACK_URL=https://<backend>/api/v1/payments/chapa/callback
CHAPA_RETURN_URL=https://<frontend>/payments/chapa/return
CHAPA_WEBHOOK_SECRET=<webhook secret>
CHAPA_STOCK_RESERVATION_MINUTES=15
```

`ChapaConfigurationValidator` fails startup when Chapa is enabled and required values are missing. Live mode is refused outside production profiles.

## 8. Automated Tests

`ChapaPaymentServiceTest`, `ChapaPaymentIntegrationTest`, `ChapaWebhookControllerTest`, `ChapaWebhookSignatureVerifierTest`, `ChapaStatusMapperTest`, `ChapaSecurityIntegrationTest`, `ChapaConcurrencyIntegrationTest`, `ChapaIdempotencyAuthorizationIntegrationTest`, `ChapaRetryLifecycleIntegrationTest`, `ChapaRefundIntegrationTest`, `ChapaRefundServiceTest`, `ChapaRefundSupplierSeparationTest`, `ChapaAccountingIntegrationTest`, `ChapaFlywayMigrationTest`, `ChapaConfigurationValidatorTest`, `ChapaCheckoutUrlValidatorTest`, `ChapaPhoneNumberTest`, `ChapaStockReservationIntegrationTest`, `ChapaRestClientTest`.

## 9. Verification Status

| Item | Status |
|---|---|
| Unit/integration tests (mocked Chapa) | Run in backend suite — see `docs/quality/test-report.md` |
| Real Chapa sandbox end-to-end | **BLOCKED_BY_EXTERNAL_DEPENDENCY** — no sandbox credentials/network access |
| Webhook replay against real provider | **BLOCKED** — same reason |
