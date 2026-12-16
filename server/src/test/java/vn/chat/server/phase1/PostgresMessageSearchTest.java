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
    @Test void stablePagesExcludeHiddenRecalledAndOtherGroupsButIncludeLegacyPlaintext()throws Exception{
        try(var a=actor();var a2=actor()){
            var query=p("keyword","match","limit",3);var first=ok(a,"MESSAGE_SEARCH_ALL",query);List<Long> ids=new ArrayList<>();for(var r:rows(first))ids.add(r.getAsJsonObject().get("id").getAsLong());
            message(direct,2,"match newly committed","2027-01-01T00:00:00Z");
            sql("UPDATE messages SET recalled_at=now() WHERE id="+old);
            var page=first;while(!page.get("nextCursor").isJsonNull()){
                query.add("cursor",page.get("nextCursor"));page=ok(a,"MESSAGE_SEARCH_ALL",query);for(var r:rows(page))ids.add(r.getAsJsonObject().get("id").getAsLong());
            }
            assertEquals(89,ids.size());assertEquals(ids.size(),new HashSet<>(ids).size());assertFalse(ids.contains(old));assertFalse(ids.contains(deleted));assertFalse(ids.contains(recalled));assertFalse(ids.contains(cutoffHidden));
            assertEquals("INVALID_REQUEST",request(a2,"MESSAGE_SEARCH_ALL",p("keyword","match","cursor",first.get("nextCursor").getAsString())).error().code());
            assertEquals("INVALID_REQUEST",request(a,"MESSAGE_SEARCH_ALL",p("keyword","different","cursor",first.get("nextCursor").getAsString())).error().code());
            assertEquals("FORBIDDEN",request(a,"MESSAGE_SEARCH",p("conversationId",hidden,"keyword","match")).error().code());
            var legacy=rows(ok(a,"MESSAGE_SEARCH",p("conversationId",encrypted,"keyword","match")));assertEquals(1,legacy.size());assertEquals("match legacy plaintext",legacy.get(0).getAsJsonObject().get("content").getAsString());
            assertEquals(1,rows(ok(a,"MESSAGE_CONTEXT",p("conversationId",encrypted,"messageId",legacy.get(0).getAsJsonObject().get("id").getAsLong()))).size());
            assertEquals("NOT_FOUND",request(a,"MESSAGE_CONTEXT",p("conversationId",encrypted,"messageId",old)).error().code());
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
    @Test void groupSenderFilterPinsSelfEvenWithoutOwnMessagesAndCentersRow()throws Exception{
        vn.chat.common.ui.AppTheme.setup();ClientRuntime.enable(trustedContext,"localhost",server.port());ClientRuntime.call("LOGIN",ClientRuntime.data("username","search_1","password","Pass@123"));
        ChatPanel panel=edt(()->{var p=new ChatPanel(ClientRuntime.currentUser());var f=new JFrame("Group sender filter");f.setContentPane(p);f.setSize(1280,820);f.setVisible(true);invoke(p,"selectConversation",new Class[]{long.class},group);return p;});
        waitUi(()->Objects.equals(field(panel,"selectedId"),group)&&!thread(panel).isEmpty());
        edt(()->{invoke(panel,"openSearchPanel");return null;});
        waitUi(()->((DefaultComboBoxModel<?>)field(field(panel,"searchUI"),"sender")).getSize()>2);
        edt(()->{
            ((JButton)find(panel,"searchSender")).doClick();JList choices=(JList)findAny(panel,"searchSenderChoices");int self=0;for(int i=0;i<choices.getModel().getSize();i++)if(Objects.equals(field(choices.getModel().getElementAt(i),"id"),1L))self++;assertEquals(1,self);Object first=choices.getModel().getElementAt(0);assertEquals(1L,field(first,"id"));
            JPanel row=(JPanel)choices.getCellRenderer().getListCellRendererComponent(choices,first,0,false,false);row.setSize(280,42);layoutTree(row);Container box=(Container)((BorderLayout)row.getLayout()).getLayoutComponent(BorderLayout.WEST);Component avatar=box.getComponent(0),label=((BorderLayout)row.getLayout()).getLayoutComponent(BorderLayout.CENTER);Rectangle a=SwingUtilities.convertRectangle(avatar.getParent(),avatar.getBounds(),row);assertEquals(21,a.getCenterY(),0.5);assertEquals(21,label.getBounds().getCenterY(),0.5);assertEquals("Bạn",((JLabel)label).getText());
            capture(panel,"group-sender-self");choices.setSelectedIndex(0);((JTextField)findAny(panel,"searchSenderFind")).postActionEvent();return null;
        });
        waitUi(()->{var criteria=(JsonObject)field(field(panel,"searchUI"),"activeCriteria");return criteria!=null&&criteria.has("senderId")&&criteria.get("senderId").getAsLong()==1;});
    }
    @Test void guiSearchPagesJumpHighlightAndRefreshStaleResult()throws Exception{
        vn.chat.common.ui.AppTheme.setup();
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
        edt(()->{var row=find(panel,"focusedMessage_"+old);var scroll=(JScrollPane)field(panel,"messageScroll");assertTrue(row.getBounds().intersects(scroll.getViewport().getViewRect()),"Focused row must be in viewport: "+row.getBounds()+" / "+scroll.getViewport().getViewRect());capture(panel,"old-target");invoke(panel,"refresh",new Class[]{boolean.class,boolean.class},true,false);return null;});
        Thread.sleep(1800);assertEquals(old,edt(()->field(panel,"contextFocus")));
        edt(()->{
            ((JButton)find(panel,"searchDateFilter")).doClick();((JTextField)findAny(panel,"searchFrom")).setText("2025-01-01");
            invoke(field(panel,"searchUI"),"hideFilters");assertEquals("",field(field(panel,"searchUI"),"appliedFrom"));assertNotNull(find(panel,"searchResult_"+old));
            ((JButton)find(panel,"searchDateFilter")).doClick();assertEquals("",((JTextField)findAny(panel,"searchFrom")).getText());invoke(field(panel,"searchUI"),"hideFilters");return null;
        });
        edt(()->{((JTextField)find(panel,"searchKeyword")).setText("");((JButton)find(panel,"searchDateFilter")).doClick();((JTextField)findAny(panel,"searchFrom")).setText("2026-01-02");((JTextField)findAny(panel,"searchTo")).setText("2026-01-02");capture(panel,"date-filter-popover");((JButton)findAny(panel,"searchFromCalendar")).doClick();capture(panel,"date-calendar-popover");assertTrue(findAny(panel,"searchCalendarDone").getHeight()>=28,"Calendar action must not be clipped");((JButton)findAny(panel,"searchCalendarDone")).doClick();((JButton)findAny(panel,"searchDateSuggestions")).doClick();capture(panel,"date-suggestions-popover");((JButton)findAny(panel,"searchDateRange")).doClick();((JButton)findAny(panel,"searchDateApply")).doClick();return null;});
        waitUi(()->find(panel,"searchResult_"+dayEnd)!=null&&find(panel,"searchResult_"+dayNext)==null);
        edt(()->{((JButton)find(panel,"searchDateFilter")).doClick();((JButton)findAny(panel,"searchDateClear")).doClick();return null;});
        // Fetch the sender facet for the broader scope, then search using only that filter.
        edt(()->{((JTextField)find(panel,"searchKeyword")).setText("match");((JButton)find(panel,"searchSubmit")).doClick();return null;});
        waitUi(()->((DefaultComboBoxModel<?>)field(field(panel,"searchUI"),"sender")).getSize()>=3&&((JButton)find(panel,"searchSender")).isShowing());
        edt(()->{((JButton)find(panel,"searchSender")).doClick();capture(panel,"sender-filter-all");var input=(JTextField)findAny(panel,"searchSenderFind");input.setText("search_2");assertEquals(1,((JList<?>)findAny(panel,"searchSenderChoices")).getModel().getSize());capture(panel,"sender-filter-popover");input.postActionEvent();((JTextField)find(panel,"searchKeyword")).setText("");((JButton)find(panel,"searchSubmit")).doClick();return null;});
        waitUi(()->((JLabel)field(field(panel,"searchUI"),"resultCount")).getText().contains("20"));
        edt(()->{((JButton)find(panel,"searchSender")).doClick();((JButton)findAny(panel,"searchAllSenders")).doClick();return null;});
        edt(()->{assertNull(find(panel,"searchScope"));invoke(panel,"closeSearchPanel");((JTextField)find(panel,"conversationSearch")).setText("onlygroup");((JButton)find(panel,"globalTabMessages")).doClick();return null;});
        waitUi(()->find(panel,"globalMessageConversation_"+group)!=null);
        edt(()->{((JButton)find(panel,"globalMessageConversation_"+group)).doClick();return null;});
        waitUi(()->find(panel,"searchResult_"+groupHit)!=null);
        edt(()->{((JButton)find(panel,"searchResult_"+groupHit)).doClick();return null;});
        waitUi(()->Objects.equals(field(panel,"selectedId"),group)&&Objects.equals(field(panel,"highlightedMessage"),groupHit));
        // Lose only the mutation event: clicking a stale hit must rely on server revalidation.
        application.chatEventSink((user,event,excluded)->event.event().equals("MESSAGES_DELETED")?0:server.sendEventToUser(user,event,excluded));
        try(var a=actor()){var q=p("conversationId",group);var ids=new JsonArray();ids.add(groupHit);q.add("messageIds",ids);ok(a,"MESSAGE_DELETE_FOR_ME",q);}
        edt(()->{((JButton)find(panel,"searchResult_"+groupHit)).doClick();return null;});
        waitUi(()->find(panel,"searchResult_"+groupHit)==null&&((JTextArea)field(field(panel,"searchUI"),"notice")).getText().contains("không còn"));
    }
    @Test void globalNamesAndMessagesAreSeparateFromFixedConversationPanel()throws Exception{
        sql("UPDATE conversations SET name='Người 2 nhóm' WHERE id="+group);
        ClientRuntime.enable(trustedContext,"localhost",server.port());ClientRuntime.call("LOGIN",ClientRuntime.data("username","search_1","password","Pass@123"));
        var delegate=new vn.chat.server.net.Dispatcher();vn.chat.server.handler.chat.MessageSearchService.register(delegate);
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        application.dispatcher().registerAuthenticated("MESSAGE_SEARCH_ALL",(ctx,request)->{calls.incrementAndGet();return delegate.dispatch(ctx,request);});
        ChatPanel panel=edt(()->{var p=new ChatPanel(ClientRuntime.currentUser());var f=new JFrame("Search four tabs");f.setContentPane(p);f.setSize(1500,860);f.setVisible(true);p.openDirectChat(2);return p;});
        waitUi(()->thread(panel).size()==20);
        edt(()->{var input=(JTextField)find(panel,"conversationSearch");assertEquals("Tìm người, nhóm, tin nhắn",input.getClientProperty("JTextField.placeholderText"));input.setText("Người 2");return null;});
        waitUi(()->find(panel,"globalConversation_"+direct)!=null&&find(panel,"globalConversation_"+group)!=null);
        assertEquals(0,calls.get(),"Default name search must not call message search");
        edt(()->{assertEquals(0,field(field(panel,"globalSearch"),"tab"));capture(panel,"style-all");((JButton)find(panel,"globalTabPeople")).doClick();assertNotNull(find(panel,"globalConversation_"+direct));assertNull(find(panel,"globalConversation_"+group));capture(panel,"style-people");((JButton)find(panel,"globalTabGroups")).doClick();assertNull(find(panel,"globalConversation_"+direct));assertNotNull(find(panel,"globalConversation_"+group));capture(panel,"style-groups");((JButton)find(panel,"globalTabAll")).doClick();return null;});
        assertEquals(0,calls.get());
        edt(()->{((JTextField)find(panel,"conversationSearch")).setText("onlygroup");((JButton)find(panel,"globalTabMessages")).doClick();return null;});
        waitUi(()->find(panel,"globalMessageConversation_"+group)!=null);
        assertEquals(1,calls.get());
        edt(()->{var row=(JButton)find(panel,"globalMessageConversation_"+group);assertTrue(row.getText().contains("1 tin nhắn trùng khớp"));assertNull(find(panel,"searchResult_"+groupHit));row.doClick();return null;});
        waitUi(()->find(panel,"searchResult_"+groupHit)!=null&&find(panel,"messageSearch").getWidth()>=300);
        edt(()->{assertEquals(group,field(panel,"selectedId"));assertEquals("onlygroup",((JTextField)find(panel,"searchKeyword")).getText());assertNull(find(panel,"searchScope"));assertTrue(((JPanel)field(panel,"conversationPane")).isShowing());((JButton)find(panel,"searchResult_"+groupHit)).doClick();return null;});
        waitUi(()->Objects.equals(field(panel,"highlightedMessage"),groupHit));
        edt(()->{invoke(panel,"closeSearchPanel");assertEquals(group,field(panel,"selectedId"));assertEquals(groupHit,field(panel,"highlightedMessage"));((JTextField)find(panel,"conversationSearch")).setText("onlygroup");((JTextField)find(panel,"conversationSearch")).setText("needleold");return null;});
        waitUi(()->find(panel,"globalMessageConversation_"+direct)!=null);
        assertNull(edt(()->find(panel,"globalMessageConversation_"+group)));
        edt(()->{((JButton)find(panel,"globalMessageConversation_"+direct)).doClick();return null;});
        waitUi(()->find(panel,"searchResult_"+old)!=null);
        edt(()->{((JButton)find(panel,"searchResult_"+old)).doClick();return null;});
        waitUi(()->Objects.equals(field(panel,"highlightedMessage"),old)&&find(panel,"focusedMessage_"+old)!=null);
        edt(()->{var row=find(panel,"focusedMessage_"+old);var scroll=(JScrollPane)field(panel,"messageScroll");assertTrue(row.getBounds().intersects(scroll.getViewport().getViewRect()),"Focused row must be in viewport: "+row.getBounds()+" / "+scroll.getViewport().getViewRect());assertTrue(((JPanel)field(panel,"content")).getWidth()>300,"Chat area must retain width");capture(panel,"four-tabs-counts-details");assertTrue(((JTextArea)field(field(panel,"searchUI"),"notice")).getWidth()<=find(panel,"messageSearch").getWidth()-20,"Notice must fit search panel");((JButton)find(panel,"searchClear")).doClick();assertEquals("",((JTextField)find(panel,"searchKeyword")).getText());invoke(panel,"closeSearchPanel");assertEquals(direct,field(panel,"selectedId"));assertEquals(old,field(panel,"highlightedMessage"));return null;});
    }
    @Test void groupedCountsUseAuthorizedSnapshotAndRevalidateWithoutIncludingNewMessages()throws Exception{
        try(var a=actor();var other=actor()){
            var q=p("keyword","match","groupByConversation",true,"limit",1);
            var first=ok(a,"MESSAGE_SEARCH_ALL",q);var directRow=first.getAsJsonArray("conversations").get(0).getAsJsonObject();
            assertEquals(direct,directRow.get("conversationId").getAsLong());assertEquals(63,directRow.get("matchCount").getAsLong());
            String cursor=first.get("nextCursor").getAsString();
            assertEquals("INVALID_REQUEST",request(other,"MESSAGE_SEARCH_ALL",p("keyword","match","groupByConversation",true,"cursor",cursor)).error().code());
            assertEquals("INVALID_REQUEST",request(a,"MESSAGE_SEARCH_ALL",p("keyword","different","groupByConversation",true,"cursor",cursor)).error().code());
            message(group,2,"match new must not increase snapshot count","2027-01-01T00:00:00Z");
            sql("UPDATE messages SET recalled_at=now() WHERE id="+groupHit);
            q.addProperty("cursor",cursor);var second=ok(a,"MESSAGE_SEARCH_ALL",q);var groupRow=second.getAsJsonArray("conversations").get(0).getAsJsonObject();
            assertEquals(group,groupRow.get("conversationId").getAsLong());assertEquals(25,groupRow.get("matchCount").getAsLong());
            q.add("cursor",second.get("nextCursor"));sql("UPDATE conversation_members SET left_at=now() WHERE user_id=1 AND conversation_id="+encrypted);
            var last=ok(a,"MESSAGE_SEARCH_ALL",q);assertTrue(last.getAsJsonArray("conversations").isEmpty());assertTrue(last.get("nextCursor").isJsonNull());
            assertEquals("INVALID_REQUEST",request(a,"MESSAGE_SEARCH",p("conversationId",direct,"keyword","match","groupByConversation",true)).error().code());
        }
    }
    private List<Long> collect(ServerConnection c,String command,JsonObject p)throws Exception{List<Long> ids=new ArrayList<>();JsonObject page;do{page=ok(c,command,p);for(var row:rows(page))ids.add(row.getAsJsonObject().get("id").getAsLong());p.add("cursor",page.get("nextCursor"));}while(!page.get("nextCursor").isJsonNull());return ids;}
    private static Object field(Object o,String name){try{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new IllegalStateException(e);}}
    private static List<ChatBUS.ThreadMessage> thread(ChatPanel p){return (List<ChatBUS.ThreadMessage>)field(p,"displayedMessages");}
    private static Component findAny(Component panel,String name){var result=find(panel,name);if(result!=null)return result;for(Window window:Window.getWindows())if(window.isShowing()){result=find(window,name);if(result!=null)return result;}return null;}
    private static Component find(Component c,String name){if(name.equals(c.getName()))return c;if(c instanceof Container p)for(var child:p.getComponents()){var v=find(child,name);if(v!=null)return v;}return null;}
    private static void invoke(Object o,String name){invoke(o,name,new Class[]{});}
    private static void invoke(Object o,String name,Class<?>[] args,Object... values){try{var m=o.getClass().getDeclaredMethod(name,args);m.setAccessible(true);m.invoke(o,values);}catch(Exception e){throw new IllegalStateException(e);}}
    private static <T>T edt(Callable<T> work)throws Exception{var f=new FutureTask<T>(work);SwingUtilities.invokeAndWait(f);return f.get(2,TimeUnit.SECONDS);}
    private static void waitUi(BooleanSupplier condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);while(System.nanoTime()<end){if(edt(condition::getAsBoolean))return;Thread.sleep(30);}fail("Search Swing timeout");}
    private static void layoutTree(Container parent){parent.doLayout();for(Component child:parent.getComponents())if(child instanceof Container nested)layoutTree(nested);}
    private static void simpleViewports(Component component,Map<JViewport,Integer> modes){if(component instanceof JViewport view){modes.put(view,view.getScrollMode());view.setScrollMode(JViewport.SIMPLE_SCROLL_MODE);}if(component instanceof Container parent)for(var child:parent.getComponents())simpleViewports(child,modes);}
    private static void capture(JPanel p,String name)throws Exception{Path dir=Path.of("target/search-ui");Files.createDirectories(dir);SwingUtilities.getWindowAncestor(p).validate();JRootPane root=SwingUtilities.getRootPane(p);layoutTree(root);var image=new BufferedImage(root.getWidth(),root.getHeight(),BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();Map<JViewport,Integer> modes=new IdentityHashMap<>();simpleViewports(root,modes);try{root.printAll(g);}finally{modes.forEach(JViewport::setScrollMode);g.dispose();}for(String popupName:List.of("senderPopup","datePopup")){Object value=field(field(p,"searchUI"),popupName);if(value instanceof JPopupMenu popup&&popup.isShowing()){layoutTree(popup);Point origin=popup.getLocationOnScreen(),base=root.getLocationOnScreen();var overlay=image.createGraphics();Map<JViewport,Integer> popupModes=new IdentityHashMap<>();simpleViewports(popup,popupModes);try{overlay.translate(origin.x-base.x,origin.y-base.y);popup.printAll(overlay);}finally{popupModes.forEach(JViewport::setScrollMode);overlay.dispose();}}}javax.imageio.ImageIO.write(image,"png",dir.resolve(name+".png").toFile());}
}
