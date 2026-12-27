# Checkout API

Use the [session helper](../README.md) and a received, active OSA-018 priced at 230.00. This fixture assumes a zero VAT rate. The preview and confirmation accept the same cart fields. The server issues a five-minute reference scoped to the staff member, warehouse, lines, customer, discounts, tier and delivery reference.

```powershell
$sku = (Invoke-StockFlowApi GET 'variants?q=OSA-018').items[0].id
$cart = @{items=@(@{variantId=$sku;quantity=2});method='CASH';paid='460.00'}
$review = Invoke-StockFlowApi POST sales/preview $cart
$review.quote
$cart.previewId = $review.previewId
$headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
$sale = Invoke-StockFlowApi POST sales $cart
$replay = Invoke-StockFlowApi POST sales $cart
$sale.invoiceId -eq $replay.invoiceId
$headers.Remove('Idempotency-Key')
```

Only a current-price, full-payment walk-in purchase with no discount, delivery or special tier can omit the preview. Valid methods are CASH, BANK, BKASH and NAGAD. Non-cash payments require a manually verified providerRef. Avoid logging this field. Use the same key and unchanged body for an unknown result. A successful replay includes Idempotent-Replay true. Changed input for a committed key produces KEY_REUSED.

For the rollback demonstration use the isolated CheckoutIT test configuration. It registers a synchronous test listener that aborts a two-line sale immediately after the invoice insert. The test obtains a new physical connection, compares table counts, verifies stock and retries the same key. No endpoint can enable this failure.

## Concurrency demonstration

From backend, run `./mvnw verify -Dit.test=ConcurrencyIT` with an isolated test database. The two worker threads open transactions, record PostgreSQL backend PIDs and wait at a bounded barrier. Both then call the proxied checkout method. Only a 409 INSUFFICIENT_STOCK is an expected rejected sale. Other worker errors fail the run. Each round has a fresh variant, its own committed ten-unit opening and unique request keys. This resets the fixture without truncating any shared table.

The test checks exactly one successful checkout, one deduction, one sale line and one invoice linked to an allocation and a PDF event. It compares units sold with the final balance, reconciles every inventory row and checks the final number of sales and key claims across all rounds. A separate two-session race submits the same command with one key. Its results must carry identical IDs and exactly one replay flag.

## Using the till

Open /pos as a cashier, manager or administrator. Press Enter on an exact SKU or barcode. Repeating it changes the existing quantity. A partial search offers a choice. A blank payment field on preview means paid in full. The client sends the explicit confirmed amount at checkout. Close the review with Escape to make changes. A shortage preserves the cart.

If checkout has an uncertain outcome, return to /pos with the original account and tab. The pending key and request body are stored per staff ID in that tab's session storage until confirmed or definitively rejected. The browser does not retry in the background. Avoid closing the tab or clearing site storage before reconciliation. Inspect invoice history before creating another sale if the original tab is lost.

```powershell
Invoke-StockFlowApi GET 'sales?page=0&size=20'
Invoke-StockFlowApi GET "sales/$($sale.id)"
```

Cashier history is filtered by the signed-in cashier's ID. The detail view keeps the posted totals separate from the current balance. For the integration test in Chrome, use a fresh demo server and run `npm run test:browser -- e2e/pos.spec.ts`. The browser lets a checkout reach the server and drops the first response. The second attempt must carry the original key and return the original invoice.

## Invoice download and recovery

The worker renders committed snapshots to STORAGE_ROOT/invoices using OpenPDF. For names outside Latin fonts, install a system font with the required script so that Java can shape the text. Windows typically uses its logical Dialog font fallback. The print button requests only the PDF and observes Retry-After while a render is pending. A lease expires after two minutes. Five unsuccessful attempts mark the job DEAD. An administrator or manager can requeue a failed job. A reprint never modifies sale lines.

```powershell
$id = $sale.invoiceId
# After the worker completes, as the owning cashier or a manager
Invoke-WebRequest "$base/invoices/$id/pdf" -WebSession $browser -OutFile ./invoice.pdf
# As a manager, if a fresh render is needed
$headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
Invoke-StockFlowApi POST "invoices/$id/render" @{}
$headers.Remove('Idempotency-Key')
```

## Settlement

Use a registered buyer with enough credit and a received variant at BDT 230, with zero VAT. The document remains unchanged after debt collection. Only the open balance changes. Test on synthetic records.

```powershell
$cart = @{customerId=$buyer.id;items=@(@{variantId=$sku;quantity=2});method='CASH';paid='77.00'}
$cart.previewId = (Invoke-StockFlowApi POST sales/preview $cart).previewId
$headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
$sale = Invoke-StockFlowApi POST sales $cart
$body = @{direction='IN';method='BANK';amount='383.00';providerRef='DEMO-SETTLEMENT';allocations=@(@{saleId=$sale.id;amount='383.00'})}
$headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
$collection = Invoke-StockFlowApi POST payments $body
$repeat = Invoke-StockFlowApi POST payments $body
$collection.id -eq $repeat.id
$headers.Remove('Idempotency-Key')
Invoke-StockFlowApi GET "sales/$($sale.id)"
```

For a supplier use direction OUT and purchaseId on each allocation. Amounts must sum to the payment. All documents must have the same trading partner. Staff manually verify any non-cash reference. No money is transferred by this application.

## Durability check

Run `./mvnw verify -Dit.test=DurabilityIT` from backend. This test starts its own test cluster through the same fixture as the other database tests. It posts a sale, captures the invoice snapshot, movement and allocation, retires pooled connections and restarts the same database server with persistent data. It checks the postmaster start time changes, validates Flyway checksums, compares the stored evidence, reconciles the ledger and replays the original request. No server name, data path or port is accepted from a caller for the restart.
