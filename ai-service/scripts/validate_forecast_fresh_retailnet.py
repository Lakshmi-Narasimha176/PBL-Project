"""Leakage-safe proxy validation on FreshRetailNet-50K.

Optional dependencies: pandas and pyarrow. Data files are not bundled with the repo.
"""

from __future__ import annotations

import argparse
from pathlib import Path

import numpy as np
import pandas as pd

from app.schemas.ai import DemandForecastRequest, DemandObservation, ProductContext
from app.services.ai_service import demand_forecast


def cohort(values: np.ndarray) -> str:
    mean = float(values.mean())
    cv = float(values.std() / mean) if mean > 0 else float("inf")
    if cv < 0.5:
        return "stable (CV < 0.5)"
    if cv >= 1.0:
        return "volatile (CV >= 1.0)"
    return "moderate (0.5 <= CV < 1.0)"


def metrics(actual: np.ndarray, predicted: np.ndarray) -> tuple[float, float, float]:
    error = actual - predicted
    actual_total = float(np.abs(actual).sum())
    return (
        float(np.abs(error).mean()),
        float(np.sqrt(np.square(error).mean())),
        float(np.abs(error).sum() / actual_total) if actual_total > 1e-9 else float("nan"),
    )


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data-dir", type=Path, required=True,
                        help="Directory containing train.parquet and eval.parquet")
    parser.add_argument("--sample-series", type=int, default=300)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    columns = ["store_id", "product_id", "dt", "sale_amount", "stock_hour6_22_cnt"]
    train = pd.read_parquet(args.data_dir / "train.parquet", columns=columns)
    evaluation = pd.read_parquet(args.data_dir / "eval.parquet", columns=columns)
    train["dt"] = pd.to_datetime(train["dt"])
    evaluation["dt"] = pd.to_datetime(evaluation["dt"])

    keys = train[["store_id", "product_id"]].drop_duplicates()
    ordered_train = train.sort_values("dt")
    initial_window = ordered_train.groupby(["store_id", "product_id"], sort=False).head(60)
    initial_window = initial_window[initial_window["stock_hour6_22_cnt"] == 0]
    stats = initial_window.groupby(["store_id", "product_id"], sort=False)["sale_amount"].agg(["mean", "std"])
    cv = stats["std"] / stats["mean"].replace(0, np.nan)
    strata = {
        "stable": stats.index[cv < 0.5],
        "moderate": stats.index[(cv >= 0.5) & (cv < 1.0)],
        "volatile": stats.index[cv >= 1.0],
    }
    per_stratum = args.sample_series // 3
    rng = np.random.default_rng(args.seed)
    selected_keys: list[tuple[int, int]] = []
    for candidates in strata.values():
        if len(candidates):
            positions = rng.choice(len(candidates), size=min(per_stratum, len(candidates)), replace=False)
            selected_keys.extend((int(a), int(b)) for a, b in candidates.take(positions).to_list())
    remaining = args.sample_series - len(selected_keys)
    selected_set = set(selected_keys)
    leftovers = [tuple(map(int, row)) for row in keys.to_numpy() if tuple(map(int, row)) not in selected_set]
    if remaining > 0 and leftovers:
        chosen = rng.choice(len(leftovers), size=min(remaining, len(leftovers)), replace=False)
        selected_keys.extend(leftovers[int(i)] for i in chosen)
    sample_size = len(selected_keys)
    sampled = pd.DataFrame(selected_keys, columns=["store_id", "product_id"])
    key_tuples = set(map(tuple, sampled.to_numpy()))
    train = train[[tuple(row) in key_tuples for row in train[["store_id", "product_id"]].to_numpy()]]
    evaluation = evaluation[[tuple(row) in key_tuples for row in evaluation[["store_id", "product_id"]].to_numpy()]]

    eval_by_key = {
        key: group.sort_values("dt")
        for key, group in evaluation.groupby(["store_id", "product_id"], sort=False)
    }
    rows: list[dict[str, str | float | int]] = []
    for (store_id, product_id), group in train.groupby(["store_id", "product_id"], sort=False):
        group = group.sort_values("dt")
        values = group["sale_amount"].to_numpy(dtype=float)
        stockout_hours = group["stock_hour6_22_cnt"].to_numpy(dtype=float)
        dates = group["dt"].dt.date.to_list()
        future = eval_by_key.get((store_id, product_id))

        for horizon in (7, 14, 30):
            if horizon == 7:
                prefix = values
                prefix_stockout_hours = stockout_hours
                prefix_dates = dates
                target = future
                if target is None or len(target) < horizon:
                    continue
                actual = target["sale_amount"].to_numpy(dtype=float)[:horizon]
                target_stockout_hours = target["stock_hour6_22_cnt"].to_numpy(dtype=float)[:horizon]
            else:
                split = len(values) - horizon
                if split < 14:
                    continue
                prefix, prefix_dates = values[:split], dates[:split]
                prefix_stockout_hours = stockout_hours[:split]
                actual = values[split:]
                target_stockout_hours = stockout_hours[split:]

            prefix_stockouts = prefix_stockout_hours > 0
            visible_target = target_stockout_hours == 0
            if int(np.count_nonzero(visible_target)) < 3:
                continue

            product = ProductContext(
                product_id=int(product_id) + 1,
                product_name=f"store-{store_id}-product-{product_id}",
                unit="normalized_sale_unit",
                current_stock=0,
                low_stock_threshold=0,
            )
            observations = [
                DemandObservation(date=day, quantity=max(0.0, float(quantity)),
                    stockout_constrained=bool(stockout))
                for day, quantity, stockout in zip(prefix_dates, prefix, prefix_stockouts, strict=True)
            ]
            forecast = demand_forecast(DemandForecastRequest(
                product=product,
                horizon_days=horizon,
                observations=observations,
            ))
            prediction = np.asarray(forecast["predicted_daily_quantities"], dtype=float)
            recent_unconstrained = prefix[-7:][~prefix_stockouts[-7:]]
            if not len(recent_unconstrained):
                valid_indices = np.flatnonzero(~prefix_stockouts)
                recent_unconstrained = prefix[valid_indices[-min(7, len(valid_indices)):]]
            baseline = np.full(horizon, float(recent_unconstrained.mean()) if len(recent_unconstrained) else 0.0)
            valid_prefix = prefix[~prefix_stockouts]
            category = cohort(valid_prefix) if len(valid_prefix) else "unknown"
            lag7_valid = (~prefix_stockouts[7:]) & (~prefix_stockouts[:-7])
            weekly_corr = (float(np.corrcoef(prefix[7:][lag7_valid], prefix[:-7][lag7_valid])[0, 1])
                           if int(np.count_nonzero(lag7_valid)) > 14 else 0.0)
            seasonality = "weekly-seasonal (lag-7 corr >= 0.3)" if np.isfinite(weekly_corr) and weekly_corr >= 0.3 else "other"
            uncensored_window = bool(np.all(target_stockout_hours == 0))
            scored_actual = actual[visible_target]
            scored_prediction = prediction[visible_target]
            scored_baseline = baseline[visible_target]

            for model_name, predicted in (("adaptive_selected", scored_prediction),
                                          ("trailing_7_day_mean", scored_baseline)):
                mae, rmse, wape = metrics(scored_actual, predicted)
                rows.append({
                    "store_id": int(store_id),
                    "product_id": int(product_id),
                    "horizon_days": horizon,
                    "cohort": category,
                    "weekly_pattern": seasonality,
                    "model": model_name,
                    "selected_model": forecast["model_or_rule"],
                    "mae": mae,
                    "rmse": rmse,
                    "wape": wape,
                    "stockout_test_days": int(np.count_nonzero(target_stockout_hours > 0)),
                    "evaluated_test_days": int(np.count_nonzero(visible_target)),
                    "uncensored_window": uncensored_window,
                    "target_days": horizon,
                })

    result = pd.DataFrame(rows)
    if result.empty:
        raise SystemExit("No valid sampled series were available for evaluation.")
    print(f"sampled_store_product_series={sample_size}")
    print(f"evaluated_model_rows={len(result)}")
    print("Overall metric means by horizon/model:")
    print(result.groupby(["horizon_days", "model"], observed=True)
          [["mae", "rmse", "wape"]].mean().round(4).to_string())
    print("Series counts by horizon and training-only demand cohort:")
    print(result.drop_duplicates(["store_id", "product_id", "horizon_days"])
          .groupby(["horizon_days", "cohort", "weekly_pattern"], observed=True).size().to_string())
    print("Selected model identity counts:")
    print(result[result["model"] == "adaptive_selected"]
          .groupby(["horizon_days", "selected_model"], observed=True).size().to_string())
    print("Metric means by horizon/cohort/model (WAPE calculated per series first):")
    print(result.groupby(["horizon_days", "cohort", "model"], observed=True)
          [["mae", "rmse", "wape"]].mean().round(4).to_string())
    seasonal = result[result["weekly_pattern"] == "weekly-seasonal (lag-7 corr >= 0.3)"]
    if not seasonal.empty:
        print("Metrics for weekly-seasonal series (lag-7 correlation selected from training data):")
        print(seasonal.groupby(["horizon_days", "model"], observed=True)
              [["mae", "rmse", "wape"]].mean().round(4).to_string())
    print("Median per-series WAPE:")
    print(result.groupby(["horizon_days", "cohort", "model"], observed=True)["wape"]
          .median().round(4).to_string())
    print("Series-level WAPE winner rate by horizon/cohort:")
    pivot = result.pivot(index=["store_id", "product_id", "horizon_days", "cohort"],
                         columns="model", values="wape").dropna()
    pivot["adaptive_wins"] = pivot["adaptive_selected"] < pivot["trailing_7_day_mean"]
    print(pivot.groupby(level=["horizon_days", "cohort"], observed=True)["adaptive_wins"]
          .mean().round(4).to_string())
    scored_windows = result.drop_duplicates(["store_id", "product_id", "horizon_days"])
    print(f"test_stockout_days={int(scored_windows['stockout_test_days'].sum())}")
    print(f"test_target_days={int(scored_windows['target_days'].sum())}")
    print(f"uncensored_days_scored={int(scored_windows['evaluated_test_days'].sum())}")
    clean = result[result["uncensored_window"]]
    print(f"fully_in_stock_test_windows={clean.drop_duplicates(['store_id', 'product_id', 'horizon_days']).shape[0] // 2}")
    if not clean.empty:
        print("Metrics restricted to test windows with zero out-of-stock hours:")
        print(clean.groupby(["horizon_days", "model"], observed=True)[["mae", "rmse", "wape"]]
              .mean().round(4).to_string())
        print("Median WAPE on fully in-stock test windows:")
        print(clean.groupby(["horizon_days", "model"], observed=True)["wape"]
              .median().round(4).to_string())


if __name__ == "__main__":
    main()
