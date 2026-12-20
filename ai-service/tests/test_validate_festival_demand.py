from datetime import date, timedelta

from scripts.validate_festival_demand import evaluate


OCCURRENCES = [date(2024, 5, 3), date(2025, 5, 2), date(2026, 5, 1)]


def fixture_rows(control_increase: bool = False):
    sales = []
    products = ("linked", "control", "new")
    by_product = {product: {} for product in products}
    current = date(2024, 1, 1)
    while current <= date(2026, 12, 31):
        for product in products:
            by_product[product][current] = 10
        current += timedelta(days=1)
    for occurrence in OCCURRENCES:
        by_product["linked"][occurrence] = 20
        by_product["control"][occurrence] = 20 if control_increase else 10
    by_product["new"][OCCURRENCES[-1]] = 10
    for product, observations in by_product.items():
        sales.extend({"shop_id": "shop-a", "product_id": product, "date": day.isoformat(),
                      "quantity": str(quantity), "available": "true"}
                     for day, quantity in observations.items())
    events = []
    for index, occurrence in enumerate(OCCURRENCES):
        products_for_occurrence = ["linked", "control"] if index < 2 else ["linked", "control", "new"]
        for product in products_for_occurrence:
            events.append({"shop_id": "shop-a", "event_key": "festival-a", "occurrence_id": f"year-{occurrence.year}",
                           "product_id": product, "start_date": occurrence.isoformat(),
                           "end_date": occurrence.isoformat(), "is_control": "true" if product == "control" else "false"})
    return sales, events


def test_identifies_festival_uplift_without_control_product_increase():
    sales, events = fixture_rows()
    rows = evaluate(sales, events)
    linked = next(row for row in rows if row["product_id"] == "linked" and row["occurrence_id"] == "year-2026")
    control = next(row for row in rows if row["product_id"] == "control" and row["occurrence_id"] == "year-2026")
    assert linked["status"] == "REVIEW"
    assert linked["usable_prior_occurrences"] == 2
    assert linked["uplift_percent"] == 100
    assert control["status"] == "REVIEW"
    assert control["uplift_percent"] == 0


def test_flags_co_moving_control_and_marks_new_product_insufficient():
    sales, events = fixture_rows(control_increase=True)
    rows = evaluate(sales, events)
    linked = next(row for row in rows if row["product_id"] == "linked" and row["occurrence_id"] == "year-2026")
    new_product = next(row for row in rows if row["product_id"] == "new")
    assert linked["status"] == "REVIEW_MISLEADING_CORRELATION"
    assert new_product["status"] == "INSUFFICIENT_HISTORY"
    assert new_product["usable_prior_occurrences"] == 0
