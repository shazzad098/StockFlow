# StockFlow | CSE352 classroom release

**Scope** · The semester release covers the P0 backlog, SF-01 to SF-28 and SF-41 to SF-43. The extension tasks SF-29 to SF-40 are separately tracked. All recorded business data is fictional. No payment is transmitted. Use this build locally.

[Quick start](../README.md) · [Recorded walkthrough](StockFlow.webm) · [ER diagram](foundation.md#decisions-and-erd) · [Schema and recovery queries](../DATABASE.md) · [OpenAPI](openapi.json) · [Task evidence](../TASKS.md) · [Performance](performance.md)

## What the release includes

| Requirement | Status | Capability and boundary |
|---|---|---|
| FR-01 | Partial | Staff access, session revocation, login history API, profile and password change. Self-service reset is deferred. |
| FR-02 | Implemented | Products, variant pricing, unique SKU and barcode, images, search and archive. |
| FR-03 | Partial | Customer addresses, limits, supplier SKU links, order receipts and settlements. Consolidated statements and supplier performance are deferred. |
| FR-04 | Implemented | Draft, approval, partial and final receipts, freight and discounts, receipt replay and over-receipt refusal. |
| FR-05 | Partial | Opening stock, receipts, issues, balance locks and movement drill-down. Counts, returns and warehouse transfers are deferred. |
| FR-06 | Implemented | Keyboard SKU entry, duplicate lines, stock errors, tier pricing, manager discounts, preview and safe retry. |
| FR-07 | Implemented | Immutable issue details, PDF generation after commit, re-render and protected download. Physical printing was not tested. |
| FR-08 | Partial | Customer and supplier payments, document allocations, manual external references, credit checks and balance limits. Due-date statements are deferred. |
| FR-09 | Deferred | Customer and supplier returns, inspection, debt reduction and refunds. |
| FR-10 | Partial | Freight and purchase discounts affect inventory cost. Expense approval and operating statements are deferred. |
| FR-11 | Implemented | Saved coordinates, text fallback, consent-based location capture, separate map layers and access tests. |
| FR-12 | Partial | Assignment, pickup, delivery, failure, rescheduling and access cutoff. A failed delivery cannot restore stock. The approved-return link is deferred. |
| FR-13 | Partial | Time-limited manager-approved fee and destination snapshot. Distance bands, routing and tracking are deferred. |
| FR-14 | Partial | Dashboard counts, period and monthly totals, balances and linked records. Advanced reports and exports are deferred. |
| FR-15 | Partial | Worker leases, retry for invoice rendering and stock status display. Scheduled alerts and optional communication are deferred. |
| FR-16 | Partial | Login history, actor records, immutable movements and delivery events. Full audit browsing and public QR verification are deferred. |
| FR-17 | Deferred | Reorder calculations and explanations. |
| FR-18 | Deferred | Forecast evaluation on a synthetic 12-week history. |
| FR-19 | Deferred | Privacy-suppressed sales heatmap. |
| FR-20 | Implemented | One checkout transaction, ordered locks, normalized request keys, rollback, replay, restart and recovery evidence. |

The live API snapshot contains the implemented controllers. API.md also describes planned features. The path variable kind is restricted to brands and categories. Sign in with a session cookie and send the CSRF header for writes. The session helper and feature guides in README provide examples. The schema covers V001 through V005. V006 and V007 remain unapplied.

## Evidence and limits

[Full regression](evidence/SF-41.txt) includes 4 Java unit tests, 31 integration tests, 3 client unit tests and 16 browser checks. [Exact SKU benchmark and browser rerun](evidence/SF-42.txt) covers the later POS change. The classroom fixture has its own smoke check. PostgreSQL 17.12 ran natively on Windows. The Docker route was not exercised. The restore drill used a separate database cluster, compared all three reconciliation queries and regenerated a recovered invoice. Uploaded image files require their own backup.

T01–T05 have direct regression evidence. T06 covers the 983 total, 383 receivable and BDT 220 product margin arithmetic. Returns, refunds and the operating statement are outside that result. T07 covers pin permissions, tile outage and no stock effect on failure. Distance boundaries are deferred. T08 covers dashboard totals and invoice snapshots only. T09 and T10 are deferred. No public routing or tracking provider was contacted by the browser tests.

The classroom uses a single warehouse, whole units, Asia/Dhaka, BDT HALF_UP and one temporary password shared by synthetic roles. Use distinct credentials elsewhere. Managers and administrators authorize manual discounts. Sale previews last five minutes and approved manual fees last fifteen. Ordinary startup defaults to zero VAT. Only the explicit classroom fixture sets 5% for the example. The POS selector currently displays up to 100 customers. Use the paged directory for longer lists. The purchase list does not reproduce every dashboard period filter. The launcher starts a new shop each run.

## Viva guide

| Time | Demonstration |
|---|---|
| 0–2 minutes | Sign in as lead. Review the three bulb variants and the opening movement for OSA-018. Use a separate SKU for any live receiving example so the ten-unit fixture stays intact. |
| 2–4 minutes | In Point of sale, scan OSA-018. Enter quantity 4, line discount 20, Demo North, Example Lane 7, delivery fee 80, invoice discount 40 and cash 600. Explain net 860, VAT 43, total 983 and due 383. The recorded walkthrough simulates the lost response in the browser. |
| 4–6 minutes | Show CheckoutIT, ConcurrencyIT and the release log. The test-only failure occurs after invoice insertion. For 8 and 7 requested against 10, one request must conflict. The number of remaining units depends on which transaction won. |
| 6–8 minutes | Assign rider-a. Sign in as rider-b and check the empty board. Have rider-a pick up the stop and report a failure. Reschedule as lead. Show that six units remain. |
| 8–10 minutes | Compare stock, net sales and the outstanding balance on the dashboard. Open the recovery and benchmark evidence. Discuss why an approved return needs a separate transaction. |

## Reproducing the recording

Use a new classroom instance with the same temporary password available to the test process as STOCKFLOW_E2E_PASSWORD. The recording posts one sale. From frontend run `npm ci`, `npx playwright install ffmpeg` and `node walkthrough.mjs` with Chrome installed. The recording uses real screens and synthetic accounts. It adds captions and simulates a lost HTTP response after a successful commit. It never records password entry. The recording writes to docs/StockFlow.webm and docs/evidence. Use a copy of the checkout to preserve the submitted evidence.

