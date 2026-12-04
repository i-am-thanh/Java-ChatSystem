package vn.chat.server.app;

import vn.chat.common.net.TlsContexts;
import vn.chat.server.config.AppConfig;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.entity.AccountEntity;
import vn.chat.server.net.TlsChatServer;
import vn.chat.server.session.SessionManager;

import java.net.InetAddress;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Entry point của module server.
 * Đọc cấu hình từ file config.properties ngoài JAR (hoặc biến môi trường như docs/TLS_LOGIN.md).
 */
public final class ServerApp {
    public static void main(String[] args) throws Exception {
        AppConfig config = AppConfig.load(args);
        String host = config.serverHost();
        int port = config.serverPort();
        Path store = config.tlsKeystore();
        char[] password = config.tlsStorePassword();

        javax.net.ssl.SSLContext context;
        try {
            context = TlsContexts.server(store, password);
        } finally {
            Arrays.fill(password, '\0');
        }

        HibernateUtil.registerEntity(AccountEntity.class);
        HibernateUtil.init(config);
        HibernateUtil.inTransaction(session -> {
            session.createMutationQuery("update AccountEntity set online=false").executeUpdate(); return null;
        });
        Phase1Application application = new Phase1Application(config);

        try (TlsChatServer server = new TlsChatServer(context, InetAddress.getByName(host), port,
                application.sessions(), application.dispatcher())) {
            application.eventSink(server::sendEventToUser);
            application.chatEventSink(server::sendEventToUser);
            Thread shutdown = new Thread(() -> {
                try { server.close(); } catch (java.io.IOException ignored) { }
            }, "chatme-shutdown");
            Runtime.getRuntime().addShutdownHook(shutdown);
            try {
                System.out.println("ChatMe TLS server (V2 PostgreSQL) listening on " + host + ":" + server.port()
                        + " [" + config + "]");
                server.serve();
            } finally {
                try { Runtime.getRuntime().removeShutdownHook(shutdown); }
                catch (IllegalStateException ignored) { }
            }
        } finally { HibernateUtil.shutdown(); }
    }
}
