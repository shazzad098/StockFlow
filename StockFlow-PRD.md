# StockFlow

An Intelligent Inventory, Sales and Location-Based Distribution Management System Using Spring Boot

**Project Proposal and Product Requirements Document**

Southeast University  |  Department of Computer Science and Engineering

CSE352 • Advanced Java Lab • Section 2

Shazzad Haque Prince • Student ID 2023000000104 • 27 December 2026 • Version 1.0

## Project synopsis

StockFlow addresses a common retail problem. A cashier can issue an invoice while another cashier sells the same remaining units. A spreadsheet may record both sales even though the shop can fulfil only one. StockFlow will make each confirmed sale a single, traceable database operation.

### Abstract

The proposed web application will connect purchasing, variant-level stock, point-of-sale billing, payments and delivery in a single Spring Boot application. PostgreSQL will store the business records. Staff will select delivery destinations on an interactive map and view outstanding dispatches by status.

The academic investigation asks whether concurrent checkout requests can preserve stock and invoice consistency under contention and failure. The evaluation will use independent database sessions, deliberately injected failures and reconciliation queries. A secondary investigation will compare simple demand forecasts against a baseline using sales recorded before each prediction date.

### Objectives and evidence

|Objective|Evidence expected at the demonstration|
|---|---|
|Prevent overselling|Two competing requests for 8 and 7 units against 10 units produce exactly one committed sale.|
|Keep records consistent|A forced failure after invoice insertion leaves no sale, payment, invoice or stock change.|
|Support fulfilment|A saved pin appears on the assigned driver's list. Another driver cannot open the same order.|
|Explain stock decisions|A low-stock recommendation shows demand, lead time, safety stock and the calculation used.|

### Reading guide

Pages 3–4 define scope and permissions. Pages 5–10 specify workflows and calculations. Pages 11–14 detail the Java implementation, data model, API and quality targets. Pages 15–17 cover verification, delivery and technical references.

> This is a project proposal and product requirements document. All figures are illustrative inputs or acceptance targets. No implementation or test result is claimed.

## Scope and release priorities

The initial deployment serves one Bangladeshi retail business. It uses BDT, Asia/Dhaka business dates, whole-unit stock and one default warehouse. Staff may sell over the counter or arrange delivery. No customer account is required for a walk-in sale.

### Release plan

|Priority|Included capabilities|
|---|---|
|P0 • Semester core|Authentication, roles, catalogue, supplier and customer records, receiving, stock ledger, POS, invoice PDF, payment records, basic dashboard and concurrency tests.|
|P0 • Map demonstration|Save a destination pin, display permitted locations, assign a driver, update delivery status and retain a text address when the map is unavailable.|
|P1 • Operational features|Returns, expenses, balances, approval history, delivery zones, distance quotes, notifications, reorder suggestions, richer reports, CSV and barcode support.|
|P2 • Extensions|Multiple warehouses, live tracking, road routing, nearby suppliers, sales heatmaps, forecasting, loyalty points, QR verification and scheduled email summaries.|

### Scope boundaries

Payment entries record cash, bank, bKash or Nagad transactions. Staff verify external payments manually. The proposed release will neither initiate transfers nor store payment credentials. VAT is a configurable classroom example. Statutory filing, payroll, marketplace integration and a full accounting ledger are outside scope.

A posted invoice records a sale immediately. Dispatch changes the fulfilment state only. If goods come back, an authorized return creates the reversal. This avoids deducting or restoring stock twice.

### Primary user stories

A cashier needs a single checkout action that can be retried safely after a connection drops. A manager needs to trace each stock change to a receipt, sale, return or correction. A driver needs the current destination without access to the customer's balance or other orders.

> Release rule • A complete P0 workflow and the integrity tests take priority over P1 and P2. Each extension has its own acceptance condition so unfinished work can be reported accurately.

## People, access and navigation

Access decisions belong in the Spring service and API layers. A hidden menu does not enforce authorization. Each request must check the user's role and access to the specific record.

### Permission matrix

|Activity|Admin|Manager|Cashier|Driver|
|---|---|---|---|---|
|Users and system settings|Manage|View own|View own|View own|
|Products and suppliers|Manage|Manage|Read prices¹|None|
|Stock and receipts|Manage|Manage|Read stock|None|
|Customer profiles|Manage|Manage|Sales use|Assigned²|
|Sales and invoices|All|All|Own sales|None|
|Refunds and adjustments|Approve|Approve|Request|None|
|Costs, profit and audit|All|Reports³|None|None|
|Delivery and map|All|Dispatch|Own sales|Assigned²|

¹ Selling prices only. ² Assigned, active deliveries expose the minimum contact and destination fields. ³ Managers may read operational history and profit reports but cannot change access policies.

### FR-01  •  Identity and sessions   /   P0

Admins create staff accounts, assign roles, activate or suspend users and review login history. Users can sign in, sign out, edit their profile and change passwords. A suspended account must lose access on its next request. P1 adds a single-use password reset link with a 15-minute expiry and a generic response for unknown addresses.

### Navigation by task

Cashiers start at POS with search, cart, customer and payment panels. Managers open a dashboard with links to receiving, stock movements, balances, reports and dispatch. Drivers see a mobile list with directions and status controls. Admins also manage user access, delivery rates and shop details.

> Acceptance • A cashier calling a profit endpoint directly receives 403. A driver opening another driver's delivery receives no customer data. The rejected requests are logged without exposing addresses.

## Catalogue, contacts and receiving

### FR-02  •  Products and variants   /   P0

Store name, category, brand, image, description and active state on the product. Each variant has a unique SKU, optional unique barcode, unit, purchase cost, retail and wholesale prices and minimum stock. Search by SKU or name and filter by category, brand and availability. Archive referenced records to preserve invoice history.

|Product|Variant|SKU|Retail BDT|Units|
|---|---|---|---|---|
|Osaka Eco LED Bulb|5 W|OSA-005|90.00|50|
|Osaka Eco LED Bulb|12 W|OSA-012|150.00|40|
|Osaka Eco LED Bulb|18 W|OSA-018|230.00|20|

Selling two 18 W bulbs must reduce OSA-018 to 18 and leave both other variants unchanged. P1 generates printable ZXing barcodes and validates CSV imports in a preview. Report row errors and duplicate SKUs before committing a batch. Exports respect the user's access rights.

### FR-03  •  Trading partners   /   P0

Record supplier company, contact person, phone, email, address and supplied SKUs. Link each receipt and payment to its supplier. Show purchase totals, paid amounts, balance and receipt history. P1 compares promised and actual receipt dates to report on-time delivery rates.

Customers may be retail, wholesale, corporate or walk-in. Registered profiles store contacts, multiple addresses, purchase and payment history, credit limit and optional map pins. Require an identified customer for credit or delivery. P2 awards configurable loyalty points on eligible sales and reverses points on return.

### FR-04  •  Purchase orders and receipts   /   P0

Create a draft with supplier, invoice reference, variants, quantities, prices, discount and freight. Approval marks the order as ordered. Only an actual receipt increases stock. Lock the order lines, reject excess units, record movements and update cost and payable together. Allow partial receipts until the order is filled.

> Acceptance • Receiving 6 of 10 units leaves 4 open. A retry with the same receipt key adds zero units. A second receipt for 4 closes the order. A new receipt for 5 must fail before any write.

## Inventory and checkout

### FR-05  •  Perpetual stock ledger   /   P0

Maintain one inventory row per warehouse and variant. Every change appends a signed movement with actor, timestamp, reason, source document, quantity and resulting balance. Starting stock is an opening movement. The sum of all signed movements must equal the current sellable balance.

|Event|Change|Control|
|---|---|---|
|Receipt or accepted return|Increase|Link the receiving or inspection record.|
|Sale or supplier return|Decrease|Check available quantity under lock.|
|Damage, loss or count variance|Adjust|Require a reason and manager approval. Separate damaged goods from sellable units.|
|Warehouse transfer • P2|Paired entries|Lock both rows in a stable order and post equal opposite quantities under one transfer ID.|

P1 physical counts compare observed units with a time-stamped balance. Reject a stale count if new movements occurred before approval. Recount before posting the difference. Never rewrite the original movement.

### FR-06  •  Point of sale   /   P0

Scan or search a SKU, add lines to a cart, combine duplicates and edit quantities. Select the customer and price tier. Show available stock, discounts, VAT, delivery fee, payment and remaining balance before confirmation. The server recomputes the total and rejects negative prices, non-positive quantities and unauthorized discounts.

The cashier confirms once. The server returns a sale ID, unique invoice number and updated balance. A shortage identifies the affected SKU and preserves the cart for correction. Drafts and cancelled carts never affect stock.

### FR-07  •  Invoice documents   /   P0

Store the shop and buyer details, issue date, SKU descriptions, quantities, prices, tax, discounts, fees, amount paid, outstanding amount and cashier at issue time. Generate a printable PDF from that snapshot after commit. Reprints retain the original number and prices even after catalogue edits.

> Acceptance • A printer or PDF failure leaves the committed sale intact. Reprinting must not generate another invoice, payment or stock movement.

## Payments, returns and margin

### FR-08  •  Settlements and credit   /   P0–P1

Record full, partial or credit sales and supplier payments. Capture method, amount, actor, timestamp and external reference where applicable. Allocate each payment to a document. Reject duplicate references per provider and amounts above the open balance. Under a customer lock, check existing receivables plus new credit against the limit.

P1 adds due dates, overdue filters, customer and supplier statements, payment receipts and a cashbook. Only cash entries affect the cash drawer. Separate sales revenue from cash collected against earlier debts.

### FR-09  •  Returns and refunds   /   P1

Reference the original line and lock it before checking the unreturned quantity. A manager approves the reason, refund and condition. Reduce outstanding debt first, then record any refund owed. Restore resalable units at their original cost. Quarantine damaged units. Supplier returns reduce sellable stock and reverse the related payable or create a supplier credit.

### FR-10  •  Costs and expenses   /   P1

Record rent, salary, utilities, transport, marketing and other expenses with date, category, evidence and approver. Allocate inbound freight and purchase discounts to received goods by line value. Do not expense that freight a second time. Use moving weighted average cost for each warehouse and SKU.

|Worked example|Calculation in BDT|
|---|---|
|Average unit cost|10 units at 150 plus 10 at 170 gives 3,200 ÷ 20 = 160.|
|Net product sales|4 × 230 less 20 line discount and 40 invoice discount = 860.|
|Invoice total|860 + 43 illustrative VAT at 5% + 80 delivery = 983.|
|Amount due|983 less 600 received = 383.|
|Gross product profit|860 less 4 × 160 cost of goods sold = 220.|
|Operating result|220 + 80 delivery income less 50 courier cost and 30 other expenses = 220. VAT is excluded from revenue.|

> Precision • Use BigDecimal, keep six decimals for average cost and round payable amounts to two decimals using HALF_UP. Allocate invoice discounts proportionally after line discounts. Assign the rounding difference to the last eligible line.

## Maps and distribution

### FR-11  •  Location capture   /   P0

Leaflet displays an OpenStreetMap base layer with visible attribution. Staff can drop or move a pin, enter a landmark and save an address. Device location is optional and requested only after a user action. Validate latitude from −90 to 90 and longitude from −180 to 180 as a pair. Save an address snapshot with each delivery.

Display customer and supplier layers with distinct icons and text labels. Filter deliveries by date, district, driver and status. Popups offer permitted details and directions. A list view remains usable if tiles fail. Missing coordinates require manual dispatch and must never default to zero.

### FR-12  •  Delivery lifecycle   /   P0

|Transition|Required action|
|---|---|
|Pending to assigned|Manager confirms the address and selects an active driver.|
|Assigned to out for delivery|Assigned driver accepts pickup. Record time and actor.|
|In transit to delivered|Record confirmation, timestamp and optional note. Close driver access.|
|In transit to failed|Record reason. Dispatch may reschedule or request a return.|
|Failed to returned|Inspect the goods and link an approved return before restoring any sellable units.|

### FR-13  •  Quotes and routing   /   P1–P2

P1 uses Haversine distance from shop to pin as an explicitly labelled straight-line estimate. Apply thresholds before rounding. Up to 2 km costs BDT 50, over 2 through 5 costs 80, over 5 through 10 costs 120 and over 10 through 20 costs 200. Beyond 20 km require a manager quote. Save the rate version and accepted fee.

P2 adds OSRM road routes, nearby suppliers filtered by SKU and optional active-trip tracking. Ask for driver permission, stop tracking at completion and purge raw fixes after 24 hours. Use only synthetic data for classroom routing. A provider outage must leave checkout usable.

> Boundary test • Exactly 5 km costs BDT 80. At 5.001 km the fee is BDT 120. A missing route requires a labelled fallback or an approved manual fee.

## Reporting and business controls

### FR-14  •  Dashboard and reports   /   P0–P1

The dashboard defaults to today in Dhaka time. Display the active date range and last refresh time. Refresh totals after committed writes. Every summary should open the underlying filtered records. Show zero for a valid empty range and a distinct error for unavailable data.

|View|Measures and behaviour|
|---|---|
|Overview • P0|Active products, customers and suppliers, today's sales, monthly net sales, purchases, low and zero stock, pending deliveries.|
|Finance • P1|Expenses, gross profit, operating result, receivables, payables and overdue amounts. Restrict costs and margins to authorized roles.|
|Trends • P1|Chart.js daily sales, monthly revenue, purchases versus sales, profit versus expenses and sales by category or area.|
|Rankings • P1|Top customers by net sales, top SKUs by net units, and active in-stock variants with no sales in the last 30 days.|
|Exports • P1|PDF purchase invoices, payment receipts, delivery challans, partner statements, monthly sales, margin and inventory reports. CSV uses the same filters.|

### FR-15  •  Alerts and scheduled tasks   /   P1

Trigger one low-stock alert when a SKU crosses its threshold and a distinct alert when stock reaches zero. Resolve the alert after replenishment. Send staff the relevant sale and delivery events. A daily Spring job checks overdue balances and prepares a manager summary. P2 adds email and WebSocket updates with a stored notification list as fallback.

### FR-16  •  Audit and verification   /   P1–P2

Record who changed a price, adjusted stock, approved a refund, changed a role or edited a rate. Include time, entity ID, reason and allowed before/after values. Prevent edits through the application. P2 invoice QR codes resolve to a limited verification view with invoice status, date and total, excluding phone and address.

> Acceptance • For the same range and permissions, the sales chart, invoice drill-down and CSV totals agree after discounts and approved returns. Payment collections do not increase sales revenue.

## Demand and location analytics

### FR-17  •  Reorder suggestions   /   P1

For each variant, use the last 28 complete days of net units sold, including zero-sale days. Flag stockout periods as a source of underestimated demand. Let d be average daily units, L supplier lead time in days and S safety stock. Inventory position equals sellable on-hand plus confirmed incoming units still outstanding.

|Decision|Rule and illustrative outcome|
|---|---|
|When to reorder|Trigger at or below ceil(d × L + S). At 5 units/day, 4 days and 10 buffer units, the threshold is 30.|
|How much to order|For a 7-day review cycle, target ceil(d × (L + 7) + S) = 65. With 20 available and 10 incoming, suggest 35 units, never below zero.|
|Insufficient history|Show the configured minimum and a history warning. Require approval before creating a purchase order.|

### FR-18  •  Demand forecasting   /   P2

Predict the next week's sales per SKU. Compare a four-week mean, a weighted mean with weights 1, 2, 3 and 4 from oldest to newest, and a linear trend fitted to earlier weeks. Use the previous week's sales as the baseline. Clip predictions at zero. Report predictions as estimates, not guaranteed demand.

For weekly totals of 10, 12, 14 and 16, the simple mean predicts 13 and the weighted mean predicts 14. If the next actual value is 15, absolute errors are 2 and 1. With at least 12 weeks, evaluate the last four weeks one at a time using only prior data. Report mean absolute error in units and retain the baseline if alternatives do not improve it.

### FR-19  •  Sales heatmap   /   P2

Aggregate net product revenue or order count by the area captured at sale time. Use date, SKU and category filters. Include a legend, an accessible table and an unmapped total. Exclude cancelled drafts and subtract approved returns against the original area. Hide small groups below five orders on shared views.

> Acceptance • Changing a customer's current address must not move historical sales. The sum of mapped, suppressed and unmapped totals must reconcile to the filtered report.

## Spring Boot architecture

Use a modular monolith so checkout, stock, invoicing and payment records share one PostgreSQL transaction. A React client communicates with one Spring Boot application. A local installation can run without a message broker or separate analytics service.

### Request path and boundaries

|Component|Implementation responsibility|
|---|---|
|Browser|React, TypeScript, Tailwind CSS and shadcn/ui render forms. Leaflet handles the map and Chart.js renders reports.|
|HTTP layer|Spring MVC controllers accept validated request DTOs. Spring Security enforces sessions and roles. ControllerAdvice maps domain errors to a consistent response.|
|Application layer|Java 21 services coordinate use cases. Modules cover identity, catalogue, procurement, inventory, sales, finance, dispatch and reporting.|
|Persistence|Spring Data JPA and Hibernate manage entities. Use explicit locking for stock and JDBC projections for aggregate reports. Flyway versions schema changes.|
|After commit|A worker reads pending outbox events for PDF creation, alerts and email. OpenPDF renders invoices. Retries use a unique event ID.|

### Advanced Java learning outcomes

Encapsulation protects stock invariants through methods such as receive and deduct. Interfaces allow a distance strategy to select straight-line or road estimates. A shared mapped superclass holds creation metadata. Java records carry DTOs and a generic PageResponse groups paginated results.

Use a Map to consolidate duplicate cart lines and Streams for small in-memory calculations. Process large reports through aggregate queries. Apply checked file handling to CSV imports and custom exceptions to rejected sales. Use ExecutorService and a start barrier in concurrency tests.

### Build and execution

Maven manages dependencies. Document endpoints with OpenAPI. Configure database credentials and optional providers through environment variables. Run Flyway against a clean database, load a separate demonstration profile, start the backend and serve the compiled UI from the same origin. Docker Compose is optional.

> Design choice • Use server-side sessions for this browser application. Keep network calls and file rendering outside database locks so a slow map or printer cannot hold up other cashiers.

## Atomic sales and concurrency

### FR-20  •  Checkout transaction   /   P0

A public SalesService.checkout method entered through the Spring proxy uses @Transactional(rollbackFor = Exception.class). All participating repositories share the transaction manager. Inner writes must never commit independently. Propagate failures to the transaction boundary before mapping them to HTTP errors.

|Step|Required operation|
|---|---|
|01  Claim request|Validate the request and claim a unique actor and idempotency key with an atomic insert. Compare the stored request hash on conflict. Replay a matching result or reject a changed payload.|
|02  Acquire locks|Merge repeated lines. Lock the credit customer when applicable, then lock inventory rows in ascending warehouse and variant order with PESSIMISTIC_WRITE. Apply the same order to other writers.|
|03  Validate again|Read committed balances under lock. Reject missing or inactive items, insufficient stock, stale prices, invalid totals and excess credit.|
|04  Post records|Write the sale, line snapshots, stock deductions, movements, invoice, payment allocations, due balance and any pending delivery. Store the response reference and outbox events.|
|05  Commit or undo|Flush constraints. On failure roll back all writes, including the key claim. On success return the saved identifiers. Retry transient lock failures only in a fresh transaction with the same key.|

### How the ACID properties will be assessed

Atomicity means that a failure after any write leaves no partial sale. Consistency requires non-negative stock, balanced line totals and one invoice per sale. Isolation means a second writer must recheck the quantity after the first commits. Durability will be checked by reading the sale after restarting PostgreSQL with persistent storage.

### Two cashiers, ten units

If A locks the row first and buys eight, B then sees two and cannot buy seven. If B commits first, A sees three and cannot buy eight. Either final balance is correct. A balance of minus five or two successful invoices fails the test.

> Recovery • If the response is lost after commit, retrying with the same key returns the original invoice. A repeated request must never charge or deduct stock twice.

## Relational data model

Each operational table has a primary key. Foreign keys preserve document history. Store timestamps as timestamptz, money as numeric(18,2), weighted costs as numeric(18,6) and coordinates to six decimals. The following groups define the logical schema.

|Tables|Relationships and constraints|
|---|---|
|users, roles, user_roles, login_events|Many-to-many role membership. Unique normalized login. Record active status and access events.|
|products, categories, brands, product_variants|One product has many variants. SKU is unique. Non-null barcodes are unique. Prices cannot be negative.|
|warehouses, inventory, stock_movements, transfers|Unique warehouse and variant pair. On-hand ≥ 0. Movements reference the inventory row and originating document. Transfers pair two movements.|
|customers, customer_addresses, suppliers, supplier_addresses, supplier_variants|One partner can have many addresses. Many suppliers can supply one variant. Store customer credit limit and supplier lead time.|
|purchases, purchase_items, receipts, receipt_items|One order has many lines and receipts. Receipt lines reference purchase lines. Enforce unique supplier and invoice reference together.|
|sales, sale_items, invoices|Sale to lines is one-to-many. Unique invoice sale_id enforces at most one invoice per sale. Copy unit price, cost, tax and allocated discount to lines.|
|payments, payment_allocations, returns, return_items|Payments allocate to sales or purchases. Require exactly one target per allocation. Return lines reference the original sale or purchase line.|
|expenses, expense_categories, delivery_zones, deliveries, delivery_events|Expenses reference a category. One optional dispatch per sale has a destination snapshot and many timestamped events.|
|notifications, audit_logs, outbox_events, request_keys, settings|Unique actor and request key. Retain response reference and payload hash. Index pending events by status and next attempt.|

### Query and integrity checks

Index sales by issue time, movements by inventory ID and time, and deliveries by driver and status. Check coordinate ranges and positive line quantities. Reconcile inventory with movement sums and invoice totals with line sums after each integration fixture. Add PostGIS only if indexed radius queries become necessary.

## API and quality requirements

### REST contract

All paths below use /api/v1. JSON requests use stable IDs and ISO dates. Lists use page and size with a maximum of 100 records. Mutating requests require authorization and CSRF protection. Checkout, receipt, refund and payment clients retain the same Idempotency-Key across retries.

|Method and path|Expected result|
|---|---|
|POST /sessions • DELETE /sessions/current|Sign in or invalidate the current session.|
|GET /variants • POST /products|Search active SKUs or create a product and its variants.|
|POST /customers • POST /suppliers|Create a partner. PUT /customers/{id}/location updates a pin.|
|POST /purchases/{id}/receipts|Receive validated lines and return the outstanding quantities.|
|POST /sales • GET /invoices/{id}/pdf|Create a sale and fetch its printable snapshot after commit.|
|POST /payments • POST /returns|Allocate a settlement or initiate a line-level reversal.|
|GET /map/{layer} • POST /deliveries/quote|Request customers, suppliers, deliveries, nearby-suppliers or sales-heatmap. Quote returns fee, method and distance.|
|PATCH /deliveries/{id}/status|Validate assignee and transition. Return status and event time.|
|GET /reports/sales • GET /inventory/reorder|Return filtered totals or explained recommendations.|

### Example checkout

For a cash sale, send {"items":[{"variantId":18,"quantity":2}],"method":"CASH","paid":"460.00"}. At BDT 230 per unit with no tax or discount, expect 201, a sale ID, invoice number, total 460.00 and due 0.00. An example conflict is 409 with code INSUFFICIENT_STOCK, variantId and available units.

### Quality targets

On a documented local test machine with 1,000 variants and 10,000 sales, target p95 under 500 ms for indexed SKU search and under 2 seconds for checkout over 200 requests with 10 concurrent clients. Exclude PDF and external services. Report actual timings and failures separately.

Use BCrypt password hashes, secure HttpOnly session cookies over HTTPS in deployment, server validation and restricted exports. Support keyboard checkout, visible focus, a 360 px driver view and text labels for map status. Restore a backup to a separate database and reconcile totals before the final demo.

## Verification and acceptance

Use JUnit 5 for calculations and domain rules, Mockito for service boundaries and Testcontainers with PostgreSQL for locks, migration and rollback tests. Browser checks cover keyboard entry, failed requests and map permissions. These are planned tests.

|Test and requirement|Setup and expected outcome|
|---|---|
|T01 • FR-01|Suspend an active cashier. A protected call fails on the next request. A driver cannot fetch another driver's delivery or financial fields.|
|T02 • FR-02–04|Reject duplicate SKUs. Receive 6 then 4 against an order of 10. Replay one receipt. Only 10 units are added and the supplier ledger agrees.|
|T03 • FR-05–07, 20|Force an exception after invoice insertion in a two-line sale. From a new session verify unchanged stock, no new movements, sale, payment, invoice or outbox event.|
|T04 • FR-20|Start independent transactions together for 8 and 7 of 10 units. Repeat 50 times with reset fixtures. Each run produces one invoice and 2 or 3 remaining units.|
|T05 • FR-06–08|Replay checkout after a lost response. Verify the same invoice. Change the payload under the same key and expect 409. Restart the database and verify the original sale persists.|
|T06 • FR-08–10|Use the BDT 983 example. Verify due 383 and product margin 220. Return one resalable unit and reject returns beyond the remaining quantity. Verify debt before cash refund.|
|T07 • FR-11–13|Deny geolocation, save a manual pin and simulate tile failure. Check 5 km and 5.001 km rates. Failed delivery alone creates no stock movement.|
|T08 • FR-14–16|Compare totals across PDF, CSV and dashboard. Cross the stock threshold twice without restocking. Expect one active low alert and a readable change history.|
|T09 • FR-17–19|Verify 35 suggested units, weighted prediction 14 and unchanged historical area after an address edit. Reconcile suppressed groups with the total.|
|T10 • Extensions|Transfer five units between warehouses with no net change. Stop tracking at delivery. Test QR privacy, loyalty reversal and a failed routing provider.|

> Evidence bundle • Keep the fixture, build revision, environment, expected value, observed value and pass/fail status. Attach SQL reconciliation output, API responses and demo screenshots. Mark unbuilt extensions as deferred.

## Implementation and evaluation plan

The estimate assumes one student working for ten teaching weeks. The project uses iterative development. Each milestone ends with a working scenario, a database fixture and a short review of unresolved defects.

|Week|Milestone and review evidence|
|---|---|
|01|Confirm requirements, create a use-case map and ER diagram, agree on P0 acceptance tests and prepare synthetic shop data.|
|02|Initialize Maven, Spring Security, PostgreSQL and Flyway. Prove role restrictions with integration tests.|
|03|Build contacts, products and variants. Show a unique SKU and a customer with two addresses.|
|04|Implement receipts, costing and signed stock history. Demonstrate a partial receipt and replay.|
|05|Implement checkout, locks and rollback. Run T03 and T04 before adding optional features.|
|06|Add invoice snapshots, PDF reprints, payments and dashboard totals. Verify retry behaviour and persistence.|
|07|Build the pin picker, location list and assignment flow. Demonstrate a denied location permission and manual entry.|
|08|Complete dispatch states and test unauthorized access. Add distance quotes and returns if P0 is stable.|
|09|Review P0 defects first. Add selected reports, reorder rules and one analytics extension if time permits.|
|10|Freeze features, restore the database, record benchmarks, run regression tests and rehearse the viva.|

### Risk management

A lock timeout should return a retryable conflict after bounded attempts. A failed PDF job remains queued for reprint. Carry a seeded local database and text-based dispatch list for unreliable classroom internet. If sales history is sparse, present a synthetic forecasting exercise with the data source clearly labelled.

### Submission package at implementation time

Prepare the repository, README, environment template, migrations, seed data, API specification, ER diagram, test evidence and a short recorded walkthrough. The final report should map every FR identifier to implemented, partial or deferred status and explain any deviations.

## Demonstration and references

### Proposed viva walkthrough

|Time|Scenario and point to explain|
|---|---|
|00–02 min|Sign in as manager, receive stock and show how a single product has independently priced variants.|
|02–04 min|Complete a partial-payment sale. Match the invoice lines, stock movement and receivable. Replay the request.|
|04–06 min|Inject a failure, inspect the rollback and run the competing checkout test. Explain why isolation needs explicit attention.|
|06–08 min|Select a delivery pin and assign a driver. Switch roles to demonstrate restricted access and a failed delivery.|
|08–10 min|Compare dashboard totals to the ledger. If implemented, show the reorder calculation and forecast error. Identify limitations.|

### Technical references

The following primary documentation supports the proposed design. Check provider terms before enabling external requests. Use fictional addresses throughout the demonstration and keep customer identifiers out of public geocoding requests.

[1. Spring Framework  /  Declarative transactions](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html)

[2. Spring Data JPA  /  Repository locking](https://docs.spring.io/spring-data/jpa/reference/jpa/locking.html)

[3. PostgreSQL  /  Explicit locking and deadlocks](https://www.postgresql.org/docs/current/explicit-locking.html)

[4. Leaflet  /  Map setup, markers and events](https://leafletjs.com/examples/quick-start/)

[5. OpenStreetMap Foundation  /  Tile usage policy](https://operations.osmfoundation.org/policies/tiles/)

[6. OpenStreetMap Foundation  /  Nominatim usage policy](https://operations.osmfoundation.org/policies/nominatim/)

### Expected contribution

The project will show how a Java application can keep sales, stock and receivables consistent while supporting a practical delivery workflow. Its strongest evidence will be a reproducible test in which two cashiers compete for limited stock and the resulting invoice agrees with every affected ledger.