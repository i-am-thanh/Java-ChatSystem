package vn.chat.server.phase1;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.user.net.ClientRuntime;
import vn.chat.user.bus.AccountBUS;
import vn.chat.admin.net.AdminRuntime;
import javax.swing.SwingUtilities;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresSessionIntegrationTest extends PostgresServerSupport {
    @BeforeEach void runtimes(){ClientRuntime.enable(trustedContext,"localhost",server.port());AdminRuntime.enable(trustedContext,"localhost",server.port());}
    @AfterEach void cleanup(){ClientRuntime.disable();AdminRuntime.disable();AdminRuntime.onConnectionLost(null);}
    @Test void adminLockStopsUserRuntimeAndChatExactlyOnce()throws Exception{
        AdminRuntime.login("admin","Admin@123");new AccountBUS().authenticate("nguyenvana","Pass@123");Object token=ClientRuntime.sessionToken();
        CountDownLatch ended=new CountDownLatch(1);AtomicInteger notices=new AtomicInteger();
        try(var listener=ClientRuntime.listen(name->{if(name.equals("ACCOUNT_LOCKED")){assertTrue(SwingUtilities.isEventDispatchThread());notices.incrementAndGet();ended.countDown();}})){
            AdminRuntime.call("ADMIN_USER_SET_STATUS",AdminRuntime.data("userId",2,"status","LOCKED"));
            assertTrue(ended.await(4,TimeUnit.SECONDS));assertNull(ClientRuntime.currentUser());assertFalse(ClientRuntime.isCurrentSession(token));
            assertEquals(0,application.sessions().countForUser(2));awaitOffline(2);SwingUtilities.invokeAndWait(()->{});assertEquals(1,notices.get());
            AdminRuntime.call("ADMIN_USER_SET_STATUS",AdminRuntime.data("userId",2,"status","ACTIVE"));
            ClientRuntime.logout();assertNotNull(new AccountBUS().authenticate("nguyenvana","Pass@123").user());
        }
    }
    @Test void queuedOldSessionFailureDoesNotEndNextLogin()throws Exception{
        AdminRuntime.login("admin","Admin@123");new AccountBUS().authenticate("nguyenvana","Pass@123");
        CountDownLatch blocked=new CountDownLatch(1),release=new CountDownLatch(1);AtomicInteger notices=new AtomicInteger();
        SwingUtilities.invokeLater(()->{blocked.countDown();try{release.await(7,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}});
        assertTrue(blocked.await(2,TimeUnit.SECONDS));
        try(var listener=ClientRuntime.listen(name->{if(name.equals("ACCOUNT_LOCKED"))notices.incrementAndGet();})){
            try{
                AdminRuntime.call("ADMIN_USER_SET_STATUS",AdminRuntime.data("userId",2,"status","LOCKED"));
                assertThrows(RuntimeException.class,()->ClientRuntime.call("WHOAMI",ClientRuntime.data()));
                ClientRuntime.logout();assertNotNull(new AccountBUS().authenticate("tranthib","Pass@123").user());
            }finally{release.countDown();}
            SwingUtilities.invokeAndWait(()->{});assertEquals(0,notices.get());assertEquals(3,ClientRuntime.currentUser().getId());
        }
    }
    @Test void revokedAdminSessionAlsoClosesAdminRuntime()throws Exception{
        try(var db=jdbc();var st=db.createStatement()){st.executeUpdate("INSERT INTO users(username,password_hash,full_name,email,role) SELECT 'operator',password_hash,'Operator','operator@example.com','ADMIN' FROM users WHERE id=1");}
        AdminRuntime.login("operator","Admin@123");long id=AdminRuntime.currentAdmin().getId();CountDownLatch ended=new CountDownLatch(1);
        AdminRuntime.onConnectionLost(ended::countDown);
        try(var admin=client()){
            login(admin,"admin","Admin@123");assertTrue(request(admin,"ADMIN_USER_SET_STATUS",AdminRuntime.data("userId",id,"status","LOCKED")).successful());
            assertTrue(ended.await(4,TimeUnit.SECONDS));assertNull(AdminRuntime.currentAdmin());assertEquals(0,application.sessions().countForUser(id));
            assertThrows(AdminRuntime.RemoteFailure.class,()->AdminRuntime.call("ADMIN_USER_LIST",AdminRuntime.data()));
        }
    }
    @Test void serverShutdownCompletesPresenceCleanupBeforeHibernateStops()throws Exception{
        try(var c=client()){
            login(c,"nguyenvana","Pass@123");assertTrue(online(2));server.close();awaitOffline(2);assertEquals(0,application.sessions().size());
        }
    }
}
