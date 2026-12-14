# Deploy the AI service on Render

1. In Render, select **New**, then **Blueprint**.
2. Connect this repository and deploy the Blueprint from `render.yaml`.
3. After the `smartstock-ai` service is live, check `https://<ai-service>.onrender.com/health`.
4. In the Spring Boot backend service's Render environment settings, set:
   - `AI_SERVICE_URL` to the AI service's public base URL, with no trailing slash and no `/health` or `/api` path.
   - `AI_REQUEST_TIMEOUT` to `45s`.
5. Save the settings and redeploy the backend.

Free Render services sleep when idle and can take 30 to 60 seconds to wake. The default 8-second AI request timeout can therefore cause a 503 during wake-up. Open the AI service's `/health` URL before a demo to wake it.

## Local fallback

From the repository root, run:

```sh
cd ai-service && python scripts/demo_ai.py
```
