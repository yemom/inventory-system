# Load-testing guide

This guide describes how to plan a safe, repeatable load test for StockFlow.
It is a procedure, not a claim that load-test scripts or a scheduled load-test
workflow are currently included in the repository.

## Safety and scope

- Run load tests only against an isolated test or explicitly approved staging
  environment. Never target production without written operational approval.
- Do not use real customer, employee, payment, or financial data.
- Use dedicated test accounts and credentials supplied through an approved
  local secret store or environment variables. Do not commit credentials or
  tokens to test scripts.
- Begin with read-only requests. Mutating tests require isolated fixtures,
  unique data per virtual user, and a verified cleanup/reset strategy.
- Set a rate and concurrency limit with the service owner before running.
  Login and authenticated API rate limits can shape results or trigger `429`
  responses.
- Stop the test if error rates, database saturation, or resource consumption
  exceed the agreed safety limits.

## Repository status

There are no tracked `tests/load/` scripts and no load-test workflow under
`.github/workflows/` at the time of writing. The `k6` command examples below
therefore use a placeholder path; they will work only after a project-specific
script has been added and reviewed.

## Test plan

1. **Record the baseline.** Note the commit, environment, database size,
   service limits, configuration, and the test account/roles used.
2. **Smoke test.** Send a small number of requests to confirm the target,
   credentials, and test data are valid.
3. **Baseline.** Measure expected traffic at a low, steady request rate.
4. **Ramp.** Increase virtual users gradually while observing latency, error
   rates, `429` responses, database connections, and CPU/memory.
5. **Soak or contention test.** Run only when the workload, duration, fixtures,
   and cleanup behavior are explicitly defined.
6. **Report.** Include the exact commit, environment, data volume, test
   parameters, results, and any cleanup performed.

Do not copy generic latency thresholds into a release gate. Define targets from
the expected workload and the capacity of the target environment.

## Metrics

| Metric | Why it matters |
|---|---|
| Requests per second | Effective throughput at the tested load |
| p50, p95, and p99 latency | Typical and tail response times |
| HTTP status distribution | Separates application errors from rate limiting |
| Error rate | Indicates failed requests and reliability under load |
| CPU and memory | Identifies application or container saturation |
| Database connections and query latency | Reveals pool pressure and slow persistence operations |
| Redis health and latency | Shows cache or rate-limit dependency behavior |

## Running a reviewed k6 script

Install k6 using the instructions for your operating system. Once a reviewed
script exists, run it from the repository root with its target and test
credentials supplied through environment variables:

```powershell
k6 run .\tests\load\<reviewed-script>.js
```

Keep the target URL and any token/password configuration outside the script.
Avoid putting secrets directly on a command line where shell history or process
inspection could expose them.

## Adding a load-test script

Before adding a script:

- Confirm the route and request contract against the current backend
  controller/DTO and its permission rules.
- Use a read-only route for an initial capacity test; authenticated routes need
  a valid test identity and appropriate permissions.
- For write workloads, use unique idempotency keys and pre-created test data.
  Never assume a sample product, customer, or warehouse ID exists.
- Ensure that every run is isolated and repeatable, and document the expected
  rate-limit behavior.
- Validate the script at a low rate before increasing concurrency.

## Automation

The current CI workflow runs backend and frontend tests, Docker builds, and
browser E2E tests; it does not run load tests. Add a scheduled or release-gated
load workflow only after defining the target environment, resource budget,
credentials, data reset policy, and failure thresholds.
