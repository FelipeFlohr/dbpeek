package dev.felipeflohr.dbpeek.internal.connection;

import dev.felipeflohr.dbpeek.api.ConnectionException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.sql.Driver;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DriverLoader {

    public static Driver load(String className) {
        try {
            return Class.forName(className).asSubclass(Driver.class).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new ConnectionException("JDBC driver class not found or not instantiable: " + className, e);
        }
    }
}
