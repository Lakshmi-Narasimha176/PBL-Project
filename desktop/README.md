# SmartStock Desktop

The Windows desktop client is a standalone JavaFX Maven project. It uses Java 17 source compatibility and JavaFX 26; run it with JDK 26.

From the repository root, build and test with:

```powershell
mvn -f desktop/pom.xml clean test
```

Start the application with:

```powershell
mvn -f desktop/pom.xml javafx:run
```

The backend base URL defaults to `http://localhost:8080`. Override it with the `SMARTSTOCK_API_BASE_URL` environment variable or the `smartstock.api.base-url` system property. The desktop polls `/api/v1/health` asynchronously and sends registration and login requests to the Spring Boot API. Access tokens stay in memory, are attached to authenticated requests, and are cleared on logout or an unauthorized response. Tokens are not persisted to disk or displayed in the UI.

Before starting the backend, set its `SMARTSTOCK_JWT_SECRET` to a private Base64-encoded random key of at least 32 bytes; the API refuses to start without one. See the repository README and `.env.example` for local configuration guidance.

After signing in, use **Products & inventory** to search and manage shop products, review current stock and movement history, record reasoned stock adjustments, and deactivate products without removing their history. Purchase price is required for new or edited products; selling price is optional and is never defaulted. Product creation records an opening-stock movement, including a zero-quantity opening.

The desktop client never connects directly to MySQL. Sales, purchases, supplier workflows, AI functionality, backend process management, and installers are not part of this milestone.
