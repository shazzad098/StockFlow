# P0 verification

Run all checks with synthetic data on an isolated development computer. The packed browser tests issue purchases, sales, settlements and deliveries. Use a fresh demo database. Keep test and demo credentials separate from any real account.

## Build and verify

Start with JDK 21, npm and a PostgreSQL 17 bin directory. Set STOCKFLOW_TEST_PG_BIN as in [README](../README.md). The native PostgreSQL fixture is required for the physical recovery drill. The container option runs the other integration checks.

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run lint
npm.cmd run typecheck
npm.cmd run test:ci
npm.cmd run build
Set-Location ../backend
.\mvnw.cmd -ntp -B verify
```

The backend includes frontend/dist under static resources when available. Build in this order in a fresh checkout. For an existing checkout use Maven clean before verify after stopping test servers. The resulting jar serves the application and /api/v1 from the same origin. The packaged browser suite checks the Spring routes directly. Start that jar on loopback port 8080 with the demo profile and wait for bootstrap to finish. In the frontend directory, set STOCKFLOW_E2E_PASSWORD to the temporary demo password and run the following.

```powershell
$env:STOCKFLOW_PACKAGED='1'
npm.cmd run test:browser
```

Check the count of passed and skipped tests before accepting a run. An unset password skips live scenarios. Review the failed worker output locally. Do not publish secrets or browser traces.

## Recovery fixture

RestoreIT uses a PostgreSQL cluster created exclusively for this run. It posts a two-unit BDT 460 cash sale and captures invoice, allocation, stock and movement totals. After a clean stop it copies the entire data directory to a new backup folder, restarts the source and restores into a second directory. The restored server listens on a separate loopback port. The test validates Flyway, compares both summaries, runs all three queries in DATABASE.md and opens a PDF rendered from the recovered invoice JSON. It fails on any mismatch. Both copies are disposable.

This fixture assumes one PostgreSQL major version and no external tablespaces. Product images and generated document files need separate storage backups in a persistent installation. The drill checks the immutable invoice data and its ability to regenerate a PDF. It does not restore a production system.

## Where to look

* SessionIT and the dispatch browser scenario cover suspension and cross-driver denial.
* ReceivingIT and LedgerIT cover partial receipts, stale or repeated writes and movement sums.
* CheckoutIT and ConcurrencyIT cover rollback and contention with independent PostgreSQL transactions.
* DurabilityIT checks a PostgreSQL restart and replay. InvoiceIT forces a render failure and tests a price change before reprint.
* PaymentsIT and DashboardIT compare open balances with posted documents. The POS browser test pays a supplier after recovering a lost sale response.
* DeliverySaleIT and DispatchIT verify destination history, manual fees and status changes without restocking.
* The browser suite covers inaccessible tiles, geolocation denial, keyboard checkout and driver completion at 360 px.
