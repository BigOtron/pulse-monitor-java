package com.pulsemonitor.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pulsemonitor.common.protocol.CommandResult;
import com.pulsemonitor.common.protocol.ErrorCode;
import com.pulsemonitor.common.protocol.ErrorMessage;
import com.pulsemonitor.common.protocol.Heartbeat;
import com.pulsemonitor.common.protocol.Message;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class RequestTrackerTest {

    @Test
    void matchesTheAnswer() throws Exception {
        RequestTracker tracker = new RequestTracker(Duration.ofSeconds(5));
        CompletableFuture<Message> future = tracker.register("r1");
        assertFalse(tracker.complete(new CommandResult("other", true, "")));
        assertFalse(tracker.complete(new Heartbeat()));
        assertTrue(tracker.complete(new CommandResult("r1", true, "done")));
        assertEquals(new CommandResult("r1", true, "done"), future.get(1, TimeUnit.SECONDS));
        assertFalse(tracker.complete(new CommandResult("r1", true, "again")));
    }

    @Test
    void failsWithTheErrorText() {
        RequestTracker tracker = new RequestTracker(Duration.ofSeconds(5));
        CompletableFuture<Message> future = tracker.register("r1");
        assertTrue(tracker.complete(new ErrorMessage("r1", ErrorCode.TIMEOUT, "too slow")));
        assertEquals("too slow", failure(future));
    }

    @Test
    void failsAfterTheTimeoutAndOnDisconnect() {
        CompletableFuture<Message> late = new RequestTracker(Duration.ofMillis(50)).register("r1");
        assertEquals("No answer in time.", failure(late));
        RequestTracker tracker = new RequestTracker(Duration.ofSeconds(5));
        CompletableFuture<Message> lost = tracker.register("r2");
        tracker.failAll("lost");
        assertEquals("lost", failure(lost));
    }

    private static String failure(CompletableFuture<Message> future) {
        ExecutionException e = assertThrows(ExecutionException.class, () -> future.get(2, TimeUnit.SECONDS));
        return assertInstanceOf(RequestFailedException.class, e.getCause()).getMessage();
    }
}
