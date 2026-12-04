package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.protocol.Packet;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Group APIs through production TLS/dispatcher; reset only chatme_phase1_test. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Timeout(40)
class PostgresGroupTest extends PostgresServerSupport {
    @BeforeEach void fixture() throws Exception {sql("DELETE FROM conversations");application.chatEventSink(server::sendEventToUser);}
    static void sql(String value) throws Exception {PostgresMessageSendTest.sql(value);}
    protected static long count(String value) throws java.sql.SQLException {
        try(var c=jdbc();var s=c.createStatement();var r=s.executeQuery(value)){r.next();return r.getLong(1);}
    }
    ServerConnection user(String name) throws Exception {var c=client();assertTrue(login(c,name,"Pass@123").successful());return c;}
    static JsonObject scope(long group){JsonObject p=new JsonObject();p.addProperty("conversationId",group);return p;}
    static JsonObject target(long group,long target){var p=scope(group);p.addProperty("targetId",target);return p;}
    JsonObject ok(ServerConnection user,String command,JsonObject p) throws Exception {
        var r=request(user,command,p);assertTrue(r.successful(),()->command+": "+r.error());
        assertTrue(new GsonBuilder().serializeNulls().create().toJson(Packet.ok(r.id(),r.payload()).toJsonObject()).length()<=8192);
        return r.payload();
    }
    long create(ServerConnection user,long... ids) throws Exception {
        JsonObject p=new JsonObject();p.addProperty("name","  Nhóm U11  ");JsonArray array=new JsonArray();for(long id:ids)array.add(id);p.add("memberIds",array);
        return ok(user,"GROUP_CREATE",p).getAsJsonObject("group").get("id").getAsLong();
    }
    @Test @Order(1) void createAndGetUsesSessionAndCreatesOneTransactionalEvent() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib");var outsider=user("lequangc")){
            JsonObject p=new JsonObject();p.addProperty("name","Nhóm thật");JsonArray ids=new JsonArray();ids.add(3);p.add("memberIds",ids);p.addProperty("actorId",4);p.addProperty("role","ADMIN");
            long id=ok(a,"GROUP_CREATE",p).getAsJsonObject("group").get("id").getAsLong();
            var group=ok(b,"GROUP_GET",scope(id));assertEquals("MEMBER",group.getAsJsonObject("group").get("myRole").getAsString());
            assertEquals(2,group.getAsJsonArray("members").size());assertEquals(1,group.getAsJsonArray("events").size());
            assertEquals(2,group.getAsJsonArray("events").get(0).getAsJsonObject().get("actorId").getAsLong());
            assertEquals("FORBIDDEN",request(outsider,"GROUP_GET",scope(id)).error().code());
            assertEquals(1,count("SELECT count(*) FROM conversation_members WHERE conversation_id="+id+" AND role='ADMIN' AND user_id=2"));
        }
    }
    @Test @Order(2) void renameAddRemoveNotifyRemovedUserWithoutGroupContent() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib");var added=user("lequangc")){
            long id=create(a,3);var qb=PostgresMessageSendTest.events(b);var qAdded=PostgresMessageSendTest.events(added);
            var rename=scope(id);rename.addProperty("name","Tên nhóm mới");ok(a,"GROUP_RENAME",rename);
            ok(a,"GROUP_ADD_MEMBER",target(id,4));assertEquals(3,ok(a,"GROUP_GET",scope(id)).getAsJsonObject("group").get("memberCount").getAsInt());
            ok(a,"GROUP_REMOVE_MEMBER",target(id,3));
            ServerConnection.Event removed=null;
            for(int i=0;i<3;i++){var e=qb.poll(5,TimeUnit.SECONDS);assertNotNull(e);if(e.payload().get("eventType").getAsString().equals("MEMBER_REMOVED"))removed=e;}
            assertNotNull(removed);assertEquals(Set.of("conversationId","eventId","eventType","targetId"),removed.payload().keySet());
            assertFalse(removed.payload().toString().contains("Tên nhóm mới"));
            assertEquals("FORBIDDEN",request(b,"GROUP_GET",scope(id)).error().code());
            assertEquals("FORBIDDEN",request(b,"MESSAGE_LIST",scope(id)).error().code());
            assertEquals("FORBIDDEN",request(b,"MESSAGE_SEND",PostgresMessageSendTest.payload(id,"lost permission")).error().code());
            ok(a,"MESSAGE_SEND",PostgresMessageSendTest.payload(id,"chỉ thành viên hiện tại"));
            assertNull(qb.poll(150,TimeUnit.MILLISECONDS));
            ServerConnection.Event live;
            do{live=qAdded.poll(5,TimeUnit.SECONDS);assertNotNull(live);}while(!live.name().equals("NEW_MESSAGE"));
            assertEquals(0,count("SELECT count(*) FROM message_receipts WHERE recipient_id=3"));
        }
    }
    @Test @Order(3) void memberCannotForgeAdministrativeCommands() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib")){
            long id=create(a,3,4);long before=count("SELECT count(*) FROM group_events");
            for(String command:List.of("GROUP_RENAME","GROUP_ADD_MEMBER","GROUP_REMOVE_MEMBER","GROUP_ASSIGN_ADMIN","GROUP_REMOVE_ADMIN","GROUP_TRANSFER_ADMIN")){
                var p=scope(id);p.addProperty("name","forged");if(!command.equals("GROUP_REMOVE_ADMIN"))p.addProperty("targetId",4);
                p.addProperty("actorId",2);p.addProperty("role","ADMIN");assertEquals("FORBIDDEN",request(b,command,p).error().code(),command);
            }
            assertEquals(before,count("SELECT count(*) FROM group_events"));
            assertEquals(1,count("SELECT count(*) FROM conversation_members WHERE role='ADMIN' AND left_at IS NULL"));
        }
    }
    @Test @Order(4) void assignSelfDemoteAndTransferPreserveAdminInvariants() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib");var c=user("lequangc")){
            long id=create(a,3,4);ok(a,"GROUP_ASSIGN_ADMIN",target(id,3));ok(b,"GROUP_REMOVE_ADMIN",scope(id));
            assertEquals("MEMBER",ok(b,"GROUP_GET",scope(id)).getAsJsonObject("group").get("myRole").getAsString());
            ok(a,"GROUP_TRANSFER_ADMIN",target(id,4));
            assertEquals("MEMBER",ok(a,"GROUP_GET",scope(id)).getAsJsonObject("group").get("myRole").getAsString());
            assertEquals("ADMIN",ok(c,"GROUP_GET",scope(id)).getAsJsonObject("group").get("myRole").getAsString());
            assertEquals("CONFLICT",request(c,"GROUP_REMOVE_ADMIN",scope(id)).error().code());
            ok(c,"GROUP_ASSIGN_ADMIN",target(id,2));
            assertEquals("FORBIDDEN",request(c,"GROUP_REMOVE_MEMBER",target(id,2)).error().code());
            assertEquals("INVALID_REQUEST",request(c,"GROUP_REMOVE_ADMIN",target(id,2)).error().code());
        }
    }
    @Test @Order(5) void concurrentAssignmentsFromDifferentAdminsCannotExceedThree() throws Exception {
        var executor=Executors.newFixedThreadPool(2);var start=new CountDownLatch(1);
        try(var peer=new PeerServer();var a=user("nguyenvana");var b=peer.client()){
            assertTrue(login(b,"tranthib","Pass@123").successful());
            long id=create(a,3,4,5);ok(a,"GROUP_ASSIGN_ADMIN",target(id,3));
            var first=executor.submit(()->{start.await();return request(a,"GROUP_ASSIGN_ADMIN",target(id,4));});
            var second=executor.submit(()->{start.await();return request(b,"GROUP_ASSIGN_ADMIN",target(id,5));});start.countDown();
            var results=List.of(first.get(8,TimeUnit.SECONDS),second.get(8,TimeUnit.SECONDS));
            assertEquals(1,results.stream().filter(ServerConnection.Response::successful).count());
            assertEquals("CONFLICT",results.stream().filter(r->!r.successful()).findFirst().orElseThrow().error().code());
            assertEquals(3,count("SELECT count(*) FROM conversation_members WHERE conversation_id="+id+" AND role='ADMIN' AND left_at IS NULL"));
            assertEquals(2,count("SELECT count(*) FROM group_events WHERE event_type='ADMIN_ASSIGNED'"));
        }finally{start.countDown();executor.shutdownNow();}
    }
    /** A separate application/router ensures the concurrency assertion depends on PostgreSQL row locks. */
    private final class PeerServer implements AutoCloseable {
        final vn.chat.server.net.TlsChatServer node;
        final ExecutorService acceptor=Executors.newSingleThreadExecutor();final Future<?> serving;
        PeerServer() throws Exception {
            var app=new vn.chat.server.app.Phase1Application();
            node=new vn.chat.server.net.TlsChatServer(serverContext,java.net.InetAddress.getByName("127.0.0.1"),0,app.sessions(),app.dispatcher());
            app.chatEventSink(node::sendEventToUser);serving=acceptor.submit(()->{node.serve();return null;});
        }
        ServerConnection client() throws Exception {return ServerConnection.connect(trustedContext,"localhost",node.port()).get(5,TimeUnit.SECONDS);}
        public void close() throws Exception {node.close();serving.get(5,TimeUnit.SECONDS);acceptor.shutdownNow();}
    }
    @Test @Order(11) void removalCannotOvertakeCommittedMessageFanout() throws Exception {
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var executor=Executors.newSingleThreadExecutor();
        try(var a=user("nguyenvana");var a2=user("nguyenvana");var b=user("tranthib")){
            long id=create(a,3,4);var queue=PostgresMessageSendTest.events(b);
            application.chatEventSink((user,event,excluded)->{
                if(user==3&&event.event().equals("NEW_MESSAGE")){
                    entered.countDown();try{if(!release.await(5,TimeUnit.SECONDS))throw new IllegalStateException("Fanout latch timeout");}
                    catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
                }
                return server.sendEventToUser(user,event,excluded);
            });
            var sent=executor.submit(()->request(a,"MESSAGE_SEND",PostgresMessageSendTest.payload(id,"committed before removal")));
            assertTrue(entered.await(5,TimeUnit.SECONDS));
            var removal=a2.request("GROUP_REMOVE_MEMBER",target(id,3));
            assertThrows(TimeoutException.class,()->removal.get(150,TimeUnit.MILLISECONDS));
            assertEquals(1,count("SELECT count(*) FROM conversation_members WHERE conversation_id="+id+" AND user_id=3 AND left_at IS NULL"));
            release.countDown();assertTrue(sent.get(5,TimeUnit.SECONDS).successful());assertTrue(removal.get(5,TimeUnit.SECONDS).successful());
            assertEquals("NEW_MESSAGE",queue.poll(5,TimeUnit.SECONDS).name());assertEquals("GROUP_UPDATED",queue.poll(5,TimeUnit.SECONDS).name());
            ok(a,"MESSAGE_SEND",PostgresMessageSendTest.payload(id,"after removal"));assertNull(queue.poll(150,TimeUnit.MILLISECONDS));
        }finally{release.countDown();executor.shutdownNow();}
    }
    @Test @Order(12) void failingGroupEventSinkCannotRollbackMutation() throws Exception {
        try(var a=user("nguyenvana")){
            long id=create(a,3);var observed=new java.util.concurrent.atomic.AtomicBoolean();
            application.chatEventSink((user,event,excluded)->{
                try{observed.set(count("SELECT count(*) FROM group_events WHERE event_type='RENAMED'")==1);}catch(Exception e){throw new IllegalStateException(e);}
                throw new IllegalStateException("Test event failure after commit");
            });
            var p=scope(id);p.addProperty("name","committed rename");ok(a,"GROUP_RENAME",p);assertTrue(observed.get());
            assertEquals(1,count("SELECT count(*) FROM conversations WHERE name='committed rename'"));assertEquals(2,count("SELECT count(*) FROM group_events"));
        }
    }
    @Test @Order(6) void leaveRequiresSuccessorAndPreservesLastPerson() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib")){
            long id=create(a,3);assertEquals("CONFLICT",request(a,"GROUP_LEAVE",scope(id)).error().code());
            var qb=PostgresMessageSendTest.events(b);var qa=PostgresMessageSendTest.events(a);
            var p=scope(id);p.addProperty("successorId",3);assertTrue(ok(a,"GROUP_LEAVE",p).get("left").getAsBoolean());
            assertNotNull(qa.poll(5,TimeUnit.SECONDS));assertNotNull(qa.poll(5,TimeUnit.SECONDS));
            assertNotNull(qb.poll(5,TimeUnit.SECONDS));assertNotNull(qb.poll(5,TimeUnit.SECONDS));
            var group=ok(b,"GROUP_GET",scope(id)).getAsJsonObject("group");assertEquals(1,group.get("memberCount").getAsInt());assertEquals("ADMIN",group.get("myRole").getAsString());
            assertEquals("CONFLICT",request(b,"GROUP_LEAVE",scope(id)).error().code());assertEquals("CONFLICT",request(b,"GROUP_REMOVE_ADMIN",scope(id)).error().code());
            assertEquals("FORBIDDEN",request(a,"GROUP_GET",scope(id)).error().code());
            assertEquals(3,count("SELECT count(*) FROM group_events"));
        }
    }
    @Test @Order(7) void successorAndLeaveRollbackTogetherWhenEventInsertFails() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib")){
            long id=create(a,3);var queue=PostgresMessageSendTest.events(b);
            sql("CREATE FUNCTION tv2_group_fail() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.event_type='MEMBER_LEFT' THEN RAISE EXCEPTION 'test group rollback'; END IF; RETURN NEW; END $$");
            sql("CREATE TRIGGER tv2_group_fail BEFORE INSERT ON group_events FOR EACH ROW EXECUTE FUNCTION tv2_group_fail()");
            try{
                var p=scope(id);p.addProperty("successorId",3);assertEquals("INTERNAL_ERROR",request(a,"GROUP_LEAVE",p).error().code());
                assertEquals(1,count("SELECT count(*) FROM group_events"));assertEquals(2,count("SELECT count(*) FROM conversation_members WHERE left_at IS NULL"));
                assertEquals(1,count("SELECT count(*) FROM conversation_members WHERE user_id=2 AND role='ADMIN' AND left_at IS NULL"));
                assertNull(queue.poll(150,TimeUnit.MILLISECONDS));
            }finally{sql("DROP TRIGGER tv2_group_fail ON group_events");sql("DROP FUNCTION tv2_group_fail()");}
        }
    }
    @Test @Order(8) void rejoinKeepsClearBoundaryAndDoesNotCreateRetroactiveReceipts() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib")){
            long id=create(a,3,4);sql("UPDATE conversation_members SET cleared_before='2020-01-01T00:00:00Z' WHERE conversation_id="+id+" AND user_id=3");
            ok(a,"GROUP_REMOVE_MEMBER",target(id,3));long gap=ok(a,"MESSAGE_SEND",PostgresMessageSendTest.payload(id,"during absence")).getAsJsonObject("message").get("id").getAsLong();
            ok(a,"GROUP_ADD_MEMBER",target(id,3));assertEquals(1,count("SELECT count(*) FROM conversation_members WHERE conversation_id="+id+" AND user_id=3 AND cleared_before='2020-01-01T00:00:00Z' AND left_at IS NULL AND role='MEMBER'"));
            assertEquals(0,count("SELECT count(*) FROM message_receipts WHERE message_id="+gap+" AND recipient_id=3"));
            assertEquals(1,ok(b,"MESSAGE_LIST",scope(id)).getAsJsonArray("messages").size());
            long next=ok(a,"MESSAGE_SEND",PostgresMessageSendTest.payload(id,"after rejoin")).getAsJsonObject("message").get("id").getAsLong();
            assertEquals(2,count("SELECT count(*) FROM message_receipts WHERE message_id="+next+" AND recipient_id IN (3,4) AND delivered_at IS NULL"));
        }
    }
    @Test @Order(9) void membershipEligibilityAndNamesValidatedOnServer() throws Exception {
        try(var a=user("nguyenvana")){
            var empty=new JsonObject();empty.addProperty("name","empty");empty.add("memberIds",new JsonArray());assertEquals("INVALID_REQUEST",request(a,"GROUP_CREATE",empty).error().code());
            long id=create(a,3);var p=scope(id);p.addProperty("name","😀".repeat(151));assertEquals("INVALID_REQUEST",request(a,"GROUP_RENAME",p).error().code());
            p.addProperty("name","😀".repeat(150));ok(a,"GROUP_RENAME",p);
            sql("INSERT INTO blocks(blocker_id,blocked_id) VALUES (4,2)");assertEquals("FORBIDDEN",request(a,"GROUP_ADD_MEMBER",target(id,4)).error().code());
            assertEquals("FORBIDDEN",request(a,"GROUP_ADD_MEMBER",target(id,13)).error().code());
            assertEquals("CONFLICT",request(a,"GROUP_ADD_MEMBER",target(id,3)).error().code());
        }
    }
    @Test @Order(10) void independentMemberAndEventPagesStayWithinFrameAndApplyClearCutoff() throws Exception {
        try(var a=user("nguyenvana");var b=user("tranthib")){
            sql("DELETE FROM blocks"); // Pagination fixture isolates payload size from seeded social restrictions.
            long id=create(a,3,4,5,6,7,8,9,10,11,12,15,16,17,18,19,20,21,22,23,24,25,26);
            sql("UPDATE users SET full_name=repeat('<',100)");
            sql("INSERT INTO group_events(conversation_id,actor_id,event_type,content,created_at) SELECT "+id+",2,'RENAMED',repeat('<',400),clock_timestamp()+i*interval '1 second' FROM generate_series(1,20) i");
            JsonObject p=scope(id);p.addProperty("limit",50);Set<Long> members=new HashSet<>(),events=new HashSet<>();int pages=0;
            do{
                var response=ok(a,"GROUP_GET",p);
                for(var m:response.getAsJsonArray("members"))assertTrue(members.add(m.getAsJsonObject().get("id").getAsLong()));
                for(var e:response.getAsJsonArray("events"))assertTrue(events.add(e.getAsJsonObject().get("id").getAsLong()));
                p.add("membersCursor",response.get("membersNextCursor"));p.add("eventsCursor",response.get("eventsNextCursor"));
                assertTrue(++pages<30);
            }while(!p.get("membersCursor").isJsonNull()||!p.get("eventsCursor").isJsonNull());
            assertEquals(23,members.size());assertEquals(21,events.size());
            var first=ok(a,"GROUP_GET",scope(id));var foreign=scope(id);foreign.add("eventsCursor",first.get("eventsNextCursor"));
            assertEquals("INVALID_REQUEST",request(b,"GROUP_GET",foreign).error().code());
            sql("UPDATE conversation_members SET cleared_before=now()+interval '1 day' WHERE user_id=2 AND conversation_id="+id);
            assertTrue(ok(a,"GROUP_GET",scope(id)).getAsJsonArray("events").isEmpty());
            sql("UPDATE conversation_members SET cleared_before=NULL WHERE user_id=2 AND conversation_id="+id);
            sql("INSERT INTO group_events(conversation_id,actor_id,event_type,content,created_at) VALUES ("+id+",2,'RENAMED',repeat('<',2000),now()+interval '1 day')");
            assertEquals("CONFLICT",request(a,"GROUP_GET",scope(id)).error().code());
        }
    }
}
