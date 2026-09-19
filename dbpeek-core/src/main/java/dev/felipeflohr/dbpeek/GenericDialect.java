package dev.felipeflohr.dbpeek;

import dev.felipeflohr.dbpeek.api.Dialect;

/**
 * Dialect for databases without a dedicated module. Only knows the driver class; every other hook
 * keeps its default, so protection relies on the guards and on JDBC's {@code setReadOnly}.
 *
 * @param driverClassName fully qualified JDBC driver class, for example {@code org.h2.Driver}
 */
public record GenericDialect(String driverClassName) implements Dialect {

    public GenericDialect {
        if (driverClassName.isBlank()) {
            throw new IllegalArgumentException("driverClassName must not be blank");
        }
    }
}
