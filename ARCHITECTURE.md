# StockFlow | System architecture and engineering decisions

Proposed implementation for CSE352. Read [data model](DATABASE.md), [HTTP contract](API.md) and [build sequence](TASKS.md) together. The target is one business, one default warehouse, BDT and whole units. Tenants, payment initiation, payroll and statutory filing are outside the semester scope.

## 1. Deployment and ownership

```mermaid
flowchart TD
    UI[React staff application] --> MVC[Security and MVC]
    MVC --> CMD[Application services]
    MVC --> Q[Report queries]
    CMD --> DB[(PostgreSQL)]
    Q --> DB
    DB --> W[Outbox worker]
    W --> PDF[Invoice storage]
    W --> N[Notifications]
    UI --> T[Map tiles]
    CMD --> G[Routing adapter outside checkout]
```

Use Java 21, Spring Boot MVC, Spring Security, Bean Validation, Spring Data JPA, Hibernate, PostgreSQL, Flyway and Maven. Keep a single deployable backend. Shared PostgreSQL transactions let receipt, checkout and refund services commit related records together. Use React, TypeScript, Tailwind, shadcn/ui, Chart.js and Leaflet. Serve built assets and /api from the same origin. A local Vite proxy forwards API traffic during development.

Suggested repository paths are backend/src/main/java/bd/edu/seu/stockflow, backend/src/main/resources/db/migration, backend/src/test, frontend/src/features, frontend/src/shared, infra and docs. Organize each Java module into web, application, domain and persistence packages. Keep HTTP DTOs separate from entities. Expose operations through narrow Java interfaces. Reject repository access across modules in architecture tests.

| Module | Owns | Entry points and dependencies |
|---|---|---|
| identity | Staff, sessions, capabilities | CurrentActor, authorize, revoke. No business dependency |
| catalog and partners | Variants, prices, contacts, address book | Resolve active SKU, get price snapshot, validate customer |
| inventory | Balances, signed movements, counts, transfers | Lock ordered keys, receive, deduct, adjust. Other modules call this writer |
| purchasing | Orders and receipts | Calls partners, inventory and finance |
| sales | Checkout, sale lines, invoice snapshots | Coordinates inventory, finance, dispatch and request keys |
| finance | Payment allocations, credit, expenses | Uses document references and balances. Does not call checkout |
| returns | Inspection and reversal | Reads locked source lines and calls inventory and finance |
| dispatch | Destinations, assignments and rates | Accepts immutable sale reference. Receives return confirmation by ID |
| reporting | Read-only projections, forecasts | JDBC aggregates and DTOs. No balance mutations |
| platform | Audit, outbox, clock, PDF and provider adapters | No dependencies from domain objects to external SDKs |

Use Java records for boundary DTOs, value types for Money and StockKey, and interfaces for DistanceCalculator, ForecastModel and InvoiceRenderer. Inject Clock for reproducible date tests. Prefer explicit domain methods over public setters for stock. Use collections to group cart lines and SQL for large report aggregates.

## 2. Checkout consistency protocol • FR-20

```mermaid
sequenceDiagram
    participant UI as Cashier
    participant S as SalesService
    participant D as PostgreSQL
    participant W as Worker
    UI->>S: Checkout with intent key
    S->>D: Begin and claim key
    alt Already committed with same hash
        D-->>S: Saved response reference
    else New intent
        S->>D: Lock customer and sorted stock rows
        S->>D: Verify prices, stock and credit
        alt Validation or persistence failure
            S->>D: Roll back all writes
            S-->>UI: Stable failure code
        else Valid
            S->>D: Write documents, ledger, outbox and result
            S->>D: Commit
            D-->>W: Committed event available to poll
        end
    end
```

1. Authenticate and check action scope. Normalize duplicate SKU lines before hashing. Reject incompatible duplicate discounts, non-positive quantities and overflow. Resolve the warehouse and require a stable key for each business intent.
2. A non-transactional facade calls a separate proxied public method with @Transactional(rollbackFor = Exception.class). Use READ COMMITTED with explicit row locks. Claim (actor, operation, key) by INSERT ON CONFLICT DO NOTHING RETURNING. Read a conflicting committed row in a subsequent statement, compare normalized payload hash and authorize replay. Changed content yields 409. A failed transaction leaves no claim.
3. For all writers follow one order where applicable: claim, partner, original document headers and lines by ID, variant rows by ID, inventory by (warehouse_id, variant_id), then dependent records. Pre-create inventory rows at SKU setup. Lock customer for all credit changes. Use PESSIMISTIC_WRITE or ordered FOR UPDATE and check results after waiting. Avoid cached availability as authority.
4. Reprice on the server. Validate expected quote/version, aggregate quantities, credit and delivery snapshot. Apply line discounts, allocate invoice discount proportionally, calculate VAT on discounted goods, add fee and subtract payment. BigDecimal HALF_UP for BDT. Keep cost at six decimals. Reject negative totals and excess payment.
5. Persist sale and snapshots, signed movements, payment allocations if positive, invoice, optional pending delivery, audit entry, outbox event and replay reference. Flush constraints. One failure must escape the transaction. Never use REQUIRES_NEW for part of this write set. An invoice sequence gap after rollback is acceptable.
6. Return identifiers after commit. On deadlock or serialization failure retry at most twice with bounded jitter in fresh transactions, using the original key. No automatic retry for validation, credit rejection or shortage. A lost response is recoverable by replay. Do not assume a timeout means rollback.

**Concurrency oracle** — With 10 units and independent requests for 8 and 7, one order succeeds. Final stock is 2 or 3. One invoice, one deduction and no partial rejected sale must exist. Test with a start barrier, distinct connections and committed setup. A synchronized Java method alone cannot coordinate multiple application instances.

## 3. Other write paths

- Purchase states DRAFT → ORDERED → PARTIAL → RECEIVED. Cancel only an unreceived order. Lock the order before enforcing remaining quantity. Receive and update the moving average in one transaction. Freight and discounts are apportioned once across the full order, with per-receipt residuals settled on the last receipt.
- Payment allocation locks the partner and affected documents in ascending ID order. Verify sum of allocations equals payment and all documents belong to that partner. Recompute outstanding values before applying. Never treat a debt collection as another sale.
- A return request has no accounting effect until approval. Lock source lines, cap cumulative approved quantities, calculate net and tax reversals using original values, reduce outstanding first, record remaining refund liability, then inspect goods. Only resalable goods increment stock. A supplier return reduces stock and payable. A linked failed dispatch closes only after all expected goods are accounted for.
- Transfers lock source and destination in the global order. Decrease and increase the same quantity at the source carrying cost. Revalue destination with weighted cost. Physical counts compare a captured version. Changes since count cause a conflict.
- Dispatch states PENDING → ASSIGNED → OUT_FOR_DELIVERY → DELIVERED or FAILED. FAILED → PENDING on reschedule, or RETURNED after approved inspection. Enforce actor, source state and version in one transaction. No transition directly changes inventory.

## 4. Side effects and failure handling

A short polling transaction claims eligible outbox rows with SKIP LOCKED, increments attempts and sets a lease. Render, send or publish outside the transaction. Record success conditionally on lease ownership. Reclaim expired leases. Retry with increasing delays and mark DEAD after five attempts for review. Use a stable document path and atomic file replacement. At-least-once delivery means external consumers also need event deduplication. Keep the notification list available if WebSocket or mail fails.

Generate OpenPDF documents only from committed immutable invoice snapshots. Restrict downloads by ownership. Use ZXing for labels. Keep uploaded images outside web roots, validate decoded type and size, and serve through controlled URLs. No external calls during checkout.

Use Leaflet with visible attribution and a list fallback. Request browser location on user action only. Map search is optional. If using public Nominatim, allow explicit submitted searches only, cache permitted results, identify the client, limit globally to one request per second and never send personal addresses. Use fictional data or a suitable private provider. No bulk tile download. Wrap optional OSRM behind a timeout and show the distance method. Manual approval handles missing data. Review [tile policy](https://operations.osmfoundation.org/policies/tiles/) and [search policy](https://operations.osmfoundation.org/policies/nominatim/) before enabling.

## 5. Analytics and quality

Compute daily boundaries in Asia/Dhaka and persist instants. Aggregate sales and approved returns independently before joining payments. Use net product sales for charts and separately report delivery and tax. Maintain a 28-day calendar including zero days for reorder calculations. With daily demand d, lead L, safety S and position P = available + open incoming, trigger when P ≤ ceil(dL + S). Recommend max(0, ceil(d(L+7)+S) − P). Use configured minimum for insufficient history.

Compare previous-week, four-week mean, weighted 1:2:3:4 and linear trend forecasts. With ≥12 complete weeks, backtest four rolling origins using prior observations only. Clip forecasts at zero. Prefer the baseline on equal MAE. Record cutoff, units and method. Suppress area groups under five orders in shared reports. Attribute returns to the original area snapshot.

## 6. Runtime and operational decisions

| Area | Decision and verification |
|---|---|
| Profiles | local, test, demo and prod. Separate databases and credentials. Synthetic fixtures restricted to demo/test |
| Configuration | SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME, SPRING_DATASOURCE_PASSWORD, STOCKFLOW_ZONE, STORAGE_ROOT, ROUTING_ENABLED and MAIL_ENABLED. Keep local secrets untracked |
| Identity | BCrypt, same-origin server sessions, CSRF on writes, session rotation on login, secure cookies in deployment. Check enabled status and role version each request |
| Logging | Include correlation ID, operation, duration and safe error code. Exclude request bodies, session values, exact locations and payment references |
| Health | Track search and checkout latency, lock waits, rejected sales, overdue events and PDF failures. Restrict operational endpoints |
| Reliability | Back up database and document storage. Restore to an isolated target, replay checks and compare totals. Never test restoration against the live database |
| Performance | 1,000 variants, 10,000 sales, 200 measured requests per scenario, 10 clients. Target p95 search <500 ms and checkout <2 s excluding external services. Report errors separately |

## 7. Implementation references

[Spring transactions](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html) · [JPA locking](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html) · [PostgreSQL locks](https://www.postgresql.org/docs/current/explicit-locking.html) · [Leaflet](https://leafletjs.com/examples/quick-start/)

Validate actual versions through the committed Maven build and frontend lockfile. These are proposed boundaries and acceptance tests, not evidence of a running deployment.
