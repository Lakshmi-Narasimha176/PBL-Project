# News context for procurement

The FastAPI service collects public RSS headlines at startup and every six hours by default. It retains headline, article URL, source, publication and retrieval timestamps, category and regional classification in SQLite. Configure `NEWS_DATABASE_PATH` to a persistent writable location. `NEWS_COLLECTION_INTERVAL_SECONDS` sets the interval with a minimum of 300 seconds. `NEWS_COLLECTION_ENABLED=false` disables collection.

The configured feeds are [PIB press releases](https://www.pib.gov.in/ViewRss.aspx?lang=1&reg=48) and [ET Agriculture markets](https://agriculture.economictimes.indiatimes.com/rss/markets-and-trade) and [food chains](https://agriculture.economictimes.indiatimes.com/rss/food-and-value-chains). [Krishi Marata Vahini](https://www.krishimaratavahini.kar.nic.in/) is a Karnataka market information portal. No documented news feed was established for it, so the collector does not scrape it. Structured market observations continue through the separate market integrations.

The collector filters food and agriculture headlines, deduplicates by canonical URL or normalized headline, and categorizes supply disruption, shortages, weather, policy, festivals and price changes. It scores matching product terms, publication age and Karnataka relevance. Karnataka-specific headlines are excluded for shops outside Karnataka or without a recognized locality. These keyword rules can miss regional names and Kannada variants.

Only headlines published within seven days are included in recommendations. Feed failures retain previously collected articles until they age out. Each feed has at most two attempts per collection, with a six-second request timeout and a response size limit. Feed status is recorded in the SQLite `feed_status` table. Procurement quantities continue to use the existing inventory, sales, supplier and market calculations. Headlines provide review leads and cannot establish a local price change or alter quantities.

On 2026-12-19, a live collection reached all three configured feeds and stored 19 filtered articles. A collected ET Agriculture headline reached the onion procurement analysis as a contextual signal. This verifies one collection and one analytical path. It does not establish sustained feed availability or a local price change.

## Purchasing opportunity review

The procurement response includes an opportunity assessment alongside the existing suggested quantity. It identifies possible pressure from headline wording, linked historical festival demand and regions mentioned in reporting. Regions mentioned with production terms are candidates for supplier verification. They do not establish the origin of the shop's goods.

The assessment compares recent local observations and checks sales velocity, stock including open orders, quote age and availability, remaining budget and expiry exposure. A review of earlier purchasing requires a pressure signal, a recorded price rise of at least 3% locally or in a historically leading region, a positive existing replenishment quantity, a current affordable quote and stock coverage within seven days of the supplier lead time. Existing expiry exposure blocks this suggestion. A missing budget or quote also blocks it.

The exploratory lead estimate compares daily percentage changes in same-source, unit-converted regional and local series over 90 days. It requires 12 paired days, a correlation of at least 0.65, and an improvement of at least 0.10 over same-day correlation. It searches lags of 1 to 14 days. The region must appear in the headline and match the recorded market area. This estimate has no out-of-sample validation and cannot establish when or whether a price change will reach the shop. If the conditions are not met the estimate is unavailable. The assessment never changes the calculated purchase quantity.

## Verification

Run `python -m pytest tests -q` from `ai-service` for rule and live FastAPI HTTP tests. The live test uses an isolated temporary news store and synthetic observations to compare recommendations before and after a headline is added. It checks that the suggested quantity and reported stock do not change.

With Maven and a JDK available, run `python scripts/verify_opportunity_live.py` from `ai-service` to start an isolated FastAPI process and exercise the Spring Boot application's Java AI client against it. This verifies the HTTP request and response contract using synthetic data. It does not start the full Spring application, MySQL, or a browser, and does not establish live stock or purchase transaction behavior.

Run `npm test -- --run` from `frontend` for the React display tests. These use mocked API responses to check the opportunity evidence, limitations and review-only wording.
