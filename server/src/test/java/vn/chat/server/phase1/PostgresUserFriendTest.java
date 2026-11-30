package vn.chat.server.phase1;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.mock.MockDatabase;
import vn.chat.user.bus.*;
import vn.chat.user.net.ClientRuntime;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresUserFriendTest extends PostgresServerSupport {
    @BeforeEach void realClient(){MockDatabase.getInstance().clear();ClientRuntime.enable(trustedContext,"localhost",server.port());new AccountBUS().authenticate("nguyenvana","Pass@123");}
    @AfterEach void closeClient(){ClientRuntime.disable();}
    @Test void socialBusUsesOwnSessionAndDeserializesRealResponses(){
        var bus=new FriendBUS();assertEquals(5,bus.load(1).friends().size());assertEquals(2,bus.load(1).incoming());
        assertEquals(FriendBUS.Relation.FRIEND,bus.searchUsers(1,"tranthib").get(0).relation());
        var requests=bus.loadRequests(1);assertEquals(2,requests.received().size());assertEquals(1,requests.sent().size());
        assertNotNull(requests.received().get(0).createdAt());assertEquals(2026,requests.received().get(0).createdAt().getYear());
        assertEquals(1,bus.respond(1,requests.received().get(0).id(),false).received().size());
        assertEquals(0,bus.cancelRequest(1,requests.sent().get(0).id()).sent().size());
        assertTrue(bus.sendFriendRequest(999,18));assertFalse(bus.sendFriendRequest(999,18));
        assertEquals(FriendBUS.Relation.SENT,bus.searchUsers(1,"khac_demo").get(0).relation());
        assertEquals(4,bus.changeRelationship(1,3,true).friends().size());
        assertThrows(FriendBUS.AlreadyBlockedException.class,()->bus.changeRelationship(1,3,true));
        assertEquals(4,bus.unblock(1,3).friends().size());
        assertEquals(FriendBUS.Relation.NONE,bus.searchUsers(1,"tranthib").get(0).relation());
        assertEquals(4,bus.getFriends(1).size());
    }
    @Test void invitationEventArrivesOnEdtAndSecondClientCanAccept()throws Exception{
        var bus=new FriendBUS();CountDownLatch event=new CountDownLatch(1);
        try(var b=client()){
            login(b,"khac_demo","Pass@123");
            try(var subscription=b.addEventListener(e->{if(e.name().equals("FRIEND_REQUEST_RECEIVED")){assertTrue(javax.swing.SwingUtilities.isEventDispatchThread());event.countDown();}})){
                assertTrue(bus.sendFriendRequest(2,18));assertTrue(event.await(3,TimeUnit.SECONDS));
                long id=request(b,"FRIEND_REQUEST_LIST",data()).payload().getAsJsonArray("received").get(0).getAsJsonObject().get("id").getAsLong();
                var payload=data("requestId",""+id);payload.addProperty("accept",true);
                assertTrue(request(b,"FRIEND_REQUEST_RESPOND",payload).successful());
                assertEquals(6,bus.load(2).friends().size());
                assertTrue(bus.searchUsers(2,"khac_demo").get(0).person().online());
            }
        }
        awaitOffline(18);assertFalse(bus.searchUsers(2,"khac_demo").get(0).person().online());
    }
}
