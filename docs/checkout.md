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
