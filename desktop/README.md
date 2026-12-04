# SmartStock Desktop

The Windows desktop client is a standalone JavaFX Maven project. It uses Java 25 source compatibility and JavaFX 26; run it with JDK 25.

From the repository root, build and test with:

```powershell
mvn -f desktop/pom.xml clean test
```

Start the application with:

```powershell
mvn -f desktop/pom.xml javafx:run
```

Run the billing prototype by itself, without signing in or starting the backend:

```powershell
mvn -f desktop/pom.xml -Djavafx.mainClass=com.smartstock.desktop.billing.BillingPrototypeApplication javafx:run
```

Run the independent analytics dashboard prototype, without signing in or starting the backend:

```powershell
mvn -f desktop/pom.xml -Djavafx.mainClass=com.smartstock.desktop.analytics.AnalyticsDashboardApplication javafx:run
```

The backend base URL defaults to `http://localhost:8080`. Override it with the `SMARTSTOCK_API_BASE_URL` environment variable or the `smartstock.api.base-url` system property. The desktop polls `/api/v1/health` asynchronously and sends registration and login requests to the Spring Boot API. Access tokens stay in memory, are attached to authenticated requests, and are cleared on logout or an unauthorized response. Tokens are not persisted to disk or displayed in the UI.

Before starting the backend, set its `SMARTSTOCK_JWT_SECRET` to a private Base64-encoded random key of at least 32 bytes; the API refuses to start without one. See the repository README and `.env.example` for local configuration guidance.

After signing in, use **Products & inventory** to search and manage shop products, review current stock and movement history, record reasoned stock adjustments, and deactivate products without removing their history. Purchase price is required for new or edited products; selling price is optional and is never defaulted. Product creation records an opening-stock movement, including a zero-quantity opening.

## Billing prototype

Select **Sales** in the desktop sidebar to open the independent JavaFX billing prototype. It uses 24 local sample grocery products, supports name/SKU/ID search and category filtering, and provides a cart, quantity and stock validation, per-product discounts, configurable bill discount, mixed product tax rates, mock Cash/UPI/Card checkout, invoice preview, and JavaFX printing.

The prototype has no database, backend, or payment integration. It does not write sales or inventory changes, and its mock product catalog is separate from the signed-in shop's real inventory. Invoice calculations use `BigDecimal`, round monetary line amounts to two decimal places using HALF_UP, apply product discounts before the bill discount, allocate the bill discount proportionally across discounted lines, and calculate each line's tax using that product's configured tax percentage. Tax totals are grouped by rate on the bill and invoice. For PDF output, choose a system PDF printer (for example, Microsoft Print to PDF) in the print dialog when available.

Billing calculation tests are included in the JavaFX Maven project's normal test suite:

```powershell
mvn -f desktop/pom.xml test
```

## Analytics dashboard prototype

The standalone analytics launcher uses deterministic mock products and 90 days of sample sales/purchase records. It provides date/category/product filters, sales and purchase trends, summary metrics, product profit/loss analysis, fast/slow movers, inventory valuation, and illustrative stock/expiry risk indicators. JavaFX Charts is used for the sales/purchase, product-profit, and inventory-category charts. Nothing is loaded from or saved to the backend or database.

Metric formulas, date-window behavior, movement thresholds, inventory valuation, and sample-risk rules are documented in [ANALYTICS-METRICS.md](./ANALYTICS-METRICS.md).

The desktop client never connects directly to MySQL. Backend sales, purchases, supplier workflows, AI functionality, backend process management, and installers remain outside this frontend prototype.

## Supplier management prototype

Run the independent supplier management UI without signing in or starting the backend:

```powershell
mvn -f desktop/pom.xml -Djavafx.mainClass=com.smartstock.desktop.supplier.ui.SupplierManagementApplication javafx:run
```

The supplier prototype contains mock suppliers and purchase records in memory. It supports searching and filtering, sorted listing, add/edit forms, field validation, deactivation/reactivation, confirmation dialogs, safe deletion of eligible inactive demo entries, and supplier detail/purchase-history dialogs. Refreshing or closing the application resets all changes. No supplier or purchase data is persisted or sent to the backend or database.

## Notifications Centre prototype

Run the independent Notifications Centre without signing in or starting the backend:

```powershell
mvn -f desktop/pom.xml -Djavafx.mainClass=com.smartstock.desktop.notifications.ui.NotificationsCentreApplication javafx:run
```

The Notifications Centre uses illustrative notifications held in memory. It supports combined text/category/severity/read-status filters, newest-first ordering, notification details, summary metrics, marking notifications read, and clearing all sample notifications after confirmation. The examples are demonstration data only and are not generated from actual inventory, supplier activity, AI analysis, or backend services. Changes reset when the application is closed. This prototype is not connected to shared application navigation.
