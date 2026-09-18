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

1. **Lexical guard.** One statement per call, no `;` anywhere outside literals and comments, and the
   first keyword must be `SELECT`, `WITH`, `EXPLAIN`, `SHOW` or `VALUES`. This alone stops all DDL and
   DML, and stops `SET TRANSACTION READ WRITE` from undoing layer 3.
2. **Syntax guard.** The exact text is parsed with JSqlParser. If it does not parse, it is rejected
   (fail-closed, no escape hatch). The tree is then inspected at every level for `SELECT ... INTO`,
   `FOR UPDATE` / `FOR SHARE`, data-modifying CTEs, `EXPLAIN` of anything but a `SELECT`, and any
   function on the dialect's forbidden list.
3. **Read-only transaction.** The connection has `autoCommit=false` and `readOnly=true`. Before every
   query the dialect can issue vendor statements; Oracle and PostgreSQL run `SET TRANSACTION READ ONLY`.
4. **Rollback, timeout, row cap.** Every query ends with a rollback, always. `queryTimeout` is applied
   with `Statement.setQueryTimeout` and `maxRows` is enforced while reading the result set, so it works
   the same on every vendor without touching your SQL.

Each layer is tested in isolation, and the whole chain is tested against real databases with
Testcontainers: a list of write attempts is sent through the library and the test verifies **in the
database** that nothing changed.

## What it does not cover

Be honest with yourself about this list.

- **Writes to another database** through `dblink`, `postgres_fdw` or similar. The remote transaction is
  not read-only. The PostgreSQL dialect forbids `dblink*` by name; foreign tables are not detectable.
- **Administrative functions that do not write data** but still cause harm, such as
  `pg_terminate_backend`. The PostgreSQL forbidden list covers the known ones.
- **Reading files from the server** (`pg_read_file`, `pg_ls_dir`) is reading, but probably not what you
  want. Also on the forbidden list.
- **A database user with write privileges.** The only truly inviolable layer is a user that can only
  `SELECT`. dbpeek recommends it and works best with it, but does not check it.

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
