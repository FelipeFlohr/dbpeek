package dev.felipeflohr.dbpeek;

import dev.felipeflohr.dbpeek.api.Dialect;

/**
 * Dialect for databases without a dedicated module. Only knows the driver class; every other hook
 * keeps its default, so protection relies on the guards and on JDBC's {@code setReadOnly}.
 */
public final class GenericDialect implements Dialect {

    private final String driverClassName;

    /**
     * @param driverClassName fully qualified JDBC driver class, for example {@code org.h2.Driver}
     * @throws IllegalArgumentException if blank
     */
    public GenericDialect(String driverClassName) {
        if (driverClassName.isBlank()) {
            throw new IllegalArgumentException("driverClassName must not be blank");
        }
        this.driverClassName = driverClassName;
    }

    @Override
    public String driverClassName() {
        return driverClassName;
    }
}
