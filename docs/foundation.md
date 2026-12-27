# SF-01 · Classroom shop

[PRD v1.0](../StockFlow-PRD.md) governs scope. [Acceptance register](../TASKS.md) maps FR-01 through FR-20. [Full ERD and columns](../DATABASE.md) and [locking protocol](../ARCHITECTURE.md) supplement this use-case map.

One shop, MAIN as the single default warehouse, BDT, whole units and Asia/Dhaka business dates. P0 covers staff, master data, receipt, ledger, POS, immutable invoices, manual settlement, dashboard and assignment with offline address fallback. Prove rollback, concurrency, replay and recovery before extending it. P1 adds reversals, counts, finance, zones, reports and replenishment. P2 covers optional warehouses, tracking, forecasts and communication. No funds transfer, tax filing or public customer lookup.

| Fictional login | Role | Start | Scenario and denial |
|---|---|---|---|
| owner | ADMIN | /dashboard | Create and suspend staff. Revoke suspended sessions on next access. |
| lead | MANAGER | /dashboard | Receive, trace balances, approve fees and assign stops. Cannot grant roles. |
| till-a, till-b | CASHIER | /pos | Sell and reprint own sales. No acquisition prices, margin or other cashier's invoices. |
| rider-a | DRIVER | /my-deliveries | Pick up assigned active stop. Lose access after completion. |
| rider-b | DRIVER | /my-deliveries | Second driver gets no details for rider-a's stop. |

## Decisions and ERD

Use one Spring transaction for every checkout, with PostgreSQL enforcing uniqueness across clients. Claim a normalized intent, lock customer then ordered stock, validate and write everything including the event. Failure after inserting the invoice must leave no new rows or balance change. Replays need current permission. Render committed snapshots outside locks. Dispatch has no ledger write. Round BDT HALF_UP to cents and costs to six places. The final eligible line absorbs discount rounding residue. The example 5% rate is illustrative. Zero-tax tests set their own rate.

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : holds
    ROLES ||--o{ USER_ROLES : grants
    USERS ||--o{ REQUEST_KEYS : claims
    USERS ||--o{ SALES : posts
    SUPPLIERS ||--o{ PURCHASES : supplies
    PURCHASES ||--o{ RECEIPTS : fulfills
    PRODUCTS ||--|{ PRODUCT_VARIANTS : groups
    PRODUCT_VARIANTS ||--|{ INVENTORY : stocks
    WAREHOUSES ||--o{ INVENTORY : contains
    INVENTORY ||--o{ STOCK_MOVEMENTS : explains
    CUSTOMERS ||--o{ CUSTOMER_ADDRESSES : saves
    CUSTOMERS o|--o{ SALES : buys
    PRODUCT_VARIANTS ||--o{ SALE_ITEMS : identifies
    SALES ||--|{ SALE_ITEMS : contains
    SALES ||--|| INVOICES : posts
    SALES ||--o| DELIVERIES : schedules
    USERS o|--o{ DELIVERIES : drives
    PAYMENTS ||--|{ PAYMENT_ALLOCATIONS : settles
    SALES o|--o{ PAYMENT_ALLOCATIONS : collects
    PURCHASES o|--o{ PAYMENT_ALLOCATIONS : pays
```

## Independent fixtures

* Catalogue isolation starts Osaka Eco LED Bulb at OSA-005 × 50, OSA-012 × 40 and OSA-018 × 20. Sell two 18 W bulbs at BDT 230.00 with zero VAT. Expect 460.00 paid and balances 50, 40, 18.
* Contention starts OSA-018 at +10 opening units costing 160.000000 each. Race 8 against 7. One invoice, one rejection, and 2 or 3 remaining. Reset between races.
* Invoice uses a separate +10 opening, registered buyer Demo North with BDT 1000.00 available credit and an approved manual delivery. Four at 230.00 less 20.00 line and 40.00 invoice discounts yield 860.00 net. Add 43.00 VAT and 80.00 delivery for 983.00 total. Cash 600.00 leaves 383.00 due. Product margin is 220.00 and stock is 6. Repeat the intent without changing either balance. Reject altered quantities under that key.
* Receiving starts from an empty SKU. Order ten, receive six, replay six, refuse five, receive four. Reconcile ledger, weighted cost and payable.
