# dbpeek

A Java 17 library that opens a JDBC connection and runs queries that **cannot** modify data.

dbpeek is a library, not a tool. It has no CLI and no server. You give it a JDBC URL, credentials
and a dialect; it gives you rows.

```java
ConnectionSpec spec = ConnectionSpec.builder()
        .url("jdbc:postgresql://localhost:5432/app")
        .username("reader")
        .password("...")
        .queryTimeout(Duration.ofSeconds(30))   // default 30s, always enforced
        .maxRows(1_000)                          // default 1000, always enforced
        .build();

try (ReadOnlyConnection conn = DbPeek.open(spec, PostgresDialect.INSTANCE)) {
    QueryResult result = conn.query("select id, name from users where active");
    for (Row row : result.rows()) {
        System.out.println(row.get("id") + " " + row.get("name"));
    }
}
```

## Modules

| Artifact           | What it is                                                             |
|--------------------|------------------------------------------------------------------------|
| `dbpeek-api`       | Contracts only: `ConnectionSpec`, `ReadOnlyConnection`, `QueryResult`, `Dialect`, exceptions. |
| `dbpeek-core`      | The engine: guards, executor, `DbPeek.open`, `GenericDialect`.         |
| `dbpeek-postgres`  | `PostgresDialect` + PostgreSQL JDBC driver.                            |
| `dbpeek-oracle`    | `OracleDialect` + ojdbc11.                                             |
| `dbpeek-firebird`  | `FirebirdDialect` + Jaybird.                                           |
| `dbpeek-testkit`   | `DialectContractTest`, the suite every dialect must pass, plus `VendorTypesTest` and `DatabaseScenarioTest`. |
| `dbpeek-bom`       | Version alignment for consumers.                                       |

Import the BOM, then depend on `dbpeek-core` plus the dialect modules you use. Each dialect module
brings its driver.

## Supported database versions

Every dialect runs the full contract suite against the oldest and the newest version it supports, on
every build:

| Dialect    | Oldest tested  | Newest tested        | Driver                  |
|------------|----------------|----------------------|-------------------------|
| PostgreSQL | 15             | latest               | pgjdbc 42.7.9           |
| Oracle     | 11g XE (11.2)  | Oracle Free (latest) | ojdbc11 23.9 + xdb      |
| Firebird   | 2.5            | 5.0                  | Jaybird 5.0.4 (java11)  |

## Opening a connection with your own driver

`DbPeek.open(spec, dialect)` loads the driver class the dialect names. When the driver comes from
somewhere else, such as a jar loaded at runtime, pass the `java.sql.Driver` instance:

```java
Driver driver = loadDriverFromJar();
try (ReadOnlyConnection conn = DbPeek.open(spec, OracleDialect.INSTANCE, driver)) {
    QueryResult result = conn.query("select owner, table_name from all_tables");
}
```

`ConnectionSpec.properties(Map<String, String>)` carries extra JDBC connection properties. A dialect can
force properties of its own through `Dialect.connectionProperties()`, or through
`connectionProperties(Map<String, String> requested)` when it needs to see what the caller asked for.
The forced properties win over the caller's properties, and `user`/`password` always come from the
`ConnectionSpec`. Parameters written into the JDBC URL itself are the driver's business: pgjdbc, for
one, lets them win over every property, so keep credentials and read-only settings out of the URL. The
guards and the read-only transaction still hold either way.

| Dialect    | Forced properties                                                 | Why |
|------------|-------------------------------------------------------------------|-----|
| PostgreSQL | `readOnly=true`, `options=-c default_transaction_read_only=on` (appended after the caller's own `options`, such as a `search_path`) | The session itself starts read-only, so even a raw `setReadOnly(false)` cannot write. |
| Oracle     | `oracle.net.disableOob=true`                                      | Oracle 11g cancels a statement with TCP out-of-band data, which forwarded ports and SSH tunnels drop; in-band breaks make the query timeout work through them. |
|            | `oracle.jdbc.timezoneAsRegion=false`                              | Oracle 11g rejects a session time zone region it does not know (such as `Etc/UTC`) with ORA-01882; sending the zone as an offset works with any JVM time zone. |
| Firebird   | none                                                              | Jaybird switches the transaction back to read-write on `setReadOnly(false)`, so no property keeps it read-only; the four layers below do. |

## How the read-only guarantee works

Every query passes through four independent layers. None of them can be disabled, by the caller or
by a dialect. A dialect can only add restrictions.

1. **Lexical guard.** A hand-written scanner rejects more than one statement per call (no `;` anywhere
   outside literals and comments), any unterminated quoted literal or dollar-quoted string, and any
   first keyword other than `SELECT`, `WITH`, `EXPLAIN`, `SHOW` or `VALUES`. It understands PostgreSQL
   `'...'`/`E'...'`/`$$...$$` quoting (matching the real driver's own statement-splitting rules exactly,
   not an approximation) and Oracle/Firebird `q'[...]'` alternative quoting. This alone stops all DDL and
   DML, stops `SET TRANSACTION READ WRITE` from undoing layer 3, and stops a hidden second statement
   from riding along inside what looks like one string.
2. **Syntax guard.** The exact text is parsed with JSqlParser. If it does not parse, it is rejected
   (fail-closed, no escape hatch). The tree is then inspected at every level — including inside window
   `PARTITION BY`, aggregate `ORDER BY`, `AT TIME ZONE`, and the `SUBSTRING`/`POSITION`/`OVERLAY` special
   syntaxes, not just ordinary argument lists — for `SELECT ... INTO`, `FOR UPDATE` / `FOR SHARE`,
   data-modifying CTEs, `EXPLAIN` of anything but a `SELECT`, `NEXT VALUE FOR` / `NEXTVAL FOR` and
   Oracle's `sequence.NEXTVAL` (also through a database link, `sequence.NEXTVAL@link`), all rejected
   unconditionally, in every dialect, since sequence advancement is never read-only, and any function on
   the dialect's forbidden list. Function names are matched after unquoting and decoding, so
   `"pg_terminate_backend"`, `` `pg_terminate_backend` `` and PostgreSQL's `U&"..."` Unicode-escape form
   all resolve to the same denied name; Oracle's `package.function` calls (`UTL_HTTP.REQUEST`,
   `SYS.DBMS_LOCK.REQUEST`) are matched on the qualified pair, not just the bare function name, so a
   user's own function sharing a name with a dangerous package member stays allowed.
3. **Read-only transaction.** The connection has `autoCommit=false` and `readOnly=true`. Before every
   query the dialect can issue vendor statements; Oracle and PostgreSQL run `SET TRANSACTION READ ONLY`.
4. **Rollback, timeout, row cap.** Every query ends with a rollback, always. `queryTimeout` is applied
   with `Statement.setQueryTimeout` and `maxRows` is enforced while reading the result set, so it works
   the same on every vendor without touching your SQL.

Each layer is tested in isolation, and the whole chain is tested against real databases with
Testcontainers: a list of write attempts is sent through the library and the test verifies **in the
database** that nothing changed. Beyond that suite, every dialect's forbidden-function list and the
guard chain as a whole were adversarially red-teamed against real PostgreSQL, Oracle and Firebird
containers — the "what it does not cover" section below is the honest result of that exercise, not a
guess.

## What it does not cover

Be honest with yourself about this list. Each dialect's forbidden-function list is a deny-by-name
list, built from real research and adversarial testing against a live database, not a formal proof —
treat it as strong, tested defense in depth, not as the reason a database user needs no privilege
limits of its own.

- **Writes to another database** through `dblink`, `postgres_fdw` or similar. The remote transaction is
  not read-only. The PostgreSQL dialect forbids the `dblink*` and `lo_*` families by name; foreign
  tables are not detectable.
- **Administrative and side-effecting functions that do not write ordinary table data**, such as
  `pg_terminate_backend`, session-level advisory locks, replication slots, and any function that itself
  executes a SQL string it was passed (PostgreSQL's `query_to_xml` family, Oracle's `DBMS_XMLGEN`/
  `DBMS_XMLQUERY`). Each dialect's forbidden list covers the ones found so far; a function with the same
  shape that hasn't been identified yet would not be caught until it is added.
- **Reading files from the server** (PostgreSQL's `pg_read_file`/`pg_ls_dir` family, Oracle's
  `UTL_FILE.FOPEN`) is reading, but probably not what you want. Also on the forbidden list.
- **Outbound network calls from inside the database** (Oracle's `UTL_HTTP`, `UTL_TCP`, `UTL_SMTP`,
  `UTL_INADDR`, the `HTTPURITYPE`/`XDBURITYPE`/`DBURITYPE` object types). Denied by name for both the
  constructor-call and qualified member-call forms; a member call on a `UriType` value already stored in
  a table column, rather than constructed fresh in the query, is not visible to the guard.
- **A pre-existing user-defined function with a side effect that escapes the read-only transaction.**
  Oracle: a function declared `PRAGMA AUTONOMOUS_TRANSACTION` commits its own writes even inside a
  read-only session; no name-based list can recognize an arbitrary user-defined function. Firebird: an
  ordinary PSQL function that internally calls `GEN_ID` advances that generator the same as calling
  `GEN_ID` directly, and the indirection defeats the direct-call denylist entry (a selectable stored
  procedure behaves the same). `OracleKnownGapsTest` and `FirebirdKnownGapsTest` pin both behaviors on
  every tested version, so a change shows up in the build. Both are structural: the
  only real defense is not granting `EXECUTE`/`USAGE` on functions or generators you don't want touched.
- **A database user with write privileges.** The only truly inviolable layer is a user that can only
  `SELECT`, with no grants beyond that. dbpeek recommends it and works best with it, but does not check
  it.

## Limitations

- One statement per call. No trailing semicolon.
- Vendor syntax that JSqlParser 5.4 does not understand is rejected. Known case: Firebird's
  `SELECT FIRST n SKIP m` and `ROWS n TO m`; use `OFFSET n ROWS FETCH FIRST m ROWS ONLY` instead.
- `SHOW` is accepted only in its parameter form (`SHOW search_path`); MySQL-style `SHOW TABLES`, `SHOW COLUMNS` and `SHOW INDEX` are rejected. `SHOW` and `VALUES` only work on vendors that support them.
- Firebird's `CAST(... AS BLOB SUB_TYPE ...)` does not parse either; select the `BLOB` column itself.
- Oracle 11g ships an old time-zone file. Around a daylight-saving rule that changed after it was built
  (Brazil dropped DST in 2019, for example), `TIMESTAMP WITH LOCAL TIME ZONE` values can carry the old
  offset.

## Value types

Values come back as `String`, `Number`, `Boolean`, `LocalDate`, `LocalTime`, `LocalDateTime`,
`OffsetDateTime`, `byte[]` or `null`. Anything else is converted with `toString()`. The vendor types below
are pinned by each dialect's `VendorTypesTest` on every tested version:

| Database   | Type                                        | Java value                                       |
|------------|---------------------------------------------|--------------------------------------------------|
| PostgreSQL | `json`, `jsonb`, `uuid`                     | `String`                                         |
| PostgreSQL | arrays                                      | `String`, such as `{1,2}`                        |
| PostgreSQL | `interval`                                  | `String`, such as `1 days 2 hours 3 mins 4 secs` |
| PostgreSQL | `bytea`                                     | `byte[]`                                         |
| PostgreSQL | `timestamptz`                               | `OffsetDateTime` in UTC                          |
| PostgreSQL | `boolean`                                   | `Boolean`                                        |
| PostgreSQL | `numeric`                                   | `BigDecimal`                                     |
| Oracle     | `DATE`                                      | `LocalDateTime` (it carries a time)              |
| Oracle     | `TIMESTAMP WITH TIME ZONE`                  | `OffsetDateTime`                                 |
| Oracle     | `TIMESTAMP WITH LOCAL TIME ZONE`            | `LocalDateTime` in the session time zone         |
| Oracle     | `INTERVAL YEAR TO MONTH`, `DAY TO SECOND`   | `String`, such as `1-2` and `1 2:3:4.0`          |
| Oracle     | `CLOB`, `XMLTYPE`                           | `String`                                         |
| Oracle     | `BLOB`, `RAW`                               | `byte[]`                                         |
| Oracle     | `NUMBER`                                    | `BigDecimal`                                     |
| Firebird   | `BLOB SUB_TYPE TEXT`                        | `String`                                         |
| Firebird   | `BLOB SUB_TYPE BINARY`                      | `byte[]`                                         |
| Firebird   | `TIMESTAMP`                                 | `LocalDateTime`                                  |
| Firebird   | `NUMERIC`                                   | `BigDecimal`                                     |
| Firebird   | `BOOLEAN` (3.0+)                            | `Boolean`                                        |
| Firebird   | `TIMESTAMP WITH TIME ZONE` (4.0+)           | `OffsetDateTime`                                 |

## Writing a dialect

Implement `dev.felipeflohr.dbpeek.api.Dialect`. Only `driverClassName()` is abstract:

```java
public final class MyDialect implements Dialect {
    @Override public String driverClassName() { return "com.example.Driver"; }
    @Override public boolean accepts(String jdbcUrl) { return jdbcUrl.startsWith("jdbc:example:"); }
    @Override public Set<String> forbiddenFunctions() { return Set.of("dangerous_fn"); }
    @Override public ErrorKind classify(SQLException e) { return ErrorKind.OTHER; }
}
```

Then extend `DialectContractTest` from `dbpeek-testkit`, point it at a Testcontainers instance of your
database, and make it pass. That is the definition of "supported".

## Building

Requires JDK 17+, Maven 3.9+ and Docker (for the dialect modules' tests). CI runs each dialect module as
its own job, so one vendor's version matrix never waits for another's.

```bash
mvn verify
```

`verify` also runs JaCoCo and fails any production module below 90% line or 85% branch coverage.
Reports land in `<module>/target/site/jacoco/index.html`.

## Releasing

Versions follow [SemVer](https://semver.org): a release that breaks the public API raises the major version.

A release is cut by tagging a commit on `master`:

```bash
git switch master && git pull
git tag v1.0.0
git push origin v1.0.0
```

The `Release` workflow checks that the tag is `vX.Y.Z` or `vX.Y.Z-suffix` and that the commit is on
`master`, runs `mvn deploy -Drevision=<version>` (which re-runs the tests and the coverage gate),
publishes every module to GitHub Packages and creates the GitHub Release. A suffix such as `-rc.1` marks
it as a pre-release. `master` itself keeps a `-SNAPSHOT` `<revision>` and never publishes.

If the release fails after the tag was pushed (the tag was rejected, or publishing stopped part-way and some
modules are already published), do not just re-run the job: GitHub Packages may refuse a version number again
once it has existed, even after its package versions were deleted. The safe recovery is to release the next
version number instead (for example `v1.0.1`, or the next patch version) from the fixed commit, and to
delete the partial package versions under the repository's *Packages* so nobody consumes them.

To reuse the same tag name anyway (best effort, and GitHub Packages may still refuse it): set the
`protect-release-tags` ruleset's enforcement to **Disabled**, delete the tag on the remote and locally with
`git push origin :refs/tags/vX.Y.Z` and `git tag -d vX.Y.Z`, re-enable the ruleset and tag again.

## License

[MIT](LICENSE)
