# StockFlow — API Conventions

**Date:** 2026-12-16  
**Base path:** `/api/v1`  
**Source of truth:** backend controllers, DTOs, and `GlobalExceptionHandler` (this document describes them; it is not an OpenAPI contract).

---

## 1. Response Envelope

Successful and failed business responses use `ApiResponse<T>`:

```json
{
  "success": true,
  "message": "Sales order created",
  "data": { },
  "code": "OPTIONAL_MACHINE_CODE",
  "requestId": "optional-correlation-id",
  "transactionReference": "optional-provider-reference"
}
```

- `success` — boolean outcome.
- `message` — human-readable, safe to show to users.
- `data` — payload (omitted when null: `@JsonInclude(NON_NULL)`).
- `code` — machine-readable error code (`VALIDATION_ERROR`, `CHAPA_PROVIDER_CONFIGURATION`, …).
- `requestId` — matches the `X-Request-ID` response header and server logs (set by `RequestIdFilter`).
- `transactionReference` — provider reference when a payment needs reconciliation.

Some read-only/administrative endpoints return raw collections (e.g. `OrganizationController.branches()` returns `List<Branch>`, exports return files). The frontend API modules normalize `res.data?.data ?? res.data`.

## 2. Pagination

Paginated endpoints accept `page` (0-based), `size`, and sometimes `sort` via Spring Data `Pageable`, and return a Spring `Page<T>` inside the envelope:

```json
{ "content": [], "totalElements": 0, "totalPages": 0, "number": 0, "size": 20 }
```

Maximum page size is capped (`spring.data.web.pageable.max-page-size=100`). An invalid `sort` field returns **400** `INVALID_QUERY_PARAMETER`, not 500.

## 3. HTTP Status Conventions

| Status | Use |
|---|---|
| 200 | Successful read/update/action |
| 201 | Resource created (purchase order, journal entry, credit note, bank account) |
| 400 | Invalid input, invalid enum, invalid date format, business rule violation (`IllegalArgumentException`, `BusinessRuleViolationException`, `MethodArgumentNotValidException` → `VALIDATION_ERROR`) |
| 401 | Missing/invalid/expired JWT, disabled or suspended account, bad credentials |
| 403 | Authenticated but lacking permission (`@PreAuthorize`) |
| 404 | Unknown resource, or a resource the caller may not discover (IDOR-safe) |
| 405 | Wrong HTTP method for an existing path |
| 409 | State conflict (`OptimisticLockingFailureException` → `CONCURRENT_MODIFICATION`, duplicate business key) |
| 422 | Semantically invalid but well-formed request (e.g. Chapa rejected checkout details) |
| 503 | Dependency unavailable (Chapa verification, payment service not configured) |

## 4. Authentication & Headers

- `Authorization: Bearer <JWT>` on all protected endpoints.
- `X-Branch-Id` (optional) selects a branch; validated server-side against the caller's tenant and grant.
- `X-Request-ID` round-trips a caller correlation id; otherwise generated.
- Public endpoints: `/api/v1/auth/login`, `/api/v1/auth/register`, `/api/v1/payments/chapa/webhook`, `/api/v1/payments/chapa/callback`, customer chatbot endpoints (token-authenticated), `/api/v1/dashboard/health`, `/error`.

## 5. Error Message Rules

- Never leak stack traces, SQL, secrets, tokens, or internal hosts. `GlobalExceptionHandler` maps unexpected exceptions to a generic message plus request id.
- Provider errors are categorized (configuration vs rejection vs unavailable) so a cashier sees an actionable, non-technical message and an administrator can correlate via `requestId`.

## 6. Validation

- Request DTOs use Jakarta Bean Validation (`@NotNull`, `@NotBlank`, `@Positive`, `@DecimalMin`, `@Size`, nested `@Valid`).
- All DTO-typed `@RequestBody` parameters are `@Valid`.
- One dynamic-key endpoint remains (`POST /purchases/{id}/receive-partial`, body `{lineId: quantity}`), with explicit key/quantity validation in the controller.

## 7. Naming & Money

- JSON fields are camelCase; database columns are snake_case.
- Money is `BigDecimal` (never floating point); currency is `ETB` unless stated.
- Dates are ISO (`yyyy-MM-dd`); timestamps are ISO local date-time.
