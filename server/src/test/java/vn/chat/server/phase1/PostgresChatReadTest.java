package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** PostgreSQL + actual TLS + production dispatcher. Only the dedicated test DB is reset. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
@Timeout(30)
class PostgresChatReadTest extends PostgresServerSupport {
    @Test void emptyDirectIsTemporaryUntilFirstMessageButGroupsAndClearedChatsRemain()throws Exception{
        long group=conversation("GROUP",2,3);
        try(var a=signedIn("nguyenvana");var b=signedIn("tranthib")){
            var first=request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",3)).payload();
            assertTrue(first.get("temporary").getAsBoolean());
            long id=first.getAsJsonObject("conversation").get("id").getAsLong();
            assertEquals(id,open(b,2));
            for(var client:List.of(a,b)){
                var items=request(client,"CONVERSATION_LIST",new JsonObject()).payload().getAsJsonArray("items");
                assertEquals(1,items.size());assertEquals(group,items.get(0).getAsJsonObject().get("id").getAsLong());
            }
            JsonObject send=numbers("conversationId",id);send.addProperty("content","first real message");
            assertTrue(request(a,"MESSAGE_SEND",send).successful());
            assertFalse(request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",3)).payload().get("temporary").getAsBoolean());
            for(var client:List.of(a,b))assertEquals(2,request(client,"CONVERSATION_LIST",new JsonObject()).payload().getAsJsonArray("items").size());
            sql("UPDATE messages SET recalled_at=now() WHERE conversation_id="+id);
            sql("INSERT INTO message_deletions(message_id,user_id) SELECT id,2 FROM messages WHERE conversation_id="+id);
            sql("UPDATE conversation_members SET cleared_before=now() WHERE conversation_id="+id+" AND user_id=2");
            assertEquals(2,request(a,"CONVERSATION_LIST",new JsonObject()).payload().getAsJsonArray("items").size());
        }
    }
    @Test void batchedListProjectionMatchesExistingVisibilityPreviewUnreadAndPermissions()throws Exception{
        long direct=conversation("DIRECT",2,3),group=conversation("GROUP",2,3),hidden=conversation("GROUP",3);
        long old=message(direct,"deleted preview","2026-01-01T00:00:00Z",false);
        sql("INSERT INTO message_deletions(message_id,user_id) VALUES ("+old+",2)");
        message(direct,"original recalled secret","2026-01-02T00:00:00Z",true);
        message(group,"before cutoff","2026-01-01T00:00:00Z",false);
        sql("UPDATE conversation_members SET cleared_before='2026-01-02T00:00:00Z' WHERE conversation_id="+group+" AND user_id=2");
        long latest=message(group,"visible group","2026-01-03T00:00:00Z",false);
        sql("INSERT INTO message_receipts(message_id,recipient_id) VALUES ("+latest+",2)");
        sql("UPDATE users SET status='LOCKED' WHERE id=3");
        var service=new vn.chat.server.handler.chat.ChatReadService();var summary=service.getClass().getDeclaredMethod("summary",Connection.class,long.class,long.class);summary.setAccessible(true);
        try(var c=jdbc()){
            var statements=new java.util.concurrent.atomic.AtomicInteger();
            Connection measured=(Connection)java.lang.reflect.Proxy.newProxyInstance(Connection.class.getClassLoader(),new Class[]{Connection.class},(proxy,method,args)->{
                if(method.getName().equals("prepareStatement")||method.getName().equals("createStatement"))statements.incrementAndGet();
                try{return method.invoke(c,args);}catch(java.lang.reflect.InvocationTargetException e){throw e.getCause();}
            });
            var rows=new vn.chat.server.dao.chat.ChatReadRepository().conversationSummaries(measured,2);assertEquals(2,rows.size());
            assertEquals(2,statements.get(),"One capability check and one batched projection, independent of conversation count");
            for(var row:rows){long id=row.get("id").getAsLong();assertNotEquals(hidden,id);assertEquals(summary.invoke(service,c,id,2L),row);}
        }
    }
    @BeforeEach void clearChatFixture() throws Exception { sql("DELETE FROM conversations"); }
    private static JsonObject numbers(String key,long value){JsonObject p=new JsonObject();p.addProperty(key,value);return p;}
    private ServerConnection signedIn(String name) throws Exception {
        var client=client();
        try { assertTrue(login(client,name,"Pass@123").successful()); return client; }
        catch(Throwable e){client.close();throw e;}
    }
    private static void sql(String statement) throws Exception {
        try(var connection=jdbc();var s=connection.createStatement()){s.execute(statement);}
    }
    private static long scalar(String statement) throws Exception {
        try(var connection=jdbc();var s=connection.createStatement();var r=s.executeQuery(statement)){r.next();return r.getLong(1);}
    }
    private static long conversation(String type,long... users) throws Exception {
        long id;
        try(var connection=jdbc();var s=connection.createStatement();var rows=s.executeQuery(
                "INSERT INTO conversations(type,name) VALUES ('"+type+"','Fixture') RETURNING id")){rows.next();id=rows.getLong(1);}
        for(long user:users)sql("INSERT INTO conversation_members(conversation_id,user_id) VALUES ("+id+","+user+")");
        return id;
    }
    private static long message(long conversation,String text,String time,boolean recalled) throws Exception {
        try(var connection=jdbc();var s=connection.prepareStatement(
                "INSERT INTO messages(conversation_id,sender_id,content,created_at,recalled_at) VALUES (?,3,?,?::timestamptz,CASE WHEN ? THEN now() ELSE NULL END) RETURNING id")){
            s.setLong(1,conversation);s.setString(2,text);s.setString(3,time);s.setBoolean(4,recalled);
            try(var r=s.executeQuery()){r.next();return r.getLong(1);}
        }
    }
    private long open(ServerConnection client,long peer) throws Exception {
        var reply=request(client,"CONVERSATION_OPEN_DIRECT",numbers("targetId",peer));
        assertTrue(reply.successful(),()->String.valueOf(reply.error()));
        return reply.payload().getAsJsonObject("conversation").get("id").getAsLong();
    }
    private static JsonObject history(long id,int limit,String cursor){
        JsonObject payload=numbers("conversationId",id);payload.addProperty("limit",limit);
        if(cursor!=null)payload.addProperty("beforeCursor",cursor);return payload;
    }
    private static String next(JsonObject page){return page.get("nextCursor").isJsonNull()?null:page.get("nextCursor").getAsString();}

    @Test void createReuseAndReopenAfterRelationshipOrPeerStatusChanges() throws Exception {
        try(var a=signedIn("nguyenvana")){
            var first=request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",3));
            assertTrue(first.successful());assertTrue(first.payload().get("created").getAsBoolean());
            long id=first.payload().getAsJsonObject("conversation").get("id").getAsLong();
            assertEquals(id,open(a,3));
            sql("DELETE FROM friendships WHERE user1_id=2 AND user2_id=3");
            sql("INSERT INTO blocks(blocker_id,blocked_id) VALUES (3,2)");
            sql("UPDATE users SET status='LOCKED' WHERE id=3");
            var reopened=request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",3));
            assertTrue(reopened.successful());assertFalse(reopened.payload().get("created").getAsBoolean());
            assertFalse(reopened.payload().getAsJsonObject("conversation").getAsJsonObject("sendPermission").get("allowed").getAsBoolean());
            assertEquals(1,scalar("SELECT count(*) FROM conversations"));
            assertEquals("FORBIDDEN",request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",7)).error().code());
            assertEquals("INVALID_REQUEST",request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",2)).error().code());
        }
    }
    @Test void simultaneousOppositeRequestsCreateExactlyOneDirectInPostgres() throws Exception {
        ExecutorService executor=Executors.newFixedThreadPool(8);CountDownLatch start=new CountDownLatch(1);
        List<ServerConnection> clients=new ArrayList<>();
        try {
            for(int i=0;i<8;i++)clients.add(signedIn(i%2==0?"nguyenvana":"tranthib"));
            List<Future<Long>> results=new ArrayList<>();
            for(int i=0;i<clients.size();i++){
                var client=clients.get(i);long peer=i%2==0?3:2;
                results.add(executor.submit(()->{assertTrue(start.await(5,TimeUnit.SECONDS));return open(client,peer);}));
            }
            start.countDown();Set<Long> ids=new HashSet<>();for(var result:results)ids.add(result.get(15,TimeUnit.SECONDS));
            assertEquals(1,ids.size());assertEquals(1,scalar("SELECT count(*) FROM conversations WHERE type='DIRECT'"));
            assertEquals(2,scalar("SELECT count(*) FROM conversation_members"));
        }finally{start.countDown();clients.forEach(ServerConnection::close);executor.shutdownNow();}
    }
    @Test void historyKeysetFiltersClearDeletionAndRecallWithoutUpdatingReceipts() throws Exception {
        long id=conversation("DIRECT",2,3);
        message(id,"before","2026-01-01T00:00:00Z",false);
        message(id,"at cutoff","2026-01-02T00:00:00Z",false);
        long deleted=message(id,"deleted","2026-01-03T00:00:00Z",false);
        long recalled=message(id,"SECRET ORIGINAL","2026-01-04T00:00:00Z",true);
        long fifth=message(id,"five","2026-01-04T00:00:00Z",false);
        long sixth=message(id,"six","2026-01-04T00:00:00Z",false);
        sql("UPDATE conversation_members SET cleared_before='2026-01-02T00:00:00Z' WHERE user_id=2 AND conversation_id="+id);
        sql("INSERT INTO message_deletions(message_id,user_id) VALUES ("+deleted+",2)");
        sql("INSERT INTO message_receipts(message_id,recipient_id) SELECT id,2 FROM messages WHERE conversation_id="+id);
        try(var a=signedIn("nguyenvana")){
            var first=request(a,"MESSAGE_LIST",history(id,2,null));assertTrue(first.successful());
            var messages=first.payload().getAsJsonArray("messages");
            assertEquals(List.of(sixth,fifth),messages.asList().stream().map(v->v.getAsJsonObject().get("id").getAsLong()).toList());
            assertNotNull(next(first.payload()));
            message(id,"arrived during paging","2026-02-01T00:00:00Z",false);
            var second=request(a,"MESSAGE_LIST",history(id,2,next(first.payload())));assertTrue(second.successful());
            assertNull(next(second.payload()));assertEquals(1,second.payload().getAsJsonArray("messages").size());
            var old=second.payload().getAsJsonArray("messages").get(0).getAsJsonObject();
            assertEquals(recalled,old.get("id").getAsLong());assertTrue(old.get("recalled").getAsBoolean());
            assertFalse(second.payload().toString().contains("SECRET ORIGINAL"));
            assertEquals(0,scalar("SELECT count(*) FROM message_receipts WHERE delivered_at IS NOT NULL OR read_at IS NOT NULL"));
        }
    }
    @Test void sessionPermissionsRejectSpoofingRevokedMembersAndForeignCursors() throws Exception {
        long id=conversation("DIRECT",2,3);message(id,"one","2026-01-01T00:00:00Z",false);message(id,"two","2026-01-02T00:00:00Z",false);
        try(var a=signedIn("nguyenvana");var b=signedIn("tranthib");var outsider=signedIn("lequangc");var guest=client()){
            JsonObject spoof=history(id,1,null);spoof.addProperty("userId",2);
            assertEquals("FORBIDDEN",request(outsider,"MESSAGE_LIST",spoof).error().code());
            assertEquals("UNAUTHENTICATED",request(guest,"MESSAGE_LIST",spoof).error().code());
            String cursor=next(request(a,"MESSAGE_LIST",history(id,1,null)).payload());assertNotNull(cursor);
            assertEquals("INVALID_REQUEST",request(b,"MESSAGE_LIST",history(id,1,cursor)).error().code());
            sql("UPDATE conversation_members SET left_at=now() WHERE user_id=2 AND conversation_id="+id);
            assertEquals("FORBIDDEN",request(a,"MESSAGE_LIST",history(id,1,cursor)).error().code());
            sql("UPDATE users SET status='LOCKED' WHERE id=3");
            assertEquals("LOCKED_ACCOUNT",request(b,"CONVERSATION_LIST",new JsonObject()).error().code());
        }
    }
    @Test void conversationSnapshotStaysOrderedAndRechecksCurrentMembership() throws Exception {
        List<Long> expected=new ArrayList<>();
        for(int i=1;i<=3;i++){long id=conversation("GROUP",2,3);message(id,"old","2026-01-0"+i+"T00:00:00Z",false);expected.add(id);}
        Collections.reverse(expected);conversation("GROUP",3,4);
        try(var a=signedIn("nguyenvana")){
            JsonObject payload=numbers("limit",1);var first=request(a,"CONVERSATION_LIST",payload);assertTrue(first.successful());
            List<Long> seen=new ArrayList<>();seen.add(first.payload().getAsJsonArray("items").get(0).getAsJsonObject().get("id").getAsLong());
            message(expected.get(2),"bumped","2027-01-01T00:00:00Z",false);conversation("GROUP",2,3);
            String cursor=next(first.payload());
            while(cursor!=null){payload.addProperty("cursor",cursor);var page=request(a,"CONVERSATION_LIST",payload);assertTrue(page.successful());
                for(var row:page.payload().getAsJsonArray("items"))seen.add(row.getAsJsonObject().get("id").getAsLong());cursor=next(page.payload());}
            assertEquals(expected,seen);
            var fresh=request(a,"CONVERSATION_LIST",numbers("limit",1));
            sql("UPDATE conversation_members SET left_at=now() WHERE user_id=2");
            var remaining=numbers("limit",1);remaining.addProperty("cursor",next(fresh.payload()));
            var empty=request(a,"CONVERSATION_LIST",remaining);assertTrue(empty.successful());
            assertEquals(0,empty.payload().getAsJsonArray("items").size());assertNull(next(empty.payload()));
        }
    }
    @Test void frameBudgetSplitsPagesAndReportsOversizedMessageWithoutSkipping() throws Exception {
        long id=conversation("DIRECT",2,3);
        for(int i=0;i<3;i++)message(id,"<".repeat(800),"2026-01-01T00:00:00Z",false);
        try(var a=signedIn("nguyenvana")){
            String cursor=null;Set<Long> seen=new HashSet<>();int pages=0;
            do{var response=request(a,"MESSAGE_LIST",history(id,50,cursor));assertTrue(response.successful());
                assertTrue(new GsonBuilder().serializeNulls().create().toJson(vn.chat.common.protocol.Packet.ok(response.id(),response.payload()).toJsonObject()).length()<=8192);
                assertEquals(1,response.payload().getAsJsonArray("messages").size());
                assertTrue(seen.add(response.payload().getAsJsonArray("messages").get(0).getAsJsonObject().get("id").getAsLong()));
                cursor=next(response.payload());assertTrue(++pages<=3);
            }while(cursor!=null);
            assertEquals(3,seen.size());
            long huge=message(id,"<".repeat(2000),"2026-02-01T00:00:00Z",false);
            var error=request(a,"MESSAGE_LIST",history(id,50,null));assertFalse(error.successful());
            assertEquals("CONFLICT",error.error().code());assertTrue(error.error().message().contains("messageId="+huge));
            sql("UPDATE messages SET recalled_at=now() WHERE id="+huge);
            var safe=request(a,"MESSAGE_LIST",history(id,1,null));assertTrue(safe.successful());
            assertEquals("Tin nhắn đã được thu hồi",safe.payload().getAsJsonArray("messages").get(0).getAsJsonObject().get("content").getAsString());
            assertTrue(a.isOpen());
        }
    }
    @Test void invalidInputsAndPendingModeAreExplicitlyRejected() throws Exception {
        try(var a=signedIn("nguyenvana")){
            assertEquals("INVALID_REQUEST",request(a,"CONVERSATION_OPEN_DIRECT",data("targetId","3")).error().code());
            JsonObject fractional=new JsonObject();fractional.addProperty("targetId",3.5);
            assertEquals("INVALID_REQUEST",request(a,"CONVERSATION_OPEN_DIRECT",fractional).error().code());
            assertEquals("INVALID_REQUEST",request(a,"CONVERSATION_LIST",numbers("limit",51)).error().code());
            JsonObject pending=new JsonObject();pending.addProperty("pendingDelivery",true);
            assertTrue(request(a,"MESSAGE_LIST",pending).successful());
            pending.addProperty("conversationId",1);
            assertEquals("INVALID_REQUEST",request(a,"MESSAGE_LIST",pending).error().code());
            var expired=data("cursor",UUID.randomUUID().toString());
            assertEquals("CONFLICT",request(a,"CONVERSATION_LIST",expired).error().code());
        }
    }
    @Test void duplicateLegacyDirectFailsWithoutMergingData() throws Exception {
        conversation("DIRECT",2,3);conversation("DIRECT",2,3);
        try(var a=signedIn("nguyenvana")){
            assertEquals("CONFLICT",request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",3)).error().code());
            assertEquals(2,scalar("SELECT count(*) FROM conversations"));
        }
    }
    @Test void newDirectRequiresActiveFriendsAndNoBlockInEitherDirection() throws Exception {
        try(var a=signedIn("nguyenvana")){
            sql("INSERT INTO blocks(blocker_id,blocked_id) VALUES (2,3)");
            assertEquals("FORBIDDEN",request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",3)).error().code());
            sql("DELETE FROM blocks WHERE blocker_id=2 AND blocked_id=3");
            sql("INSERT INTO blocks(blocker_id,blocked_id) VALUES (3,2)");
            assertEquals("FORBIDDEN",request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",3)).error().code());
            sql("DELETE FROM blocks WHERE blocker_id=3 AND blocked_id=2");
            sql("UPDATE users SET status='LOCKED' WHERE id=3");
            assertEquals("FORBIDDEN",request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",3)).error().code());
            assertEquals("NOT_FOUND",request(a,"CONVERSATION_OPEN_DIRECT",numbers("targetId",999999)).error().code());
            assertEquals(0,scalar("SELECT count(*) FROM conversations"));
        }
    }
}
