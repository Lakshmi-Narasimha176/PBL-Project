# Selective release-branch reconciliation

**Target:** `release/smartstock-rc-2026-12-14`\n**Starting release revision:** `4a8eacaceb80e225a521220ab667a2b484e1ebf3`\n**Integration revision reviewed:** `408f7320d1ada701095886ed3ae24247bf31fe7d`

The release and integration histories diverged. `408f732` sits on an integration branch that also renumbers/replaces database migrations and changes sales/returns, AI, procurement, and desktop/web behavior. Applying that branch or cherry-picking the whole commit would not be a selective port: its resulting tree deletes release news code and assumes festival provenance columns that do not exist in the release schema.

## Reconciliation decisions

- Ported the compatible CEDA response handling from `408f732` into the release adapter: both legacy and `output.data` response envelopes, flat census state/district rows, provider field aliases, and ISO or `M/d/yyyy` source dates. Added a local HTTP-fixture regression test for the current envelope. Existing release duplicate, validation, source, and shop scoping behavior remains in place.
- Retained the release festival scheduler. It already applies the Karnataka 2027 notification reference, state/locality filtering, uncertainty notes, source attribution, and owner-managed-event protection. The integration festival sync service uses a different import path and fields introduced by migration history not present on release; adding it alongside the existing scheduler risks duplicate/inconsistent events. No unreviewed locality-specific observances were copied.
- The live news feature is already present on release in `ai-service/app/services/news.py`, its tests, FastAPI lifespan startup, backend/news integration, React insights and `docs/NEWS_INTELLIGENCE.md`. The integration tree removes `news.py`, its tests, and that documentation. Kept the release implementation and did not copy those integration deletions.
- Added an anonymized CSV festival-demand holdout runner and synthetic checks for supported uplift, insufficient history and a co-moving control. This does not create field evidence.

## Remaining external validation

No `DATA_GOV_IN_API_KEY` or `CEDA_API_TOKEN` was configured in the execution environment or local deployment environment files. The authenticated Data.gov.in import and a fresh live district price observation therefore cannot be verified here. Repository test fixtures validate importer authentication/response handling and freshness rules only.

The official [AGMARKNET resource catalog](https://data.gov.in/resource/current-daily-price-various-commodities-various-markets-mandi) shows an update on 6 December 2026, while the specific [resource API details page](https://data.gov.in/apis/9ef84268-d588-465a-a308-a864a43d0070) currently says the API for this resource does not exist and asks the user to request API access. A portal API key alone therefore cannot establish a working import until the publisher enables this resource API. The catalog's recent update does not establish fresh per-district observations.

No authorized anonymized shop sales history is present. Festival demand results must remain synthetic software checks until participating shops authorize data collection and provide event-linked daily sales and control products.

No public staging/production host, deployment credentials, domain or TLS configuration is available in the checkout/environment. Deployment and public smoke testing remain blocked on an actual target and its operator configuration; no public deployment is claimed.

