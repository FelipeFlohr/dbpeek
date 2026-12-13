package dev.felipeflohr.dbpeek.internal.execution;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class StatementWatchdogTest {

    private static final Duration TINY_TIMEOUT = Duration.ofMillis(1);
    private static final long CANCEL_DEADLINE_SECONDS = 4;

    private final StatementWatchdog watchdog = new StatementWatchdog();

    @Test
    void aHangingCancelDoesNotDelayTheCancelOfAnotherStatement() throws Exception {
        CountDownLatch hangingCancelStarted = new CountDownLatch(1);
        CountDownLatch releaseHangingCancel = new CountDownLatch(1);
        CountDownLatch otherCancelled = new CountDownLatch(1);
        Statement hanging = statementCancelledBy(() -> {
            hangingCancelStarted.countDown();
            releaseHangingCancel.await();
        });
        Statement other = statementCancelledBy(otherCancelled::countDown);

        StatementWatchdog.Watch hangingWatch = watchdog.watch(hanging, TINY_TIMEOUT);
        try {
            assertThat(hangingCancelStarted.await(CANCEL_DEADLINE_SECONDS, TimeUnit.SECONDS)).isTrue();
            try (StatementWatchdog.Watch otherWatch = watchdog.watch(other, TINY_TIMEOUT)) {
                assertThat(otherCancelled.await(CANCEL_DEADLINE_SECONDS, TimeUnit.SECONDS)).isTrue();
                assertThat(otherWatch.timedOut()).isTrue();
            }
        } finally {
            releaseHangingCancel.countDown();
            hangingWatch.close();
        }
    }

    @Test
    void aFailedCancelIsNotATimeout() throws Exception {
        CountDownLatch cancelAttempted = new CountDownLatch(1);
        Statement statement = statementCancelledBy(() -> {
            cancelAttempted.countDown();
            throw new SQLException("cancel not supported");
        });

        try (StatementWatchdog.Watch watch = watchdog.watch(statement, TINY_TIMEOUT)) {
            assertThat(cancelAttempted.await(CANCEL_DEADLINE_SECONDS, TimeUnit.SECONDS)).isTrue();
            assertThat(watch.timedOut()).isFalse();
        }
    }

    @Test
    void aClosedWatchNeverCancels() throws Exception {
        CountDownLatch cancelled = new CountDownLatch(1);
        Statement statement = statementCancelledBy(cancelled::countDown);

        watchdog.watch(statement, TINY_TIMEOUT).close();

        assertThat(cancelled.await(2, TimeUnit.SECONDS)).isFalse();
    }

    private static Statement statementCancelledBy(CancelAction action) throws SQLException {
        Statement statement = mock(Statement.class);
        doAnswer(invocation -> {
            action.run();
            return null;
        }).when(statement).cancel();
        return statement;
    }

    @FunctionalInterface
    private interface CancelAction {

        void run() throws Exception;
    }
}
