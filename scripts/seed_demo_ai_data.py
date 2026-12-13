#!/usr/bin/env python3
"""Seed synthetic SmartStock AI demo products and historical sales."""

import argparse
from dataclasses import dataclass
from datetime import date, datetime, time, timedelta
from decimal import Decimal, ROUND_HALF_UP
import json
import os
import random
import sys
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen


API_BASE_ENV = "SMARTSTOCK_API_BASE_URL"
TOKEN_ENV = "SMARTSTOCK_DEMO_TOKEN"
DEFAULT_API_BASE = "http://127.0.0.1:8080/api/v1"
RANDOM_SEED = 7
DEMO_SUPPLIER_NAME = "SmartStock AI Demo Supplier"
DEMO_PAYMENT_METHOD = "AI_DEMO"


@dataclass(frozen=True)
class DemoProduct:
    name: str
    sku: str
    unit: str
    purchase_price: float
    selling_price: float
    opening_stock: float
    low_stock_threshold: float
    lead_time_days: int
    pattern: str


@dataclass(frozen=True)
class SalesRecord:
    product_sku: str
    sale_date: date
    sold_at: str
    quantity: float


PRODUCTS = (
    DemoProduct("Basmati Rice", "DEMO-AI-BASMATI", "kg", 85, 115, 120, 40, 6, "weekend_peak"),
    DemoProduct("Sunflower Oil", "DEMO-AI-SUNFLOWER", "L", 130, 165, 55, 20, 5, "upward_trend"),
    DemoProduct("Toor Dal", "DEMO-AI-TOOR", "kg", 110, 145, 75, 30, 4, "flat_noise"),
)
PRODUCT_BY_SKU = {product.sku: product for product in PRODUCTS}


def product_payload(product: DemoProduct) -> dict[str, object]:
    return {
        "name": product.name,
        "sku": product.sku,
        "category": "Demo",
        "unit": product.unit,
        "purchasePrice": product.purchase_price,
        "sellingPrice": product.selling_price,
        "lowStockThreshold": product.low_stock_threshold,
        "openingStock": product.opening_stock,
    }


def supplier_payload() -> dict[str, str]:
    return {
        "name": DEMO_SUPPLIER_NAME,
        "contactPerson": "Synthetic demo contact",
        "phoneNumber": "9000000000",
        "emailAddress": "ai-demo@example.invalid",
        "fullAddress": "Demo data only",
        "city": "Bengaluru",
        "state": "Karnataka",
        "pinCode": "560001",
        "productsSupplied": ", ".join(product.name for product in PRODUCTS),
        "paymentTerms": "Cash",
        "additionalNotes": "Synthetic supplier created by the AI demo seed script.",
    }


def quote_payload(
    product: DemoProduct,
    supplier_id: int,
    product_id: int,
    quote_date: date,
) -> dict[str, object]:
    return {
        "supplierId": supplier_id,
        "productId": product_id,
        "unitPrice": product.purchase_price,
        "availableQuantity": 1000,
        "leadTimeDays": product.lead_time_days,
        "quoteDate": quote_date.isoformat(),
        "validUntil": (quote_date + timedelta(days=30)).isoformat(),
    }


def generate_sales_history(reference_date: date | None = None) -> list[SalesRecord]:
    end_date = reference_date or date.today()
    start_date = end_date - timedelta(days=59)
    rng = random.Random(RANDOM_SEED)
    records: list[SalesRecord] = []
    for day_offset in range(60):
        sale_date = start_date + timedelta(days=day_offset)
        for product_index, product in enumerate(PRODUCTS):
            if product.pattern == "weekend_peak":
                quantity = 20 + (8 if sale_date.weekday() >= 5 else 0) + rng.uniform(-2, 2)
            elif product.pattern == "upward_trend":
                quantity = 10 + (0.18 * day_offset) + rng.uniform(-1.5, 1.5)
            else:
                quantity = 14 + rng.uniform(-2, 2)
            sold_at = datetime.combine(
                sale_date,
                time(hour=10 + product_index, minute=0, second=0, microsecond=7),
            ).strftime("%Y-%m-%d %H:%M:%S.%f")
            records.append(SalesRecord(product.sku, sale_date, sold_at, round(max(quantity, 0.01), 2)))
    return records


def dry_run_plan(reference_date: date | None = None) -> dict[str, object]:
    today = reference_date or date.today()
    return {
        "api_base_url": os.environ.get(API_BASE_ENV, DEFAULT_API_BASE),
        "products": [
            {
                "product": product_payload(product),
                "supplier_quote": {
                    "supplier": DEMO_SUPPLIER_NAME,
                    "product_sku": product.sku,
                    "unitPrice": product.purchase_price,
                    "availableQuantity": 1000,
                    "leadTimeDays": product.lead_time_days,
                    "quoteDate": today.isoformat(),
                    "validUntil": (today + timedelta(days=30)).isoformat(),
                },
            }
            for product in PRODUCTS
        ],
        "sales": [
            {
                "product_sku": record.product_sku,
                "sale_date": record.sale_date.isoformat(),
                "quantity": record.quantity,
            }
            for record in generate_sales_history(today)
        ],
        "note": "The sales REST API cannot back-date sales; use --sql to print historical INSERT statements.",
    }


def api_request(base_url: str, token: str, method: str, path: str, payload: object | None = None) -> object:
    body = None if payload is None else json.dumps(payload).encode("utf-8")
    request = Request(
        f"{base_url.rstrip('/')}{path}",
        data=body,
        method=method,
        headers={
            "Accept": "application/json",
            "Authorization": f"Bearer {token}",
            **({"Content-Type": "application/json"} if body is not None else {}),
        },
    )
    try:
        with urlopen(request, timeout=30) as response:
            response_body = response.read()
    except HTTPError as error:
        detail = error.read().decode("utf-8", errors="replace")
        raise RuntimeError(f"{method} {path} failed with HTTP {error.code}: {detail}") from error
    except URLError as error:
        raise RuntimeError(f"{method} {path} could not reach the backend: {error.reason}") from error
    if not response_body:
        return None
    return json.loads(response_body)


def find_or_create_products(base_url: str, token: str) -> dict[str, int]:
    existing = api_request(base_url, token, "GET", "/products")
    if not isinstance(existing, list):
        raise RuntimeError("GET /products returned an unexpected response.")
    by_sku = {str(item.get("sku", "")).casefold(): item for item in existing if isinstance(item, dict)}
    product_ids: dict[str, int] = {}
    for product in PRODUCTS:
        found = by_sku.get(product.sku.casefold())
        if found is None:
            found = api_request(base_url, token, "POST", "/products", product_payload(product))
            print(f"Created demo product: {product.name}", file=sys.stderr)
        else:
            print(f"Skipped existing demo product: {product.name} ({product.sku})", file=sys.stderr)
        if not isinstance(found, dict) or not isinstance(found.get("id"), int):
            raise RuntimeError(f"The backend did not return an ID for {product.name}.")
        product_ids[product.sku] = found["id"]
    return product_ids


def find_or_create_supplier(base_url: str, token: str) -> int:
    suppliers = api_request(base_url, token, "GET", "/suppliers")
    if not isinstance(suppliers, list):
        raise RuntimeError("GET /suppliers returned an unexpected response.")
    supplier = next(
        (item for item in suppliers if isinstance(item, dict) and item.get("name") == DEMO_SUPPLIER_NAME),
        None,
    )
    if supplier is None:
        supplier = api_request(base_url, token, "POST", "/suppliers", supplier_payload())
        print(f"Created demo supplier: {DEMO_SUPPLIER_NAME}", file=sys.stderr)
    else:
        print(f"Skipped existing demo supplier: {DEMO_SUPPLIER_NAME}", file=sys.stderr)
    if not isinstance(supplier, dict) or not isinstance(supplier.get("id"), int):
        raise RuntimeError("The backend did not return an ID for the demo supplier.")
    if supplier.get("active") is False:
        raise RuntimeError("The existing AI demo supplier is inactive; activate it before seeding quotes.")
    return supplier["id"]


def ensure_supplier_quotes(base_url: str, token: str, supplier_id: int, product_ids: dict[str, int]) -> None:
    today = date.today()
    for product in PRODUCTS:
        product_id = product_ids[product.sku]
        query = urlencode({"productId": product_id})
        quotes = api_request(base_url, token, "GET", f"/supplier-quotes?{query}")
        if not isinstance(quotes, list):
            raise RuntimeError(f"GET /supplier-quotes?productId={product_id} returned an unexpected response.")
        if any(
            isinstance(quote, dict)
            and quote.get("supplierId") == supplier_id
            and quote.get("productId") == product_id
            and quote.get("stale") is not True
            for quote in quotes
        ):
            print(f"Skipped existing lead-time quote for {product.name}", file=sys.stderr)
            continue
        payload = quote_payload(product, supplier_id, product_id, today)
        api_request(base_url, token, "POST", "/supplier-quotes", payload)
        print(f"Created {product.lead_time_days}-day lead-time quote for {product.name}", file=sys.stderr)


def sql_decimal(value: Decimal) -> str:
    return format(value.quantize(Decimal("0.0001"), rounding=ROUND_HALF_UP), "f")


def generate_sales_sql(
    shop_id: int,
    product_ids: dict[str, int],
    records: list[SalesRecord],
) -> str:
    if shop_id < 1:
        raise ValueError("shop_id must be positive.")
    lines = [
        "-- AI demo history. Generated from the backend's existing sales and sale_items schema.",
        "-- POST /api/v1/sales cannot back-date soldAt; this SQL adds historical rows for demo use.",
        "START TRANSACTION;",
    ]
    for record in records:
        product = PRODUCT_BY_SKU[record.product_sku]
        product_id = product_ids[product.sku]
        quantity = Decimal(str(record.quantity))
        unit_price = Decimal(str(product.selling_price))
        total = (quantity * unit_price).quantize(Decimal("0.0001"), rounding=ROUND_HALF_UP)
        sold_at = record.sold_at
        lines.extend(
            [
                "INSERT INTO sales "
                "(shop_id, sold_at, total_amount, subtotal, discount_amount, tax_rate, tax_amount, payment_method)",
                f"SELECT {shop_id}, '{sold_at}', {sql_decimal(total)}, {sql_decimal(total)}, "
                f"0.0000, 0.0000, 0.0000, '{DEMO_PAYMENT_METHOD}'",
                "WHERE NOT EXISTS (",
                "  SELECT 1 FROM sales",
                f"  WHERE shop_id = {shop_id} AND sold_at = '{sold_at}' AND payment_method = '{DEMO_PAYMENT_METHOD}'",
                ");",
                "SET @demo_ai_sale_id = (",
                "  SELECT id FROM sales",
                f"  WHERE shop_id = {shop_id} AND sold_at = '{sold_at}' AND payment_method = '{DEMO_PAYMENT_METHOD}'",
                "  ORDER BY id DESC LIMIT 1",
                ");",
                "INSERT INTO sale_items "
                "(shop_id, sale_id, product_id, line_number, quantity, unit, unit_price, line_total, unit_cost_at_sale)",
                f"SELECT {shop_id}, @demo_ai_sale_id, {product_id}, 1, {sql_decimal(quantity)}, "
                f"'{product.unit}', {sql_decimal(unit_price)}, {sql_decimal(total)}, "
                f"{sql_decimal(Decimal(str(product.purchase_price)))}",
                "FROM DUAL",
                "WHERE @demo_ai_sale_id IS NOT NULL AND NOT EXISTS (",
                "  SELECT 1 FROM sale_items",
                f"  WHERE shop_id = {shop_id} AND sale_id = @demo_ai_sale_id AND product_id = {product_id} "
                "AND line_number = 1",
                ");",
            ]
        )
    lines.append("COMMIT;")
    return "\n".join(lines) + "\n"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--dry-run", action="store_true", help="print generated product and sales data without API calls")
    mode.add_argument("--sql", action="store_true", help="create products and quotes, then print historical sales SQL")
    args = parser.parse_args(argv)
    if args.dry_run:
        print(json.dumps(dry_run_plan(), indent=2))
        return 0

    token = os.environ.get(TOKEN_ENV, "").strip()
    if not token:
        parser.error(f"Set {TOKEN_ENV} to a valid Spring backend bearer token.")
    base_url = os.environ.get(API_BASE_ENV, DEFAULT_API_BASE).rstrip("/")
    product_ids = find_or_create_products(base_url, token)
    supplier_id = find_or_create_supplier(base_url, token)
    ensure_supplier_quotes(base_url, token, supplier_id, product_ids)

    if not args.sql:
        print(
            "The sales API cannot back-date sales. Re-run with --sql to print historical INSERT "
            "statements for the backend's sales and sale_items tables.",
            file=sys.stderr,
        )
        return 0

    current_user = api_request(base_url, token, "GET", "/auth/me")
    if not isinstance(current_user, dict) or not isinstance(current_user.get("shopId"), int):
        raise RuntimeError("GET /auth/me did not return a shopId for the authenticated owner.")
    print(generate_sales_sql(current_user["shopId"], product_ids, generate_sales_history()))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
