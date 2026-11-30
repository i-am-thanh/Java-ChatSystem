package vn.chat.server.phase1;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.*;
import java.time.Duration;
import java.util.concurrent.*;
import javax.net.ssl.SSLSocket;
import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresHeartbeatTest extends PostgresServerSupport {
    @Override protected Duration idleTimeout(){return Duration.ofMillis(1800);}
    @Test void heartbeatKeepsIdleSessionAliveAndStoppingItExpiresPresence()throws Exception{
        try(var c=client()){
            login(c,"nguyenvana","Pass@123");
            var lost=new java.util.concurrent.atomic.AtomicBoolean();
            var heartbeat=new ClientHeartbeat(c,Duration.ofMillis(150),Duration.ofMillis(1500),()->lost.set(true));
            try{Thread.sleep(2200);assertTrue(request(c,"WHOAMI",data()).successful());assertTrue(online(2));assertFalse(lost.get());}finally{heartbeat.close();}
            awaitOffline(2);assertFalse(c.isOpen());
        }
    }
    @Test void unresponsiveServerNotifiesOnceOnEdtAndClosesClient()throws Exception{
        application.dispatcher().registerPublic("PING",(ctx,req)->{Thread.sleep(2400);return vn.chat.common.protocol.Packet.ok(req.id(),data());});
        CountDownLatch lost=new CountDownLatch(1);java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        try(var c=client();var heartbeat=new ClientHeartbeat(c,Duration.ofMillis(50),Duration.ofMillis(500),()->{
            assertTrue(javax.swing.SwingUtilities.isEventDispatchThread());calls.incrementAndGet();lost.countDown();
        })){
            assertTrue(lost.await(3,TimeUnit.SECONDS));assertFalse(c.isOpen());Thread.sleep(100);assertEquals(1,calls.get());
        }
    }
    @Test void partialOversizedMalformedAndPlainClientsDoNotStopGoodClient()throws Exception{
        try(var c=client();var heartbeat=new ClientHeartbeat(c,Duration.ofMillis(150),Duration.ofMillis(1500),()->{})){
            login(c,"nguyenvana","Pass@123");
            try(var bad=(SSLSocket)trustedContext.getSocketFactory().createSocket("localhost",server.port())){
                bad.startHandshake();bad.setSoTimeout(4000);bad.getOutputStream().write("{\"type\":".getBytes(java.nio.charset.StandardCharsets.UTF_8));bad.getOutputStream().flush();
                assertEquals(-1,bad.getInputStream().read()); // Frame incomplet không gia hạn deadline.
            }
            try(var bad=(SSLSocket)trustedContext.getSocketFactory().createSocket("localhost",server.port())){
                bad.startHandshake();bad.setSoTimeout(4000);bad.getOutputStream().write(("x".repeat(9000)+"\n").getBytes());bad.getOutputStream().flush();assertEquals(-1,bad.getInputStream().read());
            }
            try(var bad=(SSLSocket)trustedContext.getSocketFactory().createSocket("localhost",server.port())){
                bad.startHandshake();var channel=new JsonLineChannel(bad);bad.getOutputStream().write("{bad}\n".getBytes());bad.getOutputStream().flush();assertTrue(channel.read().contains("INVALID_REQUEST"));
            }
            try(var plain=new java.net.Socket("127.0.0.1",server.port())){plain.getOutputStream().write("plaintext\n".getBytes());plain.getOutputStream().flush();}
            assertTrue(request(c,"WHOAMI",data()).successful());
        }
        awaitOffline(2);
    }
}
