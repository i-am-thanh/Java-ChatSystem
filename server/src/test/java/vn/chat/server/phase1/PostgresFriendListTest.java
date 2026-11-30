package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresFriendListTest extends PostgresServerSupport {
    @Test void friendsBlocksAndIncomingComeFromOwnDatabaseRows()throws Exception{
        try(var c=client()){
            assertEquals("UNAUTHENTICATED",request(c,"FRIEND_LIST",data()).error().code());
            login(c,"nguyenvana","Pass@123");
            var snapshot=request(c,"FRIEND_LIST",data("userId","3")).payload();
            assertEquals(5,snapshot.get("totalFriends").getAsInt());assertEquals(3,snapshot.getAsJsonArray("friends").size());assertEquals(3,snapshot.get("nextOffset").getAsInt());
            assertEquals(14,snapshot.getAsJsonArray("blocked").get(0).getAsJsonObject().get("id").getAsLong());
            assertEquals(2,snapshot.get("incoming").getAsInt());
            try(var db=jdbc();var st=db.createStatement()){st.executeUpdate("DELETE FROM friendships WHERE user1_id=2 AND user2_id=3");}
            assertEquals(4,request(c,"FRIEND_LIST",data()).payload().get("totalFriends").getAsInt());
        }
    }
    @Test void searchHidesSelfLockedBothBlockDirectionsAndEscapesWildcards()throws Exception{
        try(var c=client()){
            login(c,"nguyenvana","Pass@123");
            for(String term:new String[]{"spammer01","chanan_demo","nguyenlocked","nguyenvana@gmail.com","%","' OR 1=1 --"})
                assertEquals(0,request(c,"USER_SEARCH",data("keyword",term)).payload().getAsJsonArray("results").size(),term);
            var underscores=request(c,"USER_SEARCH",data("keyword","_")).payload().getAsJsonArray("results");
            assertEquals(3,underscores.size());
            underscores.forEach(e->assertTrue(e.getAsJsonObject().getAsJsonObject("person").get("username").getAsString().contains("_")));
            assertEquals(1,request(c,"USER_SEARCH",data("keyword","_","offset","3")).payload().getAsJsonArray("results").size());
            var results=request(c,"USER_SEARCH",data("keyword","TRANTHIB@GMAIL.COM")).payload().getAsJsonArray("results");
            assertEquals(1,results.size());assertEquals("FRIEND",results.get(0).getAsJsonObject().get("relation").getAsString());
            assertFalse(results.toString().contains("password"));assertFalse(results.toString().contains("email"));
            assertEquals("INVALID_REQUEST",request(c,"USER_SEARCH",data("keyword","wrong@")).error().code());
            assertEquals("INVALID_REQUEST",request(c,"USER_SEARCH",data()).error().code());
            assertEquals("RECEIVED",request(c,"USER_SEARCH",data("keyword","donamk")).payload().getAsJsonArray("results").get(0).getAsJsonObject().get("relation").getAsString());
        }
    }
}
