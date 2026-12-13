"""Leakage-safe backtest on anonymized shop-product daily CSV history.

CSV columns: shop_id, product_id, date, quantity, available.
Each shop/product must contain one row per calendar day. ``available`` is true
when the product was available for sale all day; false censors observed sales.
"""

from __future__ import annotations

import argparse
from pathlib import Path

import numpy as np
import pandas as pd

from app.schemas.ai import DemandForecastRequest, DemandObservation, ProductContext
from app.services.ai_service import _forecast_candidate, demand_forecast


REQUIRED_COLUMNS = {"shop_id", "product_id", "date", "quantity", "available"}


def score(actual: np.ndarray, predicted: np.ndarray) -> tuple[float, float, float]:
    error = predicted - actual
    denominator = float(np.abs(actual).sum())
    wape = float(np.abs(error).sum() / denominator) if denominator > 1e-9 else float("nan")
    bias = float(error.sum() / denominator) if denominator > 1e-9 else float("nan")
    return float(np.abs(error).mean()), wape, bias


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("csv", type=Path, help="Anonymized daily shop-product history CSV")
    parser.add_argument("--output", type=Path, default=Path("local-retailer-product-scores.csv"))
    parser.add_argument("--horizons", type=int, nargs="+", default=[7, 14, 30])
    args = parser.parse_args()

    frame = pd.read_csv(args.csv)
    missing = REQUIRED_COLUMNS - set(frame.columns)
    if missing:
        raise SystemExit(f"Missing required CSV columns: {', '.join(sorted(missing))}")
    frame = frame.copy()
    frame["date"] = pd.to_datetime(frame["date"], errors="coerce").dt.date
    frame["quantity"] = pd.to_numeric(frame["quantity"], errors="coerce")
    availability = frame["available"].astype(str).str.strip().str.lower().map(
        {"true": True, "1": True, "yes": True, "false": False, "0": False, "no": False}
    )
    if frame["date"].isna().any() or frame["quantity"].isna().any() or availability.isna().any():
        raise SystemExit("Invalid date, quantity, or available value. Use true/false (or 1/0) for available.")
    if (frame["quantity"] < 0).any():
        raise SystemExit("Negative sales quantities are not supported; correct returns before backtesting.")
    frame["available"] = availability
    keys = ["shop_id", "product_id", "date"]
    if frame.duplicated(keys).any():
        raise SystemExit("Duplicate shop_id/product_id/date rows found. Aggregate them before backtesting.")

    rows: list[dict] = []
    skipped: dict[str, int] = {}
    for (shop_id, product_id), group in frame.groupby(["shop_id", "product_id"], sort=False):
        group = group.sort_values("date").reset_index(drop=True)
        if len(group) > 1 and (pd.Series(group["date"]).diff().dropna().dt.days != 1).any():
            skipped["non-daily series"] = skipped.get("non-daily series", 0) + 1
            continue
        for horizon in args.horizons:
            if horizon < 1 or len(group) <= horizon + 13:
                skipped["insufficient pre-test history"] = skipped.get("insufficient pre-test history", 0) + 1
                continue
            split = len(group) - horizon
            history = group.iloc[:split]
            target = group.iloc[split:]
            visible = target["available"].to_numpy(dtype=bool)
            if int(visible.sum()) < 3:
                skipped["fewer than 3 available test days"] = skipped.get("fewer than 3 available test days", 0) + 1
                continue

            history_stockouts = ~history["available"].to_numpy(dtype=bool)
            history_values = history["quantity"].to_numpy(dtype=float)
            history_dates = history["date"].to_list()
            observations = [
                DemandObservation(date=day, quantity=float(quantity), stockout_constrained=bool(stockout))
                for day, quantity, stockout in zip(history_dates, history_values, history_stockouts, strict=True)
            ]
            # demand_forecast sees training rows only. Its rolling validation folds are
            # therefore strictly earlier than this external final test window.
            forecast = demand_forecast(DemandForecastRequest(
                product=ProductContext(product_id=1, product_name="anonymized", unit="unit",
                                       current_stock=0, low_stock_threshold=0),
                horizon_days=horizon,
                observations=observations,
            ))
            baseline = _forecast_candidate("trailing_7_day_mean", history_values,
                                           history_stockouts, horizon)
            actual = target["quantity"].to_numpy(dtype=float)[visible]
            adaptive = np.asarray(forecast["predicted_daily_quantities"], dtype=float)[visible]
            baseline = baseline[visible]
            for model, predicted in (("adaptive", adaptive), ("trailing_7_day_mean", baseline)):
                mae, wape, bias = score(actual, predicted)
                rows.append({
                    "shop_id": shop_id, "product_id": product_id, "horizon_days": horizon,
                    "model": model, "selected_model": forecast["model_or_rule"],
                    "confidence": forecast["confidence"], "uncensored_train_days": int((~history_stockouts).sum()),
                    "scored_test_days": int(visible.sum()), "stockout_test_days": int((~visible).sum()),
                    "mae": mae, "wape": wape, "signed_bias": bias,
                    "test_start": target["date"].iloc[0], "test_end": target["date"].iloc[-1],
                })

    result = pd.DataFrame(rows)
    if result.empty:
        raise SystemExit("No products could be evaluated. Provide contiguous daily series and at least 14 training days.")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    result.to_csv(args.output, index=False)
    summary = result.groupby(["horizon_days", "model"], dropna=False)[["mae", "wape", "signed_bias"]].mean()
    print(f"shop_product_series={frame.groupby(['shop_id', 'product_id']).ngroups}")
    print(f"evaluated_product_horizons={result.groupby(['shop_id', 'product_id', 'horizon_days']).ngroups}")
    print(f"skipped={skipped}")
    print("Mean per-product metrics on uncensored final test days:")
    print(summary.round(4).to_string())
    print(f"Per-product results: {args.output.resolve()}")
    print("Model selection used rolling historical folds inside each training prefix; final test rows were never passed to the selector.")


if __name__ == "__main__":
    main()
