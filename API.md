# StockFlow | REST API contract v1

Implementation target for the Spring MVC backend and TypeScript client. Use [database](DATABASE.md) for persistence rules and [architecture](ARCHITECTURE.md) for atomic operations. The routes below extend the PRD where it specified workflows without paths. They are proposed interfaces, not a deployed API.

## 1. Wire conventions

- Prefix every route with /api/v1. Use application/json in UTF-8 except multipart uploads, CSV and application/pdf. IDs are positive integers. Decimal money is a string with two fractional digits. Quantities are positive integers. Coordinates are decimal numbers supplied together.
- ISO 8601 timestamps include an offset. Report from and to are inclusive Dhaka calendar dates mapped to a half-open instant range ending at the next local midnight. Use zero-based page, default size 20, maximum 100 and allowlisted sort fields with ID as tie-breaker.
- Same-origin session cookie, HttpOnly, SameSite=Lax and Secure in deployment. GET /csrf before writes and refresh after login. Send the returned token as X-CSRF-TOKEN. The browser supplies the session cookie. Never put credentials or reset tokens in URLs or logs.
- Role codes A admin, M manager, C cashier, D driver, S authenticated and P public. AM means either. Own and assigned are enforced server-side. Do not serialize JPA entities. C never receives acquisition cost or margin. D receives only current assignment contact and destination fields.
- Success defaults are 200 reads and updates, 201 creations with Location, 204 empty deletes, 202 asynchronous work. Replayed commands return original result and Idempotent-Replay: true. Return X-Request-Id for support.
- K marks Idempotency-Key required. Generate one UUID per intent and reuse for identical retries. Scope by actor and operation, including target ID. Never replay a different body under the same key. V marks a version field required for compare-and-set. A stale version returns 409 with currentVersion. Refetch before submitting edits.
- Envelope for a list is shown below. On reads with no matches return an empty items array. Do not convert unavailable reports to zeros.

```json
{"items":[{"id":18,"sku":"OSA-018","label":"18 W","retailPrice":"230.00","available":10}],"page":0,"size":20,"totalElements":1,"totalPages":1}
```

## 2. Endpoint catalogue

Braces denote path parameters. Fields listed for each operation are the principal inputs or filters. A question mark marks optional input. Unless otherwise stated return the authorized resource with id and version on mutation.

### Identity, settings and controls • FR-01, FR-16

| Method and path | Access | Request → result |
|---|---|---|
| GET /csrf | P | token and headerName, no-store |
| POST /sessions | P | login, password → user, roles, capabilities. Rotate session |
| GET /sessions/current | S | identity and allowed actions |
| DELETE /sessions/current | S | invalidate session, 204 |
| PATCH /profile | S V | name, email? → updated profile |
| POST /profile/password | S | currentPassword, newPassword → revoke old sessions |
| POST /password-resets | P | email → generic 202 |
| POST /password-resets/confirm | P | token, newPassword → 204 once |
| GET /users | A | role, enabled, q → paginated staff |
| POST /users | A | login, name, roles, initialPassword → safe profile |
| PATCH /users/{id} | A V | enabled, roles → revoke stale capabilities |
| GET /login-events | A | userId, from, to → redacted records |
| GET /settings | AM | authorized shop settings |
| PUT /settings/{key} | A V | value, effectiveAt → versioned setting |
| GET /audit-logs | AM | actorId, entityType, entityId, from, to → scoped changes |

### Catalogue and partners • FR-02–03

| Method and path | Access | Request → result |
|---|---|---|
| GET /products | AMC | q, brandId, categoryId, active → summaries |
| POST /products | AM | name, categoryId, brandId?, variants[] → product with generated IDs |
| GET /products/{id} | AMC | variant list, safe prices |
| PATCH /products/{id} | AM V | name, categoryId, active → archive without erasing history |
| POST /products/{id}/variants | AM | sku, label, unit, prices, minimumStock → variant with inventory row |
| GET /variants | AMC | sku (exact), q (substring), barcode, warehouseId, availableOnly → paginated matches |
| PATCH /variants/{id} | AM V | prices, thresholds, active, reason → updated version |
| POST /products/{id}/image | AM | multipart image → media key |
| GET /variants/{id}/barcode | AM | printable label PDF |
| POST /products/import-preview | AM | multipart CSV → previewId, validRows, errors[] |
| POST /products/import | AM K | previewId, checksum → committed count or 422 |
| GET /customers | AMC | q, type → scoped directory |
| POST /customers | AMC | name, type, phone?, addresses[] → new customer. Credit limit managed by AM |
| PATCH /customers/{id} | AMC V | contacts. AM only for creditLimit |
| POST /customers/{id}/addresses | AMC | address, area, city, landmark?, coordinates? → addressId |
| PUT /customers/{id}/location | AMC V | addressId, latitude, longitude → saved pin |
| GET /suppliers | AM | q, variantId → directory |
| POST /suppliers | AM | company, contact, phone, leadDays, variantIds, addresses → supplier |
| PATCH /suppliers/{id} | AM V | contact, leadDays, addresses, variantIds, active → saved supplier |
| GET /partners/{type}/{id}/statement | AM | type customers or suppliers, from, to → documents, payments, balance |

For categories and brands provide GET and POST on /categories and /brands and PATCH on their /{id} resources. AM writes, AMC reads. Validate normalized unique names. Master data is deactivated via active=false.

### Purchasing and inventory • FR-04–05, FR-17

| Method and path | Access | Request → result |
|---|---|---|
| GET /purchases | AM | state, supplierId, from, to → orders |
| POST /purchases | AM | supplierId, supplierInvoiceNo, items[], freight, discount → DRAFT |
| GET /purchases/{id} | AM | lines, received, remaining, amount due |
| PATCH /purchases/{id} | AM V | draft changes or state ORDERED or CANCELLED |
| POST /purchases/{id}/receipts | AM K | warehouseId, items[{purchaseItemId,quantity}] → receiptId, state, remaining |
| GET /inventory | AMC | warehouseId, variantId, status → balances, role-filtered cost |
| GET /inventory/{id}/movements | AM | from, to, reason → signed ledger |
| POST /inventory/counts | AM K | inventoryId, capturedVersion, observedQty, reason → count request |
| POST /inventory/counts/{id}/approve | AM K V | confirm variance → signed adjustment or stale conflict |
| POST /inventory/transfers | AM K | fromWarehouseId, toWarehouseId, items → paired movements |
| GET /inventory/reorder | AM | warehouseId, supplierId → position, threshold, recommended, history warning |

### Checkout, cashbook and corrections • FR-06–10, FR-20

| Method and path | Access | Request → result |
|---|---|---|
| POST /sales/preview | AMC | cart, customerId?, deliveryQuoteId? → authoritative prices, tax, due and quote reference. No reservation |
| POST /sales | AMC K | checkout command → posted sale, invoice and optional delivery ID |
| GET /sales | AMC | from, to, customerId, q → C own records only |
| GET /sales/{id} | AMC | scoped lines, invoice, paid, due and return summary |
| GET /invoices/{id}/pdf | AMC | own scope. PDF or 202 with Retry-After while queued |
| POST /invoices/{id}/render | AM K | retry failed rendering without creating a sale |
| GET /verify/{opaqueCode} | P | limited invoice status, date and total. Rate limit and redact access logs |
| POST /payments | AMC K | direction, method, amount, providerRef?, allocations[] → receipt ID. C incoming on own sales only |
| GET /payments/{id}/receipt | AMC | scoped PDF |
| POST /returns | AMC K | saleId or purchaseId, items, reason, deliveryId? → REQUESTED. C own sales only |
| POST /returns/{id}/decision | AM K V | decision, conditions[], reason → debtReduction, refundDue, movements |
| POST /returns/{id}/refunds | AM K | method, amount, providerRef? → settlement |
| POST /expenses | AM K | categoryId, amount, incurredOn, method, proofKey? → pending expense |
| POST /expenses/{id}/approve | AM K V | approval → recognized expense |
| GET /expenses | AM | from, to, categoryId, state → records |

### Map and delivery • FR-11–13, FR-19

| Method and path | Access | Request → result |
|---|---|---|
| GET /map/{layer} | AMCD | layer customers, suppliers, deliveries, nearby-suppliers or sales-heatmap. Apply restrictions below |
| POST /deliveries/quote | AMC | addressId, method, manualFee? → quoteId, fee, method, rateVersion, expiresAt. AM approves manual fee |
| GET /deliveries | AMCD | state, driverId, date → scoped stop list with text fallback |
| GET /deliveries/{id} | AMCD | assignment, destination and permitted events |
| PATCH /deliveries/{id}/status | AMD K V | state, driverId?, reason?, returnId? → event and version |
| POST /deliveries/{id}/fixes | D K | latitude, longitude, recordedAt → 202 active consented trip only |
| POST /delivery-zones | A K | effectiveAt, bands[] → immutable new rate version |

AM may view all layers. C sees customers in sales context and own deliveries. D sees assigned active deliveries only. Use bbox=west,south,east,north for marker layers. Nearby search requires variantId, lat, lng and radiusKm. Heatmap accepts from, to, variantId and categoryId. Return area aggregates only, with separate suppressed and unmapped totals. Missing coordinates stay available through the delivery list.

AM assigns and reschedules. Assigned D can mark OUT_FOR_DELIVERY then DELIVERED or FAILED. Failure requires a reason. AM closes RETURNED only with a linked approved return. Server validates state, assignment and version together.

### Analytics and notifications • FR-14–19

| Method and path | Access | Request → result |
|---|---|---|
| GET /dashboard | AM | from, to → counts, net sales, purchase totals, balances and refresh time |
| GET /reports/sales | AM | from, to, groupBy=day, month, category, area, customer or variant → net totals |
| GET /reports/{kind} | AM | profit, expenses, purchases, inventory, supplier-performance, slow-moving or cashbook → scoped report |
| GET /exports/{kind} | AM | format=csv or pdf plus same filters. Also supports products, statements, purchase invoices and challans |
| GET /forecasts | AM | variantId, cutoff → predictions, MAE, baseline and limitations |
| GET /notifications | S | unreadOnly → own records |
| PATCH /notifications/{id} | S | read=true → own notification |

## 3. Worked requests

### A. Receipt

POST /purchases/41/receipts with Idempotency-Key 469af74b-c23d-4e7a-8f90-8337c7b9f122

```json
{"warehouseId":1,"items":[{"purchaseItemId":901,"quantity":6}]}
```

201 Created for a ten-unit order with no prior receipt

```json
{"receiptId":61,"purchaseId":41,"state":"PARTIAL","remaining":[{"purchaseItemId":901,"quantity":4}]}
```

### B. Cash sale with partial payment and delivery

POST /sales with Idempotency-Key b32f3f57-cb34-4b88-b224-8412451e06ac. Fixture uses a registered customer with sufficient credit, valid price reference, taxable base BDT 860, illustrative 5% VAT and a saved BDT 80 quote.

```json
{
  "customerId":72,"warehouseId":1,"previewId":"preview-201",
  "items":[{"variantId":18,"quantity":4,"lineDiscount":"20.00"}],
  "invoiceDiscount":"40.00","deliveryQuoteId":88,
  "method":"CASH","paid":"600.00"
}
```

201 Created with Location /api/v1/sales/501

```json
{
  "id":501,"invoiceId":801,"invoiceNumber":"SF-000801",
  "subtotal":"920.00","discount":"60.00","vat":"43.00",
  "deliveryFee":"80.00","total":"983.00","paid":"600.00",
  "due":"383.00","deliveryId":101,"pdfStatus":"PENDING"
}
```

A minimal walk-in sale may omit previewId for a current-price sale with no discounts, delivery or credit. Default warehouse comes from settings. For the PRD zero-tax fixture two units at BDT 230 require BDT 460. For any changed price after preview require confirmation again. Preview references must bind the actor, normalized cart, rate and expiry. They never replace server validation.

### C. Collect the balance and assign the stop

POST /payments with a fresh key. The example closes the prior receivable.

```json
{"direction":"IN","method":"BANK","providerRef":"DEMO-BANK-12","amount":"383.00","allocations":[{"saleId":501,"amount":"383.00"}]}
```

PATCH /deliveries/101/status with another fresh key as manager

```json
{"version":0,"state":"ASSIGNED","driverId":12}
```

A driver subsequently uses version 1 for pickup. A replay of the original assignment with its key returns the same result before checking the stale version, subject to current authorization.

## 4. Errors and client policy

```json
{"status":409,"code":"INSUFFICIENT_STOCK","message":"Only 2 units remain.","requestId":"demo-0042","details":{"variantId":18,"available":2,"requested":7}}
```

| Status | Stable codes | Client response |
|---|---|---|
| 400 | MALFORMED_JSON, MISSING_KEY, INVALID_FILTER | Fix request structure |
| 401 | SESSION_EXPIRED | Clear sensitive cache, sign in and reconcile pending intent |
| 403 | FORBIDDEN, CSRF_INVALID | Refresh token for CSRF only. Never elevate access |
| 404 | NOT_FOUND | Use for invisible object IDs where enumeration would leak data |
| 409 | INSUFFICIENT_STOCK, STALE_VERSION, PRICE_CHANGED, KEY_REUSED, DUPLICATE_REFERENCE, INVALID_TRANSITION | Refetch relevant record. Resolve intent before changing key |
| 422 | VALIDATION_FAILED, CREDIT_LIMIT, OVER_RECEIPT, OVER_RETURN, QUOTE_EXPIRED | Return field paths and quantities. Keep edits |
| 429 | RATE_LIMITED | Honor Retry-After |
| 503 | LOCK_RETRY_EXHAUSTED, PROVIDER_UNAVAILABLE | Retry unchanged intent after delay or select approved fallback |

Never return stack traces, raw SQL or secret values. Validate OpenAPI schemas against actual DTOs. Add integration cases for unauthorized IDs, missing keys, stale state, duplicate replay, partial payments and the example arithmetic.

