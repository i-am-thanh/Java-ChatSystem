package vn.chat.server;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.mindrot.jbcrypt.BCrypt;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.net.TlsContexts;
import vn.chat.common.protocol.*;
import vn.chat.server.bus.AuthBUS;
import vn.chat.server.config.AppConfig;
import vn.chat.server.dao.AuthDAO;
import vn.chat.server.net.TlsChatServer;
import vn.chat.server.session.SessionManager;

import javax.net.ssl.SSLContext;
import javax.swing.SwingUtilities;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử tích hợp Mốc 0 (V2):
 * ServerConnection (TV2) <-> Packet & Dispatcher (TV3) <-> TlsChatServer & AuthBUS (TV1) qua TLS thật.
 */
@Timeout(15)
class Phase0IntegrationTest {

    @TempDir
    static Path directory;
    private static SSLContext serverContext;
    private static SSLContext trustedContext;

    private TlsChatServer server;
    private SessionManager sessions;
    private ExecutorService acceptor;
    private Future<?> serving;

    @BeforeAll
    static void certificates() throws Exception {
        String password = UUID.randomUUID().toString();
        Path keyStore = directory.resolve("phase0-server.p12");
        String executable = System.getProperty("os.name").startsWith("Windows") ? "keytool.exe" : "keytool";
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", executable).toString(),
                "-genkeypair", "-alias", "phase0", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12",
                "-keystore", keyStore.toString(), "-storepass:env", "CHAT_TEST_STORE_PASSWORD",
                "-dname", "CN=localhost", "-ext", "SAN=dns:localhost", "-validity", "2", "-noprompt");
        builder.environment().put("CHAT_TEST_STORE_PASSWORD", password);
        Process process = builder.redirectErrorStream(true).start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            fail("keytool timed out");
        }
        assertEquals(0, process.exitValue());

        serverContext = TlsContexts.server(keyStore, password.toCharArray());
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (var in = Files.newInputStream(keyStore)) {
            keys.load(in, password.toCharArray());
        }
        KeyStore trust = KeyStore.getInstance("PKCS12");
        trust.load(null, password.toCharArray());
        trust.setCertificateEntry("phase0", keys.getCertificate("phase0"));
        Path trustStore = directory.resolve("phase0-trust.p12");
        try (var out = Files.newOutputStream(trustStore)) {
            trust.store(out, password.toCharArray());
        }
        trustedContext = TlsContexts.client(trustStore, password.toCharArray());
    }

    @BeforeEach
    void start() throws Exception {
        MockDatabase.getInstance().clear();
        MockDataSeeder.seedIfEmpty();
        sessions = new SessionManager();
        AuthBUS auth = new AuthBUS(new AuthDAO(MockDatabase.getInstance()), sessions);
        server = new TlsChatServer(serverContext, InetAddress.getByName("127.0.0.1"), 0, auth, sessions);
        acceptor = Executors.newSingleThreadExecutor();
        serving = acceptor.submit(() -> {
            server.serve();
            return null;
        });
    }

    @AfterEach
    void stop() throws Exception {
        server.close();
        serving.get(5, TimeUnit.SECONDS);
        acceptor.shutdownNow();
        assertEquals(0, sessions.size());
    }

    private ServerConnection connect() throws Exception {
        return ServerConnection.connect(trustedContext, "localhost", server.port()).get(5, TimeUnit.SECONDS);
    }

    private static JsonObject loginPayload(String username, String password) {
        JsonObject p = new JsonObject();
        p.addProperty("username", username);
        p.addProperty("password", password);
        return p;
    }

    @Test
    void serverConnectionLoginAdminGuardAndLogout() throws Exception {
        try (var conn = connect()) {
            // 1. Public PING
            var ping = conn.request(Commands.PING, new JsonObject()).get(5, TimeUnit.SECONDS);
            assertTrue(ping.successful());
            assertTrue(ping.payload().get("pong").getAsBoolean());

            // 2. WHOAMI khi chưa đăng nhập -> UNAUTHENTICATED
            var unauth = conn.request(Commands.WHOAMI, new JsonObject()).get(5, TimeUnit.SECONDS);
            assertFalse(unauth.successful());
            assertEquals(ErrorCodes.UNAUTHENTICATED, unauth.error().code());

            // 3. LOGIN tài khoản USER thường
            var login = conn.request(Commands.LOGIN, loginPayload("nguyenvana", "Pass@123")).get(5, TimeUnit.SECONDS);
            assertTrue(login.successful());
            JsonObject sess = login.payload().getAsJsonObject("session");
            assertEquals("nguyenvana", sess.get("username").getAsString());
            assertEquals("USER", sess.get("role").getAsString());
            assertEquals(2L, sess.get("userId").getAsLong());

            // 4. NFR-12: USER thường gọi lệnh ADMIN_PING bị chặn với FORBIDDEN
            var forbidden = conn.request(Commands.ADMIN_PING, new JsonObject()).get(5, TimeUnit.SECONDS);
            assertFalse(forbidden.successful());
            assertEquals(ErrorCodes.FORBIDDEN, forbidden.error().code());

            // 5. LOGOUT rồi đăng nhập tài khoản ADMIN -> ADMIN_PING thành công
            var logout = conn.request(Commands.LOGOUT, new JsonObject()).get(5, TimeUnit.SECONDS);
            assertTrue(logout.successful());

            var adminLogin = conn.request(Commands.LOGIN, loginPayload("admin", "Admin@123")).get(5, TimeUnit.SECONDS);
            assertTrue(adminLogin.successful());
            assertEquals("ADMIN", adminLogin.payload().getAsJsonObject("session").get("role").getAsString());

            var adminOk = conn.request(Commands.ADMIN_PING, new JsonObject()).get(5, TimeUnit.SECONDS);
            assertTrue(adminOk.successful());
            assertTrue(adminOk.payload().get("ok").getAsBoolean());
            assertEquals("ADMIN", adminOk.payload().get("role").getAsString());
        }
    }

    @Test
    void invalidCredentialsLockedAndUnknownCommandOverPacket() throws Exception {
        try (var conn = connect()) {
            var badPass = conn.request(Commands.LOGIN, loginPayload("nguyenvana", "wrong")).get(5, TimeUnit.SECONDS);
            assertFalse(badPass.successful());
            assertEquals(ErrorCodes.INVALID_CREDENTIALS, badPass.error().code());

            var locked = conn.request(Commands.LOGIN, loginPayload("nguyenlocked", "Pass@123")).get(5, TimeUnit.SECONDS);
            assertFalse(locked.successful());
            assertEquals(ErrorCodes.LOCKED_ACCOUNT, locked.error().code());

            var unknown = conn.request("NOT_A_REAL_COMMAND", new JsonObject()).get(5, TimeUnit.SECONDS);
            assertFalse(unknown.successful());
            assertEquals(ErrorCodes.UNKNOWN_COMMAND, unknown.error().code());
        }
    }

    @Test
    void pushEventFromServerReachesClientOnSwingEdt() throws Exception {
        try (var conn = connect()) {
            var login = conn.request(Commands.LOGIN, loginPayload("nguyenvana", "Pass@123")).get(5, TimeUnit.SECONDS);
            assertTrue(login.successful());

            CompletableFuture<ServerConnection.Event> received = new CompletableFuture<>();
            CompletableFuture<Boolean> onEdt = new CompletableFuture<>();
            conn.addEventListener(event -> {
                onEdt.complete(SwingUtilities.isEventDispatchThread());
                received.complete(event);
            });

            JsonObject msg = new JsonObject();
            msg.addProperty("conversationId", 10L);
            msg.addProperty("content", "Xin chao tu server V2!");
            int delivered = server.sendEventToUser(2L, Packet.event(Events.NEW_MESSAGE, msg));
            assertEquals(1, delivered);

            var event = received.get(5, TimeUnit.SECONDS);
            assertTrue(onEdt.get(5, TimeUnit.SECONDS));
            assertEquals(Events.NEW_MESSAGE, event.name());
            assertEquals("Xin chao tu server V2!", event.payload().get("content").getAsString());
        }
    }

    @Test
    void appConfigReadsExternalFileAndHidesSecrets() throws IOException {
        Path cfg = directory.resolve("test-config.properties");
        Files.writeString(cfg, """
                server.host=127.0.0.1
                server.port=9443
                tls.storePassword=SuperSecretTlsPass
                db.url=jdbc:postgresql://localhost:5432/chat_system_db
                db.username=postgres
                db.password=SuperSecretDbPass
                llm.apiKey=sk-secret-key-123
                """);
        AppConfig config = AppConfig.load(cfg);
        assertEquals(9443, config.serverPort());
        assertEquals("jdbc:postgresql://localhost:5432/chat_system_db", config.dbUrl());
        assertEquals("sk-secret-key-123", config.llmApiKey());
        String summary = config.toString();
        assertFalse(summary.contains("SuperSecretTlsPass"));
        assertFalse(summary.contains("SuperSecretDbPass"));
        assertFalse(summary.contains("sk-secret-key-123"));
    }

    @Test
    void packetValidationAndBcryptAvailable() {
        assertThrows(IllegalArgumentException.class, () -> Packet.fromJson("{not-json}"));
        assertThrows(IllegalArgumentException.class, () -> Packet.fromJson(
                "{\"type\":\"response\",\"id\":\"1\",\"payload\":{},\"error\":{\"code\":\"X\",\"message\":\"Y\"}}"));

        Packet login = Packet.request("id-1", Commands.LOGIN, loginPayload("nguyenvana", "Pass@123"));
        assertFalse(login.toString().contains("Pass@123"));

        String hash = BCrypt.hashpw("Pass@123", BCrypt.gensalt(10));
        assertTrue(hash.startsWith("$2a$"));
        assertTrue(BCrypt.checkpw("Pass@123", hash));
        assertFalse(BCrypt.checkpw("WrongPass", hash));
    }
}
