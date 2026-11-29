package vn.chat.server.net;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.common.protocol.AuthRequest;
import vn.chat.common.protocol.AuthResponse;
import vn.chat.server.bus.AuthBUS;
import vn.chat.server.session.SessionManager;
import javax.net.ssl.*;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** TLS transport -> BUS -> DAO. Mỗi kết nối được xử lý tuần tự, các client chạy độc lập. */
public final class TlsChatServer implements AutoCloseable {
    private final SSLServerSocket listener;
    private final AuthBUS auth;
    private final SessionManager sessions;
    private final ConcurrentHashMap<UUID, SSLSocket> connections = new ConcurrentHashMap<>();
    private final ExecutorService workers = new ThreadPoolExecutor(0, 32, 30, TimeUnit.SECONDS,
            new SynchronousQueue<>(), new ThreadPoolExecutor.AbortPolicy());
    private final AtomicBoolean serving = new AtomicBoolean();
    private final Gson gson = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    public TlsChatServer(SSLContext context, InetAddress address, int port, AuthBUS auth,
                         SessionManager sessions) throws IOException {
        this.auth = auth;
        this.sessions = sessions;
        listener = (SSLServerSocket) context.getServerSocketFactory().createServerSocket();
        try {
            listener.setEnabledProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
            listener.bind(new InetSocketAddress(address, port));
        } catch (IOException | RuntimeException e) {
            listener.close();
            throw e;
        }
    }

    public int port() { return listener.getLocalPort(); }

    public void serve() throws IOException {
        if (!serving.compareAndSet(false, true)) throw new IllegalStateException("Server already started");
        while (!listener.isClosed()) {
            SSLSocket socket;
            try { socket = (SSLSocket) listener.accept(); }
            catch (IOException e) { if (listener.isClosed()) return; else throw e; }
            UUID connectionId = UUID.randomUUID();
            connections.put(connectionId, socket);
            if (listener.isClosed()) { discard(connectionId, socket); return; }
            try { workers.execute(() -> handle(connectionId, socket)); }
            catch (RejectedExecutionException e) { discard(connectionId, socket); }
        }
    }

    private void handle(UUID connectionId, SSLSocket socket) {
        try (socket) {
            socket.setSoTimeout(10_000);
            socket.startHandshake();
            socket.setSoTimeout(30_000);
            JsonLineChannel channel = new JsonLineChannel(socket);
            for (String line; (line = channel.read()) != null;) {
                AuthResponse response;
                try {
                    AuthRequest request = gson.fromJson(line, AuthRequest.class);
                    response = auth.handle(connectionId, request);
                } catch (JsonParseException | IllegalStateException e) {
                    response = AuthResponse.of(AuthResponse.Code.INVALID_REQUEST);
                }
                channel.write(response);
            }
        } catch (IOException | RuntimeException e) {
            // Không log payload, password hoặc sessionId. Lỗi của một client không dừng accept loop.
            System.err.println("Client connection closed: " + e.getClass().getSimpleName());
        } finally { discard(connectionId, socket); }
    }

    private void discard(UUID id, SSLSocket socket) {
        sessions.remove(id);
        connections.remove(id);
        try { socket.close(); } catch (IOException ignored) { }
    }

    @Override public void close() throws IOException {
        try { listener.close(); }
        finally {
            connections.forEach(this::discard);
            workers.shutdownNow();
            try { workers.awaitTermination(5, TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }
}
