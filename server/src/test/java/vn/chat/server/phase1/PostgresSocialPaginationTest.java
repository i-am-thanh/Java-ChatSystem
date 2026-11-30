package vn.chat.server.phase1;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.user.bus.*;
import vn.chat.user.net.ClientRuntime;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.common.protocol.Packet;
import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresSocialPaginationTest extends PostgresServerSupport {
    @AfterEach void clientCleanup(){ClientRuntime.disable();}
    @Test void longEscapedNamesAndLargeSocialListsStayWithinFramesAndLoadCompletely()throws Exception{
        try(var db=jdbc();var st=db.createStatement()){
            st.executeUpdate("INSERT INTO users(id,username,password_hash,full_name,email) SELECT i,'long_'||repeat('<',40)||i,(SELECT password_hash FROM users WHERE id=2),repeat('<',100),'page'||i||'@example.com' FROM generate_series(100,199) i");
            st.executeUpdate("INSERT INTO friendships(user1_id,user2_id) SELECT 2,i FROM generate_series(100,139) i");
            st.executeUpdate("INSERT INTO blocks(blocker_id,blocked_id) SELECT 2,i FROM generate_series(140,159) i");
            st.executeUpdate("INSERT INTO friend_requests(sender_id,receiver_id) SELECT i,2 FROM generate_series(160,179) i");
            st.executeUpdate("INSERT INTO friend_requests(sender_id,receiver_id) SELECT 2,i FROM generate_series(180,199) i");
        }
        ClientRuntime.enable(trustedContext,"localhost",server.port());assertNotNull(new AccountBUS().authenticate("nguyenvana","Pass@123").user());
        var bus=new FriendBUS();var snapshot=bus.load(2);assertEquals(45,snapshot.friends().size());assertEquals(21,snapshot.blocked().size());assertEquals(22,snapshot.incoming());
        assertEquals(22,bus.loadRequests(2).received().size());assertEquals(21,bus.loadRequests(2).sent().size());
        assertEquals(50,bus.searchUsers(2,"long_").size()); // Cap toàn bộ tìm kiếm, không phải cap mỗi trang.
        for(String command:new String[]{"FRIEND_LIST","FRIEND_REQUEST_LIST","USER_SEARCH"}){
            var payload=ClientRuntime.call(command,ClientRuntime.data("keyword","long_"));
            assertEquals(3,payload.get("nextOffset").getAsInt());
            assertTrue(new com.google.gson.Gson().toJson(Packet.ok("frame-test",payload).toJsonObject()).length()<JsonLineChannel.MAX_LINE_CHARS);
        }
        assertEquals(44,bus.changeRelationship(2,100,true).friends().size());
        assertTrue(ClientRuntime.call("PING",ClientRuntime.data()).get("pong").getAsBoolean());
    }
    @Test void invalidCursorIsRejectedWithoutClosingSession()throws Exception{
        try(var c=client()){
            login(c,"nguyenvana","Pass@123");
            for(String offset:new String[]{"-1","1.5","99999999","0 OR 1=1"})assertEquals("INVALID_REQUEST",request(c,"FRIEND_LIST",data("offset",offset)).error().code());
            assertEquals(0,request(c,"USER_SEARCH",data("keyword","nguyen","offset","50")).payload().getAsJsonArray("results").size());
            assertTrue(request(c,"WHOAMI",data()).successful());
        }
    }
}
