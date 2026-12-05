package vn.chat.server.net;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.common.protocol.AuthRequest;
import vn.chat.common.protocol.AuthResponse;
import vn.chat.common.protocol.ErrorCodes;
import vn.chat.common.protocol.Packet;
import vn.chat.server.bus.AuthBUS;
import vn.chat.server.session.SessionManager;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * TLS transport -> Dispatcher (chuẩn Packet V2) hoặc AuthBUS (tương thích ngược Mốc 0).
 * Mỗi kết nối chạy trên một worker độc lập; hỗ trợ đẩy Push Event xuống kết nối đang mở.
 */
public final class TlsChatServer implements AutoCloseable {
    private final SSLServerSocket listener;
    private final AuthBUS auth;
    private final SessionManager sessions;
    private final Dispatcher dispatcher;
    private final ConcurrentHashMap<UUID, SSLSocket> connections = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, JsonLineChannel> channels = new ConcurrentHashMap<>();
    private final ExecutorService workers = new ThreadPoolExecutor(0, 32, 30, TimeUnit.SECONDS,
            new SynchronousQueue<>(), new ThreadPoolExecutor.AbortPolicy());
    private final AtomicBoolean serving = new AtomicBoolean();
    private final ConcurrentHashMap<UUID,Long> deadlines=new ConcurrentHashMap<>();
    private final long idleNanos;
    private final ScheduledExecutorService watchdog=Executors.newSingleThreadScheduledExecutor(task->{
        Thread thread=new Thread(task,"tls-idle-watchdog");thread.setDaemon(true);return thread;
    });
    private final Gson gson = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    /** Giữ chữ ký khởi tạo Mốc 0 cho TlsLoginTest; tự tạo Dispatcher mặc định. */
    public TlsChatServer(SSLContext context, InetAddress address, int port, SessionManager sessions,
                         Dispatcher dispatcher) throws IOException {
        this(context, address, port, null, sessions, dispatcher);
    }

    public TlsChatServer(SSLContext context, InetAddress address, int port, AuthBUS auth,
                         SessionManager sessions) throws IOException {
        this(context, address, port, auth, sessions, Dispatcher.createDefault(auth, sessions));
    }

    public TlsChatServer(SSLContext context, InetAddress address, int port, AuthBUS auth,
                         SessionManager sessions, Dispatcher dispatcher) throws IOException {
        this(context,address,port,auth,sessions,dispatcher,java.time.Duration.ofSeconds(30));
    }
    /** Timeout tùy biến dành cho kiểm thử; production mặc định 30 giây. */
    public TlsChatServer(SSLContext context, InetAddress address, int port, AuthBUS auth,
                         SessionManager sessions, Dispatcher dispatcher,java.time.Duration idleTimeout) throws IOException {
        idleNanos=idleTimeout.toNanos();
        if(idleNanos<=0)throw new IllegalArgumentException("Positive idle timeout required");
        this.auth = auth;
        this.sessions = sessions;
        this.dispatcher = dispatcher;
        listener = (SSLServerSocket) context.getServerSocketFactory().createServerSocket();
        try {
            listener.setEnabledProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
            listener.bind(new InetSocketAddress(address, port));
            long interval=Math.max(10,Math.min(1000,idleTimeout.toMillis()/4));
            watchdog.scheduleAtFixedRate(()->{
                long now=System.nanoTime();
                deadlines.forEach((id,deadline)->{if(now-deadline>=0){SSLSocket socket=connections.get(id);if(socket!=null)try{socket.close();}catch(IOException ignored){}}});
            },interval,interval,TimeUnit.MILLISECONDS);
        } catch (IOException | RuntimeException e) {
            watchdog.shutdownNow();
            listener.close();
            throw e;
        }
    }

    public int port() { return listener.getLocalPort(); }
    public Dispatcher dispatcher() { return dispatcher; }

    /** Đẩy một gói Packet.event(...) tới đúng 1 kết nối đang mở; trả true nếu gửi thành công. */
    public boolean sendEvent(UUID connectionId, Packet event) {
        if (connectionId == null || event == null || event.type() != Packet.Type.EVENT) {
            return false;
        }
        JsonLineChannel channel = channels.get(connectionId);
        if (channel == null) {
            return false;
        }
        try {
            channel.write(event.toJsonObject());
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Đẩy một gói Packet.event(...) tới tất cả các kết nối đang đăng nhập của userId (dùng cho EventRouter). */
    public int sendEventToUser(long userId, Packet event) {
        return sendEventToUser(userId,event,null);
    }

    /** TV2: skip only the originating socket; other sessions of the sender still receive events. */
    public int sendEventToUser(long userId, Packet event, UUID excludedConnection) {
        if (event == null || event.type() != Packet.Type.EVENT) {
            return 0;
        }
        int delivered = 0;
        for (UUID connId : channels.keySet()) {
            if(connId.equals(excludedConnection))continue;
            var identity = sessions.find(connId);
            if (identity.isPresent() && identity.get().userId() == userId) {
                if (sendEvent(connId, event)) {
                    delivered++;
                }
            }
        }
        return delivered;
    }

    public void serve() throws IOException {
        if (!serving.compareAndSet(false, true)) throw new IllegalStateException("Server already started");
        while (!listener.isClosed()) {
            SSLSocket socket;
            try { socket = (SSLSocket) listener.accept(); }
            catch (IOException e) { if (listener.isClosed()) return; else throw e; }
            UUID connectionId = UUID.randomUUID();
            connections.put(connectionId, socket);
            deadlines.put(connectionId,System.nanoTime()+TimeUnit.SECONDS.toNanos(10));
            if (listener.isClosed()) { discard(connectionId, socket); return; }
            try { workers.execute(() -> handle(connectionId, socket)); }
            catch (RejectedExecutionException e) { discard(connectionId, socket); }
        }
    }

    private void handle(UUID connectionId, SSLSocket socket) {
        try (socket) {
            socket.setSoTimeout(10_000);
            socket.startHandshake();
            socket.setSoTimeout(0); // Watchdog giới hạn cả frame gửi nhỏ giọt, không chỉ từng read().
            deadlines.put(connectionId,System.nanoTime()+idleNanos);
            JsonLineChannel channel = new JsonLineChannel(socket);
            channels.put(connectionId, channel);
            RequestContext context = new RequestContext(connectionId, sessions,
                    event -> sendEvent(connectionId, event), socket.getInetAddress().getHostAddress());
            for (String line; (line = channel.read()) != null;) {
                deadlines.put(connectionId,System.nanoTime()+idleNanos);
                handleLine(connectionId, context, channel, line);
            }
        } catch (IOException | RuntimeException e) {
            // Không log payload, password hoặc sessionId. Lỗi của một client không dừng accept loop.
            System.err.println("Client connection closed: " + e.getClass().getSimpleName());
        } finally { discard(connectionId, socket); }
    }

    private void handleLine(UUID connectionId, RequestContext context, JsonLineChannel channel, String line)
            throws IOException {
        JsonElement parsed;
        try {
            parsed = gson.fromJson(line, JsonElement.class);
        } catch (JsonParseException | IllegalStateException e) {
            if(auth==null)channel.write(Packet.error("unknown",ErrorCodes.INVALID_REQUEST,"JSON không hợp lệ.").toJsonObject());
            else channel.write(AuthResponse.of(AuthResponse.Code.INVALID_REQUEST));
            return;
        }

        // Làn 1: Chuẩn Packet V2 (Q2 — có trường "type") cho ServerConnection / UserApp / AdminApp
        if (parsed != null && parsed.isJsonObject() && Packet.isEnvelope(parsed.getAsJsonObject())) {
            JsonObject obj = parsed.getAsJsonObject();
            Packet response;
            try {
                Packet request = Packet.fromJson(obj);
                if (request.type() != Packet.Type.REQUEST) {
                    String id = extractId(obj);
                    response = Packet.error(id != null ? id : "unknown", ErrorCodes.INVALID_REQUEST,
                            "Server chi chap nhan goi tin type=request.");
                } else {
                    response = dispatcher.dispatch(context, request);
                }
            } catch (IllegalArgumentException e) {
                String id = extractId(obj);
                response = Packet.error(id != null ? id : "unknown", ErrorCodes.INVALID_REQUEST,
                        "Goi tin request khong hop le.");
            }
            channel.write(response.toJsonObject());
            return;
        }

        // Làn 2: Tương thích ngược tạm thời cho TlsAuthClient / TlsLoginTest Mốc 0 (JSON phẳng không có "type")
        if (auth == null) {
            channel.write(Packet.error("unknown", ErrorCodes.INVALID_REQUEST, "Server Phase 1 yêu cầu Packet V2.").toJsonObject());
            return;
        }
        AuthResponse response;
        try {
            AuthRequest request = parsed == null ? null : gson.fromJson(parsed, AuthRequest.class);
            response = auth.handle(connectionId, request);
        } catch (JsonParseException | IllegalStateException e) {
            response = AuthResponse.of(AuthResponse.Code.INVALID_REQUEST);
        }
        channel.write(response);
    }

    private static String extractId(JsonObject obj) {
        JsonElement idEl = obj.get("id");
        if (idEl != null && idEl.isJsonPrimitive() && idEl.getAsJsonPrimitive().isString()
                && !idEl.getAsString().isBlank()) {
            return idEl.getAsString();
        }
        return null;
    }

    private void discard(UUID id, SSLSocket socket) {
        deadlines.remove(id);
        channels.remove(id);
        try { socket.close(); } catch (IOException ignored) { }
        sessions.remove(id);
        connections.remove(id);
    }

    @Override public void close() throws IOException {
        try { listener.close(); }
        finally {
            watchdog.shutdownNow();
            connections.forEach(this::discard);
            workers.shutdown();
            try { if(!workers.awaitTermination(5, TimeUnit.SECONDS))workers.shutdownNow(); }
            catch (InterruptedException e) { workers.shutdownNow();Thread.currentThread().interrupt(); }
        }
    }
}
