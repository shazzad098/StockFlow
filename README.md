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
