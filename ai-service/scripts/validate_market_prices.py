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
from datetime import date, timedelta
from pathlib import Path
from statistics import mean, median

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app.services.market_price import forecast_market_price

KEYS = ("state", "district", "market", "commodity", "variety", "grade", "unit", "source")
HORIZONS = (7, 14, 30)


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
