# Local retailer validation

No anonymized Indian grocery shop history is included in this repository. FreshRetailNet is external multi-store grocery evidence and must not be described as local-shop validation. Run the local backtest when participating shops provide authorized, anonymized daily data.

## Input file

Start from [`local-retailer-daily-data-template.csv`](local-retailer-daily-data-template.csv). Supply one row for every calendar day for each shop-product series:

| Column | Meaning |
| --- | --- |
| `shop_id` | Stable pseudonymous shop identifier; no shop or owner name |
| `product_id` | Stable pseudonymous product identifier; no customer or supplier data |
| `date` | Local business date in `YYYY-MM-DD` |
| `quantity` | Units sold that day; returns should be corrected or excluded consistently |
| `available` | `true` only if in stock all day; `false` marks sales as stockout-censored |

Do not fill unknown availability with `true`. The runner excludes unavailable dates from training, model selection and final scores. Each series must be contiguous daily history, with at least 14 training days before each holdout; longer histories are needed for advanced-model selection and medium/high confidence.

## Run the held-out comparison

```powershell
cd ai-service
uv run --with pandas --with-requirements requirements.txt python -m scripts.validate_local_retail C:\path\to\anonymized-sales.csv --output C:\path\to\product-scores.csv --horizons 7 14 30
```

For each shop-product series and horizon, the script withholds the final horizon days. Only earlier rows are passed to CAPI's forecast selector; the selector's rolling historical folds occur inside that training prefix. It compares the selected adaptive forecast with the production trailing-7-day-mean rule and scores only available test days. The CSV output contains per-shop-product MAE, WAPE, signed bias, selected model, confidence, censored-day counts and test date boundaries. Aggregate averages are descriptive; inspect each product row and the test coverage before drawing conclusions. WAPE and bias are undefined when a product has zero sales across its scored test days.

## Procurement decision evaluation

Forecast accuracy alone does not establish good purchasing decisions. For a paired CAPI review, preserve an anonymized decision snapshot per shop-product-date containing current saleable stock, outstanding purchase quantity and expected arrival, supplier quote price/availability/validity/lead time, product expiry exposure, budget, upcoming festival context, recommendation quantity/supplier/confidence/reason, and the eventual purchase and sales outcome. Use this only under the participating shop's authorization and retain no personal/customer identifiers. Compare the recommendation with the shop's eventual stockouts, excess/expiry and purchase cost, and review low-confidence cases separately. Do not infer supplier reliability without enough completed order outcomes.

The code tests cover quote selection/capacity, lead-time choice, budget limits, festival uplift, expiry cost, and forecast metadata. These are software behavior checks, not field evidence that purchase quantities are commercially optimal.

## Repeatable festival recommendation check

For a repeatable, offline holdout calculation, prepare an `events.csv` with one row per event occurrence and product, including control products:

```text
shop_id,event_key,occurrence_id,product_id,start_date,end_date,is_control
shop-a,deepavali,2024,product-rice,2024-11-01,2024-11-01,false
shop-a,deepavali,2024,control-water,2024-11-01,2024-11-01,true
```

Use stable pseudonymous IDs, mark products not linked to the event as controls, and preserve the owner-confirmed event dates and data authorization in the study log. Run the evaluator against the daily-sales CSV above:

```powershell
cd ai-service
py -3.12 -m scripts.validate_festival_demand C:\path\to\anonymized-sales.csv C:\path\to\events.csv --output C:\path\to\festival-scores.csv
```

The script uses available same-weekday sales from the prior four weeks as the baseline, excludes stockout-censored dates, and only scores an occurrence after two earlier usable occurrences. `INSUFFICIENT_HISTORY` means there is no support for a stable relationship. `REVIEW_MISLEADING_CORRELATION` flags a linked product's increase when a control product also rises by the default 20% threshold in the same event window. These are screening signals, not causal estimates; inspect each occurrence, seasonality, stock availability and procurement outcome before changing buying behavior. The automated test data is synthetic and is labelled as such; it must never be reported as shop evidence.

For an authorized participating shop, use the same authenticated shop account that owns the sales history and products. Preserve event identity consistently across at least two completed prior occurrences: event name, state, city, local start/end dates, and product IDs. Use a separate event record for each occurrence and configure the upcoming event with the same identity and affected products. Record the event's source/revision, whether its date is tentative, and the owner's confirmation in the study log; do not convert tentative dates to confirmed dates in the study data.

Read each occurrence from `GET /api/v1/festival-events`, then request `GET /api/v1/festival-events/{eventId}/analysis` for the upcoming event. Save the JSON response with a pseudonymous study ID, extraction timestamp, event source, and the sales coverage period. The endpoint is shop-authenticated and compares each linked product's observed historical event-period quantity with its preceding 28-day daily baseline. It returns per-product direction, percent change, matched occurrence count, confidence, and insufficiency status. A product without two usable prior occurrences and non-zero baseline sales must remain `INSUFFICIENT_HISTORY`; do not impute an uplift.

Before treating an increase as repeatable, inspect the same shop-product daily rows from the CSV template around every occurrence. Report each occurrence separately and inspect weekday, season, stockout/availability, pre-event stocking, and post-event effects. Include a misleading-correlation control product or period expected to remain unchanged; if its sales rise similarly, do not attribute the movement to the festival. The production endpoint currently does not adjust its 28-day baseline for weekday/seasonality or censored availability, so this manual holdout review is required. Keep the forecast or event result blinded from purchase staff until their actual procurement decision is recorded when feasible.

For a held-out evaluation, reserve the latest complete occurrence before analyzing, calculate expected demand using earlier occurrences only, and compare it with that held-out event's available-day sales and the same weekday/season-matched non-event baseline. Preserve stockout days separately and report event-level errors, number of occurrences, available-day coverage, and per-product outcomes. Use no pooled score to hide a weak shop or product. This workflow is repeatable with authorized shop records, but no anonymized shop dataset is currently included, so no field result is claimed.
