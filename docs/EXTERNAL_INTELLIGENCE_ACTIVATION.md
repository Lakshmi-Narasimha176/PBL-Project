# External intelligence activation gate

The inventory and billing features do not depend on external market data. AGMARKNET-backed market-price synchronization must remain described as optional until this checklist is completed in the target environment.

## Data.gov.in / AGMARKNET

The backend integration is configured through `DATA_GOV_IN_API_KEY` and `DATA_GOV_IN_BASE_URL` and uses the official AGMARKNET resource:

`9ef84268-d588-465a-a308-a864a43d0070`

Activation evidence must include:

1. A secret-manager reference for the issued API key. Never commit the key or put it in an image.
2. A dated authenticated request using a representative state, district, and commodity.
3. A successful authenticated application import with `importedCount > 0` and a database row showing source `data.gov.in AGMARKNET`.
4. The request status, response schema, provider rate-limit behavior, and the exact observation timestamp recorded in the release evidence.

Example provider smoke check (run only with a protected key):

```bash
curl --fail-with-body --get "${DATA_GOV_IN_BASE_URL:-https://api.data.gov.in}/resource/9ef84268-d588-465a-a308-a864a43d0070" \
  --data-urlencode "api-key=${DATA_GOV_IN_API_KEY}" \
  --data-urlencode format=json \
  --data-urlencode limit=1 \
  --data-urlencode 'filters[state]=Karnataka' \
  --data-urlencode 'filters[district]=Bengaluru' \
  --data-urlencode 'filters[commodity]=Tomato'
```

This provider check does not replace an authenticated application import through `POST /api/v1/market-prices/sync-agmarknet`.

## CEDA

CEDA access is not enabled by this repository. Before using CEDA data in a commercial product, obtain written commercial permission or select an alternative provider whose license explicitly permits the intended use, storage, display, and redistribution. Store the agreement or alternative-provider license reference in the release evidence, not in Git.

The CEDA terms currently describe free use as non-commercial and require attribution. A commercial deployment must not infer permission from API availability.

## Outage and recovery evidence

`MarketPriceServiceTest.agmarknetOutageGivesActionableManualFallbackWithoutWritingRecords` runs a local HTTP 503 simulation. It verifies that synchronization returns the manual-entry/CSV fallback and persists no partial records. A production release should additionally record one controlled provider outage/recovery observation, confirming that a later successful sync imports normally.

Run the automated fallback check with:

```bash
mvn -B -ntp -f backend/pom.xml -Dtest=MarketPriceServiceTest test
```

Until the live authenticated import and licensing evidence exist, advertise market intelligence as optional/manual or unavailable—not as an activated provider-backed live feature.
