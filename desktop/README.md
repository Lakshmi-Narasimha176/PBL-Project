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

The integrated Settings workspace loads and saves shop profile fields through the authenticated backend; appearance and display preferences remain explicitly session-local prototype controls.

The signed-in Overview and Purchases workspaces also use authenticated backend data. Overview supports 7-, 30-, and 90-day sales/purchase charts. Purchases supports draft creation, ordering, partial/full receiving, payment updates, cancellation, and optional batch/expiry details when receiving stock.

### Purchase invoice OCR

In **Purchases**, choose **Create from invoice OCR** and select a PDF or raster image. OCR runs locally in English; at most five PDF pages or image frames are processed, with a 20 MB file limit and image-dimension limits. The file picker includes PNG, JPEG, BMP, GIF, TIFF, WebP, PSD, PNM, and TGA, plus an all-files option for any other format decoded by the installed Java ImageIO readers. TIFF and other multi-frame images are limited to the first five frames.

OCR results are suggestions. The owner must match the supplier and each product, review/edit the invoice number, date, quantities and purchase prices, then confirm creation. An exact supplier/product name match is only preselected for review. The backend rejects duplicate shop/supplier/invoice-number identities; it also rejects repeat invoice-file uploads. The original supported PDF/JPEG/PNG is sent to the authenticated invoice endpoint; other recognized image formats are packaged as a PDF before upload. The backend validates file content and encrypts the stored invoice. Creating the purchase creates a draft only; stock changes only after the owner separately records receipt.

The Windows Tess4J runtime and English OCR data are supplied through Maven dependencies. On macOS/Linux, package and verify the matching Tesseract/Leptonica native libraries and English `tessdata` with the desktop distribution. OCR accuracy depends on the scan and invoice layout; unsupported or ambiguous lines need manual entry. The recognizer intentionally parses only conservative table rows and does not infer tax, discounts, or product creation.

## Billing prototype

Select **Sales** in the signed-in desktop app to use authenticated shop products and the backend sales API. Billing loads active inventory, validates quantities against loaded stock, requires an explicit tax percentage, sends a flat discount amount, and uses persisted sales data for invoices. Sales history is authenticated and paginated. Ambiguous sale outcomes lock the cart until history is reviewed. The separate Billing prototype launcher still uses local sample products for UI demonstration only.

Invoices use persisted sale lines and totals. The backend accepts a single explicit tax percentage per sale; it does not currently store per-product tax rates. Printing uses A4 pages with item rows split across pages when needed. For PDF output, choose a system PDF printer (for example, Microsoft Print to PDF) in the print dialog when available.

Billing calculation tests are included in the JavaFX Maven project's normal test suite:

```powershell
mvn -f desktop/pom.xml test
```

## Analytics dashboard prototype

The standalone analytics launcher uses deterministic mock products and 90 days of sample sales/purchase records. It provides date/category/product filters, sales and purchase trends, summary metrics, product profit/loss analysis, fast/slow movers, inventory valuation, and illustrative stock/expiry risk indicators. JavaFX Charts is used for the sales/purchase, product-profit, and inventory-category charts. Nothing is loaded from or saved to the backend or database.

Metric formulas, date-window behavior, movement thresholds, inventory valuation, and sample-risk rules are documented in [ANALYTICS-METRICS.md](./ANALYTICS-METRICS.md).

The desktop client never connects directly to MySQL. The standalone analytics, supplier-management, and notifications launchers described here are separate mock-data prototypes; they do not represent the backend-integrated workspaces in the signed-in application.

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
