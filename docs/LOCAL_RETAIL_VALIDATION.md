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

## Market-price data is a separate evidence stream

The local retailer demand runner does not validate market-price forecasts. For price evaluation use [`validate_market_prices.py`](../ai-service/scripts/validate_market_prices.py) with authorized, provenance-preserving observations split by commodity, market identity, state, unit, currency, and price definition. The runner compares the production price-trend method with last-observation and trailing median baselines at 7/14/30 days and records missing target origins. See [`REAL_WORLD_VALIDATION_PLAN.md`](REAL_WORLD_VALIDATION_PLAN.md) for required source fields and live-provider gates. No local market or retailer accuracy claim is supported by the checked-in header-only template.
