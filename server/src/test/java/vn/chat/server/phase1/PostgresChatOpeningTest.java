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
