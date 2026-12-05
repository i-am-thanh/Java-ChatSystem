package vn.chat.server.phase1;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.*;
import vn.chat.common.net.*;
import vn.chat.server.app.Phase1Application;
import vn.chat.server.net.TlsChatServer;
import javax.net.ssl.SSLContext;
import java.nio.file.*;
import java.security.KeyStore;
import java.net.InetAddress;
import java.util.UUID;
import java.util.concurrent.*;

public abstract class PostgresServerSupport extends PostgresTestSupport {
    protected static SSLContext serverContext, trustedContext;
    protected Phase1Application application;
    protected TlsChatServer server;
    private ExecutorService acceptor;
    private Future<?> serving;

    @BeforeAll static void tls() throws Exception {
        Path directory = Files.createTempDirectory("chatme-phase1-tls-");
        String password = UUID.randomUUID().toString();
        Path keysPath = directory.resolve("server.p12");
        String executable = System.getProperty("os.name").startsWith("Windows") ? "keytool.exe" : "keytool";
        ProcessBuilder process = new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin",executable).toString(),
                "-genkeypair","-alias","server","-keyalg","RSA","-keysize","2048","-storetype","PKCS12",
                "-keystore",keysPath.toString(),"-storepass:env","CHAT_TEST_TLS_PASSWORD","-dname","CN=localhost",
                "-ext","SAN=dns:localhost","-validity","2","-noprompt");
        process.environment().put("CHAT_TEST_TLS_PASSWORD",password);
        Process child = process.redirectErrorStream(true).redirectOutput(directory.resolve("keytool.txt").toFile()).start();
        if (!child.waitFor(30,TimeUnit.SECONDS)) { child.destroyForcibly(); throw new IllegalStateException("keytool timed out"); }
        Assertions.assertEquals(0,child.exitValue());
        serverContext = TlsContexts.server(keysPath,password.toCharArray());
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try(var in=Files.newInputStream(keysPath)){keys.load(in,password.toCharArray());}
        KeyStore trust=KeyStore.getInstance("PKCS12");trust.load(null,password.toCharArray());
        trust.setCertificateEntry("server",keys.getCertificate("server"));
        Path trustPath=directory.resolve("trust.p12");
        try(var out=Files.newOutputStream(trustPath)){trust.store(out,password.toCharArray());}
        trustedContext=TlsContexts.client(trustPath,password.toCharArray());
    }

    @BeforeEach void startServer() throws Exception {
        application = new Phase1Application();
        server = new TlsChatServer(serverContext,InetAddress.getByName("127.0.0.1"),0,
                null,application.sessions(),application.dispatcher(),idleTimeout());
        application.eventSink(server::sendEventToUser);
        application.chatEventSink(server::sendEventToUser);
        acceptor=Executors.newSingleThreadExecutor();
        serving=acceptor.submit(()->{server.serve();return null;});
    }
    @AfterEach void closeServer() throws Exception {
        if(server!=null)server.close();
        if(serving!=null)serving.get(5,TimeUnit.SECONDS);
        if(acceptor!=null)acceptor.shutdownNow();
        if(application!=null)Assertions.assertEquals(0,application.sessions().size());
    }
    protected ServerConnection client() throws Exception {
        return ServerConnection.connect(trustedContext,"localhost",server.port()).get(5,TimeUnit.SECONDS);
    }
    protected java.time.Duration idleTimeout(){return java.time.Duration.ofSeconds(30);}
    protected static JsonObject data(String... values) {
        JsonObject json=new JsonObject();
        for(int i=0;i<values.length;i+=2)json.addProperty(values[i],values[i+1]);
        return json;
    }
    protected static ServerConnection.Response request(ServerConnection client,String command,JsonObject payload) throws Exception {
        return client.request(command,payload).get(8,TimeUnit.SECONDS);
    }
    protected static ServerConnection.Response login(ServerConnection client,String username,String password) throws Exception {
        return request(client,"LOGIN",data("username",username,"password",password));
    }
    protected static boolean online(long userId) throws Exception {
        try(var connection=jdbc();var statement=connection.prepareStatement("SELECT is_online FROM users WHERE id=?")){
            statement.setLong(1,userId);try(var result=statement.executeQuery()){result.next();return result.getBoolean(1);}
        }
    }
    protected static void awaitOffline(long userId) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);
        while(online(userId)&&System.nanoTime()<deadline)Thread.sleep(20);
        Assertions.assertFalse(online(userId));
    }
}
