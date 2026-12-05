package vn.chat.server.phase2;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.server.phase1.PostgresServerSupport;
import vn.chat.common.net.ClientHeartbeat;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(20)
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class Phase2PresenceIdleTest extends PostgresServerSupport {
    @Override protected Duration idleTimeout(){return Duration.ofMillis(1800);}
    @Test void expiredHeartbeatPushesOfflineToLiveObserver()throws Exception{
        try(var observer=client();var hb=new ClientHeartbeat(observer,Duration.ofMillis(150),Duration.ofMillis(1200),()->{});var actor=client()){
            login(observer,"tranthib","Pass@123");var q=Phase2PresenceTest.watch(observer);
            login(actor,"nguyenvana","Pass@123");var online=q.poll(3,TimeUnit.SECONDS);assertNotNull(online);assertTrue(online.payload().get("online").getAsBoolean());
            var offline=q.poll(4,TimeUnit.SECONDS);assertNotNull(offline);assertEquals(2,offline.payload().get("userId").getAsLong());assertFalse(offline.payload().get("online").getAsBoolean());assertFalse(online(2));
            assertTrue(request(observer,"WHOAMI",data()).successful());
        }
    }
}
