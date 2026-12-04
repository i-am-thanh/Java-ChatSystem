package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
@Timeout(30)
class PostgresMessageSendTest extends PostgresServerSupport {
    @BeforeEach void fixture() throws Exception {
        sql("DELETE FROM conversations");application.chatEventSink(server::sendEventToUser);
    }
    static void sql(String sql) throws Exception {try(var c=jdbc();var s=c.createStatement()){s.execute(sql);}}
    static long scalar(String sql) throws Exception {try(var c=jdbc();var s=c.createStatement();var r=s.executeQuery(sql)){r.next();return r.getLong(1);}}
    ServerConnection user(String name) throws Exception {var c=client();assertTrue(login(c,name,"Pass@123").successful());return c;}
    static JsonObject payload(long conversation,String content){var p=new JsonObject();p.addProperty("conversationId",conversation);p.addProperty("content",content);return p;}
    long open(ServerConnection a) throws Exception {
        var p=new JsonObject();p.addProperty("targetId",3);var r=request(a,"CONVERSATION_OPEN_DIRECT",p);assertTrue(r.successful());
        return r.payload().getAsJsonObject("conversation").get("id").getAsLong();
    }
    static BlockingQueue<ServerConnection.Event> events(ServerConnection c){var q=new LinkedBlockingQueue<ServerConnection.Event>();c.addEventListener(q::add);return q;}
    @Test void realtimeAllRecipientSessionsAndOtherSenderSessionOnly() throws Exception {
        try(var a=user("nguyenvana");var a2=user("nguyenvana");var b=user("tranthib");var b2=user("tranthib")){
            long id=open(a);var qa=events(a);var qa2=events(a2);var qb=events(b);var qb2=events(b2);
            String text="  Xin chào B <>& 😀\nNguyên nội dung  ";var p=payload(id,text);p.addProperty("senderId",4);
            var r=request(a,"MESSAGE_SEND",p);assertTrue(r.successful(),()->String.valueOf(r.error()));
            for(var queue:java.util.List.of(qa2,qb,qb2)){
                var e=queue.poll(5,TimeUnit.SECONDS);assertNotNull(e);assertEquals("NEW_MESSAGE",e.name());
                assertEquals(r.payload(),e.payload());assertEquals(text,e.payload().getAsJsonObject("message").get("content").getAsString());
                assertEquals(2,e.payload().getAsJsonObject("message").get("senderId").getAsLong());
            }
            assertNull(qa.poll(150,TimeUnit.MILLISECONDS));assertEquals(1,scalar("SELECT count(*) FROM messages"));
            assertEquals(1,scalar("SELECT count(*) FROM message_receipts WHERE recipient_id=3 AND delivered_at IS NULL AND read_at IS NULL"));
            assertEquals(1,scalar("SELECT count(*) FROM conversations c JOIN messages m ON m.conversation_id=c.id WHERE c.updated_at>=m.created_at"));
        }
    }
    @Test void offlineRecipientStillHasUndeliveredReceipt() throws Exception {
        try(var a=user("nguyenvana")){
            long id=open(a);assertTrue(request(a,"MESSAGE_SEND",payload(id,"offline")).successful());
            assertEquals(1,scalar("SELECT count(*) FROM message_receipts WHERE delivered_at IS NULL AND read_at IS NULL"));
        }
    }
    @Test void checksPermissionsOnEverySend() throws Exception {
        try(var a=user("nguyenvana");var outsider=user("lequangc")){
            long id=open(a);assertEquals("FORBIDDEN",request(outsider,"MESSAGE_SEND",payload(id,"spoof")).error().code());
            sql("INSERT INTO blocks(blocker_id,blocked_id) VALUES (3,2)");
            assertEquals("FORBIDDEN",request(a,"MESSAGE_SEND",payload(id,"blocked")).error().code());
            sql("DELETE FROM blocks WHERE blocker_id=3 AND blocked_id=2");sql("DELETE FROM friendships WHERE user1_id=2 AND user2_id=3");
            assertEquals("FORBIDDEN",request(a,"MESSAGE_SEND",payload(id,"not friends")).error().code());
            sql("UPDATE users SET status='LOCKED' WHERE id=2");
            assertEquals("LOCKED_ACCOUNT",request(a,"MESSAGE_SEND",payload(id,"locked")).error().code());
            assertEquals(0,scalar("SELECT count(*) FROM messages"));
        }
    }
    @Test void groupCurrentMembersGetReceiptsDespiteBlockAndFormerMemberIsRejected() throws Exception {
        sql("INSERT INTO conversations(id,type,name) VALUES (900,'GROUP','Fixture')");
        sql("INSERT INTO conversation_members(conversation_id,user_id,left_at) VALUES (900,2,NULL),(900,3,NULL),(900,4,now())");
        sql("INSERT INTO blocks(blocker_id,blocked_id) VALUES (3,2)");
        try(var a=user("nguyenvana");var former=user("lequangc")){
            assertTrue(request(a,"MESSAGE_SEND",payload(900,"group")).successful());
            assertEquals("FORBIDDEN",request(former,"MESSAGE_SEND",payload(900,"former")).error().code());
            assertEquals(1,scalar("SELECT count(*) FROM message_receipts WHERE recipient_id=3"));
            assertEquals(0,scalar("SELECT count(*) FROM message_receipts WHERE recipient_id IN (2,4)"));
        }
    }
    @Test void oversizedOutputRollsBackAndDoesNotPublish() throws Exception {
        sql("UPDATE users SET full_name=repeat('<',100) WHERE id=2");
        try(var a=user("nguyenvana");var b=user("tranthib")){
            long id=open(a);var queue=events(b);
            var r=request(a,"MESSAGE_SEND",payload(id,"<".repeat(1270)));assertFalse(r.successful());assertEquals("INVALID_REQUEST",r.error().code());
            assertEquals(0,scalar("SELECT count(*) FROM messages"));assertEquals(0,scalar("SELECT count(*) FROM message_receipts"));
            assertNull(queue.poll(150,TimeUnit.MILLISECONDS));
            assertEquals("INVALID_REQUEST",request(a,"MESSAGE_SEND",payload(id,"  \n ")).error().code());
        }
    }
    @Test void eventFailureHappensAfterCommitAndDoesNotChangeResponseOrReceipts() throws Exception {
        try(var a=user("nguyenvana")){
            long id=open(a);var committed=new java.util.concurrent.atomic.AtomicBoolean();
            application.chatEventSink((user,event,excluded)->{
                try{committed.set(scalar("SELECT count(*) FROM messages")==1);}catch(Exception e){throw new RuntimeException(e);}
                throw new IllegalStateException("simulated broken event sink");
            });
            assertTrue(request(a,"MESSAGE_SEND",payload(id,"persist despite sink failure")).successful());assertTrue(committed.get());
            assertEquals(1,scalar("SELECT count(*) FROM messages"));assertEquals(1,scalar("SELECT count(*) FROM message_receipts WHERE delivered_at IS NULL"));
        }
    }
    @Test void receiptFailureRollsBackMessageAndDoesNotPublish() throws Exception {
        sql("CREATE FUNCTION tv2_fail_receipt() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'test receipt failure'; END $$");
        sql("CREATE TRIGGER tv2_fail_receipt BEFORE INSERT ON message_receipts FOR EACH ROW EXECUTE FUNCTION tv2_fail_receipt()");
        try(var a=user("nguyenvana");var b=user("tranthib")){
            long id=open(a);var queue=events(b);var r=request(a,"MESSAGE_SEND",payload(id,"rollback"));
            assertFalse(r.successful());assertEquals("INTERNAL_ERROR",r.error().code());
            assertEquals(0,scalar("SELECT count(*) FROM messages"));assertEquals(0,scalar("SELECT count(*) FROM message_receipts"));assertNull(queue.poll(150,TimeUnit.MILLISECONDS));
        }finally{sql("DROP TRIGGER tv2_fail_receipt ON message_receipts");sql("DROP FUNCTION tv2_fail_receipt()");}
    }
}
