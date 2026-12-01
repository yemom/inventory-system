# StockFlow AI Forecasting & Business Intelligence Report

**Date:** 2026-12-01  
**Primary Modules:**
- Backend AI Engine: `TimeSeries.java`, `ForecastingService.java`, `InventoryOptimizationService.java`, `AnomalyDetectionService.java`, `FinancialInsightService.java`, `BusinessAssistantService.java`, `AiModelRegistry.java`, `AiController.java`
- Frontend: `/reports/ai`, `/reports/ai/models`, `/reports/ai/queries`, `/assistant`

---

## 1. Engine Architecture & Data Integrity

StockFlow implements a deterministic, inspectable Java forecasting and analytics engine operating directly over tenant-scoped transactional PostgreSQL data:

- **Time Series Backtesting (`TimeSeries.java`):** Evaluates candidate models (Naive, Moving Average, Holt's Linear Exponential Smoothing) with rolling-origin validation and persists winning model metrics (`MAE`, `RMSE`, `MAPE`, `sampleSize`, `algorithm`, hyperparameters, training window) as immutable versioned rows in `ai_model_versions` via `AiModelRegistry`.
- **Insufficient-Data Honesty:** When historical sales observations fall below configured thresholds (`app.ai.minimum-demand-observations`, default `28`, or zero sales history), `ForecastingService` returns `available=false` with explicit explanations referencing the product's manual reorder level rather than fabricating synthetic numbers.
- **Tenant & Permission Isolation:** Queries scope strictly by tenant context (`TenantScopedEntity` / Hibernate filter) and sensitive financial KPIs are redacted when callers lack financial permissions (`AiServiceIntegrationTest`).

---

## 2. Forecasting Defect Fixed

- **Root Cause:** `ForecastingService.forecastRevenue(start, end, horizon)` and `ForecastingService.forecastProductDemand(productId, horizon)` validated `horizon`, ran `TimeSeries.fit(...)`, and returned `fit.forecast()` directly — which was fixed at `Math.min(14, series.length / 4)` points, ignoring custom horizons such as `7` or `30` days.
- **Fix Applied (`ForecastingService.java`):**
  - Generated forecasts explicitly using `TimeSeries.forecastWith(fit.algorithm(), series, effectiveHorizon)` for both daily revenue forecasts and product unit demand forecasts so UI horizon selections (`7`, `14`, `30`, etc.) produce the exact requested forecast length while preserving prediction intervals and backtest provenance.
- **Test Added (`AiServiceIntegrationTest.forecastsHonorRequestedHorizon`):** Verified 7-day and 30-day revenue and product demand horizons return exactly `7` and `30` forecast points respectively.

---

## 3. Verification Status

| Check | Status | Details |
| --- | --- | --- |
| `TimeSeriesTest` | **LOCALLY VERIFIED** | All 44 unit tests passed across anomaly detection, baselines, demand characteristics, descriptives, model selection/backtesting, Holt smoothing, and prediction intervals |
| `AiServiceIntegrationTest` | **LOCALLY VERIFIED** | All 33 integration tests passed (forecast accuracy, model versioning history, horizon adherence `7`/`30`, reorder recommendations, anomaly thresholds, RBAC permission boundaries) |
| Chrome Playwright E2E (`/reports/ai`) | **LOCALLY VERIFIED** | Verified real `/api/v1/ai/dashboard` load and rendering of `Forecast & AI Alerts` in Chromium after live product creation and POS sale |
| Production Render AI Endpoints | **NOT VERIFIED / BLOCKED** | Blocked because Render backend timed out |
