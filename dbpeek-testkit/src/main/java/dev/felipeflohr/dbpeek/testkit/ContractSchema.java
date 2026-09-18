package dev.felipeflohr.dbpeek.testkit;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ContractSchema {

    public static final String PEOPLE = "dbpeek_people";
    public static final String MANY = "dbpeek_many";
    public static final String TYPES = "dbpeek_types";
    public static final String SCRATCH = "dbpeek_new";

    public static final List<String> PEOPLE_NAMES = List.of("Ada", "Linus", "Grace");
    public static final int MANY_COUNT = 25;

    public static void create(AdminDatabase admin) {
        admin.execute("CREATE TABLE " + PEOPLE + " (id INTEGER NOT NULL PRIMARY KEY, name VARCHAR(50) NOT NULL)");
        for (int i = 0; i < PEOPLE_NAMES.size(); i++) {
            admin.execute("INSERT INTO " + PEOPLE + " (id, name) VALUES (" + (i + 1) + ", '" + PEOPLE_NAMES.get(i) + "')");
        }

        admin.execute("CREATE TABLE " + MANY + " (id INTEGER NOT NULL PRIMARY KEY)");
        for (int i = 1; i <= MANY_COUNT; i++) {
            admin.execute("INSERT INTO " + MANY + " (id) VALUES (" + i + ")");
        }

        admin.execute("CREATE TABLE " + TYPES + " ("
                + "int_col INTEGER, dec_col DECIMAL(10,2), text_col VARCHAR(20), "
                + "date_col DATE, ts_col TIMESTAMP, null_col VARCHAR(10))"
        );
        admin.execute("INSERT INTO " + TYPES + " VALUES ("
                + "42, 12.34, 'hello', DATE '2024-01-02', TIMESTAMP '2024-01-02 03:04:05', NULL)"
        );
        admin.settleAfterSchemaCreation();
    }

    public static void drop(AdminDatabase admin) {
        for (String table : List.of(PEOPLE, MANY, TYPES, SCRATCH)) {
            if (admin.tableExists(table)) {
                admin.execute("DROP TABLE " + table);
            }
        }
    }
}
