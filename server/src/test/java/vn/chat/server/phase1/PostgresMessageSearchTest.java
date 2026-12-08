package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.net.ServerConnection;
import vn.chat.common.protocol.Packet;
import vn.chat.user.net.*;
import vn.chat.user.bus.ChatBUS;
import vn.chat.user.gui.chat.ChatPanel;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;

/** Explicit fixtures in the dedicated local DB; production TLS handlers and real Swing. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:55433/chatme_phase1_test")
@Timeout(50)
class PostgresMessageSearchTest extends PostgresServerSupport {
    long direct,group,hidden,encrypted,old,groupHit,deleted,recalled,cutoffHidden,dayEnd,dayNext;
    @Override @BeforeEach void resetPostgres()throws Exception{
        sql("TRUNCATE users,conversations RESTART IDENTITY CASCADE");
        String hash=org.mindrot.jbcrypt.BCrypt.hashpw("Pass@123",org.mindrot.jbcrypt.BCrypt.gensalt(4));
        try(var c=jdbc();var s=c.prepareStatement("INSERT INTO users(id,username,password_hash,full_name,email,status) VALUES (?,?,?,?,?,?)")){
            for(int id=1;id<=34;id++){if(id>4&&id<10)continue;s.setInt(1,id);s.setString(2,"search_"+id);s.setString(3,hash);s.setString(4,"Người "+id);s.setString(5,"search_"+id+"@example.test");s.setString(6,id==3?"LOCKED":"ACTIVE");s.executeUpdate();}
        }
        direct=conversation("DIRECT","Direct",false);group=conversation("GROUP","Nhóm được xem",false);hidden=conversation("GROUP","Nhóm riêng",false);encrypted=conversation("GROUP","E2EE legacy",true);
        sql("INSERT INTO conversation_members(conversation_id,user_id,role,left_at) VALUES ("+direct+",1,'MEMBER',NULL),("+direct+",2,'MEMBER',NULL),("+group+",1,'ADMIN',NULL),("+group+",2,'MEMBER',NULL),("+group+",3,'MEMBER',now()),("+hidden+",4,'ADMIN',NULL),("+encrypted+",1,'ADMIN',NULL),("+encrypted+",2,'MEMBER',NULL)");
        sql("INSERT INTO friendships(user1_id,user2_id) VALUES (1,2)");
        for(int i=0;i<60;i++){long id=message(direct,2,"MATCH CÀ PHÊ literal %_ "+(i==0?"needleold":""),Instant.parse("2026-01-01T00:00:00Z").plusSeconds(i).toString());if(i==0)old=id;}
        dayEnd=message(direct,2,"match boundary","2026-01-02T16:59:59Z");dayNext=message(direct,2,"match boundary","2026-01-02T17:00:00Z");
        groupHit=message(group,3,"match onlygroup cà phê","2026-01-03T00:00:00Z");
        for(int id=10;id<=34;id++){sql("INSERT INTO conversation_members(conversation_id,user_id,left_at) VALUES ("+group+","+id+",now())");message(group,id,"facet match","2026-01-03T00:00:00Z");}
        deleted=message(direct,2,"match deleted","2026-01-01T00:01:00Z");sql("INSERT INTO message_deletions(message_id,user_id) VALUES ("+deleted+",1)");
        recalled=message(direct,2,"match recalled","2026-01-01T00:02:00Z");sql("UPDATE messages SET recalled_at=now(),recalled_by=2 WHERE id="+recalled);
        cutoffHidden=message(group,3,"match old cutoff","2025-01-01T00:00:00Z");sql("UPDATE conversation_members SET cleared_before='2026-01-01T00:00:00Z' WHERE conversation_id="+group+" AND user_id=1");
        message(hidden,4,"match private secret","2026-01-01T00:00:00Z");message(encrypted,2,"match legacy plaintext","2026-01-01T00:00:00Z");message(direct,1,"owner match","2026-01-04T00:00:00Z");
    }
    @AfterEach void cleanup()throws Exception{ClientRuntime.disable();edt(()->{for(Window w:Window.getWindows())w.dispose();return null;});}
    private static void sql(String query)throws Exception{try(var c=jdbc();var s=c.createStatement()){s.execute(query);}}
    private static long conversation(String type,String name,boolean encrypted)throws Exception{try(var c=jdbc();var s=c.prepareStatement("INSERT INTO conversations(type,name,is_encrypted) VALUES (?,?,?) RETURNING id")){s.setString(1,type);s.setString(2,name);s.setBoolean(3,encrypted);try(var r=s.executeQuery()){r.next();return r.getLong(1);}}}
    private static long message(long conv,long sender,String content,String time)throws Exception{try(var c=jdbc();var s=c.prepareStatement("INSERT INTO messages(conversation_id,sender_id,content,created_at) VALUES (?,?,?,?::timestamptz) RETURNING id")){s.setLong(1,conv);s.setLong(2,sender);s.setString(3,content);s.setString(4,time);try(var r=s.executeQuery()){r.next();return r.getLong(1);}}}
    private static JsonObject p(Object... pairs){return RemoteChatData.data(pairs);}
    private ServerConnection actor()throws Exception{var c=client();assertTrue(login(c,"search_1","Pass@123").successful());return c;}
    private static JsonObject ok(ServerConnection c,String command,JsonObject payload)throws Exception{var reply=request(c,command,payload);assertTrue(reply.successful(),()->command+": "+reply.error());assertTrue(new GsonBuilder().serializeNulls().create().toJson(Packet.ok(reply.id(),reply.payload()).toJsonObject()).length()<=8192);return reply.payload();}
    private static JsonArray rows(JsonObject page){return page.getAsJsonArray("messages");}
    @Test void singleAllAndFiltersUseAndVietnamDatesCaseAndLiteralSubstring()throws Exception{
        try(var a=actor()){
            assertEquals(60,collect(a,"MESSAGE_SEARCH",p("conversationId",direct,"keyword","cà phê")).size());
            assertEquals(0,collect(a,"MESSAGE_SEARCH",p("conversationId",direct,"keyword","ca phe")).size());
            assertEquals(60,collect(a,"MESSAGE_SEARCH_ALL",p("keyword","%_")).size());
            assertEquals(1,collect(a,"MESSAGE_SEARCH_ALL",p("keyword","match","senderId",3,"fromDate","2026-01-03","toDate","2026-01-03")).size());
            var end=collect(a,"MESSAGE_SEARCH",p("conversationId",direct,"fromDate","2026-01-02","toDate","2026-01-02"));assertEquals(List.of(dayEnd),end);
            assertEquals(List.of(dayNext),collect(a,"MESSAGE_SEARCH",p("conversationId",direct,"fromDate","2026-01-03","toDate","2026-01-03")));
            assertEquals(List.of(groupHit),collect(a,"MESSAGE_SEARCH_ALL",p("senderId",3)));
            assertEquals("INVALID_REQUEST",request(a,"MESSAGE_SEARCH_ALL",p()).error().code());
            assertEquals("INVALID_REQUEST",request(a,"MESSAGE_SEARCH_ALL",p("fromDate","2026-02-30")).error().code());
            assertEquals("INVALID_REQUEST",request(a,"MESSAGE_SEARCH_ALL",p("fromDate","2026-02-02","toDate","2026-01-01")).error().code());
            sql("DELETE FROM friendships");sql("INSERT INTO blocks(blocker_id,blocked_id) VALUES (1,2)");
            assertTrue(collect(a,"MESSAGE_SEARCH",p("conversationId",direct,"keyword","needleold")).contains(old));
        }
    }
    @Test void stablePagesRevalidateAndExcludeHiddenRecalledEncryptedAndOtherGroups()throws Exception{
        try(var a=actor();var a2=actor()){
            var query=p("keyword","match","limit",3);var first=ok(a,"MESSAGE_SEARCH_ALL",query);List<Long> ids=new ArrayList<>();for(var r:rows(first))ids.add(r.getAsJsonObject().get("id").getAsLong());
            message(direct,2,"match newly committed","2027-01-01T00:00:00Z");
            sql("UPDATE messages SET recalled_at=now() WHERE id="+old);
            var page=first;while(!page.get("nextCursor").isJsonNull()){
                query.add("cursor",page.get("nextCursor"));page=ok(a,"MESSAGE_SEARCH_ALL",query);for(var r:rows(page))ids.add(r.getAsJsonObject().get("id").getAsLong());
            }
            assertEquals(88,ids.size());assertEquals(ids.size(),new HashSet<>(ids).size());assertFalse(ids.contains(old));assertFalse(ids.contains(deleted));assertFalse(ids.contains(recalled));assertFalse(ids.contains(cutoffHidden));
            assertEquals("INVALID_REQUEST",request(a2,"MESSAGE_SEARCH_ALL",p("keyword","match","cursor",first.get("nextCursor").getAsString())).error().code());
            assertEquals("INVALID_REQUEST",request(a,"MESSAGE_SEARCH_ALL",p("keyword","different","cursor",first.get("nextCursor").getAsString())).error().code());
            assertEquals("FORBIDDEN",request(a,"MESSAGE_SEARCH",p("conversationId",hidden,"keyword","match")).error().code());
            assertTrue(rows(ok(a,"MESSAGE_SEARCH",p("conversationId",encrypted,"keyword","match"))).isEmpty());
            assertEquals("FORBIDDEN",request(a,"MESSAGE_CONTEXT",p("conversationId",encrypted,"messageId",old)).error().code());
            for(int i=0;i<6;i++)message(direct,2,"bulk "+"\\\"".repeat(1400),"2026-01-05T00:00:00Z");
            var large=ok(a,"MESSAGE_SEARCH",p("conversationId",direct,"keyword","bulk","limit",50));assertTrue(rows(large).size()<6);assertEquals(6,collect(a,"MESSAGE_SEARCH",p("conversationId",direct,"keyword","bulk","limit",50)).size());
        }
    }
    @Test void senderFacetIncludesDepartedLockedAuthorsAndIsPaged()throws Exception{
        try(var a=actor()){
            List<Long> senders=new ArrayList<>();var q=p("limit",2);JsonObject page;
            do{page=ok(a,"MESSAGE_SEARCH_SENDERS",q);for(var e:page.getAsJsonArray("senders")){var s=e.getAsJsonObject();senders.add(s.get("id").getAsLong());if(s.get("id").getAsLong()==3)assertEquals("LOCKED",s.get("status").getAsString());}q.add("cursor",page.get("nextCursor"));}while(!page.get("nextCursor").isJsonNull());
            assertEquals(28,senders.size());assertTrue(senders.contains(3L));assertFalse(senders.contains(4L));assertEquals(28,new HashSet<>(senders).size());
            assertEquals(1,ok(a,"MESSAGE_SEARCH_SENDERS",p("keyword","onlygroup")).getAsJsonArray("senders").size());
        }
    }
    @Test void contextLoadsOldTargetAndRechecksChangesBeforeClickOrPaging()throws Exception{
        try(var a=actor()){
            var initial=ok(a,"MESSAGE_CONTEXT",p("conversationId",direct,"messageId",old+10,"limit",7));assertEquals(7,rows(initial).size());assertTrue(rows(initial).asList().stream().anyMatch(m->m.getAsJsonObject().get("id").getAsLong()==old+10));
            var before=ok(a,"MESSAGE_CONTEXT",p("conversationId",direct,"messageId",old+10,"beforeCursor",initial.get("beforeCursor").getAsString()));assertFalse(rows(before).isEmpty());
            var after=ok(a,"MESSAGE_CONTEXT",p("conversationId",direct,"messageId",old+10,"afterCursor",initial.get("afterCursor").getAsString()));assertFalse(rows(after).isEmpty());
            assertEquals("INVALID_REQUEST",request(a,"MESSAGE_CONTEXT",p("conversationId",direct,"messageId",old+10,"afterCursor",initial.get("beforeCursor").getAsString())).error().code());
            sql("INSERT INTO message_deletions(message_id,user_id) VALUES ("+old+",1)");assertEquals("NOT_FOUND",request(a,"MESSAGE_CONTEXT",p("conversationId",direct,"messageId",old)).error().code());
            sql("UPDATE messages SET recalled_at=now() WHERE id="+(old+10));assertEquals("NOT_FOUND",request(a,"MESSAGE_CONTEXT",p("conversationId",direct,"messageId",old+10,"beforeCursor",initial.get("beforeCursor").getAsString())).error().code());
            sql("UPDATE conversation_members SET left_at=now() WHERE conversation_id="+group+" AND user_id=1");assertEquals("FORBIDDEN",request(a,"MESSAGE_CONTEXT",p("conversationId",group,"messageId",groupHit)).error().code());
        }
    }
    @Test void guiSearchPagesJumpHighlightAndRefreshStaleResult()throws Exception{
        assertFalse(GraphicsEnvironment.isHeadless());ClientRuntime.enable(trustedContext,"localhost",server.port());ClientRuntime.call("LOGIN",ClientRuntime.data("username","search_1","password","Pass@123"));
        ChatPanel panel=edt(()->{var p=new ChatPanel(ClientRuntime.currentUser());var f=new JFrame("U10 search");f.setContentPane(p);f.setSize(1280,820);f.setVisible(true);p.openDirectChat(2);return p;});
        waitUi(()->thread(panel).size()==20);
        assertTrue(edt(()->thread(panel).stream().noneMatch(m->m.id()==old)),"Focus must start outside the latest history page");
        edt(()->{invoke(panel,"openSearchPanel");((JTextField)find(panel,"searchKeyword")).postActionEvent();assertTrue(((JLabel)field(field(panel,"searchUI"),"resultCount")).getText().contains("Nhập"));((JTextField)find(panel,"searchKeyword")).setText("match");((JTextField)find(panel,"searchKeyword")).postActionEvent();return null;});
        waitUi(()->find(panel,"searchResult_"+old)!=null||((JButton)find(panel,"searchMore")).isVisible());
        edt(()->{((JButton)find(panel,"searchMore")).doClick();return null;});
        waitUi(()->((JLabel)field(field(panel,"searchUI"),"resultCount")).getText().contains("40"));
        edt(()->{((JTextField)find(panel,"searchKeyword")).setText("needleold");((JTextField)find(panel,"searchKeyword")).postActionEvent();return null;});
        waitUi(()->find(panel,"searchResult_"+old)!=null);edt(()->{((JButton)find(panel,"searchResult_"+old)).doClick();return null;});
        waitUi(()->Objects.equals(field(panel,"highlightedMessage"),old)&&find(panel,"focusedMessage_"+old)!=null);
        edt(()->{var row=find(panel,"focusedMessage_"+old);var scroll=(JScrollPane)field(panel,"messageScroll");assertTrue(row.getBounds().intersects(scroll.getViewport().getViewRect()));capture(panel,"old-target");invoke(panel,"refresh",new Class[]{boolean.class,boolean.class},true,false);return null;});
        Thread.sleep(1800);assertEquals(old,edt(()->field(panel,"contextFocus")));
        edt(()->{((JTextField)find(panel,"searchKeyword")).setText("");((JTextField)find(panel,"searchFrom")).setText("2026-01-02");((JTextField)find(panel,"searchTo")).setText("2026-01-02");((JButton)find(panel,"searchSubmit")).doClick();return null;});
        waitUi(()->find(panel,"searchResult_"+dayEnd)!=null&&find(panel,"searchResult_"+dayNext)==null);
        edt(()->{((JTextField)find(panel,"searchFrom")).setText("");((JTextField)find(panel,"searchTo")).setText("");return null;});
        // Fetch the sender facet for the broader scope, then search using only that filter.
        edt(()->{((JTextField)find(panel,"searchKeyword")).setText("match");((JButton)find(panel,"searchSubmit")).doClick();return null;});
        waitUi(()->((JComboBox<?>)find(panel,"searchSender")).getItemCount()>=3);
        edt(()->{var combo=(JComboBox<?>)find(panel,"searchSender");for(int i=0;i<combo.getItemCount();i++)if(combo.getItemAt(i).toString().contains("@search_2"))combo.setSelectedIndex(i);((JTextField)find(panel,"searchKeyword")).setText("");((JButton)find(panel,"searchSubmit")).doClick();return null;});
        waitUi(()->((JLabel)field(field(panel,"searchUI"),"resultCount")).getText().contains("20"));
        edt(()->{((JComboBox<?>)find(panel,"searchSender")).setSelectedIndex(0);return null;});
        edt(()->{((JComboBox<?>)find(panel,"searchScope")).setSelectedIndex(1);((JTextField)find(panel,"searchKeyword")).setText("onlygroup");((JTextField)find(panel,"searchKeyword")).postActionEvent();return null;});
        waitUi(()->find(panel,"searchResult_"+groupHit)!=null);
        edt(()->{((JButton)find(panel,"searchResult_"+groupHit)).doClick();return null;});
        waitUi(()->Objects.equals(field(panel,"selectedId"),group)&&Objects.equals(field(panel,"highlightedMessage"),groupHit));
        // Lose only the mutation event: clicking a stale hit must rely on server revalidation.
        application.chatEventSink((user,event,excluded)->event.event().equals("MESSAGES_DELETED")?0:server.sendEventToUser(user,event,excluded));
        try(var a=actor()){var q=p("conversationId",group);var ids=new JsonArray();ids.add(groupHit);q.add("messageIds",ids);ok(a,"MESSAGE_DELETE_FOR_ME",q);}
        edt(()->{((JButton)find(panel,"searchResult_"+groupHit)).doClick();return null;});
        waitUi(()->find(panel,"searchResult_"+groupHit)==null&&((JTextArea)field(field(panel,"searchUI"),"notice")).getText().contains("không còn"));
    }
    private List<Long> collect(ServerConnection c,String command,JsonObject p)throws Exception{List<Long> ids=new ArrayList<>();JsonObject page;do{page=ok(c,command,p);for(var row:rows(page))ids.add(row.getAsJsonObject().get("id").getAsLong());p.add("cursor",page.get("nextCursor"));}while(!page.get("nextCursor").isJsonNull());return ids;}
    private static Object field(Object o,String name){try{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new IllegalStateException(e);}}
    private static List<ChatBUS.ThreadMessage> thread(ChatPanel p){return (List<ChatBUS.ThreadMessage>)field(p,"displayedMessages");}
    private static Component find(Component c,String name){if(name.equals(c.getName()))return c;if(c instanceof Container p)for(var child:p.getComponents()){var v=find(child,name);if(v!=null)return v;}return null;}
    private static void invoke(Object o,String name){invoke(o,name,new Class[]{});}
    private static void invoke(Object o,String name,Class<?>[] args,Object... values){try{var m=o.getClass().getDeclaredMethod(name,args);m.setAccessible(true);m.invoke(o,values);}catch(Exception e){throw new IllegalStateException(e);}}
    private static <T>T edt(Callable<T> work)throws Exception{var f=new FutureTask<T>(work);SwingUtilities.invokeAndWait(f);return f.get(2,TimeUnit.SECONDS);}
    private static void waitUi(BooleanSupplier condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);while(System.nanoTime()<end){if(edt(condition::getAsBoolean))return;Thread.sleep(30);}fail("Search Swing timeout");}
    private static void capture(JPanel p,String name)throws Exception{Path dir=Path.of("target/search-ui");Files.createDirectories(dir);var image=new BufferedImage(p.getWidth(),p.getHeight(),BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();p.printAll(g);g.dispose();javax.imageio.ImageIO.write(image,"png",dir.resolve(name+".png").toFile());}
}
