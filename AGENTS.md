# StockFlow | Repository instructions

This file is intended for the repository root. It applies to people and coding assistants developing the CSE352 Advanced Java Lab project. This pack contains specifications only. Check the actual repository before assuming a build tool, directory or command exists.

## Start each change

1. Read [TASKS](TASKS.md) and choose a ready, unfinished item within the requested scope. Check dependencies and current working changes. Preserve unrelated edits.
2. Read the relevant [design](DESIGN.md), [architecture](ARCHITECTURE.md), [schema](DATABASE.md) and [API](API.md) sections. The approved StockFlow PRD v1.0 defines FR-01 through FR-20. Clarify material conflicts rather than silently changing user-visible financial rules.
3. Write down the expected behavior, failure path and test fixture. Keep patches small enough to review. Update the contract and tests together when behavior changes.
4. Do not claim a migration, benchmark, test, deployment or screen is complete without evidence. If a service is unavailable, report the blocked check and run independent checks.

## Repository conventions

- Proposed directories are backend, frontend, infra and docs. Keep these six Markdown files together for relative links. Place AGENTS.md at the root when using this pack as project instructions.
- Java 21 with Maven Wrapper, Spring Boot MVC, Security, JPA, PostgreSQL and Flyway. Select compatible dependency versions at bootstrap and commit the wrapper and frontend lockfile. Use Spring dependency management where possible.
- Use feature packages rooted at bd.edu.seu.stockflow. Java classes use PascalCase, methods camelCase and database fields snake_case. Prefer constructor injection, immutable request records, explicit mappers and cohesive service methods. Controllers translate HTTP. Domain rules belong in services and value objects.
- React and TypeScript strict mode. Keep DTOs, adapters and UI separate. Centralize CSRF handling, request IDs, money formatting, pagination and error decoding. No duplicated pricing engine in the browser. Avoid binary floating-point for payable amounts.
- Use English identifiers and plain UI text. Preserve Unicode customer names. Keep logging structured and screenshots synthetic. Document non-obvious business decisions and locking reasons rather than narrating simple code.

## Non-negotiable business rules

| Area | Change rule | Minimum regression evidence |
|---|---|---|
| Checkout | One public proxied transaction owns invoice, stock, lines, payment, request key and outbox | Inject failure after invoice insertion. Verify from a fresh connection |
| Stock | One ledger writer, deterministic locks, quantities positive, on-hand never negative | Concurrent 8 and 7 against 10. One success, one conflict |
| Retry | Persist actor, operation, key and normalized request hash. Verify replay rights | Same key returns same identifiers. Changed body gives 409 |
| Money | BigDecimal, HALF_UP, six-decimal costs, two-decimal BDT | 983 total, 600 paid, 383 due. Test final-cent allocation |
| History | Never edit posted invoice lines. Correct with approved reversals | Reprint identical prices after product update |
| Dispatch | Delivery status alone never changes stock | Failed stop leaves inventory unchanged |
| Privacy | Scope every query and DTO to current permissions | Driver cannot open another assignment. Cashier cannot see costs |
| Side effects | No PDF, email, routing or remote calls while database rows are locked | Simulated provider failure leaves committed sale intact |

## Safe development workflow

- Use separate development, test and demonstration databases. Never point fixtures or migrations at an unknown shared database. No destructive reset, force push, production change or external publication without explicit scope.
- Provide a tracked .env.example with names and inert placeholders only. Ignore local credentials, private exports, transaction references and media. Never paste live credentials or customer details into logs, fixtures, tickets or prompts.
- Use Flyway for schema changes. Keep applied migrations immutable. Review new columns for nullability, backfill, indexes and historical data. Test from an empty database and from the preceding migration. Never use automatic schema update as a substitute.
- Keep role checks on the server, including downloads and map layers. Require CSRF for browser writes. Parameterize SQL and allowlist dynamic report sort fields. Reject unknown privileged fields. Do not enable public map lookups on real customer records by default.
- Preserve original business data during imports. Validate headers, encodings and all rows before posting. Escape spreadsheet formula prefixes in customer-controlled CSV cells. Do not rely on filename extensions for upload validation.
- Treat a new payment provider, real tracking, public sharing or production deployment as a separate integration decision. The classroom build records payment references only.

## Proposed local workflow after bootstrap

Run from the appropriate project directory. T01–T03 in the PRD are verification IDs, while development tasks use SF numbers. The starter tasks must create the wrappers, Compose file and npm scripts first.

```powershell
# From repository root with an isolated development configuration
docker compose -f infra/compose.yaml up -d db
Set-Location backend
.\mvnw.cmd test
.\mvnw.cmd verify
.\mvnw.cmd spring-boot:run
```

```powershell
# Second terminal from repository root
Set-Location frontend
npm ci
npm run lint
npm run typecheck
npm run test:ci
npm run build
npm run dev
```

On Unix use ./mvnw. Ensure Maven verify runs both unit tests and Failsafe integration tests. Docker is required for the proposed Testcontainers suite. If unavailable, run isolated unit checks and report exactly which PostgreSQL scenarios remain unverified. Never substitute an in-memory database as concurrency evidence.

## Verification and handoff

- Unit tests cover cost, discount rounding, stock thresholds, distance bands, role rules, forecast cutoff and return limits. Inject a fixed clock. Use a deterministic fixture instead of wall-clock sleeps.
- Integration tests use a real PostgreSQL engine, independent connections, committed setup and a bounded synchronization barrier. Always propagate worker exceptions and close executors. Assert the final database state, not just HTTP status.
- UI tests cover keyboard checkout, failed response replay, no-pin fallback, role changes, and driver completion at 360 px. Test structured errors with stable codes.
- Keep demo-only failure injection in test configuration. Never add an externally callable endpoint that deliberately corrupts or aborts checkout.
- At handoff list task IDs, changes, schema impact, tests actually run and outcomes, remaining constraints and any deferred work. Update TASKS.md only for evidenced progress. Include a reproducible example for each new endpoint. Do not put real personal data in evidence.
