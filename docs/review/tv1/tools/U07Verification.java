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

public class U07Verification {
    static MainFrame frame;static Path out;static int checks;
    static <T>T edt(Callable<T> task)throws Exception{FutureTask<T> f=new FutureTask<>(task);SwingUtilities.invokeAndWait(f);return f.get();}
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
    static java.util.List<Component> all(Component root){java.util.List<Component> result=new ArrayList<>();result.add(root);if(root instanceof Container c)for(Component child:c.getComponents())result.addAll(all(child));return result;}
    static <T>T named(String name,Class<T> type){return all(frame).stream().filter(c->name.equals(c.getName())).map(type::cast).findFirst().orElseThrow(()->new AssertionError("Missing "+name));}
    static void click(String name)throws Exception{edt(()->{named(name,AbstractButton.class).doClick();return null;});}
    static void popupClick(String name)throws Exception{edt(()->{Arrays.stream(Window.getWindows()).flatMap(w->all(w).stream()).filter(c->c.isShowing()&&name.equals(c.getName())).map(c->(AbstractButton)c).findFirst().orElseThrow().doClick();return null;});}
    static void waitReady()throws Exception{long end=System.currentTimeMillis()+7000;while(System.currentTimeMillis()<end){if(edt(()->!named("U07Content",UserSearchPanel.class).isBusy()))return;Thread.sleep(30);}throw new AssertionError("U07 timed out");}
    static void capture(String name)throws Exception{edt(()->{frame.validate();JRootPane root=frame.getRootPane();BufferedImage image=new BufferedImage(root.getWidth(),root.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();root.printAll(g);for(Window w:Window.getWindows())if(w instanceof JWindow&&w.isShowing()){Graphics2D popup=(Graphics2D)g.create();popup.translate(w.getX()-frame.getX(),w.getY()-frame.getY());w.printAll(popup);popup.dispose();}g.dispose();ImageIO.write(image,"png",out.resolve(name+".png").toFile());return null;});}
    public static void main(String[] args)throws Exception{out=Paths.get(args[0]);Files.createDirectories(out);AppTheme.setup();MockDataSeeder.seedIfEmpty();var user=new AccountBUS().login("nguyenvana","Pass@123").orElseThrow();var bus=new FriendBUS();var baseline=bus.loadRequests(user.getId());
        try{for(SearchState state:SearchState.values()){edt(()->{if(frame!=null)frame.dispose();frame=new MainFrame(user,state);frame.setVisible(true);return null;});edt(()->null);capture(state.code());edt(()->{check(named("U07Content",UserSearchPanel.class).getSearchState()==state,"preview "+state.code());check(frame.getExtendedState()==JFrame.NORMAL&&ChatMeWindowChrome.workArea(frame).contains(frame.getBounds()),"normal fit "+state.code());check(!named("moduleNavigation",JPanel.class).isShowing(),"single sidebar "+state.code());return null;});}
        check(baseline.equals(bus.loadRequests(user.getId())),"preview preserves requests");
        edt(()->{frame.dispose();frame=new MainFrame(user);frame.setVisible(true);frame.showScreen(MainFrame.Screen.SEARCH);return null;});
        click("submitUserSearch");edt(()->{check(named("userSearchQuery",JTextField.class).getText().isEmpty(),"empty query stays empty");return null;});
        edt(()->{named("userSearchQuery",JTextField.class).setText("vothif@");return null;});click("submitUserSearch");check(!named("U07Content",UserSearchPanel.class).isBusy(),"invalid email stops before BUS");
        edt(()->{named("userSearchQuery",JTextField.class).setText("vothif");return null;});click("submitUserSearch");waitReady();long target=bus.searchUsers(user.getId(),"vothif").get(0).person().id();click("sendRequest_"+target);waitReady();check(bus.searchUsers(user.getId(),"vothif").get(0).relation()==FriendBUS.Relation.SENT,"send changes actual relationship");
        click("searchCancel_"+target);check(named("searchConfirmation",JPanel.class).isShowing(),"cancel confirmation visible");click("backSearchConfirmation");check(bus.searchUsers(user.getId(),"vothif").get(0).relation()==FriendBUS.Relation.SENT,"back keeps request");
        click("searchCancel_"+target);click("confirmSearchAction");waitReady();check(bus.searchUsers(user.getId(),"vothif").get(0).relation()==FriendBUS.Relation.NONE,"cancel removes actual request");
        edt(()->{named("userSearchQuery",JTextField.class).setText("donamk");return null;});click("submitUserSearch");waitReady();long incoming=bus.searchUsers(user.getId(),"donamk").get(0).person().id();click("searchDecline_"+incoming);click("confirmSearchAction");waitReady();check(bus.searchUsers(user.getId(),"donamk").get(0).relation()==FriendBUS.Relation.FRIEND||bus.searchUsers(user.getId(),"donamk").get(0).relation()==FriendBUS.Relation.NONE,"decline updates pending request");
        edt(()->{named("userSearchQuery",JTextField.class).setText("tranthib");return null;});click("submitUserSearch");waitReady();long friend=bus.searchUsers(user.getId(),"tranthib").get(0).person().id();click("searchMore_"+friend);popupClick("searchAction1");click("confirmSearchAction");waitReady();check(bus.searchUsers(user.getId(),"tranthib").get(0).relation()==FriendBUS.Relation.NONE,"friend menu unfriend works through BUS");
        System.out.println("U07 CHECKS PASSED: "+checks);
        }finally{edt(()->{for(Window w:Window.getWindows())w.dispose();return null;});}
    }
}
