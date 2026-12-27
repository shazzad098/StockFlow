# StockFlow

A staff application for a single retail shop. See the [scope and fixture guide](docs/foundation.md), [product requirements](StockFlow-PRD.md) and [verified backlog](TASKS.md). A checked task has a revision and evidence at the bottom of the backlog.

## Run the classroom demo

[Submission report](docs/submission.md) · [Walkthrough video](docs/StockFlow.webm) · [API snapshot](docs/openapi.json) · [Release checks](docs/release.md) · [Benchmark](docs/performance.md)

The Windows launcher requires PowerShell 7.4+, JDK 21 and PostgreSQL 17 binaries. The original workspace already includes local tools. The submission zip includes StockFlow.jar and source. It omits third-party runtimes and private work folders. On another computer set JAVA_HOME to the JDK and STOCKFLOW_TEST_PG_BIN to the PostgreSQL bin directory, or install the Windows PostgreSQL binaries with the npm command under PostgreSQL below. Extract to a short local path with space for a new disposable database.

From the project root in PowerShell, run the following.

```powershell
.\infra\classroom.ps1
```

Choose a temporary password with at least eight characters. When startup finishes, open [StockFlow](http://127.0.0.1:8080) in Chrome. Sign in as **lead** with the chosen password. The other demo users are **owner**, **till-a**, **till-b**, **rider-a** and **rider-b**. See the [viva steps](docs/submission.md#viva-guide) for the BDT 983 sale. In the launch window press Enter to stop the app and database after completing all writes.

The launcher uses loopback ports 8080 and 57577. It creates a new folder under .tools for every run and retains the old data for inspection. Avoid real customer information. The ordinary demo profile provisions accounts only. Adding the classroom profile on first startup adds the sample SKU balances, buyer, supplier and illustrative 5% VAT. Build from source by running npm ci and npm run build in frontend before Maven package in backend. The launcher selects StockFlow.jar at the project root when present, then falls back to the backend build.

## Backend

Use a JDK 21 installation and set JAVA_HOME to its directory. On this Windows workspace, if the local tools are present, the following works from the project root.

```powershell
$env:JAVA_HOME = (Get-ChildItem .tools/jdk* -Directory | Select-Object -First 1).FullName
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
Set-Location backend
.\mvnw.cmd -version
.\mvnw.cmd test
.\mvnw.cmd verify
```

On Unix use `./mvnw`. The wrapper downloads Maven 3.9.11 on first use. Surefire runs *Test classes. Failsafe runs *IT classes during verify. StartupIT now starts the full web context with an isolated PostgreSQL database. An invalid shop time zone must fail startup. A normal application launch requires PostgreSQL.

The environment variable names are in [.env.example](.env.example). Supply values in the process environment. Spring does not load a .env file automatically. Use separate databases for local, demo, test and production. Only run against a database you created for that purpose. Hibernate validates the schema and Flyway owns migrations. Production uses the prod profile behind HTTPS.

Keep local tools, credentials, storage, exports and test databases out of Git.

## Client

Use Node 22.12+ or a later supported release with npm. Start in frontend. Install the lockfile with `npm ci`. Run `npm run lint`, `npm run typecheck`, `npm run test:ci`, `npm run build` and `npm run test:browser`. The browser suite starts its own Vite dev server on port 5173 and uses installed Chrome. Set STOCKFLOW_BROWSER to msedge for Edge. Close any previous Vite instance before testing.

During development, use `npm run dev`. Vite proxies /api to Spring on loopback port 8080. All type and font assets are bundled locally. The navigation drawer uses a native modal dialog to restore focus to its trigger on Escape.

## PostgreSQL

For development, set the Spring variables in .env.example in the calling shell, including a new private password. Run `docker compose -f infra/compose.yaml up -d db` from the root. The database stays on loopback port 55432. Use `docker compose -f infra/compose.yaml stop db` to stop it without destroying the volume.

For tests, `mvnw.cmd verify` defaults to Testcontainers with PostgreSQL 17.12. If Docker is unavailable, point STOCKFLOW_TEST_PG_BIN at a local PostgreSQL bin directory containing initdb, pg_ctl and postgres. The suite initializes a new password-protected cluster under backend/target, starts it on a temporary loopback port, creates stockflow_test and requests shutdown when the test JVM exits. This path does not use your development database. Only run Maven clean after tests have stopped.

This Windows workspace has the binaries locally. To reproduce from the repository root with Node and JDK 21:

```powershell
npm.cmd install --prefix .tools --ignore-scripts --no-audit --no-fund @embedded-postgres/windows-x64@17.12.0-beta.19
$env:STOCKFLOW_TEST_PG_BIN = (Resolve-Path .tools/node_modules/@embedded-postgres/windows-x64/native/bin).Path
Set-Location backend
.\mvnw.cmd verify
```

## HTTP examples

With Spring running locally, inspect the schema with `curl.exe -fsS http://127.0.0.1:8080/api/v1/openapi`. Example token request in PowerShell:

```powershell
$base = 'http://127.0.0.1:8080/api/v1'
$token = Invoke-RestMethod "$base/csrf" -SessionVariable browser
$headers = @{ 'X-CSRF-TOKEN' = $token.token }
```

Reuse the web session for writes. Refresh the token after authentication. Avoid sharing the token, session cookie or password. Pagination is zero-based and limited to 100 entries per request. Supply X-Request-Id for a support reference or read the generated ID from the response.

## Database changes

V001 creates roles, staff membership, access history, reset token storage, shop settings and warehouses. Flyway seeds four roles, MAIN and an initial zero VAT rate for the classroom shop. Staff credentials are never seeded by migrations. Login IDs use lowercase ASCII with surrounding spaces removed. Display names preserve Unicode.

To check the initial schema independently, run the following after configuring test PostgreSQL.

```powershell
.\mvnw.cmd verify '-Dit.test=IdentityMigrationIT'
```

The test validates Flyway checksums, checks all four codes and the MAIN default, then attempts a second default, a duplicate normalized login and invalid unnormalized logins. Each rejected insert is a separate transaction.

## First login and identity API

In a new local database, set SPRING_PROFILES_ACTIVE to local and supply STOCKFLOW_BOOTSTRAP_PASSWORD for the first start. Only an empty users table is eligible. The login is owner. Passwords require 8 characters with a maximum of 72 UTF-8 bytes for BCrypt. In a separate demo database, the demo profile also provisions lead, till-a, till-b, rider-a and rider-b with that temporary secret. Use fictional data only. Omit the bootstrap value on later starts. No bootstrap runs under prod.

```powershell
# From backend in PowerShell 7, after setting database variables
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:STOCKFLOW_BOOTSTRAP_PASSWORD = Read-Host -MaskInput 'First administrator password'
try { .\mvnw.cmd spring-boot:run } finally { Remove-Item Env:STOCKFLOW_BOOTSTRAP_PASSWORD }
```

In another PowerShell 7 terminal use the HTTP example above first, then call the following on a disposable local database.

```powershell
function Invoke-StockFlowApi($method,$path,$body) {
  $argsForRequest = @{Method=$method; Uri="$base/$path"; WebSession=$browser; Headers=$headers}
  if ($null -ne $body) {
    $argsForRequest.Body = $body | ConvertTo-Json -Depth 8
    $argsForRequest.ContentType = 'application/json'
  }
  Invoke-RestMethod @argsForRequest
}
$me = Invoke-StockFlowApi POST sessions @{login='owner'; password=(Read-Host -MaskInput 'Password')}
$headers['X-CSRF-TOKEN'] = (Invoke-RestMethod "$base/csrf" -WebSession $browser).token
Invoke-StockFlowApi GET sessions/current
$me = Invoke-StockFlowApi PATCH profile @{version=$me.version; name='Demo operator'}
$staff = Invoke-StockFlowApi POST users @{login='extra-till'; name='Demo cashier'; roles=@('CASHIER'); initialPassword=(Read-Host -MaskInput 'New staff password')}
Invoke-StockFlowApi GET 'users?role=CASHIER&enabled=true'
Invoke-StockFlowApi PATCH "users/$($staff.id)" @{enabled=$false; roles=@('CASHIER'); version=$staff.version}
Invoke-StockFlowApi GET "login-events?userId=$($me.id)"
Invoke-StockFlowApi DELETE sessions/current
# Alternatively, while signed in, change password and invalidate existing sessions
# Invoke-StockFlowApi POST profile/password @{currentPassword=(Read-Host -MaskInput 'Current'); newPassword=(Read-Host -MaskInput 'New')}
```

A role change or suspension invalidates outstanding session tickets on their next authenticated call. The requesting administrator cannot suspend themselves or remove their own administrator role. Password reset is part of SF-31.

## Navigation checks

Set STOCKFLOW_E2E_PASSWORD in the test terminal only to exercise all role checks against a dedicated demo server. Use `npm run test:browser` in frontend. Without that value the four responsive checks run with a simulated session and the server-backed checks are reported as skipped. No credentials are saved by the browser suite.

## Automated checks

Run `./infra/verify.ps1` in PowerShell 7 at the project root after configuring JAVA_HOME and the isolated database test route above. The server check runs Maven verify (including integration tests) and captures the Maven dependency tree. The client check starts with npm ci. It records installed versions, lint, types, unit tests, build and Chrome checks. Use `-Part server` or `-Part client` to run either independently. Set STOCKFLOW_E2E_PASSWORD only when the matching demo service is ready on loopback port 8080.

Inspect the command transcripts in .tools/checks locally. The script stops on a nonzero exit. Only sanitized evidence belongs in docs/evidence. Review skipped browser tests separately from passes.

V002 adds master data and warehouse balances. On each variant insert, a PostgreSQL trigger creates its zero balance in MAIN within the same transaction. There is no opening movement until stock is actually received or opened. Do not insert a second inventory row for that pair. If MAIN is missing, the insert fails instead of exposing an unstocked variant. Non-null SKU and barcode values must already be trimmed and uppercased. The data layer rejects invalid coordinate pairs and negative balances.

`CatalogueMigrationIT` checks both fresh migration and an isolated V001 schema with existing staff upgraded to V002. Constraint failures use independent transactions. The test only uses synthetic contacts.

See [catalogue API examples](docs/catalogue.md) for product creation, variant changes, images and archive.
See [partner API examples](docs/partners.md) for supplier SKUs, customer credit and address book operations.

## Stock ledger

V003 creates purchase orders, partial receipt tables and immutable movement history. An opening is an internal operation in the inventory ledger. A new SKU has a lockable zero row. A first opening of ten units at 160.000000 posts one positive movement. Repeating the opening is rejected even if later sales bring on-hand back to zero.

The ledger participates in the caller's transaction. Lock every affected variant in ascending ID order, then every warehouse and variant pair before computing changes. Only the ledger updates the balance and writes movements. Inventory movement sources must belong to that inventory row. The test fixture uses a separate committed setup and a rolled-back opening before checking the actual opening.

Run `./mvnw verify -Dit.test=LedgerIT` in backend to apply V003 from empty and from V002, try to mutate an existing movement, and compare the balances with the ledger sums.
See [purchase API examples](docs/purchasing.md) for draft, approval and allocation rules.

## Atomic commands

V004 adds sales, immutable invoice snapshots, settlement targets and delivery snapshots. V005 adds the request key, audit log and outbox. No worker may observe an event until the business transaction commits. The claim service requires an existing transaction and a typed, normalized command. Each caller must authorize the operation first and supply a current authorization check for replay. Keys are scoped by actor and operation including any target ID. The saved response excludes provider references, addresses and credentials.

Run `./mvnw verify -Dit.test=IntentsIT` from backend for the V003 to V004 to V005 path. The rollback fixture writes an audit row and event, throws before returning and checks all three tables outside the failed transaction. A subsequent claim must succeed. A changed payload or withdrawn permission must prevent replay.

## Checkout pricing

The classroom rate starts at zero. The pricing test uses 5 percent. VAT is calculated on the discounted basket and apportioned to its lines, with the final eligible line absorbing rounding differences. Purchase charges and invoice discounts use the same residual rule. Equal-discount duplicate lines combine their quantities and discount amounts. Incompatible line discounts require correction.

The documents do not specify a cashier discount ceiling. The current policy restricts nonzero manual discounts to managers and administrators. The BDT 983 example therefore uses a manager, a named buyer and an approved delivery. Sales without a named customer require full payment.

Use `./mvnw test` in backend to check the BDT fixture, the exact credit boundary and a one-cent excess, overpayment, negative values, unsupported discounts, quantity overflow and deterministic allocation.
See [checkout API examples](docs/checkout.md) for preview, confirmation, replay and the rollback test.

## Dashboard

For an authenticated manager or administrator, run `Invoke-StockFlowApi GET 'dashboard?from=2026-12-01&to=2026-12-31'` with the session helper. The default is today in Asia/Dhaka. The range is inclusive. Monthly sales cover the calendar month of the end date. Net product sales exclude tax and delivery. Purchases use posted receipt value and date. Receivables and payables use all open documents, independently of the period. Stock counts distinguish zero from positive low stock. Each request uses a repeatable-read transaction.
See [location examples](docs/dispatch.md) for manual pins and map privacy.

