# Catalogue API examples

Use the signed-in manager or administrator session and PowerShell 7 helper from the [README](../README.md). Run in a fresh demo database before signing out. All examples use fictional products.

```powershell
$category = Invoke-StockFlowApi POST categories @{name='Lights'}
$brand = Invoke-StockFlowApi POST brands @{name='Osaka'}
Invoke-StockFlowApi GET categories
Invoke-StockFlowApi GET brands
Invoke-StockFlowApi PATCH "categories/$($category.id)" @{version=$category.version;name='Lighting'}
Invoke-StockFlowApi PATCH "brands/$($brand.id)" @{version=$brand.version;active=$true}
$line = @{sku='OSA-018';label='18 W';unit='pc';purchaseCost='160.000000';retailPrice='230.00';wholesalePrice='210.00';minimumStock=4}
$product = Invoke-StockFlowApi POST products @{categoryId=$category.id;brandId=$brand.id;name='Osaka Eco LED Bulb';variants=@($line)}
$id = $product.id
Invoke-StockFlowApi POST "products/$id/variants" @{sku='OSA-005';label='5 W';unit='pc';purchaseCost='55.00';retailPrice='90.00';wholesalePrice='80.00'}
Invoke-StockFlowApi GET "products/$id"
Invoke-StockFlowApi GET 'products?q=osaka'
Invoke-StockFlowApi GET 'variants?sku=osa-018'
Invoke-StockFlowApi GET 'variants?q=OSA-018'
$variant = $product.variants[0]
Invoke-StockFlowApi PATCH "variants/$($variant.id)" @{version=$variant.version;retailPrice='240.00';reason='Demo price change'}
# Optional small PNG supplied locally as bulb.png
Invoke-RestMethod "$base/products/$id/image" -Method Post -Headers $headers -WebSession $browser -Form @{image=(Get-Item ./bulb.png)}
Invoke-RestMethod "$base/products/$id/image" -WebSession $browser -OutFile ./preview.png
$current = Invoke-StockFlowApi GET "products/$id"
Invoke-StockFlowApi PATCH "products/$id" @{version=$current.version;active=$false}
```

Acquisition cost is omitted for cashiers, including reads of individual products. Archive keeps the underlying rows and hides the product from checkout search. Use active=false in a manager product query to retrieve archived products. Image uploads accept decodable PNG or JPEG and are re-encoded outside the web root. The record and the optional upload use separate HTTP requests.

