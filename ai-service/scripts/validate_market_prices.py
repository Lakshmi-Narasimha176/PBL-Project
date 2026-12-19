"""Leakage-safe rolling-origin evaluation of market price forecasts.

Input CSV must contain commodity, market_id, market_name, state, observation_date,
price, unit, price_definition, currency, source and source_record_id. Missing source
IDs are allowed. A target observation is matched no earlier than the forecast horizon
and no later than the configured tolerance window.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
from collections import defaultdict
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from statistics import median
from typing import Any

from app.services.market_intelligence import _predict_prefix

SCRIPT_VERSION = "market-price-eval-v1"
REQUIRED = {
    "commodity", "market_id", "market_name", "state", "observation_date", "price",
    "unit", "price_definition", "currency", "source", "source_record_id",
}


def load_observations(path: Path) -> list[dict[str, Any]]:
    with path.open(newline="", encoding="utf-8-sig") as stream:
        reader = csv.DictReader(stream)
        missing = REQUIRED - set(reader.fieldnames or [])
        if missing:
            raise ValueError("CSV missing required columns: " + ", ".join(sorted(missing)))
        result = []
        for row_num, row in enumerate(reader, 2):
            try:
                price = float(row["price"])
                day = date.fromisoformat(row["observation_date"])
                if price < 0:
                    raise ValueError("negative price")
                if any(not (row.get(key) or "").strip() for key in REQUIRED - {"source_record_id"}):
                    raise ValueError("blank identity or provenance field")
                result.append({**row, "price": price, "date": day})
            except (TypeError, ValueError) as exc:
                raise ValueError(f"Invalid observation on CSV row {row_num}: {exc}") from exc
    return result


def _metrics(pairs: list[tuple[float, float, float]], threshold: float) -> dict[str, Any]:
    if not pairs:
        return {"sample_count": 0, "mae": None, "median_absolute_error": None, "wape": None,
                "signed_bias": None, "directional_accuracy": None, "increase_precision": None,
                "increase_recall": None, "increase_false_positive_rate": None}
    errors = [pred - actual for pred, actual, _base in pairs]
    abs_errors = [abs(value) for value in errors]
    actual_total = sum(abs(actual) for _pred, actual, _base in pairs)
    actual_increase = [actual >= base * (1 + threshold / 100) for _pred, actual, base in pairs]
    predicted_increase = [pred >= base * (1 + threshold / 100) for pred, _actual, base in pairs]
    tp = sum(a and p for a, p in zip(actual_increase, predicted_increase))
    fp = sum((not a) and p for a, p in zip(actual_increase, predicted_increase))
    fn = sum(a and (not p) for a, p in zip(actual_increase, predicted_increase))
    tn = sum((not a) and (not p) for a, p in zip(actual_increase, predicted_increase))
    def direction(price: float, base: float) -> int:
        if base <= 0:
            return 0
        change_percent = ((price - base) / base) * 100
        return 1 if change_percent >= threshold else -1 if change_percent <= -threshold else 0

    directional = sum(direction(pred, base) == direction(actual, base) for pred, actual, base in pairs)
    return {
        "sample_count": len(pairs), "mae": sum(abs_errors) / len(pairs),
        "median_absolute_error": median(abs_errors), "wape": sum(abs_errors) / actual_total if actual_total else None,
        "signed_bias": sum(errors) / len(errors), "directional_accuracy": directional / len(pairs),
        "increase_precision": tp / (tp + fp) if tp + fp else None,
        "increase_recall": tp / (tp + fn) if tp + fn else None,
        "increase_false_positive_rate": fp / (fp + tn) if fp + tn else None,
    }


def evaluate_rows(rows: list[dict[str, Any]], horizons: list[int], threshold: float = 3.0,
                  tolerance_days: int = 3, origin_step_observations: int = 7) -> dict[str, Any]:
    if origin_step_observations < 1:
        raise ValueError("origin_step_observations must be positive")
    groups: dict[tuple[str, ...], list[dict[str, Any]]] = defaultdict(list)
    group_fields = ("commodity", "market_id", "market_name", "state", "unit", "price_definition", "currency", "source")
    for row in rows:
        groups[tuple(str(row[k]).strip() for k in group_fields)].append(row)
    evaluations = []
    missing_targets = 0
    for identity, series in sorted(groups.items()):
        series.sort(key=lambda row: row["date"])
        seen: set[date] = set()
        for row in series:
            if row["date"] in seen:
                raise ValueError(f"Duplicate observation date in series {identity}: {row['date']}")
            seen.add(row["date"])
        daily = [{"date": row["date"], "price": row["price"], "arrival": None,
                  "spread_ratio": None, "market_name": row["market_name"], "source": row["source"]}
                 for row in series]
        calendar_gap_days = sum(max(0, (right["date"] - left["date"]).days - 1)
                                for left, right in zip(series, series[1:]))
        for horizon in horizons:
            model_pairs: dict[str, list[tuple[float, float, float]]] = {"current_trend": [], "last_observation": [], "trailing_7_observation_median": []}
            rolling_origins: list[dict[str, Any]] = []
            missing = stale = 0
            for origin_idx in range(4, len(series) - 1, origin_step_observations):
                origin = series[origin_idx]
                target_min = origin["date"] + timedelta(days=horizon)
                target_max = target_min + timedelta(days=tolerance_days)
                targets = [row for row in series[origin_idx + 1:] if target_min <= row["date"] <= target_max]
                if not targets:
                    missing += 1
                    continue
                target = targets[0]
                prefix = daily[:origin_idx + 1]  # strict origin cutoff; later rows are used only as the target.
                forecast = _predict_prefix(prefix, horizon, [], None)
                base = float(origin["price"])
                actual = float(target["price"])
                model_pairs["current_trend"].append((float(forecast["predicted_price"]), actual, base))
                last_observation = base
                trailing_median = median(float(row["price"]) for row in series[max(0, origin_idx - 6):origin_idx + 1])
                model_pairs["last_observation"].append((last_observation, actual, base))
                model_pairs["trailing_7_observation_median"].append((trailing_median, actual, base))
                rolling_origins.append({
                    "training_through_date": origin["date"].isoformat(),
                    "target_observation_date": target["date"].isoformat(),
                    "target_horizon_days": (target["date"] - origin["date"]).days,
                    "observed_price": actual,
                    "observed_source": target["source"],
                    "observed_source_record_id": target.get("source_record_id") or None,
                    "predicted_prices": {
                        "current_trend": float(forecast["predicted_price"]),
                        "last_observation": last_observation,
                        "trailing_7_observation_median": trailing_median,
                    },
                })
                if (target["date"] - origin["date"]).days > horizon + 1:
                    stale += 1
            missing_targets += missing
            evaluations.append({
                "series": dict(zip(group_fields, identity)), "horizon_days": horizon,
                "observation_count": len(series), "calendar_gap_days": calendar_gap_days,
                "origin_step_observations": origin_step_observations,
                "missing_target_origins": missing, "tolerance_matched_targets": stale,
                "models": {name: _metrics(pairs, threshold) for name, pairs in model_pairs.items()},
                "rolling_origins": rolling_origins,
            })
    return {"evaluation_version": SCRIPT_VERSION, "generated_at": datetime.now(timezone.utc).isoformat(),
            "horizons_days": horizons, "increase_threshold_percent": threshold,
            "target_tolerance_days": tolerance_days, "series_count": len(groups),
            "evaluation_count": len(evaluations), "missing_target_origins": missing_targets,
            "breakdowns": evaluations}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("csv", type=Path)
    parser.add_argument("--output", type=Path)
    parser.add_argument("--horizons", type=int, nargs="+", default=[7, 14, 30])
    parser.add_argument("--threshold-percent", type=float, default=3.0)
    parser.add_argument("--target-tolerance-days", type=int, default=3)
    parser.add_argument("--origin-step-observations", type=int, default=7)
    args = parser.parse_args()
    if (any(h <= 0 for h in args.horizons) or args.threshold_percent < 0
            or args.target_tolerance_days < 0 or args.origin_step_observations < 1):
        parser.error("horizons and threshold must be nonnegative, horizons and origin step must be positive")
    result = evaluate_rows(load_observations(args.csv), args.horizons, args.threshold_percent,
                          args.target_tolerance_days, args.origin_step_observations)
    result["input_file"] = args.csv.name
    result["input_sha256"] = hashlib.sha256(args.csv.read_bytes()).hexdigest()
    payload = json.dumps(result, indent=2, sort_keys=True)
    if args.output:
        args.output.write_text(payload + "\n", encoding="utf-8")
    else:
        print(payload)


if __name__ == "__main__":
    main()
