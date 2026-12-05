package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import vn.chat.common.net.*;
import vn.chat.common.protocol.Packet;
import vn.chat.server.app.ServerApp;
import vn.chat.user.net.ClientRuntime;
import javax.net.ssl.*;
import java.net.*;
import java.nio.file.*;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

/** Launches the unmodified ServerApp main in a separate JVM; no test relay/dispatcher. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
@Timeout(45)
class ServerAppRealtimeTest extends PostgresTestSupport {
    @TempDir Path temporary;
    SSLContext trusted;
    int port;
    private Path certificates(String password) throws Exception {
        Path keys=temporary.resolve("server.p12");
        String exe=System.getProperty("os.name").startsWith("Windows")?"keytool.exe":"keytool";
        var builder=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin",exe).toString(),
                "-genkeypair","-alias","server","-keyalg","RSA","-keysize","2048","-storetype","PKCS12",
                "-keystore",keys.toString(),"-storepass:env","TV2_TEST_TLS_PASSWORD","-dname","CN=localhost",
                "-ext","SAN=dns:localhost","-validity","2","-noprompt");
        builder.environment().put("TV2_TEST_TLS_PASSWORD",password);
        var process=builder.redirectErrorStream(true).redirectOutput(temporary.resolve("keytool.log").toFile()).start();
        if(!process.waitFor(20,TimeUnit.SECONDS)){process.destroyForcibly();fail("keytool timeout");}assertEquals(0,process.exitValue());
        var source=KeyStore.getInstance("PKCS12");try(var in=Files.newInputStream(keys)){source.load(in,password.toCharArray());}
        var trust=KeyStore.getInstance("PKCS12");trust.load(null,password.toCharArray());trust.setCertificateEntry("server",source.getCertificate("server"));
        Path trustFile=temporary.resolve("trust.p12");try(var out=Files.newOutputStream(trustFile)){trust.store(out,password.toCharArray());}
        trusted=TlsContexts.client(trustFile,password.toCharArray());return keys;
    }
    private String classpath() throws Exception {
        Set<String> paths=new LinkedHashSet<>();
        for(ClassLoader loader=ServerApp.class.getClassLoader();loader!=null;loader=loader.getParent())
            if(loader instanceof URLClassLoader urls)for(URL url:urls.getURLs())
                if(url.getProtocol().equals("file"))paths.add(Path.of(url.toURI()).toString());
        if(paths.isEmpty()){
            String sys=System.getProperty("java.class.path","");
            if(!sys.isBlank())paths.addAll(Arrays.asList(sys.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))));
        }
        assertFalse(paths.isEmpty(),"Test launcher must expose runtime classpath");
        return String.join(java.io.File.pathSeparator,paths);
    }
    private final class Wire implements AutoCloseable {
        final SSLSocket socket;final JsonLineChannel channel;
        final List<JsonObject> pendingEvents=new ArrayList<>();
        Wire() throws Exception {
            socket=(SSLSocket)trusted.getSocketFactory().createSocket();
            try{
                var parameters=socket.getSSLParameters();parameters.setEndpointIdentificationAlgorithm("HTTPS");socket.setSSLParameters(parameters);
                socket.connect(new InetSocketAddress("localhost",port),1000);socket.setSoTimeout(5000);socket.startHandshake();channel=new JsonLineChannel(socket);
            }catch(Exception e){socket.close();throw e;}
        }
        JsonObject call(String id,String command,JsonObject payload) throws Exception {
            channel.write(Packet.request(id,command,payload).toJsonObject());
            JsonObject response;
            while(true){
                response=JsonParser.parseString(channel.read()).getAsJsonObject();
                if(!response.get("type").getAsString().equals("event"))break;
                pendingEvents.add(response); // Presence có thể xen giữa request/response và receipt.
            }
            assertEquals("response",response.get("type").getAsString());assertEquals(id,response.get("id").getAsString());
            assertFalse(response.has("error"),response.toString());return response.getAsJsonObject("payload");
        }
        void login(String username) throws Exception {var p=new JsonObject();p.addProperty("username",username);p.addProperty("password","Pass@123");call(UUID.randomUUID().toString(),"LOGIN",p);}
        JsonObject nextEvent(String name)throws Exception{
            for(var iterator=pendingEvents.iterator();iterator.hasNext();){var event=iterator.next();if(name.equals(event.get("event").getAsString())){iterator.remove();return event;}}
            while(true){var event=JsonParser.parseString(channel.read()).getAsJsonObject();assertEquals("event",event.get("type").getAsString());if(name.equals(event.get("event").getAsString()))return event;pendingEvents.add(event);}
        }
        JsonObject event() throws Exception {return nextEvent("NEW_MESSAGE").getAsJsonObject("payload");}
        JsonObject receipt() throws Exception {return nextEvent("RECEIPT_UPDATED").getAsJsonObject("payload").getAsJsonArray("receipts").get(0).getAsJsonObject();}
        public void close() throws Exception {socket.close();}
    }
    @Test void actualServerAppTwoTlsClientsMultipleSessionsAndOfflinePersistence() throws Exception {
        PostgresMessageSendTest.sql("DELETE FROM conversations");
        String secret=UUID.randomUUID().toString();Path keys=certificates(secret);
        try(var free=new java.net.ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){port=free.getLocalPort();}
        Properties config=new Properties();config.setProperty("server.host","127.0.0.1");config.setProperty("server.port",Integer.toString(port));
        config.setProperty("tls.keystore",keys.toString());config.setProperty("tls.storePassword",secret);config.setProperty("db.url",url);
        config.setProperty("db.username",System.getenv().getOrDefault("CHAT_TEST_DB_USER","postgres"));config.setProperty("db.password",System.getenv().getOrDefault("CHAT_TEST_DB_PASSWORD",""));
        Path file=temporary.resolve("server.properties");try(var out=Files.newBufferedWriter(file)){config.store(out,"Isolated ServerApp verification");}
        String exe=System.getProperty("os.name").startsWith("Windows")?"java.exe":"java";
        Process process=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin",exe).toString(),"-cp",classpath(),ServerApp.class.getName(),"--config="+file)
                .redirectErrorStream(true).start();
        // Drain the pipe without a redirected file handle that can outlive the child on Windows.
        var output=new java.io.ByteArrayOutputStream();
        Thread outputPump=new Thread(()->{try(var in=process.getInputStream()){in.transferTo(output);}catch(java.io.IOException ignored){}},"server-app-test-output");
        outputPump.setDaemon(true);outputPump.start();
        try{
            long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);Wire ready=null;
            while(ready==null&&System.nanoTime()<end&&process.isAlive())try{ready=new Wire();}catch(Exception e){Thread.sleep(100);}
            assertNotNull(ready,()->output.toString(java.nio.charset.StandardCharsets.UTF_8));
            try(Wire a=ready;Wire b=new Wire();Wire b2=new Wire()){
                a.login("nguyenvana");b.login("tranthib");b2.login("tranthib");
                var p=new JsonObject();p.addProperty("targetId",3);
                long conversation=a.call("open-direct","CONVERSATION_OPEN_DIRECT",p).getAsJsonObject("conversation").get("id").getAsLong();
                var sent=a.call("send-exact-id-001","MESSAGE_SEND",PostgresMessageSendTest.payload(conversation,"ServerApp thật: xin chào B 😀"));
                assertEquals(sent,b.event());assertEquals(sent,b2.event());
                assertEquals(1,PostgresMessageSendTest.scalar("SELECT count(*) FROM message_receipts WHERE delivered_at IS NULL AND read_at IS NULL"));
                b.call("logout-b1","LOGOUT",new JsonObject());b2.call("logout-b2","LOGOUT",new JsonObject());
                var offline=a.call("send-offline-002","MESSAGE_SEND",PostgresMessageSendTest.payload(conversation,"B offline vẫn lưu"));
                assertEquals(2,PostgresMessageSendTest.scalar("SELECT count(*) FROM messages"));
                assertEquals(2,PostgresMessageSendTest.scalar("SELECT count(*) FROM message_receipts WHERE recipient_id=3 AND delivered_at IS NULL AND read_at IS NULL"));
                assertEquals(0,PostgresMessageSendTest.scalar("SELECT count(*) FROM users WHERE id=3 AND is_online"));
                // Real runtime logs in without constructing a chat window, and starts its own background sync.
                ClientRuntime.enable(trusted,"localhost",port);
                ClientRuntime.call("LOGIN",ClientRuntime.data("username","tranthib","password","Pass@123"));
                PostgresDeliveryTest.await(()->ClientRuntime.chatMessages().size()==2);
                JsonObject delivered1=a.receipt(),delivered2=a.receipt();
                assertTrue(delivered1.get("readAt").isJsonNull());assertTrue(delivered2.get("readAt").isJsonNull());
                long first=sent.getAsJsonObject("message").get("id").getAsLong(),second=offline.getAsJsonObject("message").get("id").getAsLong();
                assertEquals(Set.of(first,second),Set.of(delivered1.get("messageId").getAsLong(),delivered2.get("messageId").getAsLong()));
                // Simulate the controller action after displaying the inbox; no GUI is implemented in this milestone.
                var future=new java.util.concurrent.atomic.AtomicReference<java.util.concurrent.CompletableFuture<JsonObject>>();
                javax.swing.SwingUtilities.invokeAndWait(()->future.set(ClientRuntime.markMessagesRead(conversation,List.of(first,second))));
                future.get().get(5,TimeUnit.SECONDS);
                assertFalse(a.receipt().get("readAt").isJsonNull());assertFalse(a.receipt().get("readAt").isJsonNull());
                ClientRuntime.call("MESSAGE_MARK_READ",PostgresDeliveryTest.ack(conversation,first,second));
                ClientRuntime.logout();ClientRuntime.call("LOGIN",ClientRuntime.data("username","tranthib","password","Pass@123"));
                assertEquals(0,ClientRuntime.call("MESSAGE_LIST",PostgresDeliveryTest.pending()).getAsJsonArray("messages").size());
                assertEquals(2,PostgresMessageSendTest.scalar("SELECT count(*) FROM messages"));
                assertEquals(2,PostgresMessageSendTest.scalar("SELECT count(*) FROM message_receipts WHERE delivered_at IS NOT NULL AND read_at IS NOT NULL"));
            }
            System.out.println("Verified separate ServerApp JVM: offline -> automatic LOGIN sync without chat UI -> delivered -> explicit read -> sender receipt events; relogin/repeated ACK do not duplicate rows.");
        }finally{ClientRuntime.disable();process.destroy();if(!process.waitFor(5,TimeUnit.SECONDS)){process.destroyForcibly();assertTrue(process.waitFor(5,TimeUnit.SECONDS));}outputPump.join(5000);assertFalse(outputPump.isAlive(),"Child output pump must stop before JUnit cleanup");}
    }
}
