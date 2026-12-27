# StockFlow | Implementation backlog and acceptance plan

Start at SF-01. All tasks are initially unchecked. P0 is the semester commitment. P1 follows a stable core. P2 is an independent extension backlog. Optional weeks are earliest review windows, not a commitment to finish all extensions in week 9.

Read [repository rules](AGENTS.md), [screen behavior](DESIGN.md), [architecture](ARCHITECTURE.md), [database](DATABASE.md) and [API](API.md). Record the revision, test command, result and evidence location before checking a task. If time is short, preserve SF-41 through SF-43 and defer optional work.

## Week 1 • Foundation

- [x] **SF-01 · P0 · Foundation**  
  Depends on no prior task. Document scope, four roles, second driver, OSA-018 and BDT 983 fixtures. Record design decisions and ERD.

- [x] **SF-02 · P0 · Initialize backend**  
  Depends on SF-01. Create Java 21 Maven wrapper, Spring dependencies, test and integration phases. Verify context startup.

- [x] **SF-03 · P0 · Initialize client**  
  Depends on SF-01. Create strict React TypeScript app, UI tokens, lockfile, lint, typecheck, test:ci, build and dev scripts. Render shell.

- [x] **SF-04 · P0 · Prepare PostgreSQL**  
  Depends on SF-02. Add infra/compose.yaml, isolated test profile and Testcontainers. Verify two independent connections.

- [x] **SF-05 · P0 · HTTP conventions**  
  Depends on SF-02, SF-03. Implement error DTOs, validation, pagination, correlation IDs and OpenAPI. Test malformed requests.

## Week 2 • Access control

- [x] **SF-06 · P0 · Identity migration**  
  Depends on SF-04. Apply V001 and seed roles. Verify normalized login uniqueness and one default warehouse.

- [x] **SF-07 · P0 · Sessions and access**  
  Depends on SF-05, SF-06. Implement login, logout, CSRF, profile, staff administration and suspension. Pass revoked-session checks.

- [x] **SF-08 · P0 · Role navigation**  
  Depends on SF-07. Test each landing route, logout cleanup, direct links, keyboard focus and mobile shell.

- [x] **SF-09 · P0 · Automated checks**  
  Depends on SF-04, SF-05. Run Maven verify, frontend checks and migrations in isolation. Retain logs and dependency versions.

## Week 3 • Catalogue and partners

- [x] **SF-10 · P0 · Catalogue migration**  
  Depends on SF-06, SF-07. Apply V002. Verify SKU and barcode uniqueness, address coordinate pairs and one inventory row per variant.

- [x] **SF-11 · P0 · Catalogue screens and API**  
  Depends on SF-08, SF-10. Create 5 W, 12 W and 18 W variants. Verify search, edit, archive and cost filtering.

- [x] **SF-12 · P0 · Trading partners**  
  Depends on SF-08, SF-10. Save supplier SKUs, customer credit and two addresses. Reject unauthorized limit changes.

## Week 4 • Receiving and inventory

- [x] **SF-13 · P0 · Stock ledger**  
  Depends on SF-10. Apply V003. Build movement writer and ordered locks. Prove opening stock equals ledger sum.

- [x] **SF-14 · P0 · Purchase orders**  
  Depends on SF-11, SF-12, SF-13. Approve draft, check supplier invoice uniqueness and freight shares. Approval cannot change stock.

- [x] **SF-15 · P0 · Atomic write infrastructure**  
  Depends on SF-13. Apply V004 and V005. Build request claims, invoice constraints, audit and outbox. Rollback releases claim.

- [x] **SF-16 · P0 · Partial receiving**  
  Depends on SF-14, SF-15. Receive 6 then 4 with replay. Verify weighted cost, payable and no over-receipt.

## Week 5 • Checkout correctness

- [x] **SF-17 · P0 · Pricing service**  
  Depends on SF-11, SF-15. Test discounts, VAT, credit, rounding residuals and BDT 983 total. Reject invalid quantities.

- [x] **SF-18 · P0 · Atomic checkout**  
  Depends on SF-12, SF-15, SF-17. Persist sale, lines, invoice, payments, ledger and event together. Force failure after invoice insertion.

- [x] **SF-19 · P0 · Concurrency suite**  
  Depends on SF-18. Race 8 and 7 against 10 fifty times. Verify exactly one invoice per race. Also race duplicate keys.

- [x] **SF-20 · P0 · POS screen**  
  Depends on SF-08, SF-17, SF-18. Keyboard search, preview, confirm and pending retry. Preserve cart after shortage and replay a lost response.

## Week 6 • Documents and settlement

- [x] **SF-21 · P0 · Invoice renderer**  
  Depends on SF-18. Render committed snapshots with outbox. Verify retries and unchanged reprint after price edit.

- [x] **SF-22 · P0 · Payments**  
  Depends on SF-16, SF-18. Record cash, bank, bKash and Nagad. Collect 383 once and reject overpayment or duplicate references.

- [x] **SF-23 · P0 · Dashboard**  
  Depends on SF-16, SF-20, SF-22. Reconcile purchases, balances, counts, net sales and low stock. Debt collection must not change revenue.

- [x] **SF-24 · P0 · Durability**  
  Depends on SF-19, SF-21, SF-22. Restart persistent test database and verify original invoice, movements and payment allocations.

## Week 7 • Location capture

- [x] **SF-25 · P0 · Location picker**  
  Depends on SF-12, SF-20. Save a manual pin. Test denied geolocation, tile outage, text list and attribution.

- [x] **SF-26 · P0 · Delivery creation**  
  Depends on SF-18, SF-25. Save address snapshot and approved manual fee atomically. Later address edits leave existing stops unchanged.

- [x] **SF-27 · P0 · Dispatch board**  
  Depends on SF-25, SF-26. Filter authorized markers and list. Assign driver and block access from a second driver.

## Week 8 • Dispatch and reversals

- [x] **SF-28 · P0 · Delivery states**  
  Depends on SF-27. Test pickup, completion, failure and rescheduling. Failed delivery leaves stock untouched. Clear closed stops.

- [ ] **SF-29 · P1 · Returns and counts**  
  Depends on SF-22, SF-28. Apply V006. Test inspection, over-return, refund, debt reduction, closing a failed delivery and stale count refusal.

- [ ] **SF-30 · P1 · Distance quotes**  
  Depends on SF-26, SF-29. Test boundaries 2, 5, 5.001, 10 and 20 km. Require approval beyond range. Invalidate changed addresses.

- [ ] **SF-31 · P1 · Account controls**  
  Depends on SF-07, SF-29. Verify reset expiry, single-use token, role history and redacted audit.

## Week 9 • Optional increments

- [ ] **SF-32 · P1 · Finance**  
  Depends on SF-23, SF-29. Approve expenses and show partner statements, cashbook and due dates. Prove 220 operating result.

- [ ] **SF-33 · P1 · Imports and documents**  
  Depends on SF-11, SF-21, SF-29. Validate CSV preview, barcode labels, payment receipts, purchase invoices and challans. Reject partial invalid imports.

- [ ] **SF-34 · P1 · Reports**  
  Depends on SF-23, SF-32. Add trends, rankings, supplier performance, valuation and exports. Compare against SQL totals.

- [ ] **SF-35 · P1 · Stock intelligence**  
  Depends on SF-16, SF-29. Add threshold alerts, overdue scheduler and reorder explanation. Verify 35 suggested units and deduplication.

- [ ] **SF-36 · P2 · Warehouse extension**  
  Depends on SF-29. Apply V007. Transfer five units with equal opposite entries. Verify destination cost and rollback.

- [ ] **SF-37 · P2 · Location extensions**  
  Depends on SF-30, SF-36. Nearby suppliers, route fallback and optional tracking. Test access cutoff and 24-hour purge.

- [ ] **SF-38 · P2 · Heatmap**  
  Depends on SF-34, SF-36. Reconcile suppressed, visible and unmapped totals after returns and address edits.

- [ ] **SF-39 · P2 · Forecast experiment**  
  Depends on SF-35, SF-36. Use 12 complete weeks and four held-out predictions. Verify sample mean 13, weighted 14 and no leakage.

- [ ] **SF-40 · P2 · Optional communication**  
  Depends on SF-21, SF-35, SF-36. Test loyalty reversals, QR redaction, queued mail and WebSocket fallback independently.

## Week 10 • Release and viva

- [x] **SF-41 · P0 · Release gate**  
  Depends on SF-09, SF-23, SF-24, SF-28. Run P0 permissions, concurrency, rollback, replay, restore, map and UI checks. Capture evidence.

- [x] **SF-42 · P0 · Performance**  
  Depends on SF-41. Use 1,000 variants and 10,000 sales. Record p95, errors, machine and revision for 200 requests with ten clients per scenario.

- [x] **SF-43 · P0 · Submission**  
  Depends on SF-41, SF-42. Package README, migrations, ERD, OpenAPI, fixtures, tests and demo. Mark optional scope implemented, partial or deferred.

## PRD traceability

| Requirement | Area | Implementation tasks |
|---|---|---|
| FR-01 | Identity and sessions | SF-06, SF-07, SF-08, SF-31 |
| FR-02 | Products and variants | SF-10, SF-11, SF-33 |
| FR-03 | Trading partners | SF-12, SF-34, SF-40 |
| FR-04 | Purchase orders and receipts | SF-14, SF-16 |
| FR-05 | Perpetual stock ledger | SF-13, SF-29, SF-36 |
| FR-06 | Point of sale | SF-17, SF-18, SF-20 |
| FR-07 | Invoice documents | SF-21, SF-33 |
| FR-08 | Settlements and credit | SF-22, SF-32 |
| FR-09 | Returns and refunds | SF-29 |
| FR-10 | Costs and expenses | SF-32 |
| FR-11 | Location capture | SF-25, SF-27 |
| FR-12 | Delivery lifecycle | SF-26, SF-27, SF-28, SF-29 |
| FR-13 | Quotes and routing | SF-30, SF-37 |
| FR-14 | Dashboard and reports | SF-23, SF-34 |
| FR-15 | Alerts and scheduled tasks | SF-35, SF-40 |
| FR-16 | Audit and verification | SF-15, SF-31, SF-40 |
| FR-17 | Reorder suggestions | SF-35 |
| FR-18 | Demand forecasting | SF-39 |
| FR-19 | Sales heatmap | SF-38 |
| FR-20 | Checkout transaction | SF-15, SF-18, SF-19, SF-24 |

## PRD test register

| Test | Fixture and expected result |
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

For mixed-priority tests report each assertion independently. Passing the dispatch fallback portion of T07 does not count as passing distance quotes. A deferred extension must remain visible as deferred.

## Release gates and viva

1. From a clean checkout, run the documented build, create an empty isolated database, apply migrations and seed fictional users. No secrets or live customer data should be needed.
2. Verify P0 tests and all implemented optional paths. For each failure record expected and observed values, owner and retest status. Include failed runs in the evidence.
3. Measure search and checkout separately with 200 requests each and ten clients. Targets are below 500 ms and 2 seconds respectively at p95. List failed requests separately and state whether PDF generation was excluded.
4. Restore from backup to a separate database and run the three checks in DATABASE.md. Open an older invoice and compare its snapshot.
5. Rehearse a ten-minute viva. Spend two minutes each on receiving, checkout and replay, rollback and concurrency, map and driver restrictions, then reports and limitations. Demonstrate only features that actually work.

### Evidence template

| Revision | Task and test | Environment | Expected | Observed | Result | Evidence path |
|---|---|---|---|---|---|---|
| Pending | SF-19 / T04 | PostgreSQL test profile | One committed sale per race | Not run | Pending | To be recorded |
| 6d29d70 | SF-01 / node docs/check-foundation.mjs | Windows / Node 26 | Independent fixtures, ERD and four roles | Reviewed scope and ERD, verified 98300 / 38300 / 22000 cents | Pass | docs/foundation.md |
| 4d55d75 | SF-02 / backend/mvnw.cmd verify in backend | Windows JDK 21.0.13.1 / Maven 3.9.11 | Unit and web context start | 1 unit + 1 IT passed, DB excluded | Pass | docs/evidence/SF-02.md |
| 794203d | SF-03 / frontend npm run lint, typecheck, test:ci, build, test:browser | Windows Node 26.8.2 Chrome | Responsive shell and scripts | 1 unit + 4 Chrome checks passed, build clean | Pass | docs/evidence/SF-03.txt |
| 1f97159 | SF-04 / backend mvnw.cmd verify -Dit.test=ConnectionsIT | JDK 21 Windows PG 17.12 native | Two simultaneous sessions | Distinct PIDs and transaction IDs. Docker path untested | Pass | docs/evidence/SF-04.txt |
| 8376578 | SF-05 / backend mvnw.cmd verify -Dit.test=HttpIT | JDK 21 Windows | Validate wire DTOs, 400/422 and OpenAPI | 3 HTTP tests, frontend lint, typecheck and 3 tests passed | Pass | docs/evidence/SF-05.txt |
| 49de339 | SF-06 / backend mvnw.cmd verify -Dit.test=IdentityMigrationIT | JDK 21 Windows PG 17.12 native | V001 empty database, roles, login and default constraints | Flyway validated, four roles and one MAIN. All four invalid inserts rejected | Pass | docs/evidence/SF-06.txt |
| a3c7422 | SF-07 / backend mvnw.cmd verify -Dit.test=SessionIT,HttpIT | JDK 21 Windows PG 17.12 native | Revoke sessions and enforce access | 5 IT passed including role change, suspension, password and CSRF | Pass | docs/evidence/SF-07.txt |
| 265a5a6 | SF-08 / frontend npm run test:browser with demo env | Chrome, demo PG 17.12 | 4 landings, direct links, logout, focus | 5 demo + 4 simulated responsive browser tests, 3 unit tests, lint, types and build passed | Pass | docs/evidence/SF-08.txt |
| b7ef98f | SF-09 / infra/verify.ps1 -Part server and -Part client | Windows JDK 21, native PG 17.12, Node 26, Chrome | Isolated full build + migration | 1 unit, 8 IT, 3 UI units, 9 browser tests passed. ESLint deprecation warning | Pass | docs/evidence/SF-09/ |
| c908ecb | SF-10 / backend mvnw.cmd verify -Dit.test=CatalogueMigrationIT | JDK 21 Windows PG 17.12 native | Fresh V002 and V001 upgrade, invalid codes and pins | Both integration tests passed, one zero balance per variant | Pass | docs/evidence/SF-10.txt |
| e1eb72b / 43ac779 | SF-11 / backend mvnw.cmd verify -Dit.test=CatalogIT | JDK 21 Windows PG 17.12 native | Three variants, search, edit, archive, no cashier costs | CatalogIT and all 10 Chrome checks passed. Images not browser-tested | Pass | docs/evidence/SF-11.txt |
| a8de1fe / be9685a | SF-12 / backend mvnw.cmd verify -Dit.test=PartnersIT | JDK 21 Windows PG 17.12 native | Two addresses, supplier SKUs, reject cashier credit changes | 2 IT, 3 unit and 11 browser checks passed | Pass | docs/evidence/SF-12.txt |
| 1a5cad7 | SF-13 / backend mvnw.cmd verify -Dit.test=LedgerIT | JDK 21 Windows PG 17.12 native | V002 to V003, rollback, immutable ledger and +10 opening | 2 IT passed, reconciled all balances | Pass | docs/evidence/SF-13.txt |
| 47866b1 | SF-14 / backend mvnw.cmd verify -Dit.test=OrderIT | JDK 21 Windows PG 17.12 native | Draft, approve, duplicate invoice and cent allocation | OrderIT passed, stock and payable zero. Purchase UI follows with receiving | Pass | docs/evidence/SF-14.txt |
| f746e25 | SF-15 / backend mvnw.cmd verify -Dit.test=IntentsIT | JDK 21 Windows PG 17.12 native | Sequential migrations, key, rollback, replay and invoice constraints | 2 integration tests passed, all 5 migrations validated | Pass | docs/evidence/SF-15.txt |
| f6a44ae / fd50c40 | SF-16 / backend mvnw.cmd verify -Dit.test=ReceivingIT | JDK 21 Windows PG 17.12 native | 6 + replay + reject 5 + 4, cost and ledger | ReceivingIT passed. Initial browser selector timeout, all 12 passed after fix | Pass | docs/evidence/SF-16.txt |
| 7ee1098 | SF-17 / backend mvnw.cmd test | JDK 21 Windows | 983 total, 383 due, rounding and credit | 3 pricing tests + clock test passed | Pass | docs/evidence/SF-17.txt |
| d38fc6c | SF-18 / backend mvnw.cmd verify -Dit.test=CheckoutIT | JDK 21 Windows PG 17.12 native | Injected failure after invoice, then same-key retry | 2 IT passed. No partial rows, stock intact, replay, actor and price checks passed | Pass | docs/evidence/SF-18.txt |
| f5965d1 | SF-19 / backend mvnw.cmd verify -Dit.test=ConcurrencyIT | JDK 21 Windows PG 17.12 native | T04 50 races and duplicate key | 50 single invoices. 20 left 2, 30 left 3. Same-key race one replay | Pass | docs/evidence/SF-19.txt |
| 5a6fa1f | SF-20 / backend mvnw.cmd package + frontend npm run test:browser | JDK 21, PostgreSQL 17.12 demo, Chrome | Keyboard, shortage, replay and invoice | 13 browser tests passed. Same invoice after lost response, 8 left from 10 | Pass | docs/evidence/SF-20.txt |
| 8e15aeb / 4a5ce66 | SF-21 / backend mvnw.cmd verify -Dit.test=InvoiceIT | JDK 21 Windows PG 17.12 native | Renderer failure, retry, unchanged price, access | InvoiceIT passed and A4 visually reviewed. Client build passed | Pass | docs/evidence/SF-21.txt |
| b62ddb9 / 30f4150 | SF-22 / backend mvnw.cmd verify -Dit.test=PaymentsIT | JDK 21 Windows PG 17.12 native | Collect 383 once, all methods, supplier balance and denied overpayments | 2 IT + client lint, types, unit checks passed. Browser flow pending | Pass | docs/evidence/SF-22.txt |
| 72813a7 / 57c53cc | SF-23 / backend mvnw.cmd verify -Dit.test=DashboardIT | JDK 21 Windows PG 17.12 native | Sales, purchases, counts and debt | DashboardIT + 14 Chrome checks passed. See overview PNGs | Pass | docs/evidence/SF-23.txt |
| 72c9b40 | SF-24 / backend mvnw.cmd verify -Dit.test=DurabilityIT | JDK 21 Windows PG 17.12 native | Persist invoice, stock, allocations and replay through PostgreSQL restart | New start time. Same snapshot, 460 paid, 8 remaining and replay passed | Pass | docs/evidence/SF-24.txt |
| d131e15 | SF-25 / frontend npm run test:browser -- e2e/maps.spec.ts | Chrome, PG 17.12 demo | Denied location and failed tiles | Manual pin saved. Attribution, text fallback and stale update verified | Pass | docs/evidence/SF-25.txt |
| d8a98d5 / 372c74a | SF-26 / backend mvnw.cmd verify -Dit.test=DeliverySaleIT | JDK 21 Windows PG 17.12 native | 983 sale with manual fee, immutable destination | DeliverySaleIT and lint/types passed. Replay single stop, 383 due | Pass | docs/evidence/SF-26.txt |
| 3ba4fe7 | SF-27 / frontend npm run test:browser -- e2e/dispatch.spec.ts | Chrome, PG 17.12 demo | Map selection and assignment with tiles blocked. Second driver denied | Assigned via marker. Non-owner list and map empty, detail 404 and customer map 403. Authorized bbox filtered | Pass | docs/evidence/SF-27.txt |
| 0c2e7c1 | SF-28 / backend mvnw.cmd verify -Dit.test=DispatchIT | JDK 21 Windows PG 17.12 native | Active pickup, failure, reassignment and phone completion without stock effects | 8 events, stock 9, no additional movement. Chrome passed at 360 px, post-close detail 404 | Pass | docs/evidence/SF-28.txt |
| d333968 / aeca26d / e673ffd | SF-41 / docs/release.md full procedure | JDK 21 Windows native PG 17.12 Chrome | P0 gate, restore, Flyway, three SQL checks and bundled UI | 4 Java unit, 31 integration, 3 client unit and 16 packaged browser checks passed. Zero reconciliation differences | Pass | docs/evidence/SF-41.txt |
| 1631c00 / 1816b15 | SF-42 / mvnw.cmd verify -Dit.test=CheckoutBenchmark | Windows 10 i5-5200U, JDK 21, PG 17.12 | 1k variants 10k sales. 200 requests per scenario and 10 clients. p95 under 500/2000 ms | Search 143.716 ms and checkout 421.185 ms p95, zero errors. Stock 9800. 16 Chrome checks passed | Pass | docs/evidence/SF-42.txt |
| 0e16fbf | SF-43 / docs/evidence/SF-43.txt procedure | Windows Chrome, JDK 21, PG 17.12 | Seeded jar, source, ERD, API, walkthrough, status and evidence | Archive and jar verified. 45.92 s video decoded at three positions. One 983 invoice, 383 due, 6 remaining | Pass | docs/evidence/SF-43.txt |
