import vn.chat.common.mock.*;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.bus.*;
import vn.chat.user.gui.friend.*;
import vn.chat.user.gui.account.ChatMeWindowChrome;
import vn.chat.user.navigation.MainFrame;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public class U06Verification {
    static MainFrame frame;
    static Path out;
    static int checks;
    static <T> T edt(Callable<T> task) throws Exception {FutureTask<T> f=new FutureTask<>(task);SwingUtilities.invokeAndWait(f);return f.get();}
    static void check(boolean okay,String text){if(!okay)throw new AssertionError(text);checks++;System.out.println("PASS "+text);}
    static java.util.List<Component> all(Component root){java.util.List<Component> result=new ArrayList<>();result.add(root);if(root instanceof Container c)for(Component child:c.getComponents())result.addAll(all(child));return result;}
    static <T> T named(String name,Class<T> type){return all(frame).stream().filter(c->name.equals(c.getName())).map(type::cast).findFirst().orElseThrow();}
    static void waitReady()throws Exception{long end=System.currentTimeMillis()+7000;while(System.currentTimeMillis()<end){if(edt(()->!named("U06Content",FriendRequestPanel.class).isBusy()))return;Thread.sleep(30);}throw new AssertionError("U06 load timed out");}
    static void click(String name)throws Exception{edt(()->{named(name,AbstractButton.class).doClick();return null;});}
    static void capture(String name)throws Exception{edt(()->{frame.validate();JRootPane root=frame.getRootPane();BufferedImage image=new BufferedImage(root.getWidth(),root.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();root.printAll(g);g.dispose();ImageIO.write(image,"png",out.resolve(name+".png").toFile());return null;});}
    public static void main(String[] args)throws Exception{out=Paths.get(args[0]);Files.createDirectories(out);AppTheme.setup();MockDataSeeder.seedIfEmpty();var user=new AccountBUS().login("nguyenvana","Pass@123").orElseThrow();var bus=new FriendBUS();var baseline=bus.loadRequests(user.getId());
        try{for(RequestState state:RequestState.values()){edt(()->{if(frame!=null)frame.dispose();frame=new MainFrame(user,state);frame.setVisible(true);return null;});edt(()->null);capture(state.code());edt(()->{check(named("U06Content",FriendRequestPanel.class).getRequestState()==state,"state "+state.code());check(frame.getExtendedState()==JFrame.NORMAL&&ChatMeWindowChrome.workArea(frame).contains(frame.getBounds()),"normal fit "+state.code());check(!named("moduleNavigation",JPanel.class).isShowing(),"one sidebar "+state.code());return null;});}
        check(baseline.equals(bus.loadRequests(user.getId())),"previews preserve mock requests");
        edt(()->{frame.dispose();frame=new MainFrame(user);frame.setVisible(true);frame.showScreen(MainFrame.Screen.REQUESTS);return null;});waitReady();
        check(named("U06Content",FriendRequestPanel.class).getComponentCount()>0,"actual requests page opens from MainFrame");
        long incoming=bus.loadRequests(user.getId()).received().get(0).id();click("acceptRequest_"+incoming);waitReady();check(bus.loadRequests(user.getId()).received().size()==1,"accept action updates actual mock data");
        long remaining=bus.loadRequests(user.getId()).received().get(0).id();click("declineRequest_"+remaining);check(named("requestConfirmation",JPanel.class).isShowing(),"decline confirmation visible");click("backRequestConfirmation");check(bus.loadRequests(user.getId()).received().size()==1,"cancel confirmation preserves invitation");
        click("declineRequest_"+remaining);click("confirmRequestAction");waitReady();check(bus.loadRequests(user.getId()).received().isEmpty(),"decline action removes final incoming invitation");
        click("requestTabSENT");long outgoing=bus.loadRequests(user.getId()).sent().get(0).id();click("cancelRequest_"+outgoing);click("confirmRequestAction");waitReady();check(bus.loadRequests(user.getId()).sent().isEmpty(),"cancel action removes outgoing invitation");
        System.out.println("U06 CHECKS PASSED: "+checks);
        }finally{edt(()->{for(Window w:Window.getWindows())w.dispose();return null;});}
    }
}
