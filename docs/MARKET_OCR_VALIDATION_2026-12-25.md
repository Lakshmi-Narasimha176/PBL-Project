# Market-price and invoice OCR validation

Validation date: 2026-12-25

## Market-price integration

Completed in code and automated tests:

- AGMARKNET/Data.gov.in request construction includes the configured resource ID, API key, state, district, commodity, pagination, retry handling, and actionable 401/403/404/429/provider-error messages.
- Returned AGMARKNET rows are now rejected unless the commodity matches the requested commodity. If the provider returns state or district fields, those must also match the requested location. This prevents an unrelated commodity or market row from being silently substituted.
- Source attribution, source record identity, original unit (`quintal` for the AGMARKNET modal mandi price), INR currency, source observation date, min/max prices, arrival quantity, and stale-data indicators are retained.
- CEDA matching remains exact for commodity, state, and district IDs; invalid dates, prices, and mismatched provider IDs are rejected.
- Fixture tests cover provider HTTP 503, credential/resource activation HTTP 403, outage-to-recovery import, unrelated commodity/district rejection, CEDA bearer authentication, Bengaluru district matching, output-envelope parsing, slash dates, and stale/fresh response data.

Evidence from this checkout:

- `mvn -q "-Dtest=MarketPriceServiceTest,CedaMarketPriceServiceTest" test` — passed.
- The local validation shell had no `DATA_GOV_IN_API_KEY` or `CEDA_API_TOKEN`; values were not printed or written. A deployment environment may still provide these values independently.
- An unauthenticated live request to the configured Data.gov.in resource on 2026-12-25 returned HTTP 400. This is not evidence of authenticated access or usable AGMARKNET data. The official resource API page must be checked from the credential-owning deployment account: https://data.gov.in/apis/9ef84268-d588-465a-a308-a864a43d0070
- Bengaluru/KR Market live validation, authenticated import, real provider freshness, and live provider outage/recovery remain operator-gated until an activated provider credential and a real response containing the intended market are supplied.

## Invoice OCR end-to-end

Completed in code and automated tests:

- Browser OCR accepts camera-compatible image files and uploaded PDF/image invoices; PDFs are rendered locally for OCR, and the original file is uploaded only after review.
- OCR parsing retains supplier, invoice number/date, quantity, unit cost, discounts, tax, batch/lot, and expiry fields without inventing invalid dates.
- Exact existing-product or SKU matches are high-confidence. Unmatched and ambiguous matches are explicitly marked `QUARANTINED` with low confidence, displayed to the reviewer, and blocked from purchase creation until manually matched or a reviewed new product is created.
- The existing reviewed new-product flow creates a zero-opening-stock catalogue product; receiving the purchase applies the quantity and batch/expiry to inventory.
- Duplicate invoice fingerprints and duplicate encrypted invoice-file hashes return conflict responses. Purchase creation, invoice attachment, receipt, stock movements, and audit notifications are transactional; integration coverage checks persisted rows and rollback behavior.

Evidence from this checkout:

- `npm test -- --run src/api/invoiceOcr.test.ts` — 3 passed.
- `npm run build` — passed.
- `mvn -q "-Dtest=InvoiceOcrServiceTest,InvoiceOcrReviewViewTest,PurchasesViewTest" test` — passed, including generated-image OCR and batch/expiry review coverage.
- `mvn -q "-Dtest=PurchaseMySqlIntegrationTest,InvoiceDocumentServiceTest" test` — passed, including encrypted storage, duplicate protection, owner scoping, purchase receipt, batch creation, and persisted transaction checks.
- Physical camera capture and supplier-format accuracy across real invoices were not performed in this environment because no camera device or capture tool was available. They remain a field/device acceptance test, not a claimed automated result.
