# Engineering Report - Official Chapa Sandbox Payments (StockFlow)

**Branch:** `feature/chapa-sandbox-payments` (base `main`; NOT merged)
**Draft PR:** not created (no `gh` CLI or GitHub token in this environment). Push the branch and open a draft PR to `main`. Do not merge.

## Release status

| Item | Status |
|---|---|
| Implementation complete | PASS |
| Automated backend tests (`mvnw clean verify`, 614 tests) | PASS |
| Automated frontend tests (27 suites / 259 tests), type-check, lint, build, `npm ci` | PASS |
| Docker Compose stack (`backend`, `frontend`, `db`, `redis`) all healthy | PASS |
| Fresh PostgreSQL migration (Flyway V1-V8) + validation | PASS |
| Real Chapa sandbox payment | NOT VERIFIED (no credentials; blocked) |
| Production readiness | NOT READY - real sandbox verification incomplete |

---

## 1. Executive summary

A comprehensive remediation audit of the Chapa integration was performed. Several confirmed defects were found and fixed: an idempotency authorization bypass, a retry/idempotency lifecycle that blocked recovery from failed/expired attempts, database locks held across slow external Chapa HTTP calls, insufficient checkout-URL validation, a missing live-key rejection rule, a self-invocation `@Transactional` bug in ambiguous reconciliation, and Docker startup failure from missing Chapa environment variables. All fixes are covered by new regression tests. The full backend suite (614 tests) and frontend suite (259 tests) pass, and the complete Docker Compose stack starts healthy.

## 2. Baseline report (actual findings before remediation)

Baseline commands executed: `mvn test` (backend) and `npx jest --runInBand` (frontend) - both green (backend EXIT=0, frontend 22 suites/227 tests). A fresh `docker compose up -d --build` showed `stockflow_backend` unhealthy with:

```
Caused by: com.inventory.backend.chapa.ChapaConfigurationException: Chapa configuration invalid; refusing to start:
  * CHAPA_SECRET_KEY is required when CHAPA_ENABLED=true
  * CHAPA_CALLBACK_URL is required when CHAPA_ENABLED=true
  * CHAPA_RETURN_URL is required when CHAPA_ENABLED=true
  * CHAPA_WEBHOOK_SECRET is required when CHAPA_ENABLED=true
```

### Confirmed defects and root causes

1. **Idempotency authorization bypass (CRITICAL).** `ChapaPaymentService.initialize()` looked up an existing transaction by `idempotencyKey` and returned its `checkoutUrl` before verifying sale ownership, tenant and branch. Root cause: the duplicate-key fast path ran before `requireSaleAccessible(...)`. A caller in another branch/tenant, or reusing a key against a different sale/amount/currency, could receive another tenant's checkout URL.

2. **Retry/idempotency lifecycle blocked recovery.** Frontend used a deterministic key `sale-{id}-{amount}` and the backend idempotency lookup returned any matching row. A failed or expired transaction permanently blocked a new, deliberate payment attempt. Root cause: idempotency keys were treated as permanent identity rather than per-attempt; no distinction between explicit rejection and ambiguous timeout.

3. **Database locks held across external HTTP.** `initialize()` held a `PESSIMISTIC_WRITE` lock on the sale row (and verification held locks) while calling Chapa. Root cause: monolithic `@Transactional` method wrapping the outbound HTTP call, risking lock contention/connection exhaustion under slow provider responses.

4. **Insufficient checkout URL validation.** `isSafeCheckoutUrl` used `startsWith("https://")` plus a space check. Root cause: no URI parsing, no exact trusted-host matching, no user-info/port/scheme checks - open-redirect risk from an untrusted provider response.

5. **Live/sandbox credential confusion.** Sandbox rejected live keys, but live mode did not reject test keys. Root cause: asymmetric validation in `ChapaConfigurationValidator`.

6. **Self-invocation `@Transactional` bug.** `reconcileAmbiguousInitialization()` called the `@Transactional verifyAndSettleForSystem()` via `this.`, bypassing Spring's proxy, producing `TransactionRequiredException: Query requires transaction be in progress`. Root cause: Spring AOP self-invocation.

7. **Docker stack unhealthy.** Chapa enabled by default with no env passthrough. Root cause: no `CHAPA_*` values in `.env` or `docker-compose.yml`.

8. **Concurrent idempotency race.** Three transactions were created for one key because a `PENDING` row without a checkout URL was treated as "not a duplicate" and a new row was inserted. Root cause: duplicate-in-progress state not recognized; tests lack the Flyway unique index (Flyway off in test profile).

---

## 3. Files changed

### Backend (main)
- `chapa/ChapaPaymentService.java`: phased transactions (short DB tx -> Chapa HTTP -> short DB tx), idempotency-after-authorization with sale/amount/currency match, duplicate-in-progress handling, explicit rejection vs ambiguous timeout outcomes, reservation expiry, `reconcileAmbiguousInitialization()` (@Transactional), `reclaimExpiredReservations()`.
- `chapa/ChapaCheckoutUrlValidator.java` (new): strict URI parsing, https-only, exact trusted hosts (`checkout.chapa.co`, `chapa.co`, `www.chapa.co`), no user-info, port 443 only, no substring matching.
- `chapa/ChapaRestClient.java`: uses strict checkout validator; 5xx treated as ambiguous `ChapaInitializationException`; 4xx explicit rejection.
- `chapa/ChapaInitializationException.java`: `ambiguous` flag + `isAmbiguous()`.
- `chapa/ChapaProperties.java`: `checkoutTrustedHosts` config.
- `chapa/ChapaConfigurationValidator.java`: live mode rejects test keys.
- `chapa/ChapaTransaction.java`: `initAmountSnapshot`, `initializationAmbiguous`, `reservationExpiresAt`, `providerInitCheckedAt`.
- `chapa/ChapaTransactionRepository.java`: scoped idempotency lookups, `sumPendingForSale` ignores expired reservations.
- `exception/GlobalExceptionHandler.java`, `security/SecurityConfig.java`, `service/FinanceService.java`, `service/SaleOrderService.java`, `service/AccountingService.java`, `model/AuditLog.java`, `repository/SaleOrderRepository.java`.

### Database
- `db/migration/V8__chapa_retry_idempotency.sql` (new; applied on top of unchanged V7): adds retry/ambiguity/reservation columns, replaces the global-unique idempotency index with a scoped partial unique index `(tenant_id, idempotency_key) WHERE status='PENDING'`, adds reservation-expiry index.

### Frontend
- `lib/payments/chapaCheckoutUrl.ts` (new) + `.test.ts`: strict URL validation mirrored client-side.
- `components/payments/ChapaPayButton.tsx`: per-attempt idempotency keys (`newAttemptKey()`), strict checkout URL check, duplicate-click protection.
- `app/(dashboard)/sales/pos/page.tsx`: strict checkout URL check.
- `app/(dashboard)/payments/chapa/return/page.tsx`: accurate CANCELLED/EXPIRED states.
- `lib/api/paymentsApi.ts`, `hooks/useChapa.ts`.

### Config / docs
- `.env`, `docker-compose.yml`: Chapa sandbox env passthrough (dev-only placeholder values, never real keys).
- `.env-example`, `frontend/.env.example`, `render.yaml`, `docs/deployment.md`, `docs/payments-chapa.md`, `docs/ENGINEERING-REPORT-chapa.md`, `README.md`.

---

## 4. Security improvements

- Idempotency key is never authorization: re-auth + tenant/branch/sale + amount/currency/saleId match before returning any checkout URL; no cross-tenant disclosure.
- Strict checkout URL validation (parsed URI, https, exact Chapa hosts, no user-info/ports/substrings) on both backend and frontend.
- No DB locks across Chapa HTTP calls; settlement remains atomic with row locks + uniqueness.
- Ambiguous provider timeouts keep the reservation (no premature release), no auto-retry, reconcilable via Chapa verification API.
- Live mode rejects test keys; fail-fast startup validation.
- JWT/authorization unchanged; only webhook + callback are public, with HMAC-SHA256 signature verification and server-side re-verification.

## 5. Database changes

- Flyway V1-V8; fresh migration + validation PASS. V7 (original Chapa tables) unchanged; V8 adds retry lifecycle columns and scoped idempotency index. No secrets stored. `ddl-auto=update` retained for dev compatibility; production should use `ddl-auto=validate` with Flyway as schema owner.

## 6. Tests actually executed and exact results

| Command | Result |
|---|---|
| `mvn test` (baseline) | EXIT=0 |
| `npx jest --runInBand` (baseline) | 22 suites / 227 tests PASS |
| `mvn test -Dtest=ChapaIdempotencyAuthorizationIntegrationTest` | EXIT=0, 8 tests PASS |
| `mvn test -Dtest=ChapaRetryLifecycleIntegrationTest` | EXIT=0, 7 tests PASS |
| `mvn test -Dtest=ChapaCheckoutUrlValidatorTest` | EXIT=0, 10 tests PASS |
| `mvn test -Dtest=ChapaFlywayMigrationTest` | EXIT=0, 3 tests PASS |
| `mvn test -Dtest=Chapa*` | 143 tests; subset-only schema-conflict artifact (class-level create-drop with shared Testcontainers DB), resolved for full-suite via `@DirtiesContext` |
| `mvn clean test` (FULL backend) | EXIT=0, 614 tests, 0 failures/errors, BUILD SUCCESS |
| `mvnw.cmd clean verify` (FULL backend, required) | EXIT=0, 614 tests, 0 failures/errors, BUILD SUCCESS |
| `npx jest --runInBand` (FULL frontend) | EXIT=0, 27 suites / 259 tests PASS |
| `npx tsc --noEmit` | EXIT=0 |
| `npx eslint .` | 0 errors (142 pre-existing warnings) |
| `npm run build` | EXIT=0, compiled successfully |
| `npm ci` | EXIT=0 |
| `docker compose up -d --build` (backend) | backend healthy, Chapa sandbox config logged |
| `docker exec stockflow_backend wget -q -O - .../actuator/health` | `{"status":"UP","groups":["liveness","readiness"]}` |
| `docker compose up -d frontend` | frontend healthy |

## 7. Remaining limitations

- Real Chapa sandbox verification NOT performed (no credentials). No claim of a real provider transaction.
- Draft PR not created (no `gh` CLI/token).
- `ddl-auto=update` coexists with Flyway; production should use `validate`.
- Chapa gateway refund execution not implemented (manual authorized refund retained); supplier payouts unchanged.

## 8. Sandbox verification status

NOT VERIFIED. No real Chapa TEST key was available. Automated tests use a mocked `ChapaClient`; no test calls real Chapa. The step-by-step real sandbox smoke-test procedure is in `docs/payments-chapa.md`.

## 9. Production readiness assessment

NOT READY for production until a real Chapa sandbox smoke test succeeds (initialization, success, failed, cancelled, pending, return URL, callback, signed webhook, duplicate webhook, server-side verification, exactly-once ledger, accounting). All automated checks and the local Docker stack pass.

## 10. Branch / commit

Branch: `feature/chapa-sandbox-payments`. Commit will be `fix: harden Chapa payment idempotency and transaction security` (see final git log for SHA). Main untouched.

