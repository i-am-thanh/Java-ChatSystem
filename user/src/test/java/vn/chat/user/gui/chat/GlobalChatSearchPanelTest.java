package vn.chat.user.gui.chat;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import vn.chat.common.enums.ConversationType;
import vn.chat.user.bus.ChatBUS;
import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class GlobalChatSearchPanelTest {
    @Test void failedMessageSourceWrapsWithinViewportAndRetryPreservesNamesAndKeyword()throws Exception{
        AtomicInteger calls=new AtomicInteger();AtomicReference<String> chosen=new AtomicReference<>();
        ChatBUS bus=new ChatBUS(){
            @Override public boolean isRemote(){return true;}
            @Override public JsonObject searchPage(String command,long actor,JsonObject criteria){
                assertFalse(SwingUtilities.isEventDispatchThread());
                if(calls.incrementAndGet()==1)throw new IllegalStateException("Yêu cầu quá thời gian chờ. Kết nối có thể vẫn hoạt động; vui lòng thử lại. ".repeat(4));
                var page=new JsonObject();var groups=new JsonArray();var row=new JsonObject();row.addProperty("conversationId",7);row.addProperty("conversationTitle","Tên người dài để kiểm tra bố cục không bị lệch hoặc cắt ngang");row.addProperty("matchCount",3);row.addProperty("lastMatchAt","2026-12-13T00:00:00Z");row.addProperty("lastMessageId",9);groups.add(row);page.add("conversations",groups);page.add("nextCursor",JsonNull.INSTANCE);return page;
            }
        };
        JFrame[] window=new JFrame[1];GlobalChatSearchPanel[] panel=new GlobalChatSearchPanel[1];AtomicReference<LoadingSkeleton> placeholder=new AtomicReference<>();
        try{
            edt(()->{panel[0]=new GlobalChatSearchPanel(bus,1,id->{},(id,query)->chosen.set(id+":"+query));window[0]=new JFrame("Search error layout");window[0].setContentPane(panel[0]);window[0].setSize(320,700);window[0].setVisible(true);panel[0].query("tìm",List.of(new ChatBUS.ConversationItem(7,ConversationType.DIRECT,"Tên tìm",false,false,2,"",null,0)));return null;});
            Thread.sleep(450);assertEquals(0,calls.get(),"Default All tab must never search message content");
            edt(()->{((JButton)find(panel[0],"globalTabMessages")).doClick();placeholder.set((LoadingSkeleton)find(panel[0],"loadingSkeleton"));assertNotNull(placeholder.get());return null;});
            await(()->((JTextArea)find(panel[0],"globalSearchStatus")).getText().contains("chưa đầy đủ"));
            edt(()->{
                window[0].validate();JPanel rows=(JPanel)field(panel[0],"rows");
                assertTrue(rows.getWidth()>200);
                for(var row:rows.getComponents()){assertEquals(0,row.getX());assertTrue(row.getWidth()<=rows.getWidth());}
                assertFalse(((JTextArea)find(panel[0],"globalSearchStatus")).getText().contains("0 hội thoại"));
                assertNull(find(panel[0],"loadingSkeleton"));assertFalse(((Timer)field(placeholder.get(),"pulse")).isRunning());
                ((JButton)find(panel[0],"globalSearchMore")).doClick();return null;
            });
            await(()->find(panel[0],"globalMessageConversation_7")!=null);
            edt(()->{((JButton)find(panel[0],"globalMessageConversation_7")).doClick();return null;});
            assertEquals("7:tìm",chosen.get());assertEquals(2,calls.get());
        }finally{edt(()->{if(panel[0]!=null)panel[0].close();if(window[0]!=null)window[0].dispose();return null;});}
    }
    private static Object field(Object o,String name){try{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new RuntimeException(e);}}
    private static Component find(Component c,String name){if(name.equals(c.getName()))return c;if(c instanceof Container parent)for(var child:parent.getComponents()){var found=find(child,name);if(found!=null)return found;}return null;}
    private static <T>T edt(Callable<T> call)throws Exception{var task=new FutureTask<>(call);SwingUtilities.invokeAndWait(task);return task.get(3,TimeUnit.SECONDS);}
    private static void await(Callable<Boolean> condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);while(!edt(condition)){if(System.nanoTime()>end)fail("Timed out");Thread.sleep(25);}}
}
