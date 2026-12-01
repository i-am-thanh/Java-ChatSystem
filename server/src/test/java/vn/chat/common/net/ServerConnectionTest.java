package vn.chat.common.net;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.protocol.*;
import vn.chat.server.bus.AuthBUS;
import vn.chat.server.dao.AuthDAO;
import vn.chat.server.net.Dispatcher;
import vn.chat.server.net.TlsChatServer;
import vn.chat.server.session.SessionManager;
import javax.net.ssl.*;
import javax.swing.SwingUtilities;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyStore;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;

/** Test-only relay: real TLS/JSON sockets, no changes to the production server. */
@Timeout(15)
class ServerConnectionTest {
    @TempDir static Path directory;
    static SSLContext serverContext;
    static SSLContext trustedContext;
    Relay relay;

    @BeforeAll static void certificates() throws Exception {
        String password = UUID.randomUUID().toString();
        Path store = directory.resolve("server.p12");
        String keytool = System.getProperty("os.name").startsWith("Windows") ? "keytool.exe" : "keytool";
        ProcessBuilder builder = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", keytool).toString(),
                "-genkeypair", "-alias", "test", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12",
                "-keystore", store.toString(), "-storepass:env", "CHAT_TEST_STORE_PASSWORD",
                "-dname", "CN=localhost", "-ext", "SAN=dns:localhost", "-validity", "2", "-noprompt");
        builder.environment().put("CHAT_TEST_STORE_PASSWORD", password);
        Path log = directory.resolve("keytool.txt");
        Process process = builder.redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!process.waitFor(30, TimeUnit.SECONDS)) { process.destroyForcibly(); fail("keytool timeout"); }
        assertEquals(0, process.exitValue(), () -> {
            try { return Files.readString(log); } catch (IOException e) { return e.toString(); }
        });
        serverContext = TlsContexts.server(store, password.toCharArray());
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (var in = Files.newInputStream(store)) { keys.load(in, password.toCharArray()); }
        KeyStore trust = KeyStore.getInstance("PKCS12");
        trust.load(null, password.toCharArray());
        trust.setCertificateEntry("test", keys.getCertificate("test"));
        Path trustPath = directory.resolve("trust.p12");
        try (var out = Files.newOutputStream(trustPath)) { trust.store(out, password.toCharArray()); }
        trustedContext = TlsContexts.client(trustPath, password.toCharArray());
        assertFalse(trust.isKeyEntry("test"));
    }

    @BeforeEach void start() throws Exception { relay = new Relay(); }
    @AfterEach void stop() throws Exception { relay.close(); }
    ServerConnection client() throws Exception {
        return ServerConnection.connect(trustedContext, "localhost", relay.port()).get(5, TimeUnit.SECONDS);
    }
    static JsonObject data(String key, String value) {
        JsonObject data = new JsonObject(); data.addProperty(key, value); return data;
    }
    static ServerConnection.Response response(CompletableFuture<ServerConnection.Response> future) throws Exception {
        return future.get(5, TimeUnit.SECONDS);
    }
    static Throwable failure(CompletableFuture<?> future) {
        return assertThrows(ExecutionException.class, () -> future.get(5, TimeUnit.SECONDS)).getCause();
    }
    static void await(BooleanSupplier condition) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean() && System.nanoTime() < end) Thread.sleep(10);
        assertTrue(condition.getAsBoolean());
    }

    @Test void twoClientsRelayAndListenerIsolationOnEdt() throws Exception {
        try (var a = client(); var b = client()) {
            response(a.request("REGISTER", data("name", "A")));
            response(b.request("REGISTER", data("name", "B")));
            CompletableFuture<ServerConnection.Event> received = new CompletableFuture<>();
            CompletableFuture<Boolean> onEdt = new CompletableFuture<>();
            b.addEventListener(event -> { throw new IllegalStateException("Broken UI listener"); });
            b.addEventListener(event -> {
                onEdt.complete(SwingUtilities.isEventDispatchThread()); received.complete(event);
            });
            JsonObject payload = data("text", "Xin chào B"); payload.addProperty("to", "B");
            var reply = response(a.request("TEST_RELAY", payload));
            assertEquals(relay.relayId.get(5, TimeUnit.SECONDS), reply.id());
            assertTrue(reply.successful());
            var event = received.get(5, TimeUnit.SECONDS);
            assertTrue(onEdt.get(5, TimeUnit.SECONDS));
            assertEquals("TEST_RELAY_RECEIVED", event.name());
            assertEquals("Xin chào B", event.payload().get("text").getAsString());
            assertEquals("A", event.payload().get("from").getAsString());
            assertTrue(response(b.request("ECHO", data("value", "still alive"))).successful());
            assertEquals(0, a.pendingCount()); assertEquals(0, b.pendingCount());
        }
    }

    @Test void outOfOrderResponsesWithInterleavedEventDuplicatesAndUnknownId() throws Exception {
        try (var a = client()) {
            CompletableFuture<Boolean> eventEdt = new CompletableFuture<>();
            a.addEventListener(event -> eventEdt.complete(SwingUtilities.isEventDispatchThread()));
            var first = a.request("HOLD", data("value", "first"));
            relay.held.get(5, TimeUnit.SECONDS);
            var second = a.request("RELEASE", data("value", "second"));
            var secondResponse = response(second);
            var firstResponse = response(first);
            assertEquals("first", firstResponse.payload().get("value").getAsString());
            assertEquals("second", secondResponse.payload().get("value").getAsString());
            assertNotEquals(firstResponse.id(), secondResponse.id());
            assertEquals(List.of(secondResponse.id(), firstResponse.id()), relay.replyOrder);
            assertTrue(eventEdt.get(5, TimeUnit.SECONDS));
            assertTrue(response(a.request("ECHO", new JsonObject())).successful());
        }
    }

    @Test void timeoutRemovesPendingAndLateResponseDoesNotPoisonNextRequest() throws Exception {
        try (var a = client()) {
            var late = a.request("HOLD", new JsonObject(), Duration.ofMillis(250));
            relay.held.get(5, TimeUnit.SECONDS);
            assertInstanceOf(TimeoutException.class, failure(late));
            assertEquals(0, a.pendingCount());
            assertTrue(response(a.request("RELEASE", data("value", "next"))).successful());
            assertTrue(response(a.request("ECHO", new JsonObject())).successful());
            assertTrue(a.isOpen());
        }
    }

    @Test void eofFailsEveryPendingRequestAndStopsResources() throws Exception {
        try (var a = client()) {
            var first = a.request("HOLD", new JsonObject());
            relay.held.get(5, TimeUnit.SECONDS);
            var second = a.request("DISCONNECT", new JsonObject());
            assertInstanceOf(EOFException.class, failure(first));
            assertInstanceOf(EOFException.class, failure(second));
            assertEquals(0, a.pendingCount());
            await(a::resourcesStopped);
            assertFalse(a.isOpen());
            assertInstanceOf(IOException.class, failure(a.request("ECHO", new JsonObject())));
        }
    }

    @Test void repeatedCloseFailsPendingAndCancellationRemovesPending() throws Exception {
        var a = client();
        try {
            var cancelled = a.request("HOLD", new JsonObject());
            relay.held.get(5, TimeUnit.SECONDS);
            assertTrue(cancelled.cancel(false));
            assertEquals(0, a.pendingCount());
            var waiting = a.request("HOLD", new JsonObject());
            a.close(); a.close();
            assertInstanceOf(IOException.class, failure(waiting));
            assertEquals(0, a.pendingCount());
            await(a::resourcesStopped);
        } finally { a.close(); }
    }

    @Test void businessErrorKeepsIdAndConnectionOpen() throws Exception {
        try (var a = client()) {
            var reply = response(a.request("FAIL", new JsonObject()));
            assertFalse(reply.successful());
            assertEquals("INVALID_REQUEST", reply.error().code());
            assertNull(reply.payload());
            assertTrue(a.isOpen());
            assertTrue(response(a.request("ECHO", new JsonObject())).successful());
        }
    }

    @Test void missingResponseIdFailsAllPendingAsProtocolError() throws Exception {
        try (var a = client()) {
            var first = a.request("HOLD", new JsonObject()); relay.held.get(5, TimeUnit.SECONDS);
            var bad = a.request("BAD_ID", new JsonObject());
            assertInstanceOf(IOException.class, failure(first));
            assertInstanceOf(IOException.class, failure(bad));
            assertEquals(0, a.pendingCount()); await(a::resourcesStopped);
        }
    }

    @Test void invalidJsonAndOversizedOrTruncatedFramesCloseConnection() throws Exception {
        for (String command : List.of("MALFORMED", "OVERSIZED", "TRUNCATED")) {
            try (var a = client()) {
                assertInstanceOf(IOException.class, failure(a.request(command, new JsonObject())));
                assertEquals(0, a.pendingCount()); await(a::resourcesStopped);
            }
        }
    }

    @Test void connectAndRequestDoNotBlockEdtDuringHandshakeOrResponseWait() throws Exception {
        // Accept TCP but deliberately do not perform TLS handshake until the test releases it.
        try (var listener = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            listener.setSoTimeout(5_000);
            CountDownLatch edtFree = new CountDownLatch(1);
            // Use a separate reference: never get/join a connection future on EDT.
            var reference = new java.util.concurrent.atomic.AtomicReference<CompletableFuture<ServerConnection>>();
            SwingUtilities.invokeAndWait(() -> {
                reference.set(ServerConnection.connect(trustedContext, "localhost", listener.getLocalPort()));
                SwingUtilities.invokeLater(edtFree::countDown);
            });
            try (var accepted = listener.accept()) {
                assertTrue(edtFree.await(2, TimeUnit.SECONDS));
                assertFalse(reference.get().isDone());
                assertTrue(reference.get().cancel(false));
            }
        }
        try (var a = client()) {
            var reference = new java.util.concurrent.atomic.AtomicReference<CompletableFuture<ServerConnection.Response>>();
            CountDownLatch edtFree = new CountDownLatch(1);
            SwingUtilities.invokeAndWait(() -> {
                reference.set(a.request("HOLD", new JsonObject(), Duration.ofMillis(250)));
                SwingUtilities.invokeLater(edtFree::countDown);
            });
            assertTrue(edtFree.await(2, TimeUnit.SECONDS));
            assertInstanceOf(TimeoutException.class, failure(reference.get()));
        }
    }

    @Test void rejectsUntrustedCertificateAndWrongHostname() throws Exception {
        assertInstanceOf(SSLException.class, failure(ServerConnection.connect(SSLContext.getDefault(), "localhost", relay.port())));
        assertInstanceOf(SSLHandshakeException.class, failure(ServerConnection.connect(trustedContext, "127.0.0.1", relay.port())));
        try (var a = client()) { assertTrue(Set.of("TLSv1.2", "TLSv1.3").contains(a.tlsProtocol())); }
    }

    @Test void oversizedRequestDoesNotDisconnectOrFailAnotherPendingRequest() throws Exception {
        try (var a = client()) {
            var waiting = a.request("HOLD", data("value", "keep pending"));
            relay.held.get(5, TimeUnit.SECONDS);
            for (String oversized : List.of("x".repeat(JsonLineChannel.MAX_LINE_CHARS), "<".repeat(1400))) {
                assertInstanceOf(IOException.class, failure(a.request("ECHO", data("value", oversized))));
                assertTrue(a.isOpen());
                assertFalse(waiting.isDone());
                assertEquals(1, a.pendingCount());
            }
            response(a.request("RELEASE", new JsonObject()));
            assertEquals("keep pending", response(waiting).payload().get("value").getAsString());
            // Exactly the framing limit is allowed. UUID lengths are stable at 36 characters.
            JsonObject payload = data("value", "");
            int overhead = new Gson().toJson(Packet.request("0".repeat(36), "ECHO", payload).toJsonObject()).length();
            String boundary = "x".repeat(JsonLineChannel.MAX_LINE_CHARS - overhead);
            assertEquals(boundary, response(a.request("ECHO", data("value", boundary))).payload().get("value").getAsString());
            assertEquals(0, a.pendingCount());
        }
    }

    @Test void twoAuthenticatedClientsRelayThroughSharedServerAndDispatcher() throws Exception {
        try (var shared = new SharedServer(); var a = shared.client(); var b = shared.client()) {
            assertEquals(ErrorCodes.UNAUTHENTICATED, response(a.request("TEST_RELAY", new JsonObject())).error().code());
            JsonObject credentials = data("username", "nguyenvana"); credentials.addProperty("password", "wrong");
            assertEquals(ErrorCodes.INVALID_CREDENTIALS, response(a.request(Commands.LOGIN, credentials)).error().code());
            credentials.addProperty("password", "Pass@123");
            assertTrue(response(a.request(Commands.LOGIN, credentials)).successful());
            credentials = data("username", "admin"); credentials.addProperty("password", "Admin@123");
            assertTrue(response(b.request(Commands.LOGIN, credentials)).successful());
            CompletableFuture<ServerConnection.Event> received = new CompletableFuture<>();
            CompletableFuture<Boolean> onEdt = new CompletableFuture<>();
            b.addEventListener(event -> { throw new IllegalStateException("Broken listener"); });
            b.addEventListener(event -> {
                onEdt.complete(SwingUtilities.isEventDispatchThread()); received.complete(event);
            });
            JsonObject message = data("text", "A gửi B qua dispatcher chuẩn");
            message.addProperty("toUserId", 1L);
            // A cannot choose the actor: the test handler derives it from the authenticated session.
            message.addProperty("fromUserId", 999L);
            var reply = response(a.request("TEST_RELAY", message));
            assertTrue(reply.successful());
            assertEquals(shared.relayId.get(5, TimeUnit.SECONDS), reply.id());
            assertEquals(1, reply.payload().get("delivered").getAsInt());
            var event = received.get(5, TimeUnit.SECONDS);
            assertTrue(onEdt.get(5, TimeUnit.SECONDS));
            assertEquals("TEST_RELAY_RECEIVED", event.name());
            assertEquals(2L, event.payload().get("fromUserId").getAsLong());
            assertEquals(message.get("text"), event.payload().get("text"));
            assertTrue(response(a.request(Commands.PING, new JsonObject())).payload().get("pong").getAsBoolean());
            assertTrue(response(b.request(Commands.WHOAMI, new JsonObject())).successful());
        }
    }

    @Test void sharedServerTimeoutHeartbeatAndShutdownReleasePending() throws Exception {
        try (var shared = new SharedServer(); var a = shared.client()) {
            shared.server.dispatcher().registerPublic("TEST_SLOW", (context, request) -> {
                Thread.sleep(300); return Packet.ok(request.id(), new JsonObject());
            });
            var slow = a.request("TEST_SLOW", new JsonObject(), Duration.ofMillis(80));
            assertInstanceOf(TimeoutException.class, failure(slow));
            // A late reply from the shared dispatcher cannot complete this later PING.
            assertTrue(response(a.request(Commands.PING, new JsonObject())).payload().get("pong").getAsBoolean());
            CompletableFuture<Void> heartbeatPing = new CompletableFuture<>();
            shared.server.dispatcher().registerPublic(Commands.PING, (context, request) -> {
                heartbeatPing.complete(null);
                JsonObject pong = new JsonObject(); pong.addProperty("pong", true);
                return Packet.ok(request.id(), pong);
            });
            CompletableFuture<Void> lost = new CompletableFuture<>();
            try (var heartbeat = new ClientHeartbeat(a, Duration.ofMillis(100), Duration.ofSeconds(2), () -> lost.complete(null))) {
                heartbeatPing.get(5, TimeUnit.SECONDS);
                assertFalse(lost.isDone());
                CountDownLatch started = new CountDownLatch(1);
                shared.server.dispatcher().registerPublic("TEST_WAIT", (context, request) -> {
                    started.countDown(); new CountDownLatch(1).await();
                    return Packet.ok(request.id(), new JsonObject());
                });
                var first = a.request("TEST_WAIT", new JsonObject());
                assertTrue(started.await(5, TimeUnit.SECONDS));
                var second = a.request(Commands.WHOAMI, new JsonObject());
                shared.server.close();
                assertInstanceOf(IOException.class, failure(first));
                assertInstanceOf(IOException.class, failure(second));
                assertEquals(0, a.pendingCount());
                await(a::resourcesStopped);
                lost.get(5, TimeUnit.SECONDS);
            }
        }
    }

    /** Uses production TLS/dispatcher/auth, with relay routes registered only by the test. No DB. */
    private static final class SharedServer implements AutoCloseable {
        final SessionManager sessions = new SessionManager();
        final TlsChatServer server;
        final ExecutorService acceptor = Executors.newSingleThreadExecutor();
        final Future<?> serving;
        final CompletableFuture<String> relayId = new CompletableFuture<>();

        SharedServer() throws IOException {
            MockDatabase.getInstance().clear(); MockDataSeeder.seedIfEmpty();
            AuthBUS auth = new AuthBUS(new AuthDAO(MockDatabase.getInstance()), sessions);
            Dispatcher dispatcher = Dispatcher.createDefault(auth, sessions);
            server = new TlsChatServer(serverContext, InetAddress.getByName("127.0.0.1"), 0, auth, sessions, dispatcher);
            dispatcher.registerAuthenticated("TEST_RELAY", (context, request) -> {
                JsonObject payload = request.payload();
                JsonObject event = data("text", payload.get("text").getAsString());
                event.addProperty("fromUserId", context.userId());
                int delivered = server.sendEventToUser(payload.get("toUserId").getAsLong(),
                        Packet.event("TEST_RELAY_RECEIVED", event));
                JsonObject result = new JsonObject(); result.addProperty("delivered", delivered);
                relayId.complete(request.id());
                return Packet.ok(request.id(), result);
            });
            serving = acceptor.submit(() -> { server.serve(); return null; });
        }

        ServerConnection client() throws Exception {
            return ServerConnection.connect(trustedContext, "localhost", server.port()).get(5, TimeUnit.SECONDS);
        }

        @Override public void close() throws Exception {
            try { server.close(); serving.get(5, TimeUnit.SECONDS); }
            finally { acceptor.shutdownNow(); }
            assertEquals(0, sessions.size());
        }
    }

    private static final class Relay implements AutoCloseable {
        final SSLServerSocket listener;
        final ExecutorService workers = Executors.newCachedThreadPool();
        final Map<String, JsonLineChannel> clients = new ConcurrentHashMap<>();
        final Set<SSLSocket> sockets = ConcurrentHashMap.newKeySet();
        final CompletableFuture<String> relayId = new CompletableFuture<>();
        final CompletableFuture<Void> held = new CompletableFuture<>();
        final List<String> replyOrder = new CopyOnWriteArrayList<>();
        final Queue<Throwable> errors = new ConcurrentLinkedQueue<>();
        Relay() throws IOException {
            listener = (SSLServerSocket) serverContext.getServerSocketFactory().createServerSocket(0, 10, InetAddress.getByName("127.0.0.1"));
            workers.submit(() -> {
                try {
                    while (!listener.isClosed()) {
                        SSLSocket socket = (SSLSocket) listener.accept();
                        sockets.add(socket); workers.submit(() -> handle(socket));
                    }
                } catch (SocketException expected) { }
                catch (IOException e) { errors.add(e); }
            });
        }
        int port() { return listener.getLocalPort(); }
        void handle(SSLSocket socket) {
            String name = null;
            try (socket) {
                socket.setSoTimeout(5_000); socket.startHandshake();
                JsonLineChannel channel = new JsonLineChannel(socket);
                JsonObject holding = null;
                for (String line; (line = channel.read()) != null;) {
                    JsonObject request = JsonParser.parseString(line).getAsJsonObject();
                    assertEquals("request", request.get("type").getAsString());
                    String id = request.get("id").getAsString();
                    UUID.fromString(id);
                    JsonObject payload = request.getAsJsonObject("payload");
                    switch (request.get("command").getAsString()) {
                        case "REGISTER" -> { name = payload.get("name").getAsString(); clients.put(name, channel); reply(channel, id, new JsonObject()); }
                        case "TEST_RELAY" -> {
                            JsonObject eventData = data("text", payload.get("text").getAsString());
                            eventData.addProperty("from", name);
                            event(clients.get(payload.get("to").getAsString()), eventData);
                            relayId.complete(id); reply(channel, id, new JsonObject());
                        }
                        case "HOLD" -> { holding = request; held.complete(null); }
                        case "RELEASE" -> {
                            event(channel, new JsonObject());
                            replyOrder.add(id); reply(channel, id, payload);
                            if (holding != null) {
                                String old = holding.get("id").getAsString(); replyOrder.add(old);
                                reply(channel, old, holding.getAsJsonObject("payload"));
                                reply(channel, old, holding.getAsJsonObject("payload")); // Duplicate/late.
                            }
                            reply(channel, UUID.randomUUID().toString(), new JsonObject()); // Unknown ID.
                        }
                        case "DISCONNECT" -> { return; }
                        case "BAD_ID" -> {
                            JsonObject bad = new JsonObject(); bad.addProperty("type", "response");
                            bad.add("payload", new JsonObject()); channel.write(bad);
                        }
                        case "MALFORMED", "OVERSIZED", "TRUNCATED" -> {
                            String command = request.get("command").getAsString();
                            String raw = command.equals("OVERSIZED") ? "x".repeat(JsonLineChannel.MAX_LINE_CHARS + 1) + "\n"
                                    : command.equals("TRUNCATED") ? "{\"type\":" : "{broken json}\n";
                            socket.getOutputStream().write(raw.getBytes(StandardCharsets.UTF_8)); socket.getOutputStream().flush();
                            return;
                        }
                        case "FAIL" -> {
                            JsonObject packet = new JsonObject(); packet.addProperty("type", "response"); packet.addProperty("id", id);
                            JsonObject error = data("code", "INVALID_REQUEST"); error.addProperty("message", "Test error");
                            packet.add("error", error); channel.write(packet);
                        }
                        default -> reply(channel, id, payload);
                    }
                }
            } catch (IOException expected) { /* Includes intentional TLS rejection and client close. */ }
            catch (Throwable e) { errors.add(e); }
            finally { if (name != null) clients.remove(name); sockets.remove(socket); }
        }
        static void reply(JsonLineChannel channel, String id, JsonObject payload) throws IOException {
            JsonObject packet = new JsonObject(); packet.addProperty("type", "response"); packet.addProperty("id", id);
            packet.add("payload", payload); packet.add("error", JsonNull.INSTANCE); channel.write(packet);
        }
        static void event(JsonLineChannel channel, JsonObject payload) throws IOException {
            JsonObject packet = new JsonObject(); packet.addProperty("type", "event"); packet.addProperty("event", "TEST_RELAY_RECEIVED");
            packet.add("payload", payload); channel.write(packet);
        }
        @Override public void close() throws Exception {
            listener.close();
            for (SSLSocket socket : sockets) socket.close();
            workers.shutdownNow(); assertTrue(workers.awaitTermination(5, TimeUnit.SECONDS));
            assertTrue(errors.isEmpty(), () -> "Relay fixture errors: " + errors);
        }
    }
}
