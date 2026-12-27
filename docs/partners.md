# Trading partner API examples

Use the [PowerShell session helper](../README.md) and a manager login. Run the [catalogue fixture](catalogue.md) through product creation first and retain the variant ID.

```powershell
$home = @{label='Home';address='Lane A';area='North';city='Demo';isDefault=$true}
$buyer = Invoke-StockFlowApi POST customers @{name='Demo Buyer';type='RETAIL';creditLimit='1000.00';addresses=@($home)}
Invoke-StockFlowApi PATCH "customers/$($buyer.id)" @{version=$buyer.version;creditLimit='1100.00'}
Invoke-StockFlowApi POST "customers/$($buyer.id)/addresses" @{address='Lane B';area='South';city='Demo'}
Invoke-StockFlowApi GET 'customers?type=RETAIL&q=Demo'
$sku = $product.variants[0].id
$supplier = Invoke-StockFlowApi POST suppliers @{company='Demo Supply';contact='Demo';phone='TEST';leadDays=4;variantIds=@($sku);addresses=@($home)}
Invoke-StockFlowApi GET "suppliers?variantId=$sku"
Invoke-StockFlowApi PATCH "suppliers/$($supplier.id)" @{version=$supplier.version;leadDays=5}
```

Send an existing address ID to edit that row. Omit the ID for a new address. Customer and supplier edits never delete an omitted address. A replacement variantIds list changes the supplier's set of supplied SKUs. Cashiers must omit creditLimit and active. Their customer responses omit the limit. Only managers and administrators can read and change supplier records.
