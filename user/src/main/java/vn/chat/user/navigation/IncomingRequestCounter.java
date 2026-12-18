package vn.chat.user.navigation;

import javax.swing.*;
import java.util.concurrent.Callable;
import java.util.function.IntConsumer;

/** Một nguồn đếm cho mọi sidebar; không để kết quả cũ ghi đè sau sự kiện mới. */
final class IncomingRequestCounter implements AutoCloseable {
    private final Callable<Integer> load;
    private final IntConsumer changed;
    private SwingWorker<Integer, Void> worker;
    private long revision;
    private boolean closed;

    IncomingRequestCounter(Callable<Integer> load, IntConsumer changed) {
        this.load = load;
        this.changed = changed;
    }

    void refresh() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::refresh);
            return;
        }
        if (closed) return;
        revision++;
        if (worker != null) return;
        start();
    }

    private void start() {
        long request = revision;
        worker = new SwingWorker<>() {
            @Override protected Integer doInBackground() throws Exception { return load.call(); }
            @Override protected void done() {
                if (closed) return;
                worker = null;
                if (request != revision) { start(); return; }
                try { changed.accept(Math.max(0, get())); }
                catch (InterruptedException error) { Thread.currentThread().interrupt(); }
                catch (java.util.concurrent.ExecutionException | java.util.concurrent.CancellationException ignored) {
                    // Giữ số gần nhất khi tải lỗi, không chớp về 0 hoặc dấu gạch ngang.
                }
            }
        };
        worker.execute();
    }

    @Override public void close() {
        closed = true;
        if (worker != null) worker.cancel(true);
    }
}
