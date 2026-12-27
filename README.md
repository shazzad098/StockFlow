# StockFlow

A staff application for a single retail shop. See the [scope and fixture guide](docs/foundation.md), [product requirements](StockFlow-PRD.md) and [verified backlog](TASKS.md). A checked task has a revision and evidence at the bottom of the backlog.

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

On Unix use `./mvnw`. The wrapper downloads Maven 3.9.11 on first use. Surefire runs *Test classes. Failsafe runs *IT classes during verify. The bootstrap startup test isolates the web context from the database. An invalid shop time zone must fail startup. A normal application launch requires PostgreSQL.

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
