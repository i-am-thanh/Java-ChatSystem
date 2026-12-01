package vn.chat.common.net;

import com.google.gson.JsonObject;
import javax.net.ssl.*;
import javax.swing.SwingUtilities;
import java.io.*;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * Shared asynchronous TLS client for UserApp/AdminApp. Only event listeners run on
 * Swing EDT; use invokeLater for UI updates from connect/request continuations.
 * Never call get/join on EDT. No automatic retry, legacy auth adapter or heartbeat.
 * Request futures complete on the common pool so user continuations cannot stall I/O/timers.
 */
public final class ServerConnection implements AutoCloseable {
    public static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(10);
    public record RemoteError(String code, String message) { }
    public record Response(String id, JsonObject payload, RemoteError error) {
        public boolean successful() { return error == null; }
    }
    public record Event(String name, JsonObject payload) { }

    private final SSLSocket socket;
    private final JsonLineChannel channel;
    private final Phase0PacketCodec codec = new Phase0PacketCodec();
    private final ExecutorService reader = Executors.newSingleThreadExecutor(daemon("server-reader"));
    private final ExecutorService writer = Executors.newSingleThreadExecutor(daemon("server-writer"));
    private final ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1, daemon("server-timeouts"));
    private final CopyOnWriteArrayList<Consumer<Event>> listeners = new CopyOnWriteArrayList<>();
    private final Object lifecycle = new Object();
    private final Map<String, Pending> pending = new HashMap<>();
    private volatile boolean closed;

    private static final class Pending {
        final CompletableFuture<Response> future = new CompletableFuture<>();
        ScheduledFuture<?> timeout;
    }

    private ServerConnection(SSLSocket socket) throws IOException {
        this.socket = socket;
        channel = new JsonLineChannel(socket);
        timer.setRemoveOnCancelPolicy(true);
        reader.execute(this::readLoop);
    }

    /** Builds/handshakes on a daemon thread, including when called from EDT. */
    public static CompletableFuture<ServerConnection> connect(SSLContext context, String host, int port) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(host, "host");
        CompletableFuture<ServerConnection> result = new CompletableFuture<>();
        daemon("server-connect").newThread(() -> {
            SSLSocket socket = null;
            try {
                if (result.isCancelled()) return;
                socket = (SSLSocket) context.getSocketFactory().createSocket();
                SSLSocket connecting = socket;
                result.whenComplete((value, error) -> {
                    if (result.isCancelled()) closeSocket(connecting);
                });
                socket.setEnabledProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
                SSLParameters parameters = socket.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                socket.setSSLParameters(parameters);
                socket.connect(new InetSocketAddress(host, port), 5_000);
                socket.setSoTimeout(10_000);
                socket.startHandshake();
                socket.setSoTimeout(0); // Individual requests have independent deadlines.
                ServerConnection connection = new ServerConnection(socket);
                if (!result.complete(connection)) connection.close();
            } catch (IOException | RuntimeException e) {
                if (socket != null) closeSocket(socket);
                result.completeExceptionally(e);
            }
        }).start();
        return result;
    }

    public CompletableFuture<Response> request(String command, JsonObject payload) {
        return request(command, payload, DEFAULT_REQUEST_TIMEOUT);
    }

    /**
     * Payload is copied; timeout includes queueing and writing, not just waiting for response.
     * An oversized local frame fails only this request; I/O failure closes the connection.
     * Timeout/cancel cannot undo a request already written. Do not retry mutations automatically.
     */
    public CompletableFuture<Response> request(String command, JsonObject payload, Duration timeout) {
        if (command == null || command.isBlank()) throw new IllegalArgumentException("Command required");
        Objects.requireNonNull(timeout, "timeout");
        long nanos = timeout.toNanos();
        if (nanos <= 0) throw new IllegalArgumentException("Positive timeout required");
        String id = UUID.randomUUID().toString();
        JsonObject packet = codec.request(id, command, payload == null ? new JsonObject() : payload.deepCopy());
        Pending item = new Pending();
        synchronized (lifecycle) {
            if (closed) return CompletableFuture.failedFuture(new IOException("Connection closed"));
            pending.put(id, item);
            item.timeout = timer.schedule(() -> {
                if (remove(id, item)) fail(item, new TimeoutException("Request timed out"));
            }, nanos, TimeUnit.NANOSECONDS);
            writer.execute(() -> {
                synchronized (lifecycle) {
                    if (closed || pending.get(id) != item) return;
                }
                try { codec.validateRequest(packet); }
                catch (IOException e) {
                    if (remove(id, item)) fail(item, e);
                    return;
                }
                synchronized (lifecycle) {
                    if (closed || pending.get(id) != item) return;
                }
                try { channel.write(packet); }
                catch (IOException | RuntimeException e) { terminate(e); }
            });
        }
        item.future.whenComplete((response, error) -> {
            if (item.future.isCancelled()) remove(id, item);
        });
        return item.future;
    }

    /** Returns a subscription whose close removes only this registration. */
    public AutoCloseable addEventListener(Consumer<Event> listener) {
        Objects.requireNonNull(listener, "listener");
        Consumer<Event> registration = event -> listener.accept(event);
        synchronized (lifecycle) {
            if (closed) throw new IllegalStateException("Connection closed");
            listeners.add(registration);
        }
        return () -> listeners.remove(registration);
    }

    public boolean isOpen() { return !closed; }
    public String tlsProtocol() { return socket.getSession().getProtocol(); }

    private void readLoop() {
        try {
            for (String line; (line = channel.read()) != null;) {
                Phase0PacketCodec.Incoming packet = codec.read(line);
                if (packet.response() != null) {
                    Response response = packet.response();
                    Pending item;
                    synchronized (lifecycle) {
                        item = pending.remove(response.id());
                        if (item != null) item.timeout.cancel(false);
                    }
                    // Late, duplicate and unknown IDs never complete a different request.
                    if (item != null) CompletableFuture.runAsync(() -> item.future.complete(response));
                } else {
                    // Copy per listener: a listener cannot mutate another listener's payload.
                    for (Consumer<Event> listener : listeners) {
                        Event event = new Event(packet.event().name(), packet.event().payload().deepCopy());
                        SwingUtilities.invokeLater(() -> {
                            if (closed || !listeners.contains(listener)) return;
                            try { listener.accept(event); }
                            catch (RuntimeException ignored) { /* Isolate application listener failures. */ }
                        });
                    }
                }
            }
            terminate(new EOFException("Server closed connection"));
        } catch (IOException | RuntimeException e) { terminate(e); }
    }

    private boolean remove(String id, Pending item) {
        synchronized (lifecycle) {
            if (!pending.remove(id, item)) return false;
            item.timeout.cancel(false);
            return true;
        }
    }

    private void terminate(Throwable cause) {
        List<Pending> waiting;
        synchronized (lifecycle) {
            if (closed) return;
            closed = true;
            waiting = new ArrayList<>(pending.values());
            pending.clear();
            for (Pending item : waiting) item.timeout.cancel(false);
            listeners.clear();
        }
        closeSocket(socket); // Releases blocked read/write before shutting down executors.
        writer.shutdownNow();
        reader.shutdownNow();
        timer.shutdownNow();
        for (Pending item : waiting) fail(item, cause);
    }

    private static void fail(Pending item, Throwable cause) {
        CompletableFuture.runAsync(() -> item.future.completeExceptionally(cause));
    }

    // Package-private diagnostics used by the transport tests, no payload exposure.
    int pendingCount() { synchronized (lifecycle) { return pending.size(); } }
    boolean resourcesStopped() { return reader.isTerminated() && writer.isTerminated() && timer.isTerminated(); }

    private static void closeSocket(SSLSocket socket) {
        try { socket.close(); } catch (IOException ignored) { }
    }

    private static ThreadFactory daemon(String name) {
        return task -> { Thread thread = new Thread(task, name); thread.setDaemon(true); return thread; };
    }

    @Override public void close() { terminate(new IOException("Connection closed by client")); }
}
