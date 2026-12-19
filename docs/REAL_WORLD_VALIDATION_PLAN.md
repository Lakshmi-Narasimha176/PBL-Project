# Real-world forecast and festival validation

**Status:** Indian kirana sales history remains unavailable. `docs/local-retailer-daily-data-template.csv` contains only its header. FreshRetailNet-50K is proxy grocery evidence. A public historical AGMARKNET sample was evaluated for market prices; see the report and limitations below. Unit and integration tests do not establish commercial accuracy.

## Market-price forecasts

The UI and API currently describe the market-price output as a bounded trend projection and explicitly mark it unvalidated. To evaluate it, collect dated observations with at least:

`commodity, market_id, market_name, state, observation_date, price, unit, source, source_record_id`

Keep each source's price definition (for example, AGMARKNET modal mandi price versus a retailer supplier quote) distinct. Do not combine different units, market identities, or price definitions into one series. Retain source dates and revisions so each forecast origin can use only information that was available then.

For each commodity-market series, create rolling-origin holdouts for 7-, 14-, and 30-day horizons. Compare the current method with a last-observation baseline and a seasonal historical baseline. Report per-series and aggregate MAE, median absolute error, WAPE where the denominator is nonzero, signed bias, and directional accuracy. Define the operational price-increase threshold with participating retailers before scoring; then report precision, recall, false-positive rate, and calibration for that threshold. Show sample counts, missing/stale dates, and results by commodity, market, and horizon. Do not label a short-lived jump a genuine increase without a predeclared persistence rule and a later-observation window.

No accuracy result should be published until a held-out future period has elapsed and actual observations exist for the same matched commodity, market, unit, and horizon. Market import credentials and source access are also required for automated collection; neither makes a forecast accurate by itself.

### Historical public sample

`ai-service/scripts/validate_market_prices.py` evaluates the production CAPI projection against exact-date 7/14/30-day holdouts, last observation and weekday baselines. CSV input requires `state,district,market,commodity,date,price,unit,source`; `variety,grade` are optional. For the India Mandi parquet format install the optional `duckdb` package in the evaluation environment and run:

```text
python scripts/validate_market_prices.py --input mandi_daily_2025.parquet --output evaluation.json
```

The reproducible sample used the [pinned public compilation](https://huggingface.co/datasets/DHIVAKARNAIDUSUNKARI/mandi-india-daily-prices-2001-2026/tree/62ad5b49bc00c60b6303ddf3d74ea0718addb59b/data/mandi_daily_by_year), `mandi_daily_2025.parquet`, SHA-256 `65a848dfc4be3f84a911e5375abfa5d67481cf547c6a9ae382932d9166bb5e93`. Original provider: Directorate of Marketing and Inspection, Ministry of Agriculture and Farmers Welfare, Government of India, [Variety-wise Daily Market Prices Data of Commodity](https://data.gov.in/resource/variety-wise-daily-market-prices-data-commodity), [Government Open Data License India](https://data.gov.in/Godl). The compilation is transformed by a third party. Its price columns have no explicit unit field; the evaluation assumes INR per quintal for the five selected commodities. Verify units against the original records before using price errors for decisions.

The script selects the most frequently observed market, variety and grade for each of Onion, Tomato, Potato, Wheat and Rice, requiring at least 60 dates. It samples origins every seven calendar days and scores only when an observation exists on the exact target date. Duplicate records within a series and date use their median. Selection uses coverage across the input file, which can introduce selection bias. The selected series run from January 1 to November 5, 2025. The published [2025 evaluation](market-forecast-evaluation-2025.json) contains per-series and aggregate results; it does not validate live provider access or shop procurement outcomes.

## Demand forecasts and procurement outcomes

Use `docs/LOCAL_RETAIL_VALIDATION.md` and `ai-service/scripts/validate_local_retail.py` for authorized, anonymized daily shop-product sales and 7/14/30-day leakage-safe holdouts. Record full-day availability accurately because stockouts censor observed demand. Review per-shop-product results and uncensored test coverage; never rely on a single pooled score.

For festival analysis, add a separately governed event reference containing event identity, locality/state, source and source revision, observed/official date range, event category, and whether dates are tentative. Link event periods to the same shop-product sales histories. Compare event demand against a predeclared, seasonally and weekday-matched non-event baseline; report event occurrences and store/product coverage. Separate day-level uplift from pre-event stocking and post-event effects. Require multiple actual occurrences before treating a product association or uplift as stable; otherwise label it insufficient history. Do not manufacture uplift from the calendar alone.

For procurement utility, preserve the anonymized decision snapshot and eventual outcome described in `LOCAL_RETAIL_VALIDATION.md`. Predefine cost weights for stockouts, expiry/waste, excess inventory and purchases, and compare recommendations against the shop's actual policy or baseline. Report paired shop-level outcomes and supplier sample sizes; recommendations remain decision support until this evaluation is complete.

## Festival date and locality audit

The current importer uses `api.dharun.dev`. Its documentation says dates are computed from panchang rules, lunar festivals are reckoned at New Delhi, and Islamic dates use a tabular calendar marked expected. This source is suitable as a candidate calendar, not an authoritative universal holiday list. Compare each imported event with the applicable state/UT government notification or gazette and, for observance dates not specified by that notice, a locality-appropriate calendar source. Record both source dates and the resolution rather than silently overwriting disagreements. Mark moon-sighting dates tentative until confirmed.

Validate national, state, and local scopes separately. Include regional names/aliases, events that span multiple days, and observances that differ by region (for example, Naraka Chaturdashi versus Lakshmi Puja dates). The current importer stores the provider's single date as both event start and end; it does not infer multi-day duration. Imported event/product links are suggestions from tags and a small hand-maintained association map. Review those links with participating shop owners; a calendar match must not itself create forecast uplift.

Useful source references for the audit:

- [Festival provider documentation](https://api.dharun.dev/docs/festivals) — states its date methodology, New Delhi reckoning, and expected Islamic dates.
- [Government of India, DoPT 2027 holiday memorandum](https://cdnbbsr.s3waas.gov.in/s3kv05c620bb840f3c37721275743f5e1a/uploads/2026/12/2026120276.pdf) — explains that some dates are Delhi-specific, state committees select local holidays, and moon-sighting dates can change.
- [IIRS/ISRO holiday calendar](https://www.iirs.gov.in/holidaycalender) — publishes a 2027 calendar and notes moon-dependent dates.
- [Andhra Pradesh High Court 2027 calendar](https://aphc.gov.in/docs/notification_1795678100_0.pdf) — illustrates state/local variations and multi-day court vacation ranges; it is not a substitute for each state's general government order.

### Karnataka 2027 state reference

The dated Government of Karnataka DPAR Notification-I, No. DPAR 12 HHL 2026, dated 21 November 2026, states that its general holidays apply throughout Karnataka. Its Notification-II separately lists public holidays under the Negotiable Instruments Act. The notification is the state-wide comparison source for 2027, not a festival calendar for every shop. The published copy is available [here (Notification-I and II, PDF)](https://ifxng3igsmvptlcs.public.blob.vercel-storage.com/doc/event/9469e62f-8de5-4ce4-baf6-5708555fa22e-ejsljCw0eXMBVvZxnjOE2upt6z4Z6o.pdf).

| Karnataka 2027 state-wide date | Notified name |
| --- | --- |
| 15 Jan | Makara Sankranti / Uttarayana Punya Kala |
| 26 Jan | Republic Day |
| 6 Mar | Maha Shivaratri |
| 10 Mar | Khutub-E-Ramzan* |
| 26 Mar | Good Friday |
| 7 Apr | Ugadi |
| 14 Apr | Dr. B.R. Ambedkar Jayanthi |
| 1 May | May Day |
| 17 May | Bakrid* |
| 16 Jun | Last Day of Moharam* |
| 4 Sep | Varasiddhi Vinayaka Vrata |
| 29 Sep | Mahalaya Amavasye |
| 2 Oct | Gandhi Jayanthi |
| 15 Oct | Valmiki Jayanthi |
| 28 Oct | Naraka Chaturdashi |
| 30 Oct | Deepavali |
| 1 Nov | Kannada Rajyosthava |
| 16 Nov | Kanakadasa Jayanthi |

The notification additionally calls out Kail Muhuruth (3 Sep), Tula Sankramana (18 Oct), and Huthri (13 Dec) as **Kodagu District only** local holidays. Do not attach these to a shop in another district. It also lists selected restricted holidays for state employees; those are not statewide public holidays and must not be imported as such. Its note says Muslim-fraternity holidays can be moved to the observed date. Dates marked * therefore remain tentative in SmartStock and require owner confirmation. Other festival observances that are absent from the general-holiday table must not be inferred from the notification.

The importer now rejects mismatched state lists and locality-restricted rows unless the shop's configured city matches the source locality. For Karnataka shops, recognized 2027 notification names use the DPAR date as the statewide reference, and a conflicting provider date is retained in the owner-review note. Moveable Muslim dates remain explicitly tentative even when the notification supplies a scheduled statewide date. A provider record without explicit locality scope is stored without a city label; the owner-review notice asks the owner to verify date and duration. State-filtered candidates remain suggestions, not official local observance confirmations. Automated tests cover date reconciliation, state match/mismatch, missing scope, explicit Kodagu locality match/mismatch, tentative dates, and source attribution. Unmatched names and other years remain provider-sourced and require audit against the applicable government notice.

## Evidence gate

Do not report “real-world validated” until authorized datasets, provenance, holdout windows, coverage, baselines, metrics, and error analysis are retained with the result. A missing dataset, an unavailable provider, or a successful test suite must be reported as a blocker or software verification only, never as a forecast pass.
