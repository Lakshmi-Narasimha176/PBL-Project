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
- **MySQL 8**: Stores shop-scoped operational records (products, inventory movements, sales, purchases, suppliers, and owner-configured festival event occurrences). Schema migrations are versioned with Flyway; V11 adds the shop-scoped event calendar and product associations.
- **FastAPI AI Service (Python 3.12)**: Analytical and predictive computation service implementing the Context-Aware Procurement Intelligence (CAPI) framework. It performs purely in-memory analytics using Pandas, NumPy, and Scikit-learn, and has zero direct database access.

## CAPI Framework & Current Procurement Behavior

The CAPI research framework defines the target optimization objective:

$$\min J = \alpha C_p + \beta C_h + \gamma C_s + \delta C_w$$

Where:
- $C_p$: Direct procurement cost ($\text{purchase\_price} \times \text{quantity}$).
- $C_h$: Holding cost ($\text{holding\_rate} \times \text{purchase\_price} \times \text{post\_order\_stock}$).
- $C_s$: Stockout and lost-sales penalty for expected unmet demand.
- $C_w$: Perishable expiry and wastage cost.
- $\alpha, \beta, \gamma, \delta$: Configurable objective weights.

The live endpoint currently uses a fixed-threshold fallback when sales history is insufficient, a forecast/lead-time quantity when enough observations are available, available-budget bounds, and evidence-backed event uplift for overlapping days. The weighted cost equation and quantitative comparison against the baselines are not yet connected to the live endpoint.

### Context-Aware Extension Points
A decoupled interface (`ContextAwareExtensionPoints`) reserves extension boundaries for:
- Local market prices
- Seasonal demand
- Indian festivals and regional calendars
- Weather risk factors
- Supplier lead times and reliability
- Product shelf life and expiry
- Available working capital

### Festival context currently connected

- Owners enter each event occurrence and its dates in the React event workspace; regional matching uses the configured state and city fields.
- Historical analysis compares matching event-period daily quantities with the 28-day pre-event baseline and requires at least two valid occurrences per product.
- Date boundaries use India Standard Time for the configured shop calendar.
- An evidence-backed uplift is passed from Spring Boot to FastAPI only for event days overlapping the requested horizon and supplier lead time. Missing or insufficient history does not produce an event factor.
- The event quantity shown to the owner is historical incremental demand, not an order recommendation; current stock, open orders, cost optimization, crop seasons, and regional event-date catalogs remain future work.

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
