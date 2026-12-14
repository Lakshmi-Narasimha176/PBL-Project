import contextlib
from datetime import date
import io
import json
import unittest
from unittest.mock import patch

from scripts.seed_demo_ai_data import (
    PRODUCTS,
    generate_sales_history,
    generate_sales_sql,
    main,
)


class SeedDemoAiDataTests(unittest.TestCase):
    def test_sales_history_is_repeatable_and_has_three_distinct_60_day_patterns(self):
        reference_date = date(2026, 12, 13)
        first = generate_sales_history(reference_date)
        second = generate_sales_history(reference_date)

        self.assertEqual(first, second)
        self.assertEqual(len(first), 180)
        self.assertEqual({record.product_sku for record in first}, {product.sku for product in PRODUCTS})
        for product in PRODUCTS:
            records = [record for record in first if record.product_sku == product.sku]
            self.assertEqual(len(records), 60)
            self.assertEqual(records[0].sale_date, date(2026, 10, 15))
            self.assertEqual(records[-1].sale_date, reference_date)

        basmati = [record for record in first if record.product_sku == "DEMO-AI-BASMATI"]
        weekday_mean = sum(record.quantity for record in basmati if record.sale_date.weekday() < 5) / sum(
            record.sale_date.weekday() < 5 for record in basmati
        )
        weekend_mean = sum(record.quantity for record in basmati if record.sale_date.weekday() >= 5) / sum(
            record.sale_date.weekday() >= 5 for record in basmati
        )
        self.assertGreater(weekend_mean - weekday_mean, 6)

        sunflower = [record for record in first if record.product_sku == "DEMO-AI-SUNFLOWER"]
        self.assertGreater(sunflower[-1].quantity, sunflower[0].quantity + 7)
        toor_dal = [record for record in first if record.product_sku == "DEMO-AI-TOOR"]
        self.assertTrue(all(12 <= record.quantity <= 16 for record in toor_dal))

    def test_dry_run_prints_data_without_requesting_a_token_or_calling_the_backend(self):
        output = io.StringIO()
        with patch.dict("os.environ", {}, clear=True), contextlib.redirect_stdout(output):
            self.assertEqual(main(["--dry-run"]), 0)

        plan = json.loads(output.getvalue())
        self.assertEqual(len(plan["products"]), 3)
        self.assertEqual(len(plan["sales"]), 180)
        self.assertEqual(plan["products"][0]["product"]["openingStock"], 120)
        self.assertEqual(plan["products"][0]["supplier_quote"]["leadTimeDays"], 6)
        self.assertIn("cannot back-date", plan["note"])

    def test_sql_contains_idempotent_inserts_for_existing_sale_tables(self):
        sql = generate_sales_sql(
            shop_id=4,
            product_ids={product.sku: index for index, product in enumerate(PRODUCTS, start=1)},
            records=generate_sales_history(date(2026, 12, 13))[:1],
        )
        self.assertIn("INSERT INTO sales", sql)
        self.assertIn("INSERT INTO sale_items", sql)
        self.assertIn("WHERE NOT EXISTS", sql)
        self.assertIn("unit_cost_at_sale", sql)
        self.assertIn("AI_DEMO", sql)


if __name__ == "__main__":
    unittest.main()
