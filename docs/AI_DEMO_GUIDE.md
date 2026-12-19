# AI demo guide

## What the AI does

1. SmartStock's AI runs as a separate Python FastAPI service, apart from the Spring backend.
2. It uses pandas, NumPy and scikit-learn to analyze historical sales.
3. It compares the trailing 7-day mean, weekly seasonal pattern and linear regression on rolling validation.
4. It uses WAPE to choose the best validated model, retaining the baseline when advanced candidates do not pass validation safeguards.
5. That forecast drives the procurement recommendation; every recommendation shows its reason, confidence and model.

## Demo script

1. Wake the AI service by opening its Render `/health` URL; free Render services may need time to start.
2. Open **AI Insights** in SmartStock.
3. Click **Update recommendations**.
4. Expand **Why this model?** on a recommendation to see the selected model and validation comparison.
5. To run the offline fallback from the repository root, use:
   ```sh
   cd ai-service && python scripts/demo_ai.py
   ```

## Troubleshooting

| Symptom | Likely cause and action |
| --- | --- |
| 503 from AI/analytics | The AI service may be asleep, or `AI_SERVICE_URL` on the Spring backend may be wrong. Wake the service and check the URL. |
| “Not enough history” | The product needs at least 14 days of sales for model comparison. |
| Slow first request | Free Render services sleep when idle. Set `AI_REQUEST_TIMEOUT=45s` on the Spring backend. |

## Render settings to set by hand

On the **Spring backend** Render service, set:

| Variable | Value |
| --- | --- |
| `AI_SERVICE_URL` | The AI service's public base URL, such as `https://<ai-service>.onrender.com` (no trailing slash or `/api` path). |
| `AI_REQUEST_TIMEOUT` | `45s` |

Save the variables and redeploy the backend after the AI service has been deployed. Seeding demo records in the database is a separate owner step; preview the seed script with `python scripts/seed_demo_ai_data.py --dry-run` before deciding to apply it.
