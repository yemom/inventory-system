# Engineering Report — Official Chapa Sandbox Payments (StockFlow)

**Feature branch:** `feature/chapa-sandbox-payments` (base `main`; **not merged**)
**Commit:** `a4ee486c95f650e9193d829e989daf630b647dde`
**Draft PR:** not created — no `gh` CLI and no GitHub token in this environment; push branch and open a **draft** PR from `feature/chapa-sandbox-payments` → `main`. **Do not merge.**

## Release status

- **IMPLEMENTATION COMPLETE** — code changes finished.
- **AUTOMATED TESTS PASS** — backend `mvnw test` (and `mvn package`, `mvn test`) EXIT=0; frontend `npm test -- --runInBand` 26 suites / 253 tests, `type-check`, `lint`, `build`, `npm ci` all pass. (Flyway migration + concurrency + security + accounting integration tests included.)
- **SANDBOX VERIFIED: NOT VERIFIED** — no real Chapa test-mode credentials are available in this environment; **external sandbox verification is blocked**. Nothing here claims a real Chapa sandbox transaction completed. Automated tests use a mocked `ChapaClient`; no test calls real Chapa.
- **READY FOR REVIEW:** blocked on (a) real Chapa sandbox smoke test, (b) draft-PR creation. Everything else passes.

---

## 1. Repository audit findings

**Backend (Spring Boot 3.2.3, Java 17, JPA/Hibernate, PostgreSQL, Spring Security, custom JWT).**
Baseline `mvn test` = EXIT=0 (all existing tests green) before changes.

- `PaymentController` `/api/v1/payments`: list (PAYMENT_READ), `recordForSale` `/sales/{id}` (PAYMENT_CREATE), `recordForPurchase` `/purchases/{id}` (PAYMENT_CREATE), `/refunds` (PAYMENT_CREATE); already avoids accepting a raw `Payment`; validates positive amount + overpayment vs outstanding; **no tenant filtering existed** for payments.
- `FinanceService`: `recordSalePayment` (COMPLETED IN CUSTOMER, external ref, recompute sale paid/status, audit `PAYMENT_RECEIVED`), `recordSupplierPayment` (OUT SUPPLIER), `recordRefund` (OUT CUSTOMER); outstanding = `finalAmount - sumCompletedForSale`; `PAY-<millis>` reference (weak, not unique); **no row lock** (concurrency gap); uses `SecurityContextHolder` for actor.
- `Payment` entity: `reference`, `orderReference`, direction IN/OUT, party, sale/purchase/customer/supplier, `paymentMethod`, status `PENDING/COMPLETED/FAILED/REVERSED`, `transactionDate`, `externalReference`, `createdBy`(+`User`); no uniqueness on `(sale, external)`; **no CHAPA support.**
- `PaymentRepository`: `sumCompletedForSale`, `sumCustomerReceipts`, etc. **all COMPLETED-only.**
- `SaleOrder`: `finalAmount`, `amountPaid`, `paymentStatus` (PAID/PARTIAL/UNPAID/REFUNDED), `status`, `currency`, `createdBy`, `warehouse`, `@Version`; **no tenant column.**
- `SaleOrderService.createSale`: creates sale + stock + **auto-payment** (COMPLETED if PAID, PENDING if UNPAID); paymentStatus PAID/UNPAID; no `tenant`. Visibility `requireVisibleSale` (own sale unless `SALES_REPORT_VIEW`/`REPORT_VIEW`).
- `Customer`: `name`, `email`, `phone`, no first/last; email nullable. **no tenant.**
- `AccountingService.syncOperationalTransactions`: double-entry; `existsBySourceTypeAndSourceId` idempotency; **payment section filtered only `direction != null`, NOT `status=COMPLETED` (gap)**.
- Financial summaries (`FinancialCalculationService`, dashboard, reports): COMPLETED-only cash; revenue from sales; returns.
- **Refunds** (`SaleOrderService.requestRefund/approveRefund`, `ReturnService`, `PaymentController.refunds`, `FinanceService.recordRefund`): refund approval; restock; accounting reversal; outgoing separate. 
- **`SecurityConfig`**: stateless JWT; `PAYMENT_CREATE/PAYMENT_READ`; only `/auth/**`, specific chatbot, health public; **CSRF already disabled in baseline**; no global auth disable; `RateLimitFilter`, `TenantFilter`.
- **Tenant**: `TenantContext` ThreadLocal from JWT `tenantId` (default `default`); `User.tenantId`; `branch`/`warehouse` free-text; **no sale-level tenant**; isolation test exists.
- **Flyway history V1..V6**, but **`flyway-core` NOT on classpath** and `spring.jpa.hibernate.ddl-auto=update` (comment said don't enable Flyway). **Gap closed here.**
- **Audit**: `AuditLogService` (@Async); had `@Lob String` on `previous/new_value` (Postgres oid cast conflict with Flyway TEXT). Fixed to TEXT.
- `application.properties` (no `application.yml`); `application-test.properties`; `StartupConfigValidator` pattern. 
- Existing payment tests: SalesPersistence, Returns/Expenses, RolePermissionEnforcement, TenantIsolation, etc. Baseline green.

**Frontend (Next.js 16 App Router, React 18, TS, Tailwind, React Query, axios `apiClient`, JWT in localStorage, `hasPermission`).**
Baseline `jest` 22/22, 227 tests. `apiClient` adds Bearer; one safe GET retry; **POST never auto-retried**. `paymentsApi` (list/recordForSale/recordForPurchase/refund); `useFinance`; payments page filters **COMPLETED** + shows pending separately. POS `(dashboard)/sales/pos` had Cash/Bank/Mobile only + auto-payment; sale detail `(dashboard)/sales/[id]`. **No Chapa; no `/payments/*` route; no return page.** `NEXT_PUBLIC_*` env convention. PageHeader/Card/Button/Badge/Input/StatCard conventions; `(dashboard)` auth layout.

**Gaps addressed:** Flyway actually enabled; COMPLETED filter in accounting; payment reference uniqueness; sale-row locking; CHAPA method; exactly-once; tenant/branch checks for Chapa; no auto pending payment for CHAPA sales; Chapa UI + return page; Chapa status hook.

## 2. Architecture implemented

No duplicate payment service/endpoint/ledger. Chapa is a thin adapter + orchestrator on the **existing** `Payment` ledger + `FinanceService` + sale + audit + accounting.

**`com.inventory.backend.chapa`** (new package):
`ChapaProperties`, `ChapaConfiguration`, `ChapaConfigurationValidator`, `ChapaClient`, `ChapaRestClient`, `ChapaPaymentService`, `ChapaPaymentController`, `ChapaWebhookController`, `ChapaCallbackController`, `ChapaTransaction`, `ChapaTransactionRepository`, `ChapaWebhookEvent`, `ChapaWebhookEventRepository`, `ChapaWebhookSignatureVerifier`, `ChapaStatusMapper`, DTOs (`ChapaInitializeRequest/Response`, `ChapaVerifyResponse`, `ChapaWebhookPayload`, `ChapaInitializationResult`, `ChapaVerificationResult`, `ChapaTransactionStatusView`, `ChapaWebhookResult`), exceptions (`ChapaException`, `ChapaConfigurationException`, `ChapaApiException`, `ChapaInitializationException`, `ChapaVerificationUnavailableException`, `ChapaPaymentException`, `ChapaTransactionNotFoundException`, `ChapaAccessDeniedException`, `ChapaWebhookSecurityException`). Wired into `GlobalExceptionHandler`. 

**Official Chapa API** (verified against current docs at developer.chapa.co):
`POST {base}/transaction/initialize`, `Authorization: Bearer`, fields `amount`(string),`currency`,`email`,`first_name`,`last_name`,`phone_number`,`tx_ref`,`callback_url`,`return_url`,`customization`,`meta`; resp `data.checkout_url`. `GET {base}/transaction/verify/{tx_ref}`; resp `status`,`data{currency,amount,mode,status,tx_ref,reference,...}`. Currency ETB. **Cancel** `PUT /transaction/cancel/{tx_ref}` exists at Chapa (not wired). **Refund** `POST /v1/refund/{tx_ref}` + `GET /v1/refund/{ref_id}/verify` documented (see §8). **Webhook** HMAC-SHA256 `chapa-signature`/`x-chapa-signature`. **Test mode** keys `CHASECK_TEST-`, public `CHAPUBK_TEST-`; **no test card/OTP invented**; official testing pages referenced. Sandbox base = production host + test key (Chapa has no separate sandbox host).

**HTTP client**: Spring `RestClient`, `SimpleClientHttpRequestFactory`, connect/read timeouts, Bearer, strict status, JSON, unknown-field tolerant; secret never logged; **init = single attempt**; **verify = bounded retry** for transient only; `Chapa*` exceptions.

**Concurrency/exactly-once**: `@Transactional`; pessimistic `PESSIMISTIC_WRITE` on sale + chapa row; `@Version`; atomic `PENDING/UNKNOWN->COMPLETED` once; DB uniques (`tx_ref`, `payment_id`, `idempotency_key`, `webhook_event_id`, `chapa_webhook_events.event_key`); outstanding recomputed under sale lock; pending-reservation; amount re-validated by `FinanceService`; DB failure → rollback; `noRollbackFor` only to persist safe pending bookkeeping on verification-unavailable.

## 3. Backend files changed / added

Added `backend/src/main/java/com/inventory/backend/chapa/*` (see §2). Added `backend/src/main/resources/db/migration/V7__chapa_sandbox_payments.sql`, `application-chapa-sandbox.properties`, `application-chapa-live.properties`; `application.properties` + `pom.xml` (flyway-core) + Flyway settings; `application-test.properties`. 
Modified `SecurityConfig`, `GlobalExceptionHandler`, `FinanceService`, `SaleOrderService`, `SaleOrderRepository`, `AccountingService`, `AuditLog`. 

## 4. Frontend files changed / added

`frontend/src/lib/api/paymentsApi.ts` (Chapa API + types); `hooks/useChapa.ts`; `components/payments/ChapaPayButton.tsx`; POS `sales/pos/page.tsx` (Chapa method, UNPAID+CHAPA sale, initialize, https checkout redirect, duplicate guard, PAYMENT_CREATE, partial/full); sale detail `sales/[id]/page.tsx`; **`app/(dashboard)/payments/chapa/return/page.tsx`**; payments page `finance/payments` (CHAPA, internal+external ref, status, pending vs completed); `.env.example`; `NEXT_PUBLIC_CHAPA_ENABLED`. No unrelated redesign.

## 5. Database migrations

**`V7__chapa_sandbox_payments.sql`** (Flyway; existing untouched). `chapa_transactions` + `chapa_webhook_events`. PENDING/COMPLETED/FAILED/CANCELLED/EXPIRED/UNKNOWN; amount>0; currency=ETB; FK sale/customer/payment; unique `tx_ref`,`payment_id`,`idempotency_key`,`webhook_event_id`,`event_key`; indexes; non-null; **no secrets**. Flyway **enabled**; `baseline-on-migrate`; `spring.flyway`... `ddl-auto=update` kept (app's schema baseline) but Flyway owns migration. Fresh + existing DB; `flyway.validate` passes. **Test profile** `spring.flyway.enabled=false` + `create-drop`. Fixed `@Lob`→TEXT on `AuditLog` for Flyway+Postgres compatibility.

## 6. Security controls

AuthN JWT; `PAYMENT_CREATE` initialize; `PAYMENT_READ` verify/status; **tenant** (`sale.createdBy.tenantId` vs `TenantContext`, `chapa_transactions.tenant_id`, never from webhook payload); **permitted branch** (assigned warehouse/branch match unless unrestricted or wide-reader; sale-not-found vs forbidden); sale ownership/cancelled/refunded; **server-generated `tx_ref`** (SecureRandom 128-bit, `SF-`, DB-unique; client can't supply/forge); amount tampering rejected (recomputed, scale≤2, >0, ETB, ≤outstanding, re-checked under lock + by `FinanceService`); currency ETB; **never trust browser `status`/`tx_ref`/webhook fields**; replay blocked; duplicate events; **unauthorized verification** denied; **webhook signature** exact documented HMAC-SHA256 + constant-time + raw body + either header + reject missing/invalid; only verification-API result settles; **public exception** only `POST /payments/chapa/webhook` + `GET /payments/chapa/callback`, **not** global, **not** disabling JWT/auth/authz, CSRF unchanged; **no secret leakage** (safe logging, redaction, no keys in responses/UI, no secret storage, sanitized `failure_reason`); **open redirect** (checkout_url https + Chapa, return built from config); **rate limiting** (existing filter + no unbounded retry; global API limits); `CSRF` untouched. 

**Safe config**: `CHAPA_*`; `ChapaProperties`; startup `ChapaConfigurationValidator` (required key/callback/return/webhook when enabled, https base, valid mode, **live blocked in dev/test**, **sandbox requires test key**, bounded retries); safe summary; `CHAPA_ENABLED=false` disables cleanly (manual unaffected); sandbox default; separate `chapa-sandbox`/`chapa-live`(+`prod`) profiles.

## 7. Payment lifecycle

`PENDING -> COMPLETED` or `PENDING -> FAILED/CANCELLED/EXPIRED`; `UNKNOWN` holding; verification-unavailable keeps `PENDING`; `COMPLETED` terminal; illegal transitions rejected. Init→local PENDING→Chapa→store checkout→return. Return page verify (no query trust). Callback + webhook→server re-verify. **Only** verified success → exactly one `Payment` CHAPA COMPLETED IN CUSTOMER, `externalReference=tx_ref`, `reference=PAY-*`, sale+customer, `transactionDate`, actor/system, audit; `amountPaid` from completed ledger; `PARTIAL/PAID`; accounting COMPLETED-only + idempotent; **pending/failed/cancelled/expired never counted**. Sale not marked paid at init. (Full detail in `docs/payments-chapa.md`.)

## 8. Refund & supplier payout boundaries

**Chapa incoming checkout only.** **Chapa gateway refund execution is NOT implemented**, although Chapa's current official API documents `POST /v1/refund/{tx_ref}` (+`GET /v1/refund/{ref_id}/verify`, statuses `initiated/processing/refunded/reversed`, charges non-refundable, amount from Chapa balance, production depends on account permissions) and a Refund webhook type. Existing **authorized/manual refund** preserved: `requestRefund→approveRefund`, refund approval, restock/restocking + accounting reversal unchanged; outgoing refund `direction=OUT`,`party=CUSTOMER`, separate; **never mark paid on request**. **Supplier payouts** unchanged (`/payments/purchases`, OUT SUPPLIER); Chapa not used as payout; no separate transfer integration.

## 9. Automated tests added

**Backend (`backend/src/test/java/com/inventory/backend/chapa/`, all green):**
`ChapaStatusMapperTest`, `ChapaWebhookSignatureVerifierTest` (**known independently-generated HMAC-SHA256 vectors**, either-header, raw/JSON-stringify, reject invalid/missing, constant-time, no-secret), `ChapaConfigurationValidatorTest`, `ChapaRestClientTest` (`MockRestServiceServer`: request construction, Bearer, field names, amount string; missing config; success; 400/500 rejection; network timeout; invalid; unsafe checkout; **no init retry**; verify success; 4xx no-retry; 5xx bounded retry; empty; unknown status), `ChapaPaymentServiceTest` (amount/currency; missing customer via controller path + service; txref uniqueness; sanitize; webhook key; tenant/branch; disabled; unknown; cross-tenant; idempotent already-processed; unavailable; **amount/currency/ref mismatch no-credit**; unknown; pending; failed; **exactly-once CHAPA**; partial; **concurrent settlement no-overcredit**), `ChapaPaymentIntegrationTest` (Testcontainers real DB + ledger + sale + audit; PENDING; checkout; no-credit; overpayment; unknown sale; init rejection/network; **duplicate idempotency**; **exactly-once + repeated return + system**; CHAPA fields; **pending not in totals**; failure; **amount mismatch**; **verification-unavailable + safe retry**; **partial**; **concurrent init no-over**; **duplicate webhook**; **forged webhook vs verify**; **cross-tenant**; manual), `ChapaConcurrencyIntegrationTest` (**real N-thread** concurrent verification exactly-one-payment; concurrent initialization no-over-reservation), `ChapaSecurityIntegrationTest` (401 unauth; 403 no PAYMENT_CREATE/PAYMENT_READ; **webhook public but 401 invalid/missing sig**; **callback public but query-status ignored**; **valid `chapa-signature`**; **valid `x-chapa-signature`**; management not made public; no global auth off), `ChapaAccountingIntegrationTest` (pending no effect; completed exactly once; idempotent sync; failed no effect), `ChapaFlywayMigrationTest` (**fresh full chain; validate; idempotent; existing; constraints; no secret cols**), `ChapaRefundSupplierSeparationTest` (**manual CASH/BANK_TRANSFER/MOBILE_MONEY/CARD/CHEQUE; refund OUT separate; supplier OUT separate**). **Permission enforcement + tenant/branch + concurrency + idempotency + accounting-once** covered.

**Frontend (`frontend/src/__tests__/`, green):** `chapaPayButton` (enabled/disabled; redirect checkout_url; unsafe URL; error; **duplicate clicks**; amount validate; partial; nothing marked complete), `posChapa` (**Chapa shown when enabled / not when disabled**; manual kept), `chapaReturn` (loading; verified; failed; cancelled; pending+retry; **not trust URL status**; malformed ref; 503; 404; no-ref; no loop; links; single verify), `chapaPaymentHistory` (**CHAPA; internal+external refs; status; date; pending vs completed; totals exclude pending**).

## 10. Exact test commands executed

Backend: `cd backend; ./mvnw.cmd test` (EXIT=0); `mvn test` (EXIT=0); `mvn test -Dtest=...` for each Chapa class; `mvn package` (EXIT=0; incl. tests); `mvn package -DskipTests`; `mvn compile`. Flyway verified in `ChapaFlywayMigrationTest`; a real app boot against fresh PostgreSQL applied **7 migrations, validated 7** (`flyway_schema_history`, `chapa_transactions`). Frontend: `cd frontend; npm ci`; `npm test -- --runInBand`; `npx jest --runInBand`; `npm run type-check`; `npm run lint`; `npm run build`. Baseline `mvn test` + `jest` run before changes (green).

## 11. Backend test results

`./mvnw.cmd test` **EXIT=0**; `mvn test` **EXIT=0**; `mvn package` **EXIT=0**. All existing tests remain green; added Chapa tests pass. (A pre-existing benign `Surefire kill self fork JVM after System.exit(0)` and Hikari shutdown warnings appear; not failures. A pre-existing fresh-DB `@Lob` oid warning is fixed.)

## 12. Frontend test results

`npm test -- --runInBand`: **26 suites / 253 tests passed** (baseline 22/22, 227 + new). 

## 13. Build & lint results

`npm ci` OK; `npm run type-check` OK; `npm run lint` **0 errors** (pre-existing warnings only, 142); `npm run build` OK (`/payments/chapa/return`). `mvnw package` OK. `git diff` inspected.

## 14. Sandbox test results

**NOT VERIFIED — external sandbox blocked.** No Chapa TEST key available; no outbound call made in automated tests. Per docs, a developer can verify with own `CHASECK_TEST-` key + webhook secret; official test cards/mobile (e.g. Visa `4200 0000 0000 0000`, CVV `123`, exp `12/34`; `0900123456`, OTP `12345` where documented) from https://developer.chapa.co/test/testing-cards + `/test/testing-mobile`; **nothing invented**. Success/fail/cancel/pending/webhook/duplicate steps in `docs/payments-chapa.md`. 

## 15. Required environment variables

`CHAPA_ENABLED=true`, `CHAPA_MODE=sandbox`, `CHAPA_SECRET_KEY` (**test `CHASECK_TEST-...`; server-side only; never committed**), `CHAPA_BASE_URL=https://api.chapa.co/v1`, `CHAPA_CALLBACK_URL`, `CHAPA_RETURN_URL`, `CHAPA_WEBHOOK_SECRET`. Optional `CHAPA_CONNECT_TIMEOUT_MS`, `CHAPA_READ_TIMEOUT_MS`, `CHAPA_VERIFY_MAX_ATTEMPTS`, `SPRING_PROFILES_ACTIVE`. When enabled, **required ones are startup-validated; fail safe.** `CHAPA_ENABLED=false` => manual only. Frontend optional `NEXT_PUBLIC_CHAPA_ENABLED`. `.env-example`, `.env-example(frontend)`, `render.yaml`, `docs/deployment.md`, `docs/payments-chapa.md`, `application.properties`, `application-test`, `application-chapa-sandbox`, `application-chapa-live`. No secrets in repo.

## 16. Remaining limitations

- **Not sandbox-verified** (no credentials; offline env). **No `gh` CLI / GitHub token** → draft PR not opened. 
- **Chapa gateway refund execution not implemented** (documented Chapa API exists; account permissions; manual refund retained). **Supplier payouts unchanged.** Chapa `PUT /transaction/cancel` not wired (cancellation observed via verification/webhook; `CANCELLED` handled). **Chapa `UNKNOWN`** requires manual review + safe retry; mismatch leaves `PENDING`. **`ddl-auto=update` + Flyway** both active (works; Flyway owns migrations; `validate`-mode prod recommendation). **CSRF was already disabled** in baseline StockFlow; not introduced. **Tenant** uses existing `user.tenantId`/`branch` model (no new sale-level tenant column); branch matching best-effort. Partial payments supported; no Chapa-over-outstanding. `meta`/split-payment not used. 
- The pre-existing `Chapa`-unrelated baseline state remains; unrelated pre-existing lint warnings persist.

## 17. Feature branch

`feature/chapa-sandbox-payments`

## 18. Commit SHA

`a4ee486c95f650e9193d829e989daf630b647dde`

## 19. Draft pull request URL

Not created (no `gh` CLI / token in this environment). Open a draft PR from `feature/chapa-sandbox-payments` → `main`. **Not merged.**
