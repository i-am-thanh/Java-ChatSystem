package vn.chat.server.phase1;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresFriendRequestTest extends PostgresServerSupport {
    private static long sentId(vn.chat.common.net.ServerConnection.Response r){return r.payload().getAsJsonArray("sent").get(0).getAsJsonObject().get("id").getAsLong();}
    @Test void inviteOwnershipAcceptRejectAndCancelPersist()throws Exception{
        try(var a=client();var b=client();var outsider=client()){
            login(a,"nguyenvana","Pass@123");login(b,"khac_demo","Pass@123");login(outsider,"tranthib","Pass@123");
            var sent=request(a,"FRIEND_REQUEST_SEND",data("targetId","18","senderId","3"));assertTrue(sent.successful());long id=sentId(sent);
            var accept=data("requestId",""+id);accept.addProperty("accept",true);
            assertEquals("FORBIDDEN",request(outsider,"FRIEND_REQUEST_RESPOND",accept).error().code());
            assertEquals("FORBIDDEN",request(a,"FRIEND_REQUEST_RESPOND",accept).error().code());
            assertEquals("FORBIDDEN",request(b,"FRIEND_REQUEST_CANCEL",data("requestId",""+id)).error().code());
            assertTrue(request(b,"FRIEND_REQUEST_RESPOND",accept).successful());
            assertEquals("CONFLICT",request(b,"FRIEND_REQUEST_RESPOND",accept).error().code());
            assertEquals(6,request(a,"FRIEND_LIST",data()).payload().getAsJsonArray("friends").size());
            long cancelled=sentId(request(a,"FRIEND_REQUEST_SEND",data("targetId","19")));
            assertTrue(request(a,"FRIEND_REQUEST_CANCEL",data("requestId",""+cancelled)).successful());
            assertEquals("CONFLICT",request(a,"FRIEND_REQUEST_CANCEL",data("requestId",""+cancelled)).error().code());
            var received=request(a,"FRIEND_REQUEST_LIST",data()).payload().getAsJsonArray("received");
            var reject=data("requestId",received.get(0).getAsJsonObject().get("id").getAsString());reject.addProperty("accept",false);
            assertTrue(request(a,"FRIEND_REQUEST_RESPOND",reject).successful());
            assertEquals(1,request(a,"FRIEND_REQUEST_LIST",data()).payload().getAsJsonArray("received").size());
        }
        try(var db=jdbc();var st=db.createStatement();var rs=st.executeQuery("SELECT count(*) FROM friend_requests WHERE sender_id=2 AND receiver_id=18 AND status='ACCEPTED'")){rs.next();assertEquals(1,rs.getInt(1));}
    }
    @Test void oppositeConcurrentInvitesCreateExactlyOnePendingPair()throws Exception{
        try(var a=client();var b=client()){
            login(a,"nguyenvana","Pass@123");login(b,"khac_demo","Pass@123");
            var first=a.request("FRIEND_REQUEST_SEND",data("targetId","18"));var second=b.request("FRIEND_REQUEST_SEND",data("targetId","2"));
            assertNotEquals(first.get(5,TimeUnit.SECONDS).successful(),second.get(5,TimeUnit.SECONDS).successful());
            for(String target:new String[]{"2","3","12","13","14","15","99999"})
                assertFalse(request(a,"FRIEND_REQUEST_SEND",data("targetId",target)).successful(),target);
            assertEquals("INVALID_REQUEST",request(a,"FRIEND_REQUEST_SEND",data("targetId","2.5")).error().code());
        }
        try(var db=jdbc();var st=db.createStatement();var rs=st.executeQuery("SELECT count(*) FROM friend_requests WHERE least(sender_id,receiver_id)=2 AND greatest(sender_id,receiver_id)=18 AND status='PENDING'")){rs.next();assertEquals(1,rs.getInt(1));}
    }
}
