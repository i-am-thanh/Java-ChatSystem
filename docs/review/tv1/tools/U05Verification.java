import vn.chat.common.mock.*;
import vn.chat.common.model.User;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.bus.*;
import vn.chat.user.gui.friend.*;
import vn.chat.user.gui.account.ChatMeWindowChrome;
import vn.chat.user.navigation.MainFrame;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Duyệt 27 trạng thái U05 và luồng thật; từng lần chạy có mock riêng trong JVM. */
public class U05Verification {
    static JFrame frame;
    static User user;
    static Path out;
    static int checks;
    static <T>T edt(Callable<T> job)throws Exception { FutureTask<T> task=new FutureTask<>(job);SwingUtilities.invokeAndWait(task);return task.get(); }
    static List<Component> all(Component c){List<Component> result=new ArrayList<>();result.add(c);if(c instanceof Container parent)for(Component child:parent.getComponents())result.addAll(all(child));return result;}
    static <T>T named(String name,Class<T> type){return all(frame.getRootPane()).stream().filter(c->name.equals(c.getName())).map(type::cast).findFirst().orElseThrow(()->new AssertionError("Missing "+name));}
    static FriendListPanel panel(){return named("U05Content",FriendListPanel.class);}
    static void check(boolean condition,String name){if(!condition)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
    static void click(String name)throws Exception{edt(()->{named(name,AbstractButton.class).doClick();return null;});}
    static void popupClick(String name)throws Exception{edt(()->{Arrays.stream(Window.getWindows()).flatMap(w->all(w).stream()).filter(c->c.isShowing()&&name.equals(c.getName())).map(c->(AbstractButton)c).findFirst().orElseThrow().doClick();return null;});}
    static void waitReady()throws Exception{waitFor(()->!panel().isBusy());}
    static void waitFor(Callable<Boolean> condition)throws Exception{long end=System.currentTimeMillis()+7000;while(System.currentTimeMillis()<end){if(edt(condition))return;Thread.sleep(30);}throw new AssertionError("Timed out state="+edt(()->panel().getFriendState()));}
    static void capture(String name)throws Exception{edt(()->{frame.validate();JRootPane content=frame.getRootPane();BufferedImage image=new BufferedImage(content.getWidth(),content.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);content.printAll(g);for(Window w:Window.getWindows())if(w instanceof JWindow&&w.isShowing()){Graphics2D popup=(Graphics2D)g.create();popup.translate(w.getX()-frame.getX(),w.getY()-frame.getY());w.printAll(popup);popup.dispose();}g.dispose();ImageIO.write(image,"png",out.resolve(name+".png").toFile());return null;});}
    static void open(FriendState state)throws Exception {edt(()->{if(frame!=null)frame.dispose();frame=new MainFrame(user,state);frame.setAlwaysOnTop(true);frame.setVisible(true);return null;});edt(()->null);}
    static void real(FriendBUS bus)throws Exception{edt(()->{if(frame!=null)frame.dispose();frame=new JFrame("ChatMe");frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);frame.setLayout(new BorderLayout());ChatMeWindowChrome.install(frame);frame.add(new FriendListPanel(user,bus));frame.setSize(1024,720);frame.setMinimumSize(new Dimension(860,480));ChatMeWindowChrome.fitToWorkArea(frame);frame.setAlwaysOnTop(true);frame.setVisible(true);return null;});waitReady();}
    public static void main(String[] args)throws Exception {
        out=Paths.get(args[0]);Files.createDirectories(out);AppTheme.setup();MockDataSeeder.seedIfEmpty();user=new AccountBUS().login("nguyenvana","Pass@123").orElseThrow();FriendBUS bus=new FriendBUS();
        try {
            var original=bus.load(user.getId());
            for(FriendState state:FriendState.values()){
                open(state);capture(state.code());
                edt(()->{
                    check(panel().getFriendState()==state,"preview "+state.code());
                    check((frame.getExtendedState()&JFrame.MAXIMIZED_BOTH)==0&&ChatMeWindowChrome.workArea(frame).contains(frame.getBounds()),"normal window fits screen "+state.code());
                    check(!named("moduleNavigation",JPanel.class).isShowing()&&Arrays.stream(Window.getWindows()).filter(w->w.isShowing()&&(w instanceof JFrame||w instanceof JDialog)).count()==1,"one application window and no duplicate sidebar "+state.code());
                    return null;
                });
            }
            check(original.equals(bus.load(user.getId())),"all previews preserve mock data");
            open(FriendState.LONG_LIST);edt(()->{frame.setSize(900,560);frame.validate();return null;});edt(()->null);
            capture("U05-small-window");edt(()->{check(named("friendListScroll",JScrollPane.class).getVerticalScrollBar().isVisible(),"long list scrolls in smaller normal window");JScrollPane side=named("friendSidebarScroll",JScrollPane.class);Component account=named("friendAccountMenu",JButton.class).getParent();Rectangle bounds=SwingUtilities.convertRectangle(account.getParent(),account.getBounds(),side.getViewport().getView());System.out.println("SMALL frame="+frame.getSize()+" sidebarPreferred="+side.getViewport().getView().getPreferredSize()+" viewport="+side.getViewport().getViewRect()+" account="+bounds);check(side.getVerticalScrollBar().isVisible()||side.getViewport().getViewRect().contains(bounds),"short sidebar keeps account reachable");return null;});
            open(FriendState.NO_MATCH_ALL);click("friendEmptyAction");edt(()->{check(named("friendSearch",JTextField.class).getText().isEmpty()&&panel().getFriendState()==FriendState.ALL,"clear filter restores all friends");return null;});
            open(FriendState.NONE_ONLINE);click("friendEmptyAction");edt(()->{check(panel().getFriendState()==FriendState.ALL,"empty online view links to all friends");return null;});
            AtomicBoolean failLoad=new AtomicBoolean(false),failWrite=new AtomicBoolean(false);AtomicInteger writes=new AtomicInteger();
            FriendBUS flaky=new FriendBUS(){@Override public Snapshot load(long id){if(failLoad.get())throw new IllegalStateException("offline");return super.load(id);}@Override public Snapshot unblock(long a,long b){writes.incrementAndGet();if(failWrite.get())throw new IllegalStateException("offline");return super.unblock(a,b);}};
            failLoad.set(true);real(flaky);edt(()->{check(panel().getFriendState()==FriendState.ERROR_ALL,"initial load failure shows retry state");return null;});failLoad.set(false);click("friendEmptyAction");waitReady();
            edt(()->{check(panel().getFriendState()==FriendState.ALL,"actual account friends load through BUS");named("friendSearch",JTextField.class).setText("zz-no-name");check(panel().getFriendState()==FriendState.NO_MATCH_ALL,"real filtering reports no results");return null;});click("clearFriendSearch");
            failLoad.set(true);edt(()->{panel().reload(true);return null;});waitFor(()->panel().hasStaleData()&&!panel().isBusy());edt(()->{check(panel().hasStaleData(),"load failure preserves cached list");check(all(frame).stream().anyMatch(c->c instanceof JLabel l&&l.getName()!=null&&l.getName().startsWith("presence_")&&l.getText().contains("Chờ cập nhật")),"stale presence is unknown rather than offline");return null;});capture("U05-real-disconnected");
            failLoad.set(false);click("reconnectFriends");edt(()->{check(panel().isBusy(),"reconnect progress visible");return null;});waitReady();edt(()->{check(!panel().hasStaleData(),"reconnect restores live mock snapshot");return null;});
            long peer=original.friends().get(0).id();bus.unfriendOrBlock(user.getId(),peer,true);edt(()->{panel().reload(true);return null;});waitReady();click("tabBLOCKED");click("unblock_"+peer);
            edt(()->{check(frame.getRootPane().getDefaultButton()==named("cancelFriendConfirmation",JButton.class),"unblock confirmation defaults to cancel");return null;});
            Point behind=edt(()->{JButton button=named("tabALL",JButton.class);Point p=button.getLocationOnScreen();p.translate(button.getWidth()/2,button.getHeight()/2);return p;});Robot robot=new Robot();robot.mouseMove(behind.x,behind.y);robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);robot.waitForIdle();
            edt(()->{check(panel().getFriendState()==FriendState.CONFIRM_UNBLOCK,"confirmation blocks pointer events behind it");named("cancelFriendConfirmation",JButton.class).requestFocusInWindow();return null;});robot.keyPress(java.awt.event.KeyEvent.VK_TAB);robot.keyRelease(java.awt.event.KeyEvent.VK_TAB);robot.waitForIdle();
            edt(()->{check(SwingUtilities.isDescendingFrom(KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner(),named("friendConfirmationOverlay",JPanel.class)),"confirmation traps keyboard focus");return null;});
            click("cancelFriendConfirmation");check(writes.get()==0,"cancelling never calls unblock");click("unblock_"+peer);failWrite.set(true);click("confirmFriendAction");waitReady();edt(()->{check(panel().getFriendState()==FriendState.UNBLOCK_ERROR,"unblock failure shown inline");return null;});check(bus.load(user.getId()).blocked().stream().anyMatch(p->p.id()==peer),"failed unblock retains relationship");
            failWrite.set(false);click("unblock_"+peer);edt(()->{JButton confirm=named("confirmFriendAction",JButton.class);confirm.doClick();confirm.doClick();check(!named("unblock_"+peer,JButton.class).isEnabled(),"unblock prevents duplicate submission");return null;});waitReady();check(writes.get()==2,"one write per confirmed attempt");check(bus.load(user.getId()).blocked().stream().noneMatch(p->p.id()==peer)&&bus.load(user.getId()).friends().stream().noneMatch(p->p.id()==peer),"successful unblock removes block without friendship restoration");
            bus.unfriendOrBlock(user.getId(),peer,true);for(var p:bus.load(user.getId()).blocked())if(p.id()!=peer)bus.unblock(user.getId(),p.id());edt(()->{panel().reload(true);return null;});waitReady();waitFor(()->all(frame).stream().anyMatch(c->("unblock_"+peer).equals(c.getName())));click("unblock_"+peer);click("confirmFriendAction");waitReady();edt(()->{check(panel().getFriendState()==FriendState.UNBLOCKED_LAST,"unblock last user displays empty blocked state");return null;});
            edt(()->{frame.dispose();frame=new MainFrame(user);frame.setVisible(true);((MainFrame)frame).showScreen(MainFrame.Screen.FRIENDS);return null;});waitReady();
            edt(()->{check(frame.getExtendedState()==JFrame.NORMAL,"actual MainFrame stays in normal mode");named("friendNavCHAT",JButton.class).doClick();check(((MainFrame)frame).getCurrentScreen()==MainFrame.Screen.CHAT,"sidebar returns to existing chat");((MainFrame)frame).showScreen(MainFrame.Screen.FRIENDS);return null;});waitReady();
            long chatPeer=bus.load(user.getId()).friends().get(0).id();click("chat_"+chatPeer);edt(()->{check(((MainFrame)frame).getCurrentScreen()==MainFrame.Screen.CHAT,"friend chat opens existing U09");return null;});
            int conversations=new ChatBUS().getConversations(user.getId()).size();edt(()->{((MainFrame)frame).openFriendGroup();check(all(frame).stream().anyMatch(c->c instanceof vn.chat.user.gui.group.GroupDialog.Page page&&page.isShowing()&&page.isCreating()),"group action opens existing U11");((MainFrame)frame).showScreen(MainFrame.Screen.FRIENDS);return null;});waitReady();check(new ChatBUS().getConversations(user.getId()).size()==conversations,"opening group form never creates a group automatically");
            click("friendMore_"+chatPeer);popupClick("friendAction1");click("confirmFriendAction");waitReady();check(bus.load(user.getId()).friends().stream().noneMatch(p->p.id()==chatPeer),"unfriend menu removes selected friendship after confirmation");
            long blockPeer=bus.load(user.getId()).friends().get(0).id();click("friendMore_"+blockPeer);popupClick("friendAction2");click("confirmFriendAction");waitReady();check(bus.load(user.getId()).blocked().stream().anyMatch(p->p.id()==blockPeer),"block menu persists selected outgoing block");
            bus.unfriendOrBlock(user.getId(),peer,true);real(flaky);click("tabBLOCKED");click("unblock_"+peer);int beforeClose=writes.get();click("confirmFriendAction");edt(()->{frame.dispose();return null;});Thread.sleep(500);check(writes.get()==beforeClose&&bus.load(user.getId()).blocked().stream().anyMatch(p->p.id()==peer),"closing cancels unblock before pending timer starts BUS");
            System.out.println("U05 CHECKS PASSED: "+checks);
        }finally{edt(()->{for(Window w:Window.getWindows())w.dispose();return null;});}
    }
}
