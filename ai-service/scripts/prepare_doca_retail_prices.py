"""Convert the India Data Portal's DoCA retail-price CSV to evaluator input."""
from __future__ import annotations

import argparse
import csv
from pathlib import Path


SOURCE_NAME = "Department of Consumer Affairs via India Data Portal"
FIELDS = [
    "commodity", "market_id", "market_name", "state", "observation_date", "price",
    "unit", "price_definition", "currency", "source", "source_record_id",
]


def convert(source: Path, output: Path, state_code: str | None = None) -> tuple[int, int]:
    written = skipped = 0
    with source.open(newline="", encoding="utf-8-sig") as source_stream, output.open(
        "w", newline="", encoding="utf-8"
    ) as output_stream:
        reader = csv.DictReader(source_stream)
        required = {"id", "date", "state_name", "state_code", "commodity", "price"}
        missing = required - set(reader.fieldnames or [])
        if missing:
            raise ValueError("Source CSV missing columns: " + ", ".join(sorted(missing)))
        writer = csv.DictWriter(output_stream, fieldnames=FIELDS)
        writer.writeheader()
        for row in reader:
            if state_code and row["state_code"].strip() != state_code:
                continue
            if not (row.get("price") or "").strip():
                skipped += 1
                continue
            price = float(row["price"])
            if price < 0:
                skipped += 1
                continue
            state = row["state_name"].strip()
            writer.writerow({
                "commodity": row["commodity"].strip(),
                "market_id": row["state_code"].strip(),
                "market_name": state,
                "state": state,
                "observation_date": row["date"].strip(),
                "price": price,
                "unit": "NOT_REPORTED",
                "price_definition": "RETAIL_STATE_LEVEL_AVERAGE",
                "currency": "INR",
                "source": SOURCE_NAME,
                "source_record_id": row["id"].strip(),
            })
            written += 1
    return written, skipped


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="Downloaded DoCA source CSV")
    parser.add_argument("output", type=Path, help="Normalized evaluator CSV")
    parser.add_argument("--state-code", help="Optional DoCA state code filter")
    args = parser.parse_args()
    written, skipped = convert(args.source, args.output, args.state_code)
    print(f"written_observations={written}")
    print(f"skipped_missing_or_invalid_prices={skipped}")
    print("price_unit=NOT_REPORTED_BY_SOURCE")


if __name__ == "__main__":
    main()
