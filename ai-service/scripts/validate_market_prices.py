"""Evaluate the CAPI market projection on dated, held out price observations.

CSV columns: state,district,market,commodity,date,price,unit,source; optional
variety,grade. Parquet files in the published India Mandi dataset schema can
also be read with the optional `duckdb` package. See REAL_WORLD_VALIDATION_PLAN.md.
"""

import argparse
import csv
import hashlib
import json
import sys
from collections import defaultdict
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from statistics import mean, median
from typing import Any

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app.services.market_price import forecast_market_price
from app.services.market_intelligence import _predict_prefix

KEYS = ("state", "district", "market", "commodity", "variety", "grade", "unit", "source")
HORIZONS = (7, 14, 30)
SCRIPT_VERSION = "market-price-eval-v1"


def read_csv(path):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        reader = csv.DictReader(stream)
        required = {"state", "district", "market", "commodity", "date", "price", "unit", "source"}
        if not required.issubset(reader.fieldnames or []):
            raise ValueError("CSV is missing required provenance columns")
        for row in reader:
            yield row


def read_mandi_parquet(path):
    try:
        import duckdb
    except ImportError as error:
        raise SystemExit("Parquet input requires the optional duckdb package") from error
    # Keep varieties and grades separate. Selection uses coverage, never forecast error.
    query = """
        WITH daily AS (
          SELECT State AS state, District AS district, Market AS market, Commodity AS commodity,
                 coalesce(Variety, '') AS variety, coalesce(Grade, '') AS grade,
                 cast(Arrival_Date AS DATE) AS day, median(Modal_Price) AS price
          FROM read_parquet(?)
          WHERE Arrival_Date IS NOT NULL AND Modal_Price > 0
            AND State IS NOT NULL AND District IS NOT NULL AND Market IS NOT NULL AND Commodity IS NOT NULL
          GROUP BY ALL
        ), coverage AS (
          SELECT state, district, market, commodity, variety, grade, count(*) AS days
          FROM daily GROUP BY ALL HAVING count(*) >= 60
        ), ranked AS (
          SELECT *, row_number() OVER (PARTITION BY commodity ORDER BY days DESC, state, district, market, variety, grade) AS rank
          FROM coverage
        ), chosen AS (
          SELECT * FROM ranked WHERE rank = 1 AND commodity IN ('Onion','Tomato','Potato','Wheat','Rice')
        )
        SELECT d.state, d.district, d.market, d.commodity, d.variety, d.grade, d.day, d.price
        FROM daily d JOIN chosen c USING (state, district, market, commodity, variety, grade)
        ORDER BY d.commodity, d.day
    """
    with duckdb.connect() as connection:
        connection.execute("SET threads=2")
        connection.execute("SET memory_limit='512MB'")
        cursor = connection.execute(query, [str(path)])
        for state, district, market, commodity, variety, grade, day, price in cursor.fetchall():
            yield dict(zip(KEYS, (state, district, market, commodity, variety, grade,
                                  "INR/quintal", "AGMARKNET via public India Mandi dataset")), date=day, price=price)


def direction(price, base):
    change = (price / base - 1) * 100
    return "increase" if change >= 3 else "decrease" if change <= -3 else "stable"


def score(rows):
    if not rows:
        return {"windows": 0}
    errors = [prediction - actual for prediction, actual, _ in rows]
    absolute = [abs(error) for error in errors]
    denominator = sum(actual for _, actual, _ in rows)
    predicted = [direction(p, base) for p, _, base in rows]
    actual = [direction(a, base) for _, a, base in rows]
    tp = sum(p == a == "increase" for p, a in zip(predicted, actual))
    fp = sum(p == "increase" and a != "increase" for p, a in zip(predicted, actual))
    fn = sum(p != "increase" and a == "increase" for p, a in zip(predicted, actual))
    tn = len(rows) - tp - fp - fn
    return {"windows": len(rows), "mae": round(mean(absolute), 4),
            "median_absolute_error": round(median(absolute), 4),
            "wape": round(sum(absolute) / denominator, 4) if denominator else None,
            "signed_bias": round(mean(errors), 4),
            "directional_accuracy": round(sum(p == a for p, a in zip(predicted, actual)) / len(rows), 4),
            "increase_precision": round(tp / (tp + fp), 4) if tp + fp else None,
            "increase_recall": round(tp / (tp + fn), 4) if tp + fn else None,
            "increase_false_positive_rate": round(fp / (fp + tn), 4) if fp + tn else None}


def evaluate(observations, step_days=7):
    series = defaultdict(lambda: defaultdict(list))
    rejected = 0
    for row in observations:
        try:
            key = tuple(str(row.get(field) or "") for field in KEYS)
            day = row["date"] if isinstance(row["date"], date) else date.fromisoformat(row["date"])
            price = float(row["price"])
            if not all(key[i] for i in (0, 1, 2, 3, 6, 7)) or not 0 < price < float("inf"):
                raise ValueError()
            series[key][day].append(price)
        except (ValueError, TypeError, KeyError):
            rejected += 1
    aggregate = defaultdict(list)
    results = []
    for key, by_day in sorted(series.items()):
        points = {day: median(prices) for day, prices in by_day.items()}
        days = sorted(points)
        last_origin = None
        metrics = defaultdict(list)
        for origin in days:
            if last_origin is not None and (origin - last_origin).days < step_days:
                continue
            last_origin = origin
            history = [{"date": d, "price": points[d]} for d in days
                       if origin - timedelta(days=90) <= d <= origin]
            for horizon in HORIZONS:
                target = origin + timedelta(days=horizon)
                if target not in points:
                    continue
                forecast = forecast_market_price(history, horizon, today=origin)["market_price_forecast"]
                if forecast is None:
                    continue
                base = points[origin]
                seasonal = next((p["price"] for p in reversed(history) if p["date"].weekday() == target.weekday()), None)
                for model, prediction in (("projection", forecast), ("last_observation", base), ("weekday_baseline", seasonal)):
                    if prediction is None:
                        continue
                    entry = (prediction, points[target], base)
                    metrics[horizon, model].append(entry)
                    aggregate[horizon, model].append(entry)
        results.append({"series": dict(zip(KEYS, key)), "observed_days": len(days),
                        "first_observed_date": days[0].isoformat(), "last_observed_date": days[-1].isoformat(),
                        "metrics": {f"{h}d/{m}": score(v) for (h, m), v in sorted(metrics.items())}})
    return {"horizons_days": HORIZONS, "origin_step_days": step_days, "rejected_rows": rejected,
            "target_rule": "exact calendar date; no future observations in training",
            "direction_threshold_percent": 3,
            "aggregate": {f"{h}d/{m}": score(v) for (h, m), v in sorted(aggregate.items())},
            "series": results}


# Compatibility evaluator retained for the repository's leakage-focused fixture
# tests. The production CLI above evaluates the published mandi schema; this API
# evaluates the richer SmartStock provenance schema used by the original tests.
def _metrics(pairs: list[tuple[float, float, float]], threshold: float) -> dict[str, Any]:
    if not pairs:
        return {"sample_count": 0, "mae": None, "median_absolute_error": None, "wape": None,
                "signed_bias": None, "directional_accuracy": None, "increase_precision": None,
                "increase_recall": None, "increase_false_positive_rate": None}
    errors = [pred - actual for pred, actual, _base in pairs]
    absolute = [abs(value) for value in errors]
    actual_total = sum(abs(actual) for _pred, actual, _base in pairs)
    actual_increase = [actual >= base * (1 + threshold / 100) for _pred, actual, base in pairs]
    predicted_increase = [pred >= base * (1 + threshold / 100) for pred, _actual, base in pairs]
    tp = sum(a and p for a, p in zip(actual_increase, predicted_increase))
    fp = sum((not a) and p for a, p in zip(actual_increase, predicted_increase))
    fn = sum(a and (not p) for a, p in zip(actual_increase, predicted_increase))
    tn = sum((not a) and (not p) for a, p in zip(actual_increase, predicted_increase))
    def direction(price: float, base: float) -> int:
        if base <= 0: return 0
        change = (price - base) / base * 100
        return 1 if change >= threshold else -1 if change <= -threshold else 0
    return {"sample_count": len(pairs), "mae": sum(absolute) / len(pairs),
            "median_absolute_error": median(absolute),
            "wape": sum(absolute) / actual_total if actual_total else None,
            "signed_bias": sum(errors) / len(errors),
            "directional_accuracy": sum(direction(p, b) == direction(a, b) for p, a, b in pairs) / len(pairs),
            "increase_precision": tp / (tp + fp) if tp + fp else None,
            "increase_recall": tp / (tp + fn) if tp + fn else None,
            "increase_false_positive_rate": fp / (fp + tn) if fp + tn else None}


def evaluate_rows(rows: list[dict[str, Any]], horizons: list[int], threshold: float = 3.0,
                 tolerance_days: int = 3, origin_step_observations: int = 7) -> dict[str, Any]:
    if origin_step_observations < 1: raise ValueError("origin_step_observations must be positive")
    groups: dict[tuple[str, ...], list[dict[str, Any]]] = defaultdict(list)
    fields = ("commodity", "market_id", "market_name", "state", "unit", "price_definition", "currency", "source")
    for row in rows: groups[tuple(str(row[k]).strip() for k in fields)].append(row)
    evaluations, missing_total = [], 0
    for identity, series in sorted(groups.items()):
        series.sort(key=lambda row: row["date"])
        seen: set[date] = set()
        for row in series:
            if row["date"] in seen: raise ValueError(f"Duplicate observation date in series {identity}: {row['date']}")
            seen.add(row["date"])
        daily = [{"date": row["date"], "price": row["price"], "arrival": None, "spread_ratio": None,
                  "market_name": row["market_name"], "source": row["source"]} for row in series]
        gaps = sum(max(0, (right["date"] - left["date"]).days - 1) for left, right in zip(series, series[1:]))
        for horizon in horizons:
            model_pairs = {"current_trend": [], "last_observation": [], "trailing_7_observation_median": []}
            origins, missing = [], 0
            for index in range(4, len(series) - 1, origin_step_observations):
                origin = series[index]
                minimum, maximum = origin["date"] + timedelta(days=horizon), origin["date"] + timedelta(days=horizon + tolerance_days)
                targets = [row for row in series[index + 1:] if minimum <= row["date"] <= maximum]
                if not targets: missing += 1; continue
                target = targets[0]
                forecast = _predict_prefix(daily[:index + 1], horizon, [], None)
                base, actual = float(origin["price"]), float(target["price"])
                trend = float(forecast["predicted_price"])
                trailing = median(float(row["price"]) for row in series[max(0, index - 6):index + 1])
                model_pairs["current_trend"].append((trend, actual, base)); model_pairs["last_observation"].append((base, actual, base)); model_pairs["trailing_7_observation_median"].append((trailing, actual, base))
                origins.append({"training_through_date": origin["date"].isoformat(), "target_observation_date": target["date"].isoformat(),
                                "target_horizon_days": (target["date"] - origin["date"]).days, "observed_price": actual,
                                "observed_source": target["source"], "observed_source_record_id": target.get("source_record_id"),
                                "predicted_prices": {"current_trend": trend, "last_observation": base, "trailing_7_observation_median": trailing}})
            missing_total += missing
            evaluations.append({"series": dict(zip(fields, identity)), "horizon_days": horizon, "observation_count": len(series),
                               "calendar_gap_days": gaps, "origin_step_observations": origin_step_observations,
                               "missing_target_origins": missing, "tolerance_matched_targets": 0,
                               "models": {name: _metrics(pairs, threshold) for name, pairs in model_pairs.items()}, "rolling_origins": origins})
    return {"evaluation_version": SCRIPT_VERSION, "generated_at": datetime.now(timezone.utc).isoformat(),
            "horizons_days": horizons, "increase_threshold_percent": threshold, "target_tolerance_days": tolerance_days,
            "series_count": len(groups), "evaluation_count": len(evaluations), "missing_target_origins": missing_total,
            "breakdowns": evaluations}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, required=True, help="CSV or India Mandi parquet file")
    parser.add_argument("--output", type=Path, help="JSON output path (default: stdout)")
    parser.add_argument("--step-days", type=int, default=7)
    args = parser.parse_args()
    if args.step_days < 1:
        parser.error("--step-days must be positive")
    observations = read_mandi_parquet(args.input) if args.input.suffix.lower() == ".parquet" else read_csv(args.input)
    result = evaluate(observations, args.step_days)
    with args.input.open("rb") as stream:
        result["input_sha256"] = hashlib.file_digest(stream, "sha256").hexdigest()
    output = json.dumps(result, indent=2)
    if args.output:
        args.output.write_text(output + "\n", encoding="utf-8")
    else:
        print(output)


if __name__ == "__main__":
    main()
