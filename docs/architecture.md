# System architecture

## Components and ownership

```mermaid
flowchart LR
  D[JavaFX Desktop App] -->|HTTP / JSON via Bearer JWT| J[Spring Boot API]
  W[React + TypeScript Web App] -->|Bearer-authenticated HTTP / JSON| J
  J -->|JPA + Flyway| M[(MySQL 8)]
  J -->|Aggregated shop context HTTP / JSON| A[FastAPI AI Service]
```

- **JavaFX Desktop App**: The presentation and interactive client for shop owners. It connects exclusively to the Java Spring Boot API. It does not connect to MySQL or call the Python AI service directly.
- **React Web App**: The Vite-served browser workspace for shop-owner dashboard and purchase management. It uses the same authenticated Java API and never accesses MySQL directly.
- **Spring Boot Backend**: The authoritative system of record, owning all business workflows, authentication, authorization, transactional boundaries, and database writes.
- **MySQL 8**: Stores shop-scoped operational records (products, inventory movements, sales, purchases, suppliers, and shop-profile details). Schema migrations are versioned with Flyway; V8 adds inventory batches, V9 adds the persistent shop profile, V10–V13 add locality, festivals, market prices and encrypted invoice metadata, V14 snapshots sale costs, V15–V17 restore profile compatibility and add product-scoped festival context and notification types, and V18 allows depleted batches to remain at zero for auditability.
- **FastAPI AI Service (Python 3.12)**: Analytical and predictive computation service implementing the Context-Aware Procurement Intelligence (CAPI) framework. It performs purely in-memory analytics using Pandas, NumPy, and Scikit-learn, and has zero direct database access.

## Procurement recommendations and CAPI status

The proposed CAPI optimization objective is:

$$\min J = \alpha C_p + \beta C_h + \gamma C_s + \delta C_w$$

Where:
- $C_p$: Direct procurement cost ($\text{purchase\_price} \times \text{quantity}$).
- $C_h$: Holding cost ($\text{holding\_rate} \times \text{purchase\_price} \times \text{post\_order\_stock}$).
- $C_s$: Stockout and lost-sales penalty for expected unmet demand.
- $C_w$: Perishable expiry and wastage cost.
- $\alpha, \beta, \gamma, \delta$: Configurable objective weights.

The live recommendation endpoint does not optimize this weighted objective. It currently uses:
1. Fixed reorder threshold baseline.
2. Sales velocity and lead-time baseline.
3. Outstanding ordered/partially received quantities deducted from stock need.
4. An optional shop-wide request budget allocated across products using latest recorded product purchase cost.

The live path does not currently have reliable integrations for local market prices, festival/seasonal calendars, supplier-specific availability/current pricing/lead times, weather, or expiry risk. Shop location exists in the profile but is not connected to a market-data source. Lead time and available budget are optional inputs to a recommendation request; the budget is not persisted. AI suggestions are not converted automatically into purchase records; purchase creation remains a separate user workflow. `ContextAwareExtensionPoints` in `app.services.capi` is an extension interface, not a live input source.

## Batch sales and FEFO

When a product has tracked purchase batches, sales lock those batches within the same shop and product scope as the product stock lock. Saleable batch stock excludes expired batches, and allocation consumes non-expired batches in ascending expiry date, receipt time, and batch ID order (FEFO). A sale can still use unbatched ledger quantity left by legacy or non-batch receipts. Depleted tracked batches remain at zero and are ignored by expiry and wastage exposure. Sale-line COGS currently snapshots the product's current purchase price; it does not yet use the exact cost of each consumed batch.

## Data and Tenant Boundaries

1. **Shop-Level Tenant Isolation**:
   - Every operational and analytical request requires a valid JWT bearer token.
   - The authenticated `ShopOwnerPrincipal` is extracted from the verified token claims on the server. Client-provided shop IDs are never trusted as authorization scopes.
   - Spring Boot queries only products and sales belonging to `principal.shopId()`.
2. **AI Data Boundary**:
   - Python receives only minimal, anonymized, aggregated product summaries and daily demand totals.
   - Customer identities, profiles, passwords, tokens, and secrets are strictly excluded from AI payloads.
   - Python has no database credentials and never writes to MySQL.
3. **Resilience & Graceful Degradation**:
   - If the AI service is unavailable or times out (configurable via `smartstock.ai.request-timeout`, default 8s), the Java backend returns actionable errors and the desktop application displays clear status notices while all core inventory and product features remain fully operational.
