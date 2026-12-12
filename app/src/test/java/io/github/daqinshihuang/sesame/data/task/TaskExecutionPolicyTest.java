package io.github.daqinshihuang.sesame.data.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

import io.github.daqinshihuang.sesame.util.RunGeneration;
import io.github.daqinshihuang.sesame.util.TaskCancelledException;

public class TaskExecutionPolicyTest {

    @Test
    public void returnsImmediatelyWhenFirstResultSucceeds() {
        AtomicInteger calls = new AtomicInteger();

        String result = TaskExecutionPolicy.executeIdempotent(3, 1000L, 0L,
                () -> {
                    calls.incrementAndGet();
                    return "ok";
                }, "ok"::equals);

        assertEquals("ok", result);
        assertEquals(1, calls.get());
    }

    @Test
    public void retriesUntilResultMatchesPredicate() {
        AtomicInteger calls = new AtomicInteger();

        int result = TaskExecutionPolicy.executeIdempotent(4, 1000L, 0L,
                calls::incrementAndGet, value -> value == 3);

        assertEquals(3, result);
        assertEquals(3, calls.get());
    }

    @Test
    public void honorsAttemptLimit() {
        AtomicInteger calls = new AtomicInteger();

        int result = TaskExecutionPolicy.executeIdempotent(3, 1000L, 0L,
                calls::incrementAndGet, value -> false);

        assertEquals(3, result);
        assertEquals(3, calls.get());
    }

    @Test
    public void zeroTimeBudgetStillAllowsOnlyFirstAttempt() {
        AtomicInteger calls = new AtomicInteger();

        int result = TaskExecutionPolicy.executeIdempotent(3, 0L, 0L,
                calls::incrementAndGet, value -> false);

        assertEquals(1, result);
        assertEquals(1, calls.get());
    }

    @Test
    public void throwsLastFailureWhenNoAttemptReturnedValue() {
        AtomicInteger calls = new AtomicInteger();

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> TaskExecutionPolicy.executeIdempotent(2, 1000L, 0L,
                        () -> {
                            throw new IllegalStateException("failure-" + calls.incrementAndGet());
                        }, value -> true));

        assertEquals("failure-2", error.getMessage());
        assertEquals(2, calls.get());
    }

    @Test
    public void staleGenerationStopsBeforeAnotherAttempt() {
        AtomicInteger calls = new AtomicInteger();
        RunGeneration previous = RunGeneration.bind(0L, () -> 1L);
        try {
            assertThrows(TaskCancelledException.class,
                    () -> TaskExecutionPolicy.executeIdempotent(3, 1000L, 0L,
                            calls::incrementAndGet, value -> false));
            assertEquals(1, calls.get());
        } finally {
            RunGeneration.restore(previous);
        }
    }
}
