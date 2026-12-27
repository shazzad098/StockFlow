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

## Assignment and map scope

A manager can select a pending stop and assign an enabled driver. The board uses the same paged results for markers and text, including unpinned stops in the list only. District matches the saved area. Day boundaries use Dhaka time. The dedicated map endpoints accept a west,south,east,north bounding box. Drivers can retrieve only their own active deliveries. The customer and supplier map layers are unavailable to drivers.

```powershell
$drivers = Invoke-StockFlowApi GET deliveries/drivers
$stop = Invoke-StockFlowApi GET "deliveries/$($deliverySale.deliveryId)"
Invoke-StockFlowApi GET 'deliveries?state=PENDING&district=North'
Invoke-StockFlowApi GET 'map/customers?bbox=90,23,91,24'
Invoke-StockFlowApi GET 'map/suppliers?bbox=90,23,91,24'
Invoke-StockFlowApi GET 'map/deliveries?state=PENDING'
$headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
$assigned = Invoke-StockFlowApi PATCH "deliveries/$($stop.id)/status" @{version=$stop.version;state='ASSIGNED';driverId=$drivers[0].id}
$headers.Remove('Idempotency-Key')
```

## Pickup and completion

Sign in as the assigned driver and refresh the session helper's CSRF header. Pickup and completion each need a new request key. Reusing a key never reopens access after completion.

```powershell
$headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
$trip = Invoke-StockFlowApi PATCH "deliveries/$($stop.id)/status" @{state='OUT_FOR_DELIVERY';version=$assigned.version}
$headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
Invoke-StockFlowApi PATCH "deliveries/$($stop.id)/status" @{state='DELIVERED';version=$trip.version;reason='Confirmed'}
$headers.Remove('Idempotency-Key')
```

To simulate an unsuccessful stop use FAILED with a nonblank reason in place of DELIVERED. In the manager session, refresh the failed stop and PATCH PENDING using the current version and a new key. This clears the assignment. Assign another driver to try again. The service records events and does not call the stock ledger.
