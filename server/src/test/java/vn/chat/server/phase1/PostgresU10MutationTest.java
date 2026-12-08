package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.protocol.*;
import vn.chat.server.net.RequestHandler;
import vn.chat.user.net.*;
import vn.chat.user.bus.ChatBUS;
import vn.chat.user.gui.chat.*;
import javax.swing.*;
import java.awt.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;

/** Real PostgreSQL/TLS, explicit isolated fixtures; never executes 00–90 or shared DB config. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:55433/chatme_phase1_test")
@Timeout(50)
class PostgresU10MutationTest extends PostgresServerSupport {
    long direct,group;
    @BeforeAll static void migration()throws Exception{try(var c=jdbc();var s=c.createStatement()){s.execute(Files.readString(root.resolve("script/07_chat_clear_operations.sql")));}}
    @Override @BeforeEach void resetPostgres()throws Exception{
        sql("TRUNCATE users,conversations RESTART IDENTITY CASCADE");
        String hash=org.mindrot.jbcrypt.BCrypt.hashpw("Pass@123",org.mindrot.jbcrypt.BCrypt.gensalt(4));
        try(var c=jdbc();var s=c.prepareStatement("INSERT INTO users(id,username,password_hash,full_name,email,role) VALUES (?,?,?,?,?,?)")){
            for(int i=1;i<=4;i++){s.setInt(1,i);s.setString(2,"u10_"+i);s.setString(3,hash);s.setString(4,"U10 "+i);s.setString(5,"u10_"+i+"@example.test");s.setString(6,i==4?"ADMIN":"USER");s.executeUpdate();}
        }
        sql("INSERT INTO friendships(user1_id,user2_id) VALUES (1,2)");
        direct=conversation("DIRECT");group=conversation("GROUP");
        sql("INSERT INTO conversation_members(conversation_id,user_id,role) VALUES ("+direct+",1,'MEMBER'),("+direct+",2,'MEMBER'),("+group+",1,'ADMIN'),("+group+",2,'MEMBER')");
        sql("INSERT INTO group_events(conversation_id,actor_id,event_type,content) VALUES ("+group+",1,'CREATED','Old group event')");
    }
    @AfterEach void cleanup()throws Exception{ClientRuntime.disable();edt(()->{for(Window w:Window.getWindows())w.dispose();return null;});}
    private static void sql(String q)throws Exception{try(var c=jdbc();var s=c.createStatement()){s.execute(q);}}
    private static String value(String q)throws Exception{try(var c=jdbc();var s=c.createStatement();var r=s.executeQuery(q)){r.next();return r.getString(1);}}
    private static long conversation(String type)throws Exception{return Long.parseLong(value("INSERT INTO conversations(type,name) VALUES ('"+type+"','U10 fixture') RETURNING id"));}
    private static JsonObject p(Object... pairs){return RemoteChatData.data(pairs);}
    private ServerConnection user(int id)throws Exception{var c=client();assertTrue(login(c,"u10_"+id,"Pass@123").successful());return c;}
    private static JsonObject ok(ServerConnection c,String cmd,JsonObject p)throws Exception{var response=request(c,cmd,p);assertTrue(response.successful(),()->cmd+": "+response.error());assertTrue(new GsonBuilder().serializeNulls().create().toJson(Packet.ok(response.id(),response.payload()).toJsonObject()).length()<=8192);return response.payload();}
    private long send(ServerConnection c,long conv,String text)throws Exception{return ok(c,"MESSAGE_SEND",p("conversationId",conv,"content",text)).getAsJsonObject("message").get("id").getAsLong();}
    private static JsonObject ids(long conv,long... ids){var p=p("conversationId",conv);var array=new JsonArray();for(long id:ids)array.add(id);p.add("messageIds",array);return p;}
    private JsonArray history(ServerConnection c,long conv)throws Exception{return ok(c,"MESSAGE_LIST",p("conversationId",conv,"limit",50)).getAsJsonArray("messages");}
    private static boolean has(JsonArray rows,long id){return rows.asList().stream().anyMatch(m->m.getAsJsonObject().get("id").getAsLong()==id);}
    private static void await(BooleanSupplier condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);while(System.nanoTime()<end){if(condition.getAsBoolean())return;Thread.sleep(30);}fail("U10 wait timeout");}

    @Test void twoClientsTwoSessionsPrivateDeleteRecallAndSpamEvidence()throws Exception{
        try(var a=user(1);var a2=user(1);var b=user(2);var admin=user(4)){
            var eventsA=new LinkedBlockingQueue<ServerConnection.Event>();var eventsB=new LinkedBlockingQueue<ServerConnection.Event>();
            a2.addEventListener(eventsA::add);b.addEventListener(eventsB::add);
            long message=send(a,direct,"Original spam evidence");
            var report=ok(b,"SPAM_REPORT_CREATE",p("reportedUserId",1,"messageId",message,"reason","Fixture evidence"));
            ok(a,"MESSAGE_DELETE_FOR_ME",ids(direct,message));ok(a2,"MESSAGE_DELETE_FOR_ME",ids(direct,message));
            assertFalse(has(history(a2,direct),message));assertTrue(has(history(b,direct),message));
            await(()->eventsA.stream().anyMatch(e->e.name().equals("MESSAGES_DELETED")));
            assertTrue(eventsB.stream().noneMatch(e->e.name().equals("MESSAGES_DELETED")));
            ok(a2,"MESSAGE_RECALL",ids(direct,message));String timestamp=value("SELECT recalled_at FROM messages WHERE id="+message);
            ok(a,"MESSAGE_RECALL",ids(direct,message));assertEquals(timestamp,value("SELECT recalled_at FROM messages WHERE id="+message));
            var row=history(b,direct).get(0).getAsJsonObject();assertTrue(row.get("recalled").getAsBoolean());assertEquals("Tin nhắn đã được thu hồi",row.get("content").getAsString());
            assertEquals("Tin nhắn đã được thu hồi",ok(b,"MESSAGE_LIST",p("pendingDelivery",true)).getAsJsonArray("messages").get(0).getAsJsonObject().get("content").getAsString());
            String preview=ok(b,"CONVERSATION_LIST",p()).getAsJsonArray("items").get(0).getAsJsonObject().get("preview").getAsString();assertFalse(preview.contains("Original"));
            await(()->eventsB.stream().anyMatch(e->e.name().equals("MESSAGE_RECALLED")));
            assertTrue(eventsB.stream().filter(e->e.name().equals("MESSAGE_RECALLED")).noneMatch(e->e.payload().toString().contains("Original")));
            long reportId=Long.parseLong(value("SELECT id FROM spam_reports LIMIT 1"));
            assertEquals("Original spam evidence",ok(admin,"ADMIN_SPAM_DETAIL",p("reportId",reportId)).getAsJsonObject("detail").getAsJsonObject("evidenceMessage").get("content").getAsString());
        }
    }
    @Test void invalidBatchRollsBackAndNoGroupAdminPrivilegeOrLockedActor()throws Exception{
        try(var a=user(1);var b=user(2);var outsider=user(3)){
            long mine=send(a,group,"mine"),other=send(b,group,"other");
            assertEquals("FORBIDDEN",request(a,"MESSAGE_RECALL",ids(group,mine,other)).error().code());
            assertNull(value("SELECT recalled_at FROM messages WHERE id="+mine));
            assertEquals("NOT_FOUND",request(a,"MESSAGE_DELETE_FOR_ME",ids(group,mine,999999)).error().code());assertEquals("0",value("SELECT count(*) FROM message_deletions"));
            assertEquals("FORBIDDEN",request(outsider,"MESSAGE_DELETE_FOR_ME",ids(group,mine)).error().code());
            assertEquals("FORBIDDEN",request(outsider,"CONVERSATION_CLEAR_HISTORY",p("conversationId",group,"operationId",UUID.randomUUID())).error().code());
            sql("CREATE OR REPLACE FUNCTION u10_fail_delete() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.message_id="+other+" THEN RAISE EXCEPTION 'fixture rollback'; END IF; RETURN NEW; END $$");
            sql("CREATE TRIGGER u10_fail_delete BEFORE INSERT ON message_deletions FOR EACH ROW EXECUTE FUNCTION u10_fail_delete()");
            try{assertFalse(request(a,"MESSAGE_DELETE_FOR_ME",ids(group,mine,other)).successful());assertEquals("0",value("SELECT count(*) FROM message_deletions"));}
            finally{sql("DROP TRIGGER u10_fail_delete ON message_deletions");sql("DROP FUNCTION u10_fail_delete()");}
            sql("UPDATE users SET status='LOCKED' WHERE id=1");assertEquals("LOCKED_ACCOUNT",request(a,"MESSAGE_RECALL",ids(group,mine)).error().code());
        }
    }
    @Test void actualTimeoutThenNewMessageThenReplayRetainsFirstCutoffAcrossReconnect()throws Exception{
        try(var a=user(1);var a2=user(1);var b=user(2)){
            long old=send(b,direct,"old");String operation=UUID.randomUUID().toString();var clear=p("conversationId",direct,"operationId",operation);
            CountDownLatch committed=new CountDownLatch(1);AtomicBoolean first=new AtomicBoolean(true);
            RequestHandler original=handler("CONVERSATION_CLEAR_HISTORY");
            application.dispatcher().registerAuthenticated("CONVERSATION_CLEAR_HISTORY",(ctx,req)->{var result=original.handle(ctx,req);if(first.getAndSet(false)){committed.countDown();Thread.sleep(350);}return result;});
            var timedOut=a.request("CONVERSATION_CLEAR_HISTORY",clear,Duration.ofMillis(100));assertTrue(committed.await(3,TimeUnit.SECONDS));
            assertInstanceOf(TimeoutException.class,assertThrows(ExecutionException.class,()->timedOut.get(3,TimeUnit.SECONDS)).getCause());
            long fresh=send(b,direct,"after first clear");String cutoff=value("SELECT cleared_before FROM chat_clear_operations WHERE actor_id=1");
            var replay=ok(a2,"CONVERSATION_CLEAR_HISTORY",clear);assertEquals(cutoff,value("SELECT cleared_before FROM chat_clear_operations WHERE actor_id=1"));
            assertFalse(has(history(a2,direct),old));assertTrue(has(history(a2,direct),fresh));assertTrue(has(history(b,direct),old));
            try(var reconnect=user(1)){assertEquals(replay,ok(reconnect,"CONVERSATION_CLEAR_HISTORY",clear));}
            assertEquals("1",value("SELECT count(*) FROM chat_clear_operations"));
            assertEquals("CONFLICT",request(a2,"CONVERSATION_CLEAR_HISTORY",p("conversationId",group,"operationId",operation)).error().code());
            ok(a2,"CONVERSATION_CLEAR_HISTORY",p("conversationId",group,"operationId",UUID.randomUUID()));
            assertEquals(0,ok(a2,"GROUP_GET",p("conversationId",group)).getAsJsonArray("events").size());
            assertEquals(1,ok(b,"GROUP_GET",p("conversationId",group)).getAsJsonArray("events").size());
            ok(a2,"GROUP_RENAME",p("conversationId",group,"name","After clear"));
            assertEquals(1,ok(a2,"GROUP_GET",p("conversationId",group)).getAsJsonArray("events").size());
            closeServer();startServer(); // Same DB, completely new dispatcher/router/session manager.
            try(var restarted=user(1)){assertEquals(replay,ok(restarted,"CONVERSATION_CLEAR_HISTORY",clear));assertTrue(has(history(restarted,direct),fresh));}
        }
    }
    @Test void concurrentSendAndClearLinearizeOnConversationLock()throws Exception{
        try(var a=user(1);var b=user(2)){
            var pool=Executors.newFixedThreadPool(2);
            try{for(int i=0;i<5;i++){
                var start=new CountDownLatch(1);String operation=UUID.randomUUID().toString();
                var clear=pool.submit(()->{start.await();return ok(a,"CONVERSATION_CLEAR_HISTORY",p("conversationId",direct,"operationId",operation));});
                var sent=pool.submit(()->{start.await();return send(b,direct,"racing message");});start.countDown();
                var cutoff=OffsetDateTime.parse(clear.get().get("clearedBefore").getAsString()).toInstant();long id=sent.get();
                var created=OffsetDateTime.parse(value("SELECT created_at FROM messages WHERE id="+id).replace(' ','T')).toInstant();
                assertEquals(created.isAfter(cutoff),has(history(a,direct),id));assertTrue(has(history(b,direct),id));
            }}finally{pool.shutdownNow();}
        }
    }
    @Test void realChatPanelLoadedOlderRowsMutateThroughDialogAndOtherSessionEvents()throws Exception{
        assertFalse(GraphicsEnvironment.isHeadless());
        try(var a=user(1);var a2=user(1);var b=user(2)){
            List<Long> messages=new ArrayList<>();for(int i=0;i<30;i++)messages.add(send(a,direct,"UI message "+i));
            ClientRuntime.enable(trustedContext,"localhost",server.port());ClientRuntime.call("LOGIN",ClientRuntime.data("username","u10_1","password","Pass@123"));
            ChatPanel panel=edt(()->{var p=new ChatPanel(ClientRuntime.currentUser());var f=new JFrame("U10 PostgreSQL");f.setContentPane(p);f.setSize(1120,760);f.setVisible(true);p.openDirectChat(2);return p;});
            waitUi(()->thread(panel).size()==20);edt(()->{((JButton)field(panel,"older")).doClick();return null;});waitUi(()->thread(panel).size()==30);
            long oldest=messages.get(0);
            edt(()->{invoke(panel,"beginMessageSelection",new Class[]{long.class},oldest);SwingUtilities.invokeLater(()->invoke(panel,"showMessageConfirmation",new Class[]{MessageSearchDeletePanel.Confirmation.class},MessageSearchDeletePanel.Confirmation.DELETE_FOR_ME));return null;});
            await(()->{try{return edt(()->button("Xóa phía tôi")!=null);}catch(Exception e){return false;}});
            edt(()->{button("Xóa phía tôi").doClick();return null;});waitUi(()->thread(panel).size()==29&&thread(panel).stream().noneMatch(m->m.id()==oldest));assertTrue(has(history(b,direct),oldest));
            long recalled=messages.get(1);ok(a2,"MESSAGE_RECALL",ids(direct,recalled));waitUi(()->thread(panel).stream().anyMatch(m->m.id()==recalled&&m.recalled()&&m.content().equals("Tin nhắn đã được thu hồi")));
            long incoming=send(b,direct,"Incoming runtime cache");await(()->ClientRuntime.chatMessages().stream().anyMatch(m->m.get("id").getAsLong()==incoming));
            ok(a2,"MESSAGE_DELETE_FOR_ME",ids(direct,incoming));await(()->ClientRuntime.chatMessages().stream().noneMatch(m->m.get("id").getAsLong()==incoming));
            ok(a2,"CONVERSATION_CLEAR_HISTORY",p("conversationId",direct,"operationId",UUID.randomUUID()));waitUi(()->thread(panel).isEmpty());
            long fresh=send(b,direct,"Still visible after clear");waitUi(()->thread(panel).stream().anyMatch(m->m.id()==fresh));assertEquals(32,history(b,direct).size());
            long own=send(a,direct,"Recall through GUI");waitUi(()->thread(panel).stream().anyMatch(m->m.id()==own));
            confirm(panel,MessageSearchDeletePanel.Confirmation.RECALL,own,"Thu hồi");
            waitUi(()->thread(panel).stream().anyMatch(m->m.id()==own&&m.recalled()));
            confirm(panel,MessageSearchDeletePanel.Confirmation.CLEAR_HISTORY,null,"Xóa toàn bộ");
            waitUi(()->thread(panel).isEmpty());assertEquals(33,history(b,direct).size());
        }
    }
    @Test void staleLivePacketsCannotRestoreRuntimeDeletedClearedOrRecalledContent()throws Exception{
        try(var controller=new ChatDeliveryController((command,payload)->new JsonObject(),event->{})){
            var message=p("id",1,"conversationId",7,"senderId",2,"content","secret","createdAt","2026-01-01T00:00:00Z","recalled",false);
            var payload=new JsonObject();payload.add("message",message);
            controller.event(new ServerConnection.Event("NEW_MESSAGE",payload));await(()->controller.messages().size()==1);
            controller.event(new ServerConnection.Event("MESSAGE_RECALLED",ids(7,1)));
            controller.event(new ServerConnection.Event("NEW_MESSAGE",payload));Thread.sleep(100);
            assertEquals("Tin nhắn đã được thu hồi",controller.messages().get(0).get("content").getAsString());
            controller.event(new ServerConnection.Event("MESSAGES_DELETED",ids(7,1)));
            controller.event(new ServerConnection.Event("NEW_MESSAGE",payload));Thread.sleep(100);assertTrue(controller.messages().isEmpty());
            controller.event(new ServerConnection.Event("HISTORY_CLEARED",p("conversationId",7,"clearedBefore","2026-01-02T00:00:00Z")));
            message.addProperty("id",2);controller.event(new ServerConnection.Event("NEW_MESSAGE",payload));Thread.sleep(100);assertTrue(controller.messages().isEmpty());
            message.addProperty("createdAt","2026-01-03T00:00:00Z");controller.event(new ServerConnection.Event("NEW_MESSAGE",payload));await(()->controller.messages().size()==1);
        }
    }
    private static void confirm(ChatPanel panel,MessageSearchDeletePanel.Confirmation kind,Long id,String label)throws Exception{
        edt(()->{if(id!=null)invoke(panel,"beginMessageSelection",new Class[]{long.class},id);SwingUtilities.invokeLater(()->invoke(panel,"showMessageConfirmation",new Class[]{MessageSearchDeletePanel.Confirmation.class},kind));return null;});
        await(()->{try{return edt(()->button(label)!=null);}catch(Exception e){return false;}});edt(()->{button(label).doClick();return null;});
    }
    private RequestHandler handler(String command)throws Exception{var f=application.dispatcher().getClass().getDeclaredField("routes");f.setAccessible(true);var route=((Map<?,?>)f.get(application.dispatcher())).get(command);var m=route.getClass().getDeclaredMethod("handler");m.setAccessible(true);return (RequestHandler)m.invoke(route);}
    private static Object field(Object o,String name){try{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new IllegalStateException(e);}}
    private static void invoke(Object o,String name,Class<?>[] types,Object... args){try{var m=o.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(o,args);}catch(Exception e){throw new IllegalStateException(e);}}
    private static List<ChatBUS.ThreadMessage> thread(ChatPanel p){return (List<ChatBUS.ThreadMessage>)field(p,"displayedMessages");}
    private static JButton button(String text){for(Window w:Window.getWindows())if(w instanceof JDialog&&w.isShowing()){JButton b=button(w,text);if(b!=null)return b;}return null;}
    private static JButton button(Component c,String text){if(c instanceof JButton b&&text.equals(b.getText()))return b;if(c instanceof Container p)for(Component child:p.getComponents()){var b=button(child,text);if(b!=null)return b;}return null;}
    private static <T>T edt(Callable<T> work)throws Exception{var f=new FutureTask<T>(work);SwingUtilities.invokeAndWait(f);return f.get(2,TimeUnit.SECONDS);}
    private static void waitUi(BooleanSupplier condition)throws Exception{await(()->{try{return edt(condition::getAsBoolean);}catch(Exception e){throw new IllegalStateException(e);}});}
}
