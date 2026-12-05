package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import vn.chat.user.net.ClientRuntime;
import javax.swing.SwingUtilities;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
@Timeout(40)
class PostgresDeliveryTest extends PostgresServerSupport {
    @BeforeEach void fixture() throws Exception {PostgresMessageSendTest.sql("DELETE FROM conversations");application.chatEventSink(server::sendEventToUser);}
    @AfterEach void retire(){ClientRuntime.disable();}
    ServerConnection user(String name) throws Exception {var c=client();assertTrue(login(c,name,"Pass@123").successful());return c;}
    long open(ServerConnection a) throws Exception {JsonObject p=new JsonObject();p.addProperty("targetId",3);return request(a,"CONVERSATION_OPEN_DIRECT",p).payload().getAsJsonObject("conversation").get("id").getAsLong();}
    long send(ServerConnection a,long conversation,String text) throws Exception {var r=request(a,"MESSAGE_SEND",PostgresMessageSendTest.payload(conversation,text));assertTrue(r.successful(),()->String.valueOf(r.error()));return r.payload().getAsJsonObject("message").get("id").getAsLong();}
    static JsonObject pending(){JsonObject p=new JsonObject();p.addProperty("pendingDelivery",true);return p;}
    static JsonObject ack(long conversation,long... ids){JsonObject p=new JsonObject();p.addProperty("conversationId",conversation);JsonArray a=new JsonArray();for(long id:ids)a.add(id);p.add("messageIds",a);return p;}
    static void await(java.util.function.BooleanSupplier condition) throws Exception {long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(!condition.getAsBoolean()&&System.nanoTime()<end)Thread.sleep(20);assertTrue(condition.getAsBoolean());}
    @Test void runtimeAutoSyncWithoutChatThenReadAndReloginDoNotDuplicate() throws Exception {
        try(var a=user("nguyenvana")){
            long c=open(a),id=send(a,c,"offline before login");var events=new LinkedBlockingQueue<ServerConnection.Event>();a.addEventListener(e->{if(e.name().equals("RECEIPT_UPDATED"))events.add(e);});
            ClientRuntime.enable(trustedContext,"localhost",server.port());
            ClientRuntime.call("LOGIN",data("username","tranthib","password","Pass@123"));
            await(()->ClientRuntime.chatMessages().size()==1);
            var delivered=events.poll(5,TimeUnit.SECONDS);assertNotNull(delivered);assertEquals("RECEIPT_UPDATED",delivered.name());
            var receipt=delivered.payload().getAsJsonArray("receipts").get(0).getAsJsonObject();
            assertFalse(receipt.get("deliveredAt").isJsonNull());assertTrue(receipt.get("readAt").isJsonNull());
            String firstDelivered=receipt.get("deliveredAt").getAsString();
            var readFuture=new java.util.concurrent.atomic.AtomicReference<CompletableFuture<JsonObject>>();
            SwingUtilities.invokeAndWait(()->readFuture.set(ClientRuntime.markMessagesRead(c,List.of(id))));
            readFuture.get().get(5,TimeUnit.SECONDS);
            var read=events.poll(5,TimeUnit.SECONDS);assertNotNull(read);assertFalse(read.payload().getAsJsonArray("receipts").get(0).getAsJsonObject().get("readAt").isJsonNull());
            var repeated=ClientRuntime.call("MESSAGE_MARK_DELIVERED",ack(c,id));assertEquals(firstDelivered,repeated.getAsJsonArray("receipts").get(0).getAsJsonObject().get("deliveredAt").getAsString());
            ClientRuntime.logout();ClientRuntime.call("LOGIN",data("username","tranthib","password","Pass@123"));
            assertEquals(0,ClientRuntime.call("MESSAGE_LIST",pending()).getAsJsonArray("messages").size());
            assertEquals(1,PostgresMessageSendTest.scalar("SELECT count(*) FROM messages"));assertEquals(1,PostgresMessageSendTest.scalar("SELECT count(*) FROM message_receipts"));
        }
    }
    @Test void keysetSurvivesAckAndNoAckRemainsPendingAcrossLogin() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib")){
            long c=open(a);List<Long> ids=new ArrayList<>();for(int i=0;i<5;i++)ids.add(send(a,c,"m"+i));
            var p=pending();p.addProperty("limit",2);var first=request(b,"MESSAGE_LIST",p);assertTrue(first.successful());
            assertEquals(ids.subList(0,2),first.payload().getAsJsonArray("messages").asList().stream().map(v->v.getAsJsonObject().get("id").getAsLong()).toList());
            assertEquals(5,request(b,"MESSAGE_LIST",pending()).payload().getAsJsonArray("messages").size());
            assertTrue(request(b,"MESSAGE_MARK_DELIVERED",ack(c,ids.get(0),ids.get(1))).successful());
            p.add("cursor",first.payload().get("nextCursor"));var next=request(b,"MESSAGE_LIST",p);assertTrue(next.successful());
            assertEquals(ids.get(2),next.payload().getAsJsonArray("messages").get(0).getAsJsonObject().get("id").getAsLong());
            request(b,"LOGOUT",new JsonObject());assertTrue(login(b,"tranthib","Pass@123").successful());
            assertEquals(3,request(b,"MESSAGE_LIST",pending()).payload().getAsJsonArray("messages").size());
            var mixed=pending();mixed.addProperty("conversationId",c);
            assertEquals("INVALID_REQUEST",request(b,"MESSAGE_LIST",mixed).error().code());
        }
    }
    @Test void receiptsAreSharedAndReadFirstIsExplicitAckWithStableTimestamps() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib");var b2=user("tranthib");var outsider=user("lequangc")){
            long c=open(a),id=send(a,c,"receipt");var p=ack(c,id);p.addProperty("recipientId",2);
            assertEquals("FORBIDDEN",request(outsider,"MESSAGE_MARK_DELIVERED",p).error().code());
            var read=request(b,"MESSAGE_MARK_READ",p);assertTrue(read.successful());
            var again=request(b2,"MESSAGE_MARK_DELIVERED",ack(c,id));assertEquals(read.payload(),again.payload());
            assertEquals(read.payload(),request(b2,"MESSAGE_MARK_READ",ack(c,id)).payload());
            assertEquals(0,request(b2,"MESSAGE_LIST",pending()).payload().getAsJsonArray("messages").size());
            assertEquals(1,PostgresMessageSendTest.scalar("SELECT count(*) FROM message_receipts WHERE delivered_at IS NOT NULL AND read_at IS NOT NULL"));
        }
    }
    @Test void invalidBatchRollsBackAndVisibilityFiltersPendingAndAck() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib")){
            long c=open(a),first=send(a,c,"one"),second=send(a,c,"two");
            assertEquals("FORBIDDEN",request(b,"MESSAGE_MARK_DELIVERED",ack(c,first,999999)).error().code());
            assertEquals(0,PostgresMessageSendTest.scalar("SELECT count(*) FROM message_receipts WHERE delivered_at IS NOT NULL"));
            PostgresMessageSendTest.sql("INSERT INTO message_deletions(message_id,user_id) VALUES ("+first+",3)");
            assertEquals(1,request(b,"MESSAGE_LIST",pending()).payload().getAsJsonArray("messages").size());
            assertEquals("FORBIDDEN",request(b,"MESSAGE_MARK_READ",ack(c,first)).error().code());
            PostgresMessageSendTest.sql("UPDATE conversation_members SET cleared_before=now() WHERE conversation_id="+c+" AND user_id=3");
            assertEquals(0,request(b,"MESSAGE_LIST",pending()).payload().getAsJsonArray("messages").size());
            assertEquals("FORBIDDEN",request(b,"MESSAGE_MARK_DELIVERED",ack(c,second)).error().code());
        }
    }
    @Test void pendingFramesSplitAndOversizedItemIsAnExplicitError() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib")){
            long c=open(a);send(a,c,"<".repeat(800));send(a,c,"<".repeat(800));
            var page=request(b,"MESSAGE_LIST",pending());assertTrue(page.successful());assertEquals(1,page.payload().getAsJsonArray("messages").size());assertFalse(page.payload().get("nextCursor").isJsonNull());
            PostgresMessageSendTest.sql("UPDATE messages SET content=repeat('<',2000)");
            assertEquals("CONFLICT",request(b,"MESSAGE_LIST",pending()).error().code());
            var mixed=pending();mixed.addProperty("conversationId",c);assertEquals("INVALID_REQUEST",request(b,"MESSAGE_LIST",mixed).error().code());
        }
    }
    @Test void runtimeLiveAndBacklogDeduplicateOnEdt() throws Exception {
        try(var a=user("nguyenvana")){
            long c=open(a);for(int i=0;i<25;i++)send(a,c,"backlog "+i);
            var seen=ConcurrentHashMap.<Long>newKeySet();var repeated=new java.util.concurrent.atomic.AtomicBoolean();
            try(var subscription=ClientRuntime.listenPackets(e->{if(e.name().equals("NEW_MESSAGE")){
                assertTrue(SwingUtilities.isEventDispatchThread());if(!seen.add(e.payload().getAsJsonObject("message").get("id").getAsLong()))repeated.set(true);
            }})){
                ClientRuntime.enable(trustedContext,"localhost",server.port());ClientRuntime.call("LOGIN",data("username","tranthib","password","Pass@123"));
                send(a,c,"live interleaved");await(()->ClientRuntime.chatMessages().size()==26&&seen.size()==26);
                await(()->{try{return PostgresMessageSendTest.scalar("SELECT count(*) FROM message_receipts WHERE delivered_at IS NULL")==0;}catch(Exception e){return false;}});
                assertFalse(repeated.get());assertEquals(26,PostgresMessageSendTest.scalar("SELECT count(*) FROM message_receipts"));
            }
        }
    }
    @Test void concurrentAckFromTwoSessionsDoesNotRegressReadOrCreateReceipt() throws Exception {
        var pool=Executors.newFixedThreadPool(2);var start=new CountDownLatch(1);
        try(var a=user("nguyenvana");var b=user("tranthib");var b2=user("tranthib")){
            long c=open(a),id=send(a,c,"concurrent receipt");
            var delivered=pool.submit(()->{start.await();return request(b,"MESSAGE_MARK_DELIVERED",ack(c,id));});
            var read=pool.submit(()->{start.await();return request(b2,"MESSAGE_MARK_READ",ack(c,id));});start.countDown();
            assertTrue(delivered.get(5,TimeUnit.SECONDS).successful());var finalRead=read.get(5,TimeUnit.SECONDS);assertTrue(finalRead.successful());
            assertEquals(finalRead.payload(),request(b,"MESSAGE_MARK_DELIVERED",ack(c,id)).payload());
            assertEquals(1,PostgresMessageSendTest.scalar("SELECT count(*) FROM message_receipts WHERE read_at IS NOT NULL AND delivered_at IS NOT NULL"));
        }finally{start.countDown();pool.shutdownNow();}
    }
}
