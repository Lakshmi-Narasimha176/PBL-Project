# Analytics prototype metric definitions

This dashboard is a standalone JavaFX prototype. All records are deterministic mock data generated locally for the 90 calendar days ending on the date shown in the header. The dashboard does not connect to a backend, database, or live shop data. Mock current inventory is internally reconciled as opening stock + sample receipts − net units sold; all quantities are synthetic.

## Date ranges and product filters

Today, 7 days, 30 days, and 90 days use inclusive calendar dates ending on the displayed as-of date. Previous-period KPI comparisons use the immediately preceding range of the same length. Category and product-name/SKU filters apply to the sales, purchase, profit, movement, inventory, and risk views. Category filtering limits which product transactions are included; it does not change the stored mock products or transaction records.

## Sales, costs, and profitability

- **Net sales**: for each completed mock sales line, selling price × (units sold − returned units), less the line discount scaled to the units retained. Returned units and discounts therefore reduce recognized revenue.
- **Total purchases**: purchase transaction quantity × unit purchase cost during the selected range. This represents purchase expenditure and is **not** used as COGS.
- **Cost of goods sold (COGS)**: backend reports use the sale-line cost snapshot, calculated from the exact received lots consumed. The standalone mock dashboard continues to use its synthetic product purchase cost × net units sold (units sold − returned units).
- **Gross profit**: net sales revenue − COGS. It excludes operating expenses and other overhead.
- **Gross margin**: gross profit ÷ net sales × 100. If net sales are zero, margin is zero rather than an undefined value.
- Product margin is calculated from that product's net sales and COGS. Products with no net revenue show a zero margin.

Sales chart points and the sales KPI use the same discounted, return-adjusted lines. Purchase chart points and the purchase KPI use the same purchase transaction amounts. The 30-day chart groups daily data into weeks; the 90-day chart groups it into calendar months.

## Inventory valuation

- **Inventory cost value**: current mock stock quantity × unit purchase cost.
- **Inventory selling value**: current mock stock quantity × current selling price.
- **Potential inventory gross profit**: inventory selling value − inventory cost value. This is an estimate on unsold stock, not realized sales profit.
- **Total stock**: sum of current mock quantities for the filtered products.

## Product movement thresholds

Movement units sold are net of returns. Average daily sales = net units sold during the selected period ÷ inclusive calendar days in that period. Sale frequency is the count of distinct dates with transactions.

- **Fast-moving**: average daily sales of at least **0.40 units/day** (about 12 units per 30 days). Sorted by velocity.
- **Slow-moving**: average daily sales below **0.10 units/day** and the last sale was at least **21 days** ago. A product with no sale in the generated 90-day sample is assigned a 90-day last-sale gap. Sorted by days since last sale.

These are explicit sample-analysis thresholds, not universal retail rules. They are defined in `StockMovementAnalyzer` and are not claimed to be live or predictive.

## Inventory risk rules

All risks are illustrative and use the trailing 90-day net sales velocity for stock coverage, independently of the selected sales chart range. Category and text search still filter which products are considered.

- **Low stock**: current quantity is below the product's configured minimum. Zero stock is Critical; otherwise stock at/below safety stock is High; other below-minimum stock is Medium.
- **Stockout**: estimated days until stockout = current stock ÷ 90-day average daily sales. The safety-stock reorder point is (stock − safety stock, floored at zero) ÷ average daily sales. A reorder point within supplier lead time is High; stockout within supplier lead time is Critical; stockout within lead time plus seven days is Medium. Zero sales velocity is not divided by; no days-to-stockout estimate is emitted.
- **Overstock**: estimated stock cover exceeds 90 days and stock is more than twice the minimum. Cover above 180 days is High; otherwise Medium. Products with zero sales velocity are instead surfaced by the slow-moving rule.
- **Slow-moving inventory**: uses the slow-moving thresholds above. Sixty or more days since the last sale is High; otherwise Medium.
- **Expiry**: sample expiry dates within the next 30 days are included. Expiry in 0–7 days is Critical, 8–14 High, and 15–30 Medium. Expired products are not represented as "approaching expiry".

The risk labels describe fixed rules applied to synthetic sample values. They are not actual stock alerts, supplier advice, or forecasts.
