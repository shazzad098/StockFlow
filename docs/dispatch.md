# Delivery and location examples

In the [staff helper](../README.md), sign in as a manager. Use only synthetic addresses in the demo. Select a registered customer with a saved address. The customer's version guards the address update.

```powershell
$buyer = (Invoke-StockFlowApi GET 'customers?q=Demo').items[0]
$address = $buyer.addresses[0].id
$buyer = Invoke-StockFlowApi PUT "customers/$($buyer.id)/location" @{version=$buyer.version;addressId=$address;latitude=23.812345;longitude=90.412345}
```

Set both values to null to clear a pin. The text address is preserved and dispatch remains manual. The customer and supplier screens open maps only on user action. Opening a public map discloses the viewed tile area to the provider. No address text is geocoded. Do not use public services for real records. Configure VITE_TILE_URL before building to select a compatible private tile service if needed. Review attribution when changing providers.

The default browser layer follows the [OSM tile policy](https://operations.osmfoundation.org/policies/tiles/). There is no background prefetch or public address search. Review the [Nominatim policy](https://operations.osmfoundation.org/policies/nominatim/) before enabling search. Browser tests intercept public tile requests.

## Delivery checkout

A manager approves a manual fee for a saved destination. A cashier can request the latest valid approved fee. A quote expires after 15 minutes or on address version change. Confirmed stops use the stored address snapshot. Map availability has no effect on billing.

```powershell
$quote = Invoke-StockFlowApi POST deliveries/quote @{addressId=$address;method='MANUAL';manualFee='80.00'}
$approved = Invoke-StockFlowApi POST deliveries/quote @{addressId=$address;method='APPROVED'}
$cart = @{customerId=$buyer.id;deliveryQuoteId=$approved.quoteId;items=@(@{variantId=$sku;quantity=1});method='CASH'}
$review = Invoke-StockFlowApi POST sales/preview $cart
$cart.previewId = $review.previewId
$cart.paid = $review.quote.total
$headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
$deliverySale = Invoke-StockFlowApi POST sales $cart
$headers.Remove('Idempotency-Key')
```
