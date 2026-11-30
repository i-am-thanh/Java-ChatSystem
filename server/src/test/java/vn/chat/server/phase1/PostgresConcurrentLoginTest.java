package vn.chat.server.phase1;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresConcurrentLoginTest extends PostgresServerSupport {
    @Test void twentySimultaneousLoginsPersistTwentyAuditPairsAndCleanAllSessions()throws Exception{
        List<ServerConnection> clients=new ArrayList<>();
        long history=count("login_history"),opens=count("app_open_events");
        try{
            List<CompletableFuture<ServerConnection>> connecting=new ArrayList<>();
            for(int i=0;i<20;i++)connecting.add(ServerConnection.connect(trustedContext,"localhost",server.port()));
            for(var future:connecting)clients.add(future.get(15,TimeUnit.SECONDS));
            List<CompletableFuture<ServerConnection.Response>> logins=new ArrayList<>();
            for(var client:clients)logins.add(client.request("LOGIN",data("username","nguyenvana","password","Pass@123")));
            for(var future:logins){var response=future.get(15,TimeUnit.SECONDS);assertTrue(response.successful(),()->String.valueOf(response.error()));}
            assertEquals(20,application.sessions().countForUser(2));assertEquals(history+20,count("login_history"));assertEquals(opens+20,count("app_open_events"));
            for(var client:clients)assertTrue(request(client,"WHOAMI",data()).successful());
        }finally{clients.forEach(ServerConnection::close);}
        awaitOffline(2);assertEquals(0,application.sessions().size());
    }
}
