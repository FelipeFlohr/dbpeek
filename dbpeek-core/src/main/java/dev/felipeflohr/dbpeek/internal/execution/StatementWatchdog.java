package dev.felipeflohr.dbpeek.internal.execution;

import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

final class StatementWatchdog {

    private static final Duration GRACE = Duration.ofSeconds(1);
    private static final Duration CANCEL_COMPLETION_WAIT = Duration.ofSeconds(10);
    private static final ScheduledThreadPoolExecutor SCHEDULER = createScheduler();
    private static final ExecutorService CANCELLERS = Executors.newCachedThreadPool(daemonThreads("dbpeek-statement-cancel"));

    Watch watch(Statement statement, Duration timeout) {
        Watch watch = new Watch(statement);
        watch.schedule(timeout.plus(GRACE));
        return watch;
    }

    private static ScheduledThreadPoolExecutor createScheduler() {
        ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(1, daemonThreads("dbpeek-statement-watchdog"));
        scheduler.setRemoveOnCancelPolicy(true);
        return scheduler;
    }

    private static ThreadFactory daemonThreads(String name) {
        return task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        };
    }

    static final class Watch implements AutoCloseable {

        private enum State {
            WATCHING,
            CANCELLING,
            CANCELLED,
            CANCEL_FAILED,
            CLOSED
        }

        private final Statement statement;
        private final AtomicReference<State> state = new AtomicReference<>(State.WATCHING);
        private final CountDownLatch cancelAttempt = new CountDownLatch(1);
        private ScheduledFuture<?> cancellation;

        private Watch(Statement statement) {
            this.statement = statement;
        }

        boolean timedOut() {
            awaitRunningCancel();
            return state.get() == State.CANCELLED;
        }

        @Override
        public void close() {
            if (!state.compareAndSet(State.WATCHING, State.CLOSED)) {
                awaitRunningCancel();
            }
            cancellation.cancel(false);
        }

        private void schedule(Duration delay) {
            cancellation = SCHEDULER.schedule(this::startCancel, delay.toMillis(), TimeUnit.MILLISECONDS);
        }

        private void startCancel() {
            if (state.compareAndSet(State.WATCHING, State.CANCELLING)) {
                CANCELLERS.execute(this::cancel);
            }
        }

        private void cancel() {
            boolean cancelled = false;
            try {
                cancelled = tryCancel();
            } finally {
                state.set(cancelled ? State.CANCELLED : State.CANCEL_FAILED);
                cancelAttempt.countDown();
            }
        }

        private boolean tryCancel() {
            try {
                statement.cancel();
                return true;
            } catch (SQLException | RuntimeException e) {
                return false;
            }
        }

        private void awaitRunningCancel() {
            if (state.get() != State.CANCELLING) {
                return;
            }
            try {
                cancelAttempt.await(CANCEL_COMPLETION_WAIT.toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
