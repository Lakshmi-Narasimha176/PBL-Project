"""Evaluate festival-period sales against prior matched-weekday baselines.

The runner accepts only authorized, anonymized shop/product IDs. It scores a
festival occurrence only when at least two earlier usable occurrences exist;
it reports control-product co-movement as a misleading-correlation warning.
"""

from __future__ import annotations

import argparse
import csv
import math
from collections import defaultdict
from datetime import date, timedelta
from pathlib import Path


SALES_COLUMNS = {"shop_id", "product_id", "date", "quantity", "available"}
EVENT_COLUMNS = {"shop_id", "event_key", "occurrence_id", "product_id",
                 "start_date", "end_date", "is_control"}


def _truth(value: str) -> bool:
    normalized = value.strip().lower()
    if normalized in {"true", "1", "yes"}:
        return True
    if normalized in {"false", "0", "no"}:
        return False
    raise ValueError("available and is_control must be true/false (or 1/0).")


def _read(path: Path, required: set[str]) -> list[dict[str, str]]:
    with path.open(newline="", encoding="utf-8-sig") as stream:
        reader = csv.DictReader(stream)
        missing = required - set(reader.fieldnames or ())
        if missing:
            raise ValueError(f"{path}: missing columns: {', '.join(sorted(missing))}")
        return list(reader)


def evaluate(sales_rows: list[dict[str, str]], event_rows: list[dict[str, str]],
             minimum_uplift: float = 0.20) -> list[dict[str, str | int | float]]:
    sales: dict[tuple[str, str], dict[date, tuple[float, bool]]] = defaultdict(dict)
    for row in sales_rows:
        key = (row["shop_id"].strip(), row["product_id"].strip())
        day = date.fromisoformat(row["date"])
        quantity = float(row["quantity"])
        if not key[0] or not key[1] or not math.isfinite(quantity) or quantity < 0:
            raise ValueError("Shop/product IDs must be pseudonymous non-empty IDs and quantities non-negative.")
        if day in sales[key]:
            raise ValueError(f"Duplicate daily observation for {key} on {day}.")
        sales[key][day] = (quantity, _truth(row["available"]))

    events = []
    seen = set()
    for raw in event_rows:
        row = {key: value.strip() for key, value in raw.items()}
        start, end = date.fromisoformat(row["start_date"]), date.fromisoformat(row["end_date"])
        if end < start:
            raise ValueError("Festival end_date precedes start_date.")
        key = (row["shop_id"], row["event_key"], row["occurrence_id"], row["product_id"])
        if not all(key) or key in seen:
            raise ValueError("Event/product occurrence keys must be non-empty and unique.")
        seen.add(key)
        events.append({**row, "start": start, "end": end, "control": _truth(row["is_control"])})

    scored = []
    event_groups: dict[tuple[str, str, str], list[dict]] = defaultdict(list)
    for event in events:
        event_groups[(event["shop_id"], event["event_key"], event["product_id"])].append(event)
    for event in events:
        shop, product = event["shop_id"], event["product_id"]
        observations = sales.get((shop, product), {})
        days = [event["start"] + timedelta(days=offset)
                for offset in range((event["end"] - event["start"]).days + 1)]
        usable_actual = [observations[day][0] for day in days if day in observations and observations[day][1]]
        prior = [item for item in event_groups[(shop, event["event_key"], product)]
                 if item["start"] < event["start"] and item["occurrence_id"] != event["occurrence_id"]]
        usable_prior = []
        for prior_event in prior:
            prior_days = [prior_event["start"] + timedelta(days=offset)
                          for offset in range((prior_event["end"] - prior_event["start"]).days + 1)]
            if prior_days and all(day in observations and observations[day][1] for day in prior_days):
                usable_prior.append(prior_event)
        baseline_daily = []
        for day in days:
            matched = [observations.get(day - timedelta(days=offset))
                       for offset in range(7, 35, 7)]
            matched = [record[0] for record in matched if record is not None and record[1]]
            if matched:
                baseline_daily.append(sum(matched) / len(matched))
        actual_daily = sum(usable_actual) / len(usable_actual) if usable_actual else None
        baseline = sum(baseline_daily) / len(baseline_daily) if baseline_daily else None
        uplift = ((actual_daily / baseline) - 1) if actual_daily is not None and baseline and baseline > 0 else None
        if len(usable_prior) < 2:
            uplift = None
        status = "INSUFFICIENT_HISTORY"
        if len(usable_prior) >= 2 and actual_daily is not None and baseline is not None and baseline > 0:
            status = "REVIEW"
        scored.append({"shop_id": shop, "event_key": event["event_key"], "occurrence_id": event["occurrence_id"],
                       "product_id": product, "is_control": event["control"],
                       "usable_prior_occurrences": len(usable_prior), "available_event_days": len(usable_actual),
                       "event_daily_quantity": actual_daily if actual_daily is not None else "",
                       "matched_weekday_baseline": baseline if baseline is not None else "",
                       "uplift_percent": uplift * 100 if uplift is not None else "", "status": status})

    for row in scored:
        if row["status"] != "REVIEW" or row["is_control"]:
            continue
        controls = [candidate for candidate in scored
                    if candidate["shop_id"] == row["shop_id"]
                    and candidate["event_key"] == row["event_key"]
                    and candidate["occurrence_id"] == row["occurrence_id"]
                    and candidate["is_control"] and candidate["status"] == "REVIEW"]
        if row["uplift_percent"] != "" and float(row["uplift_percent"]) >= minimum_uplift * 100 and any(
                candidate["uplift_percent"] != "" and float(candidate["uplift_percent"]) >= minimum_uplift * 100
                for candidate in controls):
            row["status"] = "REVIEW_MISLEADING_CORRELATION"
    return scored


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("sales_csv", type=Path, help="Authorized anonymized daily shop-product sales CSV")
    parser.add_argument("events_csv", type=Path, help="Event occurrence/product links; include control products")
    parser.add_argument("--output", type=Path, default=Path("festival-demand-scores.csv"))
    parser.add_argument("--minimum-uplift", type=float, default=0.20)
    args = parser.parse_args()
    if args.minimum_uplift < 0:
        parser.error("--minimum-uplift must be non-negative")
    try:
        rows = evaluate(_read(args.sales_csv, SALES_COLUMNS), _read(args.events_csv, EVENT_COLUMNS),
                        args.minimum_uplift)
    except (ValueError, OSError) as error:
        parser.error(str(error))
    columns = ["shop_id", "event_key", "occurrence_id", "product_id", "is_control",
               "usable_prior_occurrences", "available_event_days", "event_daily_quantity",
               "matched_weekday_baseline", "uplift_percent", "status"]
    with args.output.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=columns)
        writer.writeheader()
        writer.writerows(rows)
    print(f"Wrote {len(rows)} anonymized event-product results to {args.output}")


if __name__ == "__main__":
    main()
