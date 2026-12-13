# Final validation report

**Date:** 2026-12-13  
**Scope:** Release preparation; no major feature work.

## AI Insights first load

A clean JavaFX owner session was started against the local Spring Boot service, isolated MySQL database, and FastAPI service. The initial AI Insights load succeeded and rendered inventory risk, demand forecast, and procurement recommendations. The test shop had one recorded sale, so the forecast correctly reported low confidence and insufficient history.

The original failure was intermittent and did not recur during this fresh-session run. Code inspection found that `AiInsightsView` treated status, inventory, and product-list requests as one all-or-nothing operation. A failure in any one request replaced every AI section with an unavailable message, including sections whose requests had succeeded. The view now handles these requests independently, so a failing section no longer hides successful results. JavaFX `AiInsightsViewTest` passes.

## Forecast proxy backtest

The service's linear time-trend forecast was compared with a trailing 7-day mean using the [UCI Online Retail dataset](https://archive.ics.uci.edu/dataset/352/online%2Bretail), a public UK online retailer transaction history. The evaluation used positive quantities, the top 10 SKUs selected from data available at each of three chronological cutoffs (2011-06-01, 2011-08-02, 2011-10-03), calendar-filled training history ending at each cutoff, and 7-, 14-, and 30-day holdouts. Each forecast used only its training prefix. There were 30 SKU series per cutoff and 90 SKU-origin-horizon evaluations per model (180 paired model/baseline metric rows). Metrics below are averages across SKU series; WAPE is computed per series before averaging.

| Horizon | Model | MAE | RMSE | Mean WAPE | Median WAPE |
| ---: | --- | ---: | ---: | ---: | ---: |
| 7 days | Linear trend | 123.704 | 192.746 | 1.411 | 1.000 |
| 7 days | Trailing 7-day mean | 129.955 | 206.774 | 1.274 | 0.934 |
| 14 days | Linear trend | 115.099 | 198.711 | 1.210 | 1.000 |
| 14 days | Trailing 7-day mean | 124.132 | 217.910 | 1.421 | 0.955 |
| 30 days | Linear trend | 109.170 | 211.903 | 1.262 | 1.005 |
| 30 days | Trailing 7-day mean | 115.531 | 227.134 | 1.408 | 0.952 |

The trend model has lower average MAE and RMSE at all horizons; mean WAPE is worse at 7 days and better at 14 and 30 days. Median WAPE is worse at all three horizons, indicating the average gains are not consistent across products. Errors are large and the sample is small. This dataset covers a UK online gift retailer, not a representative neighborhood grocery shop, and it does not validate festival demand or local seasonality. Treat these results as a leakage-aware proxy check, not production accuracy evidence. Representative local retail histories are still required before making an accuracy claim.

## Market and supplier failure handling

- Supplier quote service and AI procurement unit tests pass. A regression test now verifies expired quotes are marked stale. Procurement integration filters expired, inactive, or unavailable supplier quotes before constructing AI context; AI tests cover quote selection and availability caps.
- Market-price locality fallback and stale-price exclusion are covered in `AiIntegrationServiceTest`. Manual market-price persistence and shop scoping are covered by the MySQL market/festival integration test.
- The AGMARKNET sync path returns an explicit temporary-unavailable error on provider request failures and retains manual-entry/CSV paths. A live provider outage was not induced during this run because no external API credential was configured. Provider behavior is verified from code, not from a live outage test.

## Cross-client and release checks

- JavaFX live workflow: signed in with an isolated verification owner, loaded persisted inventory, and viewed AI inventory, forecast, and procurement sections against the live backend and AI service.
- Backend focused tests: supplier quote and AI integration test classes pass. AI service forecast and procurement tests: **17 passed**. JavaFX AI Insights tests: passed. The earlier complete backend run passed **145 tests**; the complete suite was not rerun for this report.
- React production build: `npm run build` passed. Vite reports a large JavaScript chunk (835.90 kB) and PDF worker (1,271.92 kB); code splitting is a release optimization item.
- Fresh isolated MySQL migration verification for Flyway V1–V20 passed in the prior verification run. A new deployment was not performed in this validation pass.
- A complete React owner workflow, full owner journey across both clients, production deployment, and live external-provider outage test remain outstanding. No representative local grocery sales history was available.

## Release assessment

Builds and targeted cross-service checks are healthy. The AI Insights all-or-nothing rendering defect is addressed. Forecast accuracy, live provider failure behavior, a complete React and JavaFX owner journey, and production deployment remain release gates; the available evidence does not support calling the system production-verified.
