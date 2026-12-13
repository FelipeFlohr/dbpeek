package dev.felipeflohr.dbpeek.api;

public interface ReadOnlyConnection extends AutoCloseable {

    QueryResult query(String sql);

    QueryResult query(String sql, QueryLimits limits);

    @Override
    void close();
}
