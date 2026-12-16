package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.server.handler.chat.ChatReadService;
import vn.chat.server.net.Dispatcher;
import vn.chat.user.bus.ChatBUS;
import vn.chat.user.gui.chat.ChatPanel;
import vn.chat.user.net.*;
import javax.swing.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresChatOpeningTest extends PostgresServerSupport {
    private JFrame window;
    @BeforeEach void fixture()throws Exception{PostgresMessageSendTest.sql("DELETE FROM conversations");}
    @AfterEach void cleanup()throws Exception{if(window!=null)SwingUtilities.invokeAndWait(window::dispose);ClientRuntime.disable();}
    private void login(){ClientRuntime.enable(trustedContext,"localhost",server.port());ClientRuntime.call("LOGIN",ClientRuntime.data("username","nguyenvana","password","Pass@123"));}
    @Test void sendTimeoutReconcilesWithoutResendingMutation()throws Exception{
        login();var data=new RemoteChatData();long conversation=data.open(2,3).getId();data.send(conversation,2,"seed");
        ChatPanel panel=edt(()->{window=new JFrame();var p=new ChatPanel(ClientRuntime.currentUser());window.add(p);window.setSize(1200,800);window.setVisible(true);invoke(p,"selectConversation",conversation);return p;});await(()->edt(()->!(Boolean)field(panel,"refreshing")&&!((List<?>)field(panel,"displayedMessages")).isEmpty()));
        var service=new vn.chat.server.handler.chat.MessageSendService((vn.chat.server.net.EventRouter)field(application,"chatEvents"));CountDownLatch committed=new CountDownLatch(1),release=new CountDownLatch(1);AtomicInteger writes=new AtomicInteger();
        application.dispatcher().registerAuthenticated("MESSAGE_SEND",(ctx,req)->{writes.incrementAndGet();var response=service.handle(ctx,req);committed.countDown();assertTrue(release.await(18,TimeUnit.SECONDS));return response;});
        try{
            edt(()->{((javax.swing.text.JTextComponent)field(panel,"composer")).setText("commit but delayed reply");invokeNoArgs(panel,"sendRemote");return null;});assertTrue(committed.await(3,TimeUnit.SECONDS));
            Thread.sleep(10500);await(()->edt(()->!(Boolean)field(panel,"sending")));assertFalse(edt(()->((String)field(panel,"sendError")).isBlank()));assertEquals("commit but delayed reply",edt(()->((javax.swing.text.JTextComponent)field(panel,"composer")).getText()));release.countDown();
            await(()->edt(()->((List<ChatBUS.ThreadMessage>)field(panel,"displayedMessages")).stream().anyMatch(m->m.id()>0&&m.content().equals("commit but delayed reply"))));
            edt(()->{((javax.swing.text.JTextComponent)field(panel,"composer")).setText("commit but delayed reply");invokeNoArgs(panel,"sendRemote");return null;});assertEquals(1,writes.get());assertEquals(1,PostgresMessageSendTest.scalar("SELECT count(*) FROM messages WHERE content='commit but delayed reply'"));
        }finally{release.countDown();}
    }
    @Test void optimisticSendAndIncomingEventPaintWhileSendReplyIsBlockedWithoutHistoryReload()throws Exception{
        login();var data=new RemoteChatData();long conversation=data.open(2,3).getId();data.send(conversation,2,"seed");
        ChatPanel panel=edt(()->{window=new JFrame();var p=new ChatPanel(ClientRuntime.currentUser());window.add(p);window.setSize(1200,800);window.setVisible(true);invoke(p,"selectConversation",conversation);return p;});
        await(()->edt(()->!(Boolean)field(panel,"refreshing")&&((List<?>)field(panel,"displayedMessages")).size()==1));
        var service=new vn.chat.server.handler.chat.MessageSendService((vn.chat.server.net.EventRouter)field(application,"chatEvents"));var entered=new CountDownLatch(1);var release=new CountDownLatch(1);AtomicInteger sends=new AtomicInteger(),reads=new AtomicInteger();
        Dispatcher delegate=new Dispatcher();ChatReadService.register(delegate);application.dispatcher().registerAuthenticated("MESSAGE_LIST",(ctx,req)->{if(req.payload().has("conversationId")&&!req.payload().has("receiptsMessageIds"))reads.incrementAndGet();return delegate.dispatch(ctx,req);});
        application.dispatcher().registerAuthenticated("MESSAGE_SEND",(ctx,req)->{var response=service.handle(ctx,req);if(ctx.userId()==2){sends.incrementAndGet();entered.countDown();assertTrue(release.await(8,TimeUnit.SECONDS));}return response;});
        try(var b=client()){
            assertTrue(login(b,"tranthib","Pass@123").successful());
            edt(()->{((javax.swing.text.JTextComponent)field(panel,"composer")).setText("instant optimistic");invokeNoArgs(panel,"sendRemote");assertTrue(((List<ChatBUS.ThreadMessage>)field(panel,"displayedMessages")).stream().anyMatch(m->m.id()<0&&m.content().equals("instant optimistic")));return null;});
            assertTrue(entered.await(3,TimeUnit.SECONDS));assertEquals(1,sends.get());edt(()->{((javax.swing.text.JTextComponent)field(panel,"composer")).setText("next draft");return null;});
            assertTrue(request(b,"MESSAGE_SEND",RemoteChatData.data("conversationId",conversation,"content","B during held response")).successful());
            await(()->edt(()->((List<ChatBUS.ThreadMessage>)field(panel,"displayedMessages")).stream().anyMatch(m->m.content().equals("B during held response"))));
            release.countDown();await(()->edt(()->!(Boolean)field(panel,"sending")));
            assertEquals(1,edt(()->((List<ChatBUS.ThreadMessage>)field(panel,"displayedMessages")).stream().filter(m->m.content().equals("instant optimistic")).count()));
            assertEquals("next draft",edt(()->((javax.swing.text.JTextComponent)field(panel,"composer")).getText()));assertEquals(0,reads.get(),"Normal response/event must not issue history reloads");
        }finally{release.countDown();}
    }
    @Test void receiptNamesComeFromServerForDirectAndPastGroupRecipients()throws Exception{
        login();var data=new RemoteChatData();long direct=data.open(2,3).getId();data.send(direct,2,"receipt identity");
        var directMessage=data.history(direct,2,null).messages().get(0);
        var expected=new java.util.HashMap<Long,String>();try(var c=jdbc();var s=c.createStatement();var rows=s.executeQuery("SELECT id,coalesce(nullif(full_name,''),username) FROM users WHERE id IN(3,4)")){while(rows.next())expected.put(rows.getLong(1),rows.getString(2));}
        assertEquals(expected.get(3L),data.receipts(direct,directMessage.id(),2).get(0).name());
        assertEquals(expected.get(3L),data.loadReceipts(direct,2,List.of(directMessage)).get(0).receipts().get(0).name());
        PostgresMessageSendTest.sql("INSERT INTO conversations(type,name) VALUES('GROUP','Receipt names fixture')");long group=PostgresMessageSendTest.scalar("SELECT max(id) FROM conversations WHERE type='GROUP'");
        PostgresMessageSendTest.sql("INSERT INTO conversation_members(conversation_id,user_id) VALUES("+group+",2),("+group+",3),("+group+",4)");
        ClientRuntime.call("MESSAGE_SEND",RemoteChatData.data("conversationId",group,"content","group receipt identity"));
        PostgresMessageSendTest.sql("UPDATE users SET status='LOCKED' WHERE id=3");PostgresMessageSendTest.sql("UPDATE conversation_members SET left_at=now() WHERE conversation_id="+group+" AND user_id=4");
        var message=data.history(group,2,null).messages().get(0);
        for(var receipt:data.loadReceipts(group,2,List.of(message)).get(0).receipts())assertEquals(expected.get(receipt.recipientId()),receipt.name());
        assertEquals(2,data.receipts(group,message.id(),2).size());for(var receipt:data.receipts(group,message.id(),2))assertEquals(expected.get(receipt.recipientId()),receipt.name());
    }
    @Test void temporaryDirectOpensWithoutListRowRestoresDraftAndPromotesAfterSend()throws Exception{
        login();var user=new vn.chat.common.model.User();user.setId(2L);
        ChatPanel panel=edt(()->{window=new JFrame();var p=new ChatPanel(user);window.add(p);window.setSize(1100,700);window.setVisible(true);return p;});
        var bus=(ChatBUS)field(panel,"chatBUS");long id=bus.openDirectConversation(2,3).getId();
        edt(()->{invoke(panel,"selectConversation",id);return null;});
        await(()->edt(()->!(Boolean)field(panel,"refreshing")&&!(Boolean)field(panel,"threadLoading")));
        assertEquals(id,edt(()->(Long)field(panel,"selectedId")));
        assertTrue(edt(()->((java.util.List<?>)field(panel,"allItems")).isEmpty()));
        assertTrue(edt(()->((javax.swing.text.JTextComponent)field(panel,"composer")).isEnabled()));
        edt(()->{((javax.swing.text.JTextComponent)field(panel,"composer")).setText("draft survives");panel.setVisible(false);return null;});
        assertNull(edt(()->field(panel,"selectedId")));
        bus.openDirectConversation(2,3);
        edt(()->{panel.setVisible(true);invoke(panel,"selectConversation",id);return null;});
        await(()->edt(()->!(Boolean)field(panel,"refreshing")&&!(Boolean)field(panel,"threadLoading")));
        assertEquals("draft survives",edt(()->((javax.swing.text.JTextComponent)field(panel,"composer")).getText()));
        bus.sendMessage(id,2,"first GUI conversation message");
        edt(()->{invokeRefresh(panel);return null;});
        await(()->edt(()->((java.util.List<?>)field(panel,"allItems")).size()==1&&field(panel,"temporaryConversation")==null));
        edt(()->{invokeNoArgs(panel,"dismissTemporaryConversation");return null;});
        assertEquals(id,edt(()->(Long)field(panel,"selectedId")));
    }
    @Test void startupListIsSharedAndVisibleBeforeBlockedBacklog()throws Exception{
        Dispatcher delegate=new Dispatcher();ChatReadService.register(delegate);
        CountDownLatch listEntered=new CountDownLatch(1),releaseList=new CountDownLatch(1),pendingEntered=new CountDownLatch(1),releasePending=new CountDownLatch(1);
        AtomicInteger lists=new AtomicInteger();
        application.dispatcher().registerAuthenticated("CONVERSATION_LIST",(ctx,req)->{lists.incrementAndGet();listEntered.countDown();assertTrue(releaseList.await(6,TimeUnit.SECONDS));return delegate.dispatch(ctx,req);});
        application.dispatcher().registerAuthenticated("MESSAGE_LIST",(ctx,req)->{pendingEntered.countDown();assertTrue(releasePending.await(6,TimeUnit.SECONDS));return delegate.dispatch(ctx,req);});
        try{
            login();assertTrue(listEntered.await(3,TimeUnit.SECONDS));assertEquals(1,pendingEntered.getCount(),"Backlog must not start before list response");
            ChatPanel panel=edt(()->{var p=new ChatPanel(ClientRuntime.currentUser());window=new JFrame("Startup regression");window.setContentPane(p);window.setSize(1200,800);window.setVisible(true);return p;});
            releaseList.countDown();assertTrue(pendingEntered.await(5,TimeUnit.SECONDS));
            await(()->edt(()->(Boolean)field(panel,"conversationListLoaded")));
            assertEquals(1,lists.get(),"First screen must consume the startup result, not issue a second list request");
            assertFalse(edt(()->((JLabel)field(panel,"serverError")).isVisible()),"A blocked background sync cannot turn a loaded list into a failure");
        }finally{releaseList.countDown();releasePending.countDown();}
    }
    @Test void startupSnapshotIsDiscardedAfterSendBeforeFirstScreenLoads()throws Exception{
        try(var a=client()){
            assertTrue(login(a,"nguyenvana","Pass@123").successful());
            var opened=request(a,"CONVERSATION_OPEN_DIRECT",RemoteChatData.data("targetId",3));assertTrue(opened.successful());long conversation=opened.payload().getAsJsonObject("conversation").get("id").getAsLong();
            Dispatcher delegate=new Dispatcher();ChatReadService.register(delegate);CountDownLatch projected=new CountDownLatch(1);
            application.dispatcher().registerAuthenticated("CONVERSATION_LIST",(ctx,req)->{var result=delegate.dispatch(ctx,req);projected.countDown();return result;});
            login();assertTrue(projected.await(4,TimeUnit.SECONDS));
            ClientRuntime.call("MESSAGE_SEND",RemoteChatData.data("conversationId",conversation,"content","new after initial snapshot"));
            var list=new RemoteChatData().conversations(2);assertEquals("new after initial snapshot",list.stream().filter(c->c.id()==conversation).findFirst().orElseThrow().preview());
        }
    }
    @Test void searchDeadlineReportsTimeoutWithoutClaimingLostConnection()throws Exception{
        login();CountDownLatch release=new CountDownLatch(1);
        application.dispatcher().registerAuthenticated("MESSAGE_SEARCH_ALL",(ctx,req)->{
            assertTrue(release.await(25,TimeUnit.SECONDS));JsonObject page=new JsonObject();page.add("conversations",new JsonArray());page.add("nextCursor",JsonNull.INSTANCE);return vn.chat.common.protocol.Packet.ok(req.id(),page);
        });
        try{
            var failure=assertThrows(IllegalStateException.class,()->ClientRuntime.call("MESSAGE_SEARCH_ALL",RemoteChatData.data("keyword","slow","groupByConversation",true)));
            assertTrue(failure.getMessage().contains("quá thời gian"));assertFalse(failure.getMessage().contains("Không kết nối"));
            assertInstanceOf(TimeoutException.class,failure.getCause());
        }finally{release.countDown();}
        assertNotNull(ClientRuntime.call("WHOAMI",new JsonObject()).getAsJsonObject("user"));
    }
    @Test void contentPaintsBeforeBlockedReceiptBatchWithoutReloadingConversationList()throws Exception{
        login();var data=new RemoteChatData();long conversation=data.open(2,3).getId();
        for(int i=0;i<20;i++)data.send(conversation,2,"Opening test "+i);
        Dispatcher delegate=new Dispatcher();ChatReadService.register(delegate);
        AtomicInteger lists=new AtomicInteger(),batches=new AtomicInteger(),singles=new AtomicInteger();
        CountDownLatch blocked=new CountDownLatch(1),release=new CountDownLatch(1),historyBlocked=new CountDownLatch(1),historyRelease=new CountDownLatch(1);
        application.dispatcher().registerAuthenticated("CONVERSATION_LIST",(ctx,req)->{lists.incrementAndGet();return delegate.dispatch(ctx,req);});
        application.dispatcher().registerAuthenticated("MESSAGE_LIST",(ctx,req)->{
            if(req.payload().has("conversationId")&&!req.payload().has("receiptsMessageId")&&!req.payload().has("receiptsMessageIds")){historyBlocked.countDown();assertTrue(historyRelease.await(8,TimeUnit.SECONDS));}
            if(req.payload().has("receiptsMessageId"))singles.incrementAndGet();
            if(req.payload().has("receiptsMessageIds")){batches.incrementAndGet();blocked.countDown();assertTrue(release.await(8,TimeUnit.SECONDS));}
            return delegate.dispatch(ctx,req);
        });
        try{
            ChatPanel[] panel=new ChatPanel[1];
            SwingUtilities.invokeAndWait(()->{panel[0]=new ChatPanel(ClientRuntime.currentUser());window=new JFrame("Chat opening regression");window.setContentPane(panel[0]);window.setSize(1200,800);window.setVisible(true);});
            await(()->lists.get()>0);
            await(()->edt(()->!((Boolean)field(panel[0],"refreshing"))));
            int previousLists=lists.get();
            SwingUtilities.invokeAndWait(()->{invoke(panel[0],"selectConversation",conversation);assertNotNull(find((java.awt.Component)field(panel[0],"messages"),"loadingSkeleton"));});
            assertTrue(historyBlocked.await(6,TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(()->{
                window.setSize(1100,760);window.validate();
                JScrollPane scroll=(JScrollPane)field(panel[0],"messageScroll");
                scroll.getViewport().dispatchEvent(new java.awt.event.ComponentEvent(scroll.getViewport(),java.awt.event.ComponentEvent.COMPONENT_RESIZED));
                assertTrue((Boolean)field(panel[0],"threadLoading"));
                assertNotNull(find((java.awt.Component)field(panel[0],"messages"),"loadingSkeleton"),"Resizing while history is blocked must retain the skeleton");
            });
            historyRelease.countDown();
            assertTrue(blocked.await(6,TimeUnit.SECONDS));
            assertEquals(20,edt(()->((List<?>)field(panel[0],"displayedMessages")).size()),"Content must be visible while receipt response is blocked");
            assertTrue(edt(()->((JPanel)field(panel[0],"content")).isShowing()));
            assertEquals(previousLists,lists.get(),"Selecting a known chat must not reload the list");
            assertEquals(0,singles.get());assertEquals(1,batches.get());
            release.countDown();
            await(()->edt(()->((List<ChatBUS.ThreadMessage>)field(panel[0],"displayedMessages")).stream().filter(m->!m.receipts().isEmpty()).count()==1));
            var old=edt(()->((List<ChatBUS.ThreadMessage>)field(panel[0],"displayedMessages")).get(0));
            var last=edt(()->((List<ChatBUS.ThreadMessage>)field(panel[0],"displayedMessages")).get(19));
            assertNotNull(edt(()->find(panel[0],"inlineReceipt_"+last.id())));assertNull(edt(()->find(panel[0],"inlineReceipt_"+old.id())));
            SwingUtilities.invokeLater(()->{try{var method=ChatPanel.class.getDeclaredMethod("showReceipts",ChatBUS.ThreadMessage.class);method.setAccessible(true);method.invoke(panel[0],old);}catch(Exception e){throw new RuntimeException(e);}});
            await(()->edt(()->((List<ChatBUS.ThreadMessage>)field(panel[0],"displayedMessages")).get(0).receipts().size()==1));
            assertEquals(2,batches.get(),"An old message receipt is fetched only when its info is opened");
            SwingUtilities.invokeAndWait(()->{for(var w:java.awt.Window.getWindows())if(w instanceof JDialog d&&Boolean.TRUE.equals(d.getRootPane().getClientProperty("u09.receipt")))d.dispose();});
            try(var b=client()){
                assertTrue(login(b,"tranthib","Pass@123").successful());
                assertTrue(request(b,"MESSAGE_SEND",RemoteChatData.data("conversationId",conversation,"content","Peer ends the conversation")).successful());
                SwingUtilities.invokeAndWait(()->invokeRefresh(panel[0]));
                await(()->edt(()->((List<ChatBUS.ThreadMessage>)field(panel[0],"displayedMessages")).stream().anyMatch(m->m.content().equals("Peer ends the conversation"))));
                assertNull(edt(()->field(panel[0],"inlineReceiptId")),"No status when the peer sent the last message");
                SwingUtilities.invokeAndWait(()->{invokeNoArgs(panel[0],"openSearchPanel");((JTextField)find(panel[0],"searchKeyword")).setText("Opening test 0");((JButton)find(panel[0],"searchSubmit")).doClick();});
                await(()->edt(()->find(panel[0],"searchResult_"+old.id())!=null));
                SwingUtilities.invokeAndWait(()->((JButton)find(panel[0],"searchResult_"+old.id())).doClick());
                await(()->edt(()->Objects.equals(field(panel[0],"contextFocus"),old.id())&&field(panel[0],"contextAfter")!=null));
                assertNull(edt(()->field(panel[0],"inlineReceiptId")),"The last message in an old context window is not the conversation's last message");
            }
        }finally{release.countDown();}
    }
    @Test void batchReceiptsArePagedBoundToScopeAndNeverDiscloseOtherSenders()throws Exception{
        login();var data=new RemoteChatData();long conversation=data.open(2,3).getId();
        for(int i=0;i<3;i++)data.send(conversation,2,"batch "+i);
        var messages=data.history(conversation,2,null).messages();assertTrue(messages.stream().allMatch(m->m.receipts().isEmpty()));
        JsonArray ids=new JsonArray();messages.forEach(m->ids.add(m.id()));
        var payload=RemoteChatData.data("conversationId",conversation,"limit",1);payload.add("receiptsMessageIds",ids);
        Set<Long> seen=new HashSet<>();String cursor=null;
        do{var page=ClientRuntime.call("MESSAGE_LIST",payload);assertTrue(page.toString().length()<8192);
            assertEquals(1,page.getAsJsonArray("receipts").size());assertTrue(seen.add(page.getAsJsonArray("receipts").get(0).getAsJsonObject().get("messageId").getAsLong()));
            cursor=page.get("receiptsNextCursor").isJsonNull()?null:page.get("receiptsNextCursor").getAsString();
            if(cursor!=null)payload.addProperty("receiptsCursor",cursor);
        }while(cursor!=null);
        assertEquals(3,seen.size());
        var changed=payload.deepCopy();changed.add("receiptsMessageIds",new JsonArray());
        assertEquals("INVALID_REQUEST",assertThrows(ClientRuntime.RemoteFailure.class,()->ClientRuntime.call("MESSAGE_LIST",changed)).code());
        try(var b=client();var outsider=client()){
            assertTrue(login(b,"tranthib","Pass@123").successful());assertTrue(login(outsider,"phamthid","Pass@123").successful());
            payload.remove("receiptsCursor");
            assertTrue(request(b,"MESSAGE_LIST",payload).payload().getAsJsonArray("receipts").isEmpty());
            assertEquals("FORBIDDEN",request(outsider,"MESSAGE_LIST",payload).error().code());
        }
        PostgresMessageSendTest.sql("INSERT INTO message_deletions(message_id,user_id) VALUES ("+messages.get(0).id()+",2)");
        assertEquals(2,data.loadReceipts(conversation,2,messages).stream().filter(m->!m.receipts().isEmpty()).count());
    }
    private static Object field(Object target,String name){try{var f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}catch(Exception e){throw new RuntimeException(e);}}
    private static java.awt.Component find(java.awt.Component c,String name){if(name.equals(c.getName()))return c;if(c instanceof java.awt.Container p)for(var child:p.getComponents()){var found=find(child,name);if(found!=null)return found;}return null;}
    private static void invokeRefresh(ChatPanel target){try{var m=ChatPanel.class.getDeclaredMethod("refresh",boolean.class,boolean.class);m.setAccessible(true);m.invoke(target,true,false);}catch(Exception e){throw new RuntimeException(e);}}
    private static void invokeNoArgs(ChatPanel target,String name){try{var m=ChatPanel.class.getDeclaredMethod(name);m.setAccessible(true);m.invoke(target);}catch(Exception e){throw new RuntimeException(e);}}
    private static void invoke(Object target,String name,long id){try{var m=target.getClass().getDeclaredMethod(name,long.class);m.setAccessible(true);m.invoke(target,id);}catch(Exception e){throw new RuntimeException(e);}}
    private static <T>T edt(Callable<T> call)throws Exception{FutureTask<T> task=new FutureTask<>(call);SwingUtilities.invokeAndWait(task);return task.get();}
    private static void await(Callable<Boolean> condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(!condition.call()){if(System.nanoTime()>end)fail("Timed out");Thread.sleep(20);}}
}
