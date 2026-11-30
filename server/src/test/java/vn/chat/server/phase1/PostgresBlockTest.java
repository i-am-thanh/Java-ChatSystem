package vn.chat.server.phase1;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresBlockTest extends PostgresServerSupport {
    @Test void blockDeletesFriendshipAndPendingButUnblockDoesNotRestore()throws Exception{
        try(var a=client();var b=client()){
            login(a,"nguyenvana","Pass@123");login(b,"tranthib","Pass@123");
            assertTrue(request(a,"USER_BLOCK",data("targetId","3","actorId","1")).successful());
            assertTrue(request(a,"USER_BLOCK",data("targetId","3")).successful());
            assertEquals(0,request(b,"USER_SEARCH",data("keyword","nguyenvana@gmail.com")).payload().getAsJsonArray("results").size());
            assertEquals("CONFLICT",request(b,"FRIEND_REQUEST_SEND",data("targetId","2")).error().code());
            request(b,"USER_UNBLOCK",data("targetId","2")); // Cannot remove somebody else's block.
            assertEquals("CONFLICT",request(b,"FRIEND_REQUEST_SEND",data("targetId","2")).error().code());
            var snapshot=request(a,"USER_UNBLOCK",data("targetId","3")).payload();assertEquals(4,snapshot.getAsJsonArray("friends").size());
            assertTrue(request(b,"FRIEND_REQUEST_SEND",data("targetId","2")).successful());
            request(a,"USER_BLOCK",data("targetId","3"));
            assertEquals(0,request(b,"FRIEND_REQUEST_LIST",data()).payload().getAsJsonArray("sent").size());
            assertTrue(request(a,"FRIEND_REMOVE",data("targetId","4")).successful());
            assertEquals("CONFLICT",request(a,"FRIEND_REMOVE",data("targetId","4")).error().code());
            assertEquals("INVALID_REQUEST",request(a,"USER_BLOCK",data("targetId","2")).error().code());
        }
    }
    @Test void blockFailureRollsBackFriendshipDeletion()throws Exception{
        try(var db=jdbc();var st=db.createStatement()){
            st.execute("CREATE FUNCTION phase1_fail_block() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'test failure'; END $$");
            st.execute("CREATE TRIGGER phase1_fail_block BEFORE INSERT ON blocks FOR EACH ROW EXECUTE FUNCTION phase1_fail_block()");
        }
        try(var a=client()){
            login(a,"nguyenvana","Pass@123");
            var result=request(a,"USER_BLOCK",data("targetId","3"));assertEquals("INTERNAL_ERROR",result.error().code());
            assertFalse(result.error().message().contains("test failure"));
            assertEquals(5,request(a,"FRIEND_LIST",data()).payload().getAsJsonArray("friends").size());
        }finally{try(var db=jdbc();var st=db.createStatement()){st.execute("DROP TRIGGER phase1_fail_block ON blocks");st.execute("DROP FUNCTION phase1_fail_block()");}}
    }
    @Test void concurrentBlockAndAcceptNeverLeaveFriendshipBehind()throws Exception{
        try(var a=client();var b=client()){
            login(a,"nguyenvana","Pass@123");login(b,"donamk","Pass@123");
            long id=request(a,"FRIEND_REQUEST_LIST",data()).payload().getAsJsonArray("received").asList().stream()
                    .filter(e->e.getAsJsonObject().getAsJsonObject("person").get("id").getAsLong()==10).findFirst().orElseThrow().getAsJsonObject().get("id").getAsLong();
            var accept=data("requestId",""+id);accept.addProperty("accept",true);
            var first=a.request("FRIEND_REQUEST_RESPOND",accept);var second=b.request("USER_BLOCK",data("targetId","2"));
            first.get(5,TimeUnit.SECONDS);assertTrue(second.get(5,TimeUnit.SECONDS).successful());
        }
        try(var db=jdbc();var st=db.createStatement();var rs=st.executeQuery("SELECT count(*) FROM friendships WHERE user1_id=2 AND user2_id=10")){rs.next();assertEquals(0,rs.getInt(1));}
        try(var db=jdbc();var st=db.createStatement();var rs=st.executeQuery("SELECT count(*) FROM friend_requests WHERE sender_id=10 AND receiver_id=2 AND status='PENDING'")){rs.next();assertEquals(0,rs.getInt(1));}
    }
}
