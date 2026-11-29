package vn.chat.server.app;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.net.TlsContexts;
import vn.chat.server.bus.AuthBUS;
import vn.chat.server.dao.AuthDAO;
import vn.chat.server.net.TlsChatServer;
import vn.chat.server.session.SessionManager;
import java.net.InetAddress;
import java.nio.file.Path;
import java.util.Arrays;

/** Chạy từ project root; xem docs/TLS_LOGIN.md. */
public final class ServerApp {
    public static void main(String[] args) throws Exception {
        String host = System.getenv().getOrDefault("CHAT_SERVER_HOST", "127.0.0.1");
        int port = Integer.parseInt(System.getenv().getOrDefault("CHAT_SERVER_PORT", "8443"));
        Path store = Path.of(System.getenv().getOrDefault("CHAT_TLS_KEYSTORE", ".tls/server.p12"));
        char[] password = TlsContexts.storePassword();
        javax.net.ssl.SSLContext context;
        try { context = TlsContexts.server(store, password); }
        finally { Arrays.fill(password, '\0'); }
        MockDataSeeder.seedIfEmpty();
        SessionManager sessions = new SessionManager();
        AuthBUS auth = new AuthBUS(new AuthDAO(MockDatabase.getInstance()), sessions);
        try (TlsChatServer server = new TlsChatServer(context, InetAddress.getByName(host), port, auth, sessions)) {
            Thread shutdown = new Thread(() -> {
                try { server.close(); } catch (java.io.IOException ignored) { }
            }, "chatme-shutdown");
            Runtime.getRuntime().addShutdownHook(shutdown);
            try {
                System.out.println("ChatMe TLS server (MOCK) listening on " + host + ":" + server.port());
                server.serve();
            } finally {
                try { Runtime.getRuntime().removeShutdownHook(shutdown); }
                catch (IllegalStateException ignored) { }
            }
        }
    }
}
