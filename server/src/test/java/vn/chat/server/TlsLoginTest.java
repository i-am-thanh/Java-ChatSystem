package vn.chat.server;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import vn.chat.common.enums.UserRole;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.net.*;
import vn.chat.common.protocol.*;
import vn.chat.server.bus.AuthBUS;
import vn.chat.server.dao.AuthDAO;
import vn.chat.server.net.TlsChatServer;
import vn.chat.server.session.SessionManager;
import javax.net.ssl.*;
import java.io.*;
import java.net.InetAddress;
import java.nio.file.*;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static vn.chat.common.protocol.AuthResponse.Code.*;

/** Kết nối TLS thật trên cổng ephemeral; không dùng certificate/private key trong repo. */
class TlsLoginTest {
    @TempDir static Path directory;
    private static SSLContext serverContext;
    private static SSLContext trustedContext;
    private TlsChatServer server;
    private SessionManager sessions;
    private ExecutorService acceptor;
    private Future<?> serving;

    @BeforeAll static void certificates() throws Exception {
        String password = UUID.randomUUID().toString();
        Path keyStore = directory.resolve("server.p12");
        String executable = System.getProperty("os.name").startsWith("Windows") ? "keytool.exe" : "keytool";
        ProcessBuilder builder = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", executable).toString(),
                "-genkeypair", "-alias", "test", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12",
                "-keystore", keyStore.toString(), "-storepass:env", "CHAT_TEST_STORE_PASSWORD",
                "-dname", "CN=localhost", "-ext", "SAN=dns:localhost", "-validity", "2", "-noprompt");
        builder.environment().put("CHAT_TEST_STORE_PASSWORD", password);
        Path log = directory.resolve("keytool.txt");
        Process process = builder.redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) { process.destroyForcibly(); fail("keytool timed out"); }
        assertEquals(0, process.exitValue(), () -> {
            try { return Files.readString(log); } catch (IOException e) { return e.toString(); }
        });
        serverContext = TlsContexts.server(keyStore, password.toCharArray());
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (var in = Files.newInputStream(keyStore)) { keys.load(in, password.toCharArray()); }
        KeyStore trust = KeyStore.getInstance("PKCS12");
        trust.load(null, password.toCharArray());
        trust.setCertificateEntry("test", keys.getCertificate("test"));
        Path trustStore = directory.resolve("trust.p12");
        try (var out = Files.newOutputStream(trustStore)) { trust.store(out, password.toCharArray()); }
        trustedContext = TlsContexts.client(trustStore, password.toCharArray());
        assertFalse(trust.isKeyEntry("test"), "Client truststore must not contain server private key");
    }

    @BeforeEach void start() throws Exception {
        MockDatabase.getInstance().clear();
        MockDataSeeder.seedIfEmpty();
        sessions = new SessionManager();
        AuthBUS auth = new AuthBUS(new AuthDAO(MockDatabase.getInstance()), sessions);
        server = new TlsChatServer(serverContext, InetAddress.getByName("127.0.0.1"), 0, auth, sessions);
        acceptor = Executors.newSingleThreadExecutor();
        serving = acceptor.submit(() -> { server.serve(); return null; });
    }

    @AfterEach void stop() throws Exception {
        server.close();
        serving.get(5, TimeUnit.SECONDS);
        acceptor.shutdownNow();
        assertEquals(0, sessions.size(), "Shutdown must release authenticated sessions");
    }

    private TlsAuthClient client() throws IOException { return new TlsAuthClient(trustedContext, "localhost", server.port()); }
    private AuthResponse login(TlsAuthClient client, String username, String password) throws IOException {
        return client.send(new AuthRequest("LOGIN", username, password));
    }
    private void awaitSessions(int size) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (sessions.size() != size && System.nanoTime() < deadline) Thread.sleep(10);
        assertEquals(size, sessions.size());
    }

    @Test void loginLogoutAndWhoamiOverTls() throws Exception {
        try (var client = client()) {
            assertTrue(Set.of("TLSv1.2", "TLSv1.3").contains(client.tlsProtocol()));
            assertEquals(UNAUTHENTICATED, client.send(new AuthRequest("WHOAMI", null, null)).code());
            var response = login(client, "  NGUYENVANA  ", "Pass@123");
            assertEquals(OK, response.code());
            assertEquals("nguyenvana", response.session().username());
            assertEquals(UserRole.USER, response.session().role());
            assertEquals(2, response.session().userId());
            assertEquals(response, client.send(new AuthRequest("WHOAMI", null, null)));
            assertEquals(1, sessions.size());
            assertEquals(ALREADY_AUTHENTICATED, login(client, "admin", "Admin@123").code());
            assertEquals(1, sessions.size());
            assertEquals(OK, client.send(new AuthRequest("LOGOUT", null, null)).code());
            assertEquals(UNAUTHENTICATED, client.send(new AuthRequest("WHOAMI", null, null)).code());
            assertEquals(0, sessions.size());
            assertEquals(UserRole.ADMIN, login(client, "admin", "Admin@123").session().role());
        }
        awaitSessions(0);
    }

    @Test void invalidAndLockedAccountsNeverCreateSession() throws Exception {
        try (var client = client()) {
            assertEquals(INVALID_CREDENTIALS, login(client, "nguyenvana", "wrong").code());
            assertEquals(INVALID_CREDENTIALS, login(client, "missing", "Pass@123").code());
            assertEquals(INVALID_CREDENTIALS, login(client, "nguyenlocked", "wrong").code());
            assertEquals(LOCKED_ACCOUNT, login(client, "nguyenlocked", "Pass@123").code());
            assertEquals(INVALID_REQUEST, login(client, " ", "Pass@123").code());
            assertEquals(INVALID_REQUEST, login(client, "nguyenvana", null).code());
            assertEquals(UNKNOWN_COMMAND, client.send(new AuthRequest("DELETE_ALL", null, null)).code());
            assertEquals(0, sessions.size());
            assertNull(login(client, "nguyenvana", "wrong").session());
        }
    }

    @Test void rolesComeFromAccountDataNotUsername() throws Exception {
        var account = MockDatabase.getInstance().getUsers().get(1);
        account.setUsername("renamed-operator");
        account.setRole(UserRole.ADMIN);
        MockDatabase.getInstance().getUsers().get(0).setRole(UserRole.USER);
        try (var client = client(); var other = client()) {
            assertEquals(UserRole.ADMIN, login(client, "renamed-operator", "Pass@123").session().role());
            assertEquals(UserRole.USER, login(other, "admin", "Admin@123").session().role());
        }
    }

    @Test void sessionsAreIsolatedAndDisconnectRemovesOnlyItsSession() throws Exception {
        try (var first = client(); var second = client()) {
            var a = login(first, "nguyenvana", "Pass@123");
            var b = login(second, "nguyenvana", "Pass@123");
            assertNotEquals(a.session().sessionId(), b.session().sessionId());
            assertEquals(2, sessions.size());
            first.close();
            awaitSessions(1);
            assertEquals(b, second.send(new AuthRequest("WHOAMI", null, null)));
        }
        awaitSessions(0);
    }

    @Test void badJsonAndForgedRoleCannotBypassAuthentication() throws Exception {
        try (var socket = rawClient()) {
            var writer = new OutputStreamWriter(socket.getOutputStream(), java.nio.charset.StandardCharsets.UTF_8);
            var channel = new JsonLineChannel(socket);
            writer.write("not-json\nnull\n[]\n"); writer.flush();
            for (int i = 0; i < 3; i++) assertTrue(channel.read().contains("INVALID_REQUEST"));
            writer.write("{\"command\":\"LOGIN\",\"username\":\"nguyenvana\",\"password\":\"Pass@123\",\"role\":\"ADMIN\",\"userId\":1}\n");
            writer.flush();
            String response = channel.read();
            assertTrue(response.contains("\"role\":\"USER\""));
            assertFalse(response.contains("password"));
            assertFalse(response.contains("Pass@123"));
        }
    }

    private SSLSocket rawClient() throws IOException {
        SSLSocket socket = (SSLSocket) trustedContext.getSocketFactory().createSocket("localhost", server.port());
        socket.setSoTimeout(5_000);
        socket.startHandshake();
        return socket;
    }

    @Test void oversizedFrameClosesOnlyOffendingConnection() throws Exception {
        try (var socket = rawClient()) {
            socket.getOutputStream().write(("x".repeat(JsonLineChannel.MAX_LINE_CHARS + 1) + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            socket.getOutputStream().flush();
            assertEquals(-1, socket.getInputStream().read());
        }
        try (var client = client()) { assertEquals(OK, login(client, "nguyenvana", "Pass@123").code()); }
    }

    @Test void untrustedCertificateIsRejectedAndServerContinues() throws Exception {
        assertThrows(SSLException.class, () -> new TlsAuthClient(SSLContext.getDefault(), "localhost", server.port()));
        try (var client = client()) { assertEquals(OK, login(client, "nguyenvana", "Pass@123").code()); }
    }

    @Test void hostnameMismatchIsRejected() {
        // Test certificate chỉ có SAN localhost, không có IP 127.0.0.1.
        assertThrows(SSLHandshakeException.class, () -> new TlsAuthClient(trustedContext, "127.0.0.1", server.port()));
        assertEquals(0, sessions.size());
    }

    @Test void handlesTwentyConcurrentClients() throws Exception {
        ExecutorService clients = Executors.newFixedThreadPool(20);
        CountDownLatch ready = new CountDownLatch(20);
        CountDownLatch release = new CountDownLatch(1);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 20; i++) results.add(clients.submit(() -> {
                try (var client = client()) {
                    var response = login(client, "nguyenvana", "Pass@123");
                    assertEquals(OK, response.code());
                    ready.countDown();
                    assertTrue(release.await(10, TimeUnit.SECONDS));
                    return response.session().sessionId();
                }
            }));
            assertTrue(ready.await(15, TimeUnit.SECONDS));
            assertEquals(20, sessions.size());
            release.countDown();
            Set<String> identities = new HashSet<>();
            for (var result : results) identities.add(result.get(10, TimeUnit.SECONDS));
            assertEquals(20, identities.size());
            awaitSessions(0);
        } finally { release.countDown(); clients.shutdownNow(); }
    }

    @Test void sessionManagerRejectsOverwriteAndDoesNotExposeOtherConnections() {
        UUID connection = UUID.randomUUID();
        sessions.open(connection, 2, "sample", UserRole.USER);
        assertThrows(IllegalStateException.class, () -> sessions.open(connection, 1, "admin", UserRole.ADMIN));
        assertTrue(sessions.find(UUID.randomUUID()).isEmpty());
        sessions.remove(connection);
        assertEquals(0, sessions.size());
    }

    @Test void shutdownClearsSessionsWhileClientsAreStillConnected() throws Exception {
        try (var client = client()) {
            assertEquals(OK, login(client, "nguyenvana", "Pass@123").code());
            assertEquals(1, sessions.size());
            server.close();
            assertEquals(0, sessions.size());
            assertThrows(IOException.class, () -> client.send(new AuthRequest("WHOAMI", null, null)));
        }
    }

    @Test void plaintextLoginIsRejectedAndCannotCreateSession() throws Exception {
        try (var socket = new java.net.Socket("localhost", server.port())) {
            socket.setSoTimeout(5_000);
            socket.getOutputStream().write("{\"command\":\"LOGIN\",\"username\":\"admin\",\"password\":\"Admin@123\"}\n"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            socket.getOutputStream().flush();
            // TLS alert hoặc EOF/reset đều không phải phản hồi JSON đăng nhập thành công.
            try { assertNotEquals('{', socket.getInputStream().read()); }
            catch (java.net.SocketException expected) { }
        }
        assertEquals(0, sessions.size());
        try (var client = client()) { assertEquals(OK, login(client, "nguyenvana", "Pass@123").code()); }
    }
}
