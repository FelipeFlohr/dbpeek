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
| `dbpeek-testkit`   | `DialectContractTest`: the test suite every dialect must pass.         |
| `dbpeek-bom`       | Version alignment for consumers.                                       |

Import the BOM, then depend on `dbpeek-core` plus the dialect modules you use. Each dialect module
brings its driver.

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
   data-modifying CTEs, `EXPLAIN` of anything but a `SELECT`, `NEXT VALUE FOR` / `NEXTVAL FOR` (rejected
   unconditionally, in every dialect, since sequence advancement is never read-only), and any function on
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
  `GEN_ID` directly, and the indirection defeats the direct-call denylist entry. Both are structural: the
  only real defense is not granting `EXECUTE`/`USAGE` on functions or generators you don't want touched.
- **A database user with write privileges.** The only truly inviolable layer is a user that can only
  `SELECT`, with no grants beyond that. dbpeek recommends it and works best with it, but does not check
  it.

## Limitations

- One statement per call. No trailing semicolon.
- Vendor syntax that JSqlParser 5.4 does not understand is rejected. Known case: Firebird's
  `SELECT FIRST n SKIP m` and `ROWS n TO m`; use `OFFSET n ROWS FETCH FIRST m ROWS ONLY` instead.
- `SHOW` is accepted only in its parameter form (`SHOW search_path`); MySQL-style `SHOW TABLES`, `SHOW COLUMNS` and `SHOW INDEX` are rejected. `SHOW` and `VALUES` only work on vendors that support them.
- Values come back as `String`, `Number`, `Boolean`, `LocalDate`, `LocalTime`, `LocalDateTime`,
  `OffsetDateTime`, `byte[]` or `null`. Anything else is converted with `toString()`. Oracle `DATE`
  arrives as `LocalDateTime` because it carries a time.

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

Requires JDK 17+, Maven 3.9+ and Docker (for the dialect modules' tests).

```bash
mvn verify
```

`verify` also runs JaCoCo and fails any production module below 90% line or 85% branch coverage.
Reports land in `<module>/target/site/jacoco/index.html`.

## Releasing

Versions follow [SemVer](https://semver.org). While the API is still being validated the project stays on
`0.x`, where a minor release may break compatibility.

A release is cut by tagging a commit on `master`:

```bash
git switch master && git pull
git tag v0.1.0
git push origin v0.1.0
```

The `Release` workflow checks that the tag is `vX.Y.Z` or `vX.Y.Z-suffix` and that the commit is on
`master`, runs `mvn deploy -Drevision=<version>` (which re-runs the tests and the coverage gate),
publishes every module to GitHub Packages and creates the GitHub Release. A suffix such as `-rc.1` marks
it as a pre-release. `master` itself keeps a `-SNAPSHOT` `<revision>` and never publishes.

If the release fails after the tag was pushed (the tag was rejected, or publishing stopped part-way and some
modules are already published), do not just re-run the job: GitHub Packages may refuse a version number again
once it has existed, even after its package versions were deleted. The safe recovery is to release the next
version number instead (for example `v0.1.0-rc.2`, or the next patch version) from the fixed commit, and to
delete the partial package versions under the repository's *Packages* so nobody consumes them.

To reuse the same tag name anyway (best effort, and GitHub Packages may still refuse it): set the
`protect-release-tags` ruleset's enforcement to **Disabled**, delete the tag on the remote and locally with
`git push origin :refs/tags/vX.Y.Z` and `git tag -d vX.Y.Z`, re-enable the ruleset and tag again.
