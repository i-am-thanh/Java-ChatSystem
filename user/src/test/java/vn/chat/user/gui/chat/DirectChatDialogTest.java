package vn.chat.user.gui.chat;

import org.junit.jupiter.api.Test;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.model.Conversation;
import vn.chat.user.bus.ChatBUS;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class DirectChatDialogTest {
    @Test void contactsLoadInBackgroundAndOpeningUsesSelectedUsernameWithRecoverableErrors() throws Exception {
        CountDownLatch release=new CountDownLatch(1);AtomicInteger requests=new AtomicInteger();AtomicLong opened=new AtomicLong();
        ChatBUS bus=new ChatBUS(){
            @Override public List<Participant> getDirectContacts(long actor){assertFalse(SwingUtilities.isEventDispatchThread());try{assertTrue(release.await(5,TimeUnit.SECONDS));}catch(InterruptedException e){throw new RuntimeException(e);}return List.of(new Participant(2,"tranthib","Trần Thị Bích",true,AccountStatus.ACTIVE),new Participant(3,"lequangc","Lê Quang Cường",false,AccountStatus.ACTIVE));}
            @Override public Conversation openDirectConversation(long actor,String username){assertFalse(SwingUtilities.isEventDispatchThread());assertEquals("tranthib",username);if(requests.incrementAndGet()==1)throw new IllegalStateException("Không thể mở cuộc trò chuyện. Vui lòng thử lại.");Conversation c=new Conversation();c.setId(42L);return c;}
        };
        DirectChatDialog dialog=edt(()->{vn.chat.common.ui.AppTheme.setup();var d=new DirectChatDialog(null,bus,1,opened::set);d.setModalityType(Dialog.ModalityType.MODELESS);d.setVisible(true);assertTrue(d.isUndecorated());assertFalse(((JButton)find(d,"directOpen")).isEnabled());assertTrue(find(d,"loadingSkeleton").isShowing());return d;});
        try {
            release.countDown();await(()->((JList<?>)find(dialog,"directFriends")).getModel().getSize()==2);
            edt(()->{((JList<?>)find(dialog,"directFriends")).setSelectedIndex(0);assertEquals("tranthib",((JTextField)find(dialog,"directUsername")).getText());capture(dialog);((JButton)find(dialog,"directOpen")).doClick();return null;});
            await(()->find(dialog,"directError").isVisible());
            edt(()->{assertTrue(((JTextArea)find(dialog,"directError")).getText().contains("Vui lòng thử lại"));assertTrue(((JButton)find(dialog,"directOpen")).isEnabled());((JButton)find(dialog,"directOpen")).doClick();return null;});
            await(()->opened.get()==42);assertEquals(2,requests.get());assertFalse(edt(dialog::isDisplayable));
        } finally {release.countDown();edt(()->{dialog.dispose();return null;});}
    }
    @Test void closingWhileRequestIsPendingDoesNotNavigateWhenItCompletes() throws Exception {
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);AtomicInteger navigations=new AtomicInteger();
        ChatBUS bus=new ChatBUS(){
            @Override public List<Participant> getDirectContacts(long actor){return List.of();}
            @Override public Conversation openDirectConversation(long actor,String username){entered.countDown();try{assertTrue(release.await(5,TimeUnit.SECONDS));}catch(InterruptedException e){throw new RuntimeException(e);}Conversation c=new Conversation();c.setId(7L);return c;}
        };
        DirectChatDialog dialog=edt(()->{var d=new DirectChatDialog(null,bus,1,id->navigations.incrementAndGet());d.setModalityType(Dialog.ModalityType.MODELESS);d.setVisible(true);((JTextField)find(d,"directUsername")).setText("old_chat");((JButton)find(d,"directOpen")).doClick();return d;});
        try {assertTrue(entered.await(3,TimeUnit.SECONDS));edt(()->{((JButton)find(dialog,"directClose")).doClick();return null;});release.countDown();Thread.sleep(200);edt(()->null);assertEquals(0,navigations.get());assertFalse(edt(dialog::isDisplayable));}
        finally {release.countDown();edt(()->{dialog.dispose();return null;});}
    }
    private static void capture(DirectChatDialog dialog){try{dialog.validate();JRootPane root=dialog.getRootPane();layout(root);BufferedImage image=new BufferedImage(root.getWidth(),root.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();root.printAll(g);g.dispose();Path path=Path.of("target/search-ui/direct-chat-dialog.png");Files.createDirectories(path.getParent());javax.imageio.ImageIO.write(image,"png",path.toFile());}catch(Exception e){throw new RuntimeException(e);}}
    private static void layout(Container c){c.doLayout();for(Component child:c.getComponents())if(child instanceof Container p)layout(p);}
    private static Component find(Component c,String name){if(name.equals(c.getName()))return c;if(c instanceof Container p)for(Component child:p.getComponents()){Component found=find(child,name);if(found!=null)return found;}return null;}
    private static <T>T edt(Callable<T> work)throws Exception{FutureTask<T> task=new FutureTask<>(work);SwingUtilities.invokeAndWait(task);return task.get(3,TimeUnit.SECONDS);}
    private static void await(Callable<Boolean> condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);while(!edt(condition)){if(System.nanoTime()>end)fail("Timed out waiting for dialog");Thread.sleep(20);}}
}
