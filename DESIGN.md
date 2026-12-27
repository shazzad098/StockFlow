# StockFlow | Interface and interaction specification

CSE352 • Advanced Java Lab • Southeast University • Specification 1.0

Use [API](API.md) for payloads, [architecture](ARCHITECTURE.md) for transaction boundaries and [tasks](TASKS.md) for release order. Screen paths below are browser routes. These are proposed designs for a staff web application.

## 1. Design goals

A cashier should confirm a sale without switching tabs. A manager should trace every balance to its source. A driver should find the next destination on a small phone without seeing the shop's finances. Keep the order total and the effect on stock visible before committing a change.

| Role | Landing route | Visible actions | Restrictions |
|---|---|---|---|
| Admin | /dashboard | All modules, accounts, settings, audit | Confirm high-impact changes |
| Manager | /dashboard | Receive, adjust, approve, dispatch, analyze | Own profile only for account changes |
| Cashier | /pos | Search, sell, register customer, reprint own invoices, request returns | No cost or profit. Own sales and deliveries only |
| Driver | /my-deliveries | Open assigned stop, call, navigate, update status | Only active assignments. Clear data when assignment ends |

The menu uses the current session's capabilities. Server authorization applies independently. A deep link must never briefly render data from an earlier user. Clear cached views on logout, suspension or role change.

## 2. Visual system

| Token | Value | Usage |
|---|---|---|
| canvas / surface | #F4F7FA / #FFFFFF | Page and working area |
| ink / muted | #112C46 / #475569 | Headings, values and helper text |
| primary / hover | #00776F / #005D57 | Confirm actions with white text |
| border / focus | #CBD5E1 / #1D4ED8 | Separators and 3px focus ring |
| danger | #B91C1C on #FEF2F2 | Rejected sale or overdue amount |
| caution | #854D0E on #FEF9C3 | Stock warning and pending approval |
| success | #166534 on #F0FDF4 | Completed movement or delivery |

Use Inter with system sans-serif fallback and Noto Sans Bengali for Bengali names. Use tabular numerals, 14/20 px table text, 16/24 px form text, 20/28 px section titles and 28/36 px page titles. Use a 4 px spacing unit, 8 px corners and 24 px desktop gutters. Aim for 44 px touch targets. Keep labels above inputs. Never rely on color alone.

At 1280 px and up use a 232 px sidebar, 64 px header and 12-column workspace. At 768–1279 px collapse navigation to a drawer and use two summary columns. Below 768 px use one column, accessible cards for rows, a sticky primary action and full-width dialogs. Verify 360, 768, 1280 and 1440 px. Avoid horizontal page scrolling. Tables with many columns may scroll inside a labelled region.

## 3. Screen inventory and interaction contracts

### Sign-in and administration • FR-01

- /login has login, password visibility toggle, submit and reset link when enabled. Generic failure leaves the login intact and clears password. Return only to a permitted in-app destination.
- /profile supports changing password and contact details. /admin/users filters accounts by status and role. Show assigned work before suspension. /admin/settings manages shop details, VAT example, warehouse origin, rate versions and effective dates.
- /admin/audit filters date, actor, entity and action. Use read-only before/after values. Keep credentials, tokens and raw locations out of logs.

### Overview and reporting • FR-14, FR-15, FR-19

- /dashboard shows Dhaka date range and last refresh. Lead with net sales, low stock, receivables and pending dispatches. Below show product/customer/supplier counts, monthly sales, purchases and zero stock. Financial cards require permission.
- /reports offers daily and monthly trends, purchase vs sales, expense vs profit, category/area breakdown, slow movers, top SKUs and top customers. Clicking a bar opens filtered records. Preserve filters in the URL without including personal information. Export the same date and role scope.
- Show a table alternative for every chart. A zero-value report says “No posted sales in this period”. A failed query says “Sales unavailable” with Retry. Never substitute zero for an error.
- /notifications groups unread items by severity. Open a stock alert directly on the affected SKU. Acknowledging an alert does not replenish stock.

### Catalogue, partners and receiving • FR-02–05

| Route | Main controls | Validation and recovery |
|---|---|---|
| /products | Image, name, category, brand, variant grid, barcode labels, CSV preview | Mark duplicate SKU on its row. Archive referenced products. Preview CSV errors before import |
| /customers | Type, phone, addresses, price tier, credit and history | Credit requires a named customer. Hide financial history outside allowed roles |
| /suppliers | Contacts, SKUs, lead time, promised dates, map, history | Warn on repeated invoice number for this supplier |
| /purchases/:id | Draft lines, discount, freight, approve, receive, print | Show ordered, already received, receiving now and remaining side by side |
| /inventory | Warehouse filter, available units, threshold, movement drawer | Show document, actor, time, signed delta and resulting balance |
| /inventory/counts | Expected, counted, variance, reason and approval | A stale version requires a recount. Transfers show both locations |

### Checkout • FR-06–08, FR-20

At desktop width use seven columns for search and cart, five for payment. At phone width show a cart summary bar and open payment as a full screen with a back action. Keep cart data in memory and retain the pending request key for uncertain outcomes. Never silently post offline.

1. Focus SKU search. Enter scans one exact active SKU. A partial match opens the variant list. Repeated scans increment the existing line. Allow keyboard quantity edits and removal with Undo before confirmation.
2. Select walk-in or registered buyer. Show price tier, line discounts, invoice discount, tax, delivery fee, paid and due. Display a review warning on price changes. Use server quotes for confirmation.
3. Require method for positive payment, reference for non-cash, and an address for delivery. Disable Confirm while pending. A keyboard shortcut may open review but must not bypass it.
4. On success open /sales/:id with invoice number, amount received, outstanding amount, Print and New sale. If the PDF is pending, show “Sale saved. Preparing invoice.” Retry the PDF request only.
5. On a timeout show “Checking whether this sale was saved”. Retry the unchanged body with its original key. Do not offer another checkout until reconciled. For a definitive shortage, highlight the SKU, announce available units and retain the cart. Editing a rejected cart creates a new intent.

**Acceptance fixture** — Four OSA-018 units at BDT 230, discounts of 20 and 40, illustrative VAT 43 and delivery 80 display BDT 983.00. BDT 600.00 paid leaves BDT 383.00. A cashier cannot see acquisition cost in the DOM or network response.

### Finance and corrections • FR-08–10

/payments opens a partner statement with outstanding documents and allocation amounts. /returns starts from an invoice or receipt. Show original units, previously returned quantity, eligible quantity, condition, debt reduction and refund separately. Require manager confirmation and prevent repeated approval. /expenses records category, amount, date, proof and approver. Display cash drawer entries separately from bank and mobile payment records.

### Dispatch and location • FR-11–13

/dispatch uses a synchronized stop list and Leaflet map. /my-deliveries defaults to a list on mobile. Selecting a row highlights its marker and vice versa. Use a pin for customers, square for suppliers and numbered markers for stops. Include a legend and text status. Keep visible OpenStreetMap attribution. Load the list even if tiles fail.

| State | Action | Feedback |
|---|---|---|
| Address draft | Enter text, landmark and area. Optionally drop or move pin or request device location | Display coordinates and accuracy. Never silently infer a missing pin |
| Quote | Choose approved manual fee or request estimate | Show distance type, rate, effective version and fee. Expire on destination change |
| Pending / assigned | Manager assigns active driver. Driver accepts pickup | Announce assignment and refresh only authorized rows |
| Out for delivery | Mark delivered or failed with reason | Confirm completion. Remove closed stop from driver cache |
| Failed | Manager reschedules or links approved return | State explicitly that failure alone leaves inventory unchanged |

Disable optional tracking until the driver opts in. Stop and clear tracking on completion. P2 heatmap uses aggregate bins, an accessible table and separate suppressed/unmapped totals. Avoid exact customer dots in shared analytics.

### Inventory intelligence • FR-17–19

/insights lists SKU, days of history, on-hand, incoming, lead time, safety stock and suggested quantity. Expand any recommendation to reveal the arithmetic. A purchase draft requires deliberate review. Chart historical and estimated weeks with solid and dashed lines, mark forecast origin, display baseline and model MAE in units, and label sparse history or stockout periods.

## 4. Shared components and verification

- Build AppShell, CapabilityGate, MoneyField, QuantityField, VariantPicker, PartnerCombobox, DataTable, LedgerDrawer, InvoicePreview, MapPicker, StatusBadge, ErrorSummary and ConfirmDialog. Keep API mapping outside presentational components.
- A dialog traps focus while open, closes on Escape before posting and returns focus to the trigger. Announce updates in a live region. Use persistent inline errors for rejected operations. Provide keyboard alternatives for pins and charts.
- Render BDT with two decimals, negative values with a minus sign, integer quantities and Dhaka-local timestamps. Print A4 invoices with repeated headings, page numbers, totals kept together, and no navigation. Long SKU names wrap without obscuring quantity.
- Verify loading, empty, unauthorized, conflict, offline, server error and successful states. Test long Bengali names, zoom at 200%, keyboard-only checkout and the 360 px delivery list. Take screenshots using fictional data only.
