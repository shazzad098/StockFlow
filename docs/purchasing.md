# Purchase order API

Use a manager or administrator session with the [PowerShell helper](../README.md). Start with the supplier and active SKU from the [partner examples](partners.md). Each supplier invoice number must be unique for that supplier. References are trimmed and uppercased.

```powershell
$draft = @{
  supplierId=$supplier.id
  supplierInvoiceNo='DEMO-PO-1'
  discount='10.00'
  freight='20.00'
  items=@(@{variantId=$sku;quantity=10;unitCost='159.00'})
}
$order = Invoke-StockFlowApi POST purchases $draft
Invoke-StockFlowApi GET 'purchases?state=DRAFT'
$path = "purchases/$($order.id)"
Invoke-StockFlowApi GET $path
$order = Invoke-StockFlowApi PATCH $path @{version=$order.version;draft=$draft}
$order = Invoke-StockFlowApi PATCH $path @{version=$order.version;state='ORDERED'}
```

Editing a draft replaces the unposted lines. Send either a whole draft or one state change. DRAFT and ORDERED can be cancelled before receipt. Approval freezes the lines but leaves stock and supplier debt unchanged. Freight and discounts are divided by line value. Round shares to cents and give the last positive line the remainder. If all line values are zero, only zero total charges are accepted. In the example the ordered landed value is BDT 1,600.00 and the amount due at approval is BDT 0.00.

## Receiving and inventory

Use the approved order above. The key identifies the intended receipt. Repeating the first call with its key returns the existing receipt. The second delivery needs a fresh key.

```powershell
$stock = (Invoke-StockFlowApi GET "inventory?variantId=$sku").items[0]
$line = $order.items[0].id
$body = @{warehouseId=$stock.warehouseId;items=@(@{purchaseItemId=$line;quantity=6})}
$headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
$first = Invoke-StockFlowApi POST "$path/receipts" $body
$again = Invoke-StockFlowApi POST "$path/receipts" $body
$headers['Idempotency-Key'] = [guid]::NewGuid().ToString()
$body.items[0].quantity = 4
Invoke-StockFlowApi POST "$path/receipts" $body
$headers.Remove('Idempotency-Key')
Invoke-StockFlowApi GET "$path"
Invoke-StockFlowApi GET "inventory/$($stock.id)/movements"
```

For the fixture, the first landed value is BDT 960.00 and the last is 640.00. With no other transactions the full payable is 1,600.00. Line discounts and freight were allocated before receipt. Use differences of cumulative rounded line values on partial receipts so the final receipt settles any fractional cent. Cashiers can view inventory quantities but have no access to movement history or average cost.
