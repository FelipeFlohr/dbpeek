package dev.felipeflohr.dbpeek.internal.execution;

import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

final class StatementWatchdog {

    private static final Duration GRACE = Duration.ofSeconds(1);
    private static final ScheduledExecutorService SCHEDULER = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "dbpeek-statement-watchdog");
        thread.setDaemon(true);
        return thread;
    });

    Watch watch(Statement statement, Duration timeout) {
        AtomicBoolean fired = new AtomicBoolean();
        ScheduledFuture<?> cancellation = SCHEDULER.schedule(
                () -> cancel(statement, fired),
                timeout.plus(GRACE).toMillis(),
                TimeUnit.MILLISECONDS
        );
        return new Watch(cancellation, fired);
    }

    private static void cancel(Statement statement, AtomicBoolean fired) {
        fired.set(tryCancel(statement));
    }

    private static boolean tryCancel(Statement statement) {
        try {
            statement.cancel();
            return true;
        } catch (SQLException e) {
            return false;
        }
    }

    record Watch(
            ScheduledFuture<?> cancellation,
            AtomicBoolean fired
    ) implements AutoCloseable {

        boolean timedOut() {
            return fired.get();
        }

        @Override
        public void close() {
            cancellation.cancel(false);
        }
    }
}
