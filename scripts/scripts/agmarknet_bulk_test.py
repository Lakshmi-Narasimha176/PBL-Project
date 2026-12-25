from __future__ import annotations

import os
import sys
import time
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from typing import Any

import requests

RESOURCE_ID = "9ef84268-d588-465a-a308-a864a43d0070"
BASE_URL = f"https://api.data.gov.in/resource/{RESOURCE_ID}"
COMMODITIES = ["Onion", "Tomato", "Potato", "Wheat", "Maize", "Soyabean"]
CONNECT_TIMEOUT = 10
READ_TIMEOUT = 30
MAX_ATTEMPTS = 3
BACKOFF_BASE_SECONDS = 1.0
REQUEST_DELAY_SECONDS = 0.5
MAX_RETRY_AFTER_WAIT_SECONDS = 30
PAGE_LIMIT = 10


def _retry_after_seconds(value: str | None) -> float | None:
    if not value:
        return None
    try:
        return max(0.0, float(value.strip()))
    except (TypeError, ValueError):
        try:
            when = parsedate_to_datetime(value)
            if when.tzinfo is None:
                when = when.replace(tzinfo=timezone.utc)
            return max(0.0, (when - datetime.now(timezone.utc)).total_seconds())
        except (TypeError, ValueError, OverflowError):
            return None


def _request(params: dict[str, Any], api_key: str) -> tuple[requests.Response | None, float, str | None]:
    """Request JSON with bounded retries; never include the credential in diagnostics."""
    params = dict(params)
    params["api-key"] = api_key
    started = time.perf_counter()
    for attempt in range(1, MAX_ATTEMPTS + 1):
        try:
            response = requests.get(
                BASE_URL,
                params=params,
                headers={"Accept": "application/json"},
                timeout=(CONNECT_TIMEOUT, READ_TIMEOUT),
            )
        except (requests.Timeout, requests.ConnectionError) as exc:
            elapsed = time.perf_counter() - started
            if attempt < MAX_ATTEMPTS:
                time.sleep(BACKOFF_BASE_SECONDS * (2 ** (attempt - 1)))
                continue
            return None, elapsed, f"{type(exc).__name__} after {MAX_ATTEMPTS} attempts; check network reachability and API response latency."
        except requests.RequestException as exc:
            elapsed = time.perf_counter() - started
            return None, elapsed, f"{type(exc).__name__}; request could not be completed."

        status = response.status_code
        if status == 429 or 500 <= status <= 599:
            if attempt < MAX_ATTEMPTS:
                retry_after = _retry_after_seconds(response.headers.get("Retry-After"))
                if retry_after is not None and retry_after > MAX_RETRY_AFTER_WAIT_SECONDS:
                    return response, time.perf_counter() - started, (
                        f"HTTP {status}; server requested Retry-After of {retry_after:.0f}s, "
                        f"which exceeds the {MAX_RETRY_AFTER_WAIT_SECONDS}s diagnostic wait limit. "
                        "Request was not retried; rerun later."
                    )
                delay = retry_after if retry_after is not None else BACKOFF_BASE_SECONDS * (2 ** (attempt - 1))
                time.sleep(delay)
                continue
            return response, time.perf_counter() - started, f"HTTP {status} persisted after {MAX_ATTEMPTS} attempts; the service may be throttling or temporarily unavailable."
        if not 200 <= status <= 299:
            return response, time.perf_counter() - started, f"HTTP {status}; check API permissions, resource access, and request parameters."
        return response, time.perf_counter() - started, None

    return None, time.perf_counter() - started, "Request attempts exhausted."


def fetch(label: str, api_key: str, commodity: str | None = None) -> dict[str, Any]:
    params: dict[str, Any] = {"format": "json", "limit": PAGE_LIMIT, "offset": 0}
    if commodity is not None:
        params["filters[commodity]"] = commodity

    response, elapsed, request_error = _request(params, api_key)
    result: dict[str, Any] = {
        "commodity": label,
        "status": response.status_code if response is not None else None,
        "elapsed": elapsed,
        "total": None,
        "received": 0,
        "state": "failed",
        "error": request_error,
    }
    if request_error:
        return result
    if response is None:
        result["error"] = "No HTTP response was received."
        return result

    body = response.content
    if not body or not body.strip():
        result["state"] = "empty"
        result["error"] = None
        return result
    try:
        data = response.json()
    except (requests.exceptions.JSONDecodeError, ValueError):
        result["error"] = "The server returned a successful status but the body was not valid JSON."
        return result

    if not isinstance(data, dict):
        result["error"] = f"Unexpected JSON structure: expected an object, received {type(data).__name__}."
        return result
    if "records" not in data:
        result["error"] = "Unexpected API response structure: the 'records' field is missing."
        return result
    records = data["records"]
    if not isinstance(records, list):
        result["error"] = "Unexpected API response structure: 'records' is not a list."
        return result

    result["received"] = len(records)
    total = data.get("total")
    if total is not None:
        try:
            result["total"] = int(total)
        except (TypeError, ValueError):
            result["error"] = "The response 'total' field was present but not numeric; records were still parsed."
            result["state"] = "failed"
            return result
    result["state"] = "empty" if not records else "success"
    result["error"] = None
    if records:
        first = records[0]
        if isinstance(first, dict):
            print(f"  Response fields: {', '.join(sorted(str(key) for key in first.keys()))}")
        else:
            result["state"] = "failed"
            result["error"] = "Unexpected record structure: records should contain objects."
    return result


def report(result: dict[str, Any]) -> None:
    status = str(result["status"]) if result["status"] is not None else "n/a"
    total = str(result["total"]) if result["total"] is not None else "not supplied"
    print(
        f"{result['commodity']}: HTTP {status}, {result['elapsed']:.2f}s, "
        f"total matching={total}, received={result['received']}, state={result['state']}",
        flush=True,
    )
    if result["error"]:
        print(f"  Error: {result['error']}", flush=True)


def main() -> int:
    api_key = os.environ.get("DATA_GOV_IN_API_KEY")
    if not api_key or not api_key.strip():
        print("Missing required environment variable DATA_GOV_IN_API_KEY; no requests were made.", file=sys.stderr)
        return 2

    results: list[dict[str, Any]] = []
    print("AGMARKNET resource diagnostic (API key is not displayed).")
    print(f"Timeouts: connect={CONNECT_TIMEOUT}s, read={READ_TIMEOUT}s; page limit={PAGE_LIMIT}.")
    print("Step 1: minimal request without a commodity filter.")
    results.append(fetch("Resource probe (no commodity filter)", api_key))
    report(results[-1])

    print("Step 2: individual commodity requests.")
    for commodity in COMMODITIES:
        time.sleep(REQUEST_DELAY_SECONDS)
        result = fetch(commodity, api_key, commodity)
        results.append(result)
        report(result)

    commodity_results = results[1:]
    successful = sum(item["state"] == "success" for item in commodity_results)
    empty = sum(item["state"] == "empty" for item in commodity_results)
    failed = sum(item["state"] == "failed" for item in commodity_results)
    print(f"Summary: successful={successful}, empty={empty}, failed={failed} (commodities tested={len(commodity_results)}).")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
