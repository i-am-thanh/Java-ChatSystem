package vn.chat.user.navigation;

import org.junit.jupiter.api.Test;
import javax.swing.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class IncomingRequestCounterTest {
    @Test void discardsStaleResponsesRetainsCountOnFailureAndClosesCleanly() throws Exception {
        CountDownLatch firstStarted = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        List<Integer> values = new CopyOnWriteArrayList<>();
        IncomingRequestCounter counter = new IncomingRequestCounter(() -> {
            int call = calls.incrementAndGet();
            if (call == 1) { firstStarted.countDown(); assertTrue(release.await(4, TimeUnit.SECONDS)); return 3; }
            if (call == 2) return 2;
            if (call == 3) throw new IllegalStateException("temporary connection failure");
            return 0;
        }, values::add);
        try {
            SwingUtilities.invokeAndWait(counter::refresh);
            assertTrue(firstStarted.await(4, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(counter::refresh);
            release.countDown();
            await(() -> values.equals(List.of(2)));
            SwingUtilities.invokeAndWait(counter::refresh);
            await(() -> calls.get() >= 3);
            Thread.sleep(150);
            SwingUtilities.invokeAndWait(() -> assertEquals(List.of(2), values));
            SwingUtilities.invokeAndWait(counter::refresh);
            await(() -> values.equals(List.of(2, 0)));
            SwingUtilities.invokeAndWait(counter::close);
            int before = calls.get();
            SwingUtilities.invokeAndWait(counter::refresh);
            assertEquals(before, calls.get());
        } finally {
            release.countDown();
            SwingUtilities.invokeAndWait(counter::close);
        }
    }
    private static void await(Callable<Boolean> check) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        while (System.nanoTime() < end) { if (check.call()) return; Thread.sleep(20); }
        fail("counter did not reach expected state");
    }
}
