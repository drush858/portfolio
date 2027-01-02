# Portfolio Tracker

Personal stock portfolio tracker. Spring Boot 4 / Java 17 / MySQL,
server-rendered Thymeleaf UI. Single user, runs locally.

## Configuration

Secrets and machine-specific settings live in environment variables,
referenced from `src/main/resources/application-local.properties`
(gitignored, never committed). The shape of that file:

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/${DB_NAME:portfoliodb}
spring.datasource.username=${DB_USER:root}
spring.datasource.password=${DB_PASSWORD}
spring.jpa.hibernate.ddl-auto=validate
alphavantage.api.key=${ALPHAVANTAGE_API_KEY}
alphavantage.api.url=https://www.alphavantage.co/query
finnhub.api.key=${FINNHUB_API_KEY}
```

Run with the `local` profile active.

Environment variables used:

| Variable             | Meaning                     | Default       |
|----------------------|-----------------------------|---------------|
| `DB_NAME`            | MySQL database name         | `portfoliodb` |
| `DB_USER`            | MySQL user                  | `root`        |
| `DB_PASSWORD`        | MySQL password              | *(required)*  |
| `DB_HOST`            | MySQL host (scripts only)   | `localhost`   |
| `DB_PORT`            | MySQL port (scripts only)   | `3306`        |
| `ALPHAVANTAGE_API_KEY` | Alpha Vantage API key     | *(required)*  |
| `FINNHUB_API_KEY`    | Finnhub API key             | *(required)*  |

**Important:** variables set only in the STS launch configuration are
visible to the app but NOT to the backup scripts or Task Scheduler.
Set them as Windows user environment variables instead (Settings →
search "environment variables" → "Edit environment variables for your
account"), and then STS, the scripts, and scheduled tasks all see them.
Restart STS after changing them.

## Database schema (Flyway)

Flyway owns the schema; Hibernate only validates it
(`ddl-auto=validate`). Migrations live in
`src/main/resources/db/migration` and run automatically at startup,
before Hibernate validates.

- `V1__baseline.sql` creates every table.
- `spring.flyway.baseline-on-migrate=true` with
  `spring.flyway.baseline-version=1` (in `application.properties`)
  handles the two cases:
  - **Existing database** (tables already there, no Flyway history):
    on the first startup with Flyway, it records a baseline at
    version 1 in a new `flyway_schema_history` table and does **not**
    run V1 against your data. Future `V2__...`, `V3__...` migrations
    will run normally.
  - **Fresh empty database**: V1 runs and builds the whole schema.
- Tests use H2 with Hibernate `create-drop`; Flyway is disabled in
  `application-test.properties` because the migrations are MySQL DDL.
- **Future schema changes**: add a new `V2__description.sql` (next
  number up). Never edit a migration that has already run against a
  database you care about — Flyway checksums them and will refuse to
  start. (V1 is the one exception while it is only a baseline: see
  below.)

### Verify the baseline against your real database

`V1__baseline.sql` was derived from the JPA entities, not dumped from
your live database. Before relying on it to recreate the database,
diff it against reality:

1. Dump just the schema (PowerShell, from the project folder; adjust
   the mysqldump path if it isn't on your PATH):

   ```powershell
   $env:MYSQL_PWD = $env:DB_PASSWORD
   mysqldump --no-data --skip-comments --user=$env:DB_USER portfoliodb `
       --result-file=real-schema.sql
   Remove-Item Env:MYSQL_PWD
   ```

2. Compare `real-schema.sql` with
   `src\main\resources\db\migration\V1__baseline.sql`. Ignore
   formatting, column order, auto-generated foreign-key names
   (`FK` + hash in the dump vs readable names in V1), and
   `AUTO_INCREMENT=` counters. Pay attention to table names, column
   names, and column types. The spots most likely to differ, because
   they depend on how/when the live schema was originally created:
   - UUID columns: `binary(16)` in V1 (Hibernate 7 default) vs
     possibly `varchar(36)`/`char(36)` in the live database.
   - `account.user_id`: the entity's join column is written `userId`;
     Spring's naming strategy should have turned it into `user_id`,
     but confirm.
   - Boolean columns (`account.is_active`, `cash_transaction.editable`):
     `bit(1)` in V1 vs possibly `tinyint(1)`.
   - `holding.strike_price`: `decimal(38,2)` (Hibernate's BigDecimal
     default) in V1.
   - Datetime columns: `datetime(6)` in V1 vs possibly `datetime`.
3. If anything differs, **correct V1 to match the live database** and
   commit that. This is safe even after Flyway has baselined your
   existing database: a baseline record carries no checksum for V1,
   and V1 only ever executes against a fresh, empty database. The
   goal is that a from-scratch database ends up identical to the real
   one, so Hibernate's `validate` passes against both.
4. Delete `real-schema.sql` when done (don't commit it).

## Backups

`scripts\backup-db.ps1` dumps the database with `mysqldump`
(`--single-transaction`, so it's a consistent snapshot without
locking the app out) to a timestamped file, and keeps the newest 14:

```powershell
.\scripts\backup-db.ps1
# -> backups\portfoliodb-20270101-020000.sql
```

`backups\` is gitignored. A backup on the same disk as the database
only protects against mistakes, not disk failure — point it at
somewhere that survives this machine:

```powershell
.\scripts\backup-db.ps1 -BackupDir "$env:USERPROFILE\OneDrive\portfolio-backups"
```

### Schedule it weekly (Windows Task Scheduler)

Run once in PowerShell (adjust the project path and backup folder).
This creates a task that runs every Sunday at 2:00 AM as your user,
so it sees your user environment variables:

```powershell
$action = New-ScheduledTaskAction -Execute 'powershell.exe' `
    -Argument '-NoProfile -ExecutionPolicy Bypass -File "C:\path\to\portfolio\scripts\backup-db.ps1" -BackupDir "C:\Users\<you>\OneDrive\portfolio-backups"'
$trigger = New-ScheduledTaskTrigger -Weekly -DaysOfWeek Sunday -At 2:00AM
Register-ScheduledTask -TaskName 'Portfolio DB Backup' -Action $action -Trigger $trigger
```

Check on it occasionally: Task Scheduler → "Portfolio DB Backup" →
Last Run Result should be `0x0`, and the backup folder should have a
recent file of plausible size. A backup that silently stopped running
is the classic failure mode.

## Restore

Stop the app first, then:

```powershell
.\scripts\restore-db.ps1 backups\portfoliodb-20270101-020000.sql
```

It shows what it's about to overwrite and makes you type `RESTORE`
to confirm. The database is created first if it doesn't exist.

To **test** a backup without touching real data, restore it into a
scratch database and eyeball the row counts in MySQL Workbench:

```powershell
$env:DB_NAME = 'portfoliodb_test'
.\scripts\restore-db.ps1 backups\portfoliodb-20270101-020000.sql
Remove-Item Env:DB_NAME
```

Do this once after setting backups up, and again every few months.
An untested backup is a hope, not a backup.

Manual equivalent, if you ever need it:

```powershell
$env:MYSQL_PWD = $env:DB_PASSWORD
cmd /c "mysql --user=$env:DB_USER portfoliodb < backups\portfoliodb-20270101-020000.sql"
Remove-Item Env:MYSQL_PWD
```

## Recreate from scratch (new machine)

1. Install JDK 17+, MySQL Server, and STS; clone this repo.
2. Create an empty database and set the environment variables above
   (Windows user variables). Create
   `src\main\resources\application-local.properties` from the shape in
   "Configuration" — it is gitignored, so it does not come with the
   clone.
3. Start the app with the `local` profile. Flyway sees an empty
   database and runs `V1__baseline.sql`, creating every table;
   Hibernate then validates the schema against the entities.
4. To bring your data over, stop the app and restore your latest
   backup with `scripts\restore-db.ps1`. (The dump includes the
   `flyway_schema_history` table, so Flyway stays consistent.)
5. Register your user in the app if you skipped the restore, then
   re-create accounts/trades — or better, restore the backup.

## Tests

Unit tests live in `src/test/java`. Note: some older integration
tests are not yet safe to run against a real database — check before
running the whole suite.
