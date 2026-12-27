# HTTP benchmark

Run in a separate Maven process with the [test database settings](../README.md). Run the test alone. It intentionally checks the size of a fresh synthetic shop. Allow several minutes for initial data creation.

```powershell
Set-Location backend
.\mvnw.cmd -ntp -B verify '-Dit.test=CheckoutBenchmark'
```

The benchmark launches Spring on a random loopback port. Ten independent HTTP/1.1 clients authenticate as the same demo cashier and receive independent cookies and CSRF tokens. Test data includes one lighting product with 1,000 distinct variants. The stock service records 20 units per variant at BDT 160. Four workers create the initial 10,000 one-unit walk-in sales through the real checkout service. Each transaction posts the invoice, settlement, stock, audit and outbox event. Rendering is disabled in the test profile.

The SKU test checks that PostgreSQL can use the exact SKU index. One unmeasured HTTP request validates the lookup before the historical sales are inserted. Each measurement starts ten workers at a barrier. Each worker sends 20 successive requests with one in flight per worker, with no pacing or automatic retries. Search uses GET /api/v1/variants?sku=LOAD-55 and other exact matches. Checkout uses POST /api/v1/sales with a new key, one unit and BDT 230 in cash. The measured orders use 200 distinct variants. See ConcurrencyIT for simultaneous sales of the same SKU.

Elapsed times include local HTTP, session checks, application, database, serialization and client validation. They exclude sign-in, fixture creation, PDF rendering and third-party services. The p95 is the 190th sorted time of 200 successes. Any HTTP, validation or timeout error fails the run. The targets are below 500 ms for search and 2,000 ms for checkout. Final checks require 10,200 invoices, sales and allocations, 9,800 units remaining and no ledger discrepancies. Results characterize a single warm local process and this workload only.

## Measured result

Revision 1631c00 completed both scenarios on the Windows i5-5200U computer. Search p95 was 143.716 ms and checkout p95 was 421.185 ms. All 400 requests succeeded. The maximum checkout was 1,803.991 ms. The [raw summary](evidence/SF-42.txt) records the query plan, versions, final reconciliation and test command. An earlier setup attempt stopped before measurement because the fixture resolved a warehouse outside the ledger transaction. The successful rerun used a fresh cluster.
