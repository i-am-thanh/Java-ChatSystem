import vn.chat.common.mock.MockDataSeeder;
import vn.chat.common.model.User;
import vn.chat.common.ui.AppTheme;
import vn.chat.user.bus.AccountBUS;
import vn.chat.user.bus.FriendBUS;
import vn.chat.user.gui.friend.U08State;
import vn.chat.user.navigation.MainFrame;
import vn.chat.user.gui.account.ChatMeWindowChrome;
import javax.swing.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.*;

/** Chụp và kiểm tra bảy trạng thái U08 trên cửa sổ thật. */
public class U08Verification {
    static <T>T edt(Callable<T> call) throws Exception { FutureTask<T> task=new FutureTask<>(call); SwingUtilities.invokeAndWait(task); return task.get(); }
    static Component find(Component root,String name) { if(name.equals(root.getName()))return root;
        if(root instanceof Container parent)for(Component child:parent.getComponents()){Component match=find(child,name);if(match!=null)return match;}return null; }
    static void require(boolean value,String message){if(!value)throw new AssertionError(message);System.out.println("PASS "+message);}
    public static void main(String[] args)throws Exception {
        Path out=Paths.get(args[0]);Files.createDirectories(out);AppTheme.setup();MockDataSeeder.seedIfEmpty();
        User user=new AccountBUS().login("nguyenvana","Pass@123").orElseThrow();
        var original=new FriendBUS().load(user.getId());
        for(U08State state:U08State.values()) {
            edt(()->{MainFrame frame=new MainFrame(user,state);frame.setVisible(true);
                require(frame.getExtendedState()==JFrame.NORMAL&&ChatMeWindowChrome.workArea(frame).contains(frame.getBounds()),"normal window "+state.code());
                require(!((JPanel)find(frame,"moduleNavigation")).isShowing(),"single full-page sidebar "+state.code());
                boolean modal=state==U08State.CONFIRM_UNFRIEND||state==U08State.UNFRIEND_ERROR||state==U08State.CONFIRM_BLOCK||state==U08State.BLOCK_ERROR;
                require((find(frame,"friendConfirmation")!=null)==modal,"dialog state "+state.code());
                if(modal)require(find(frame,"cancelFriendConfirmation")!=null&&find(frame,"confirmFriendAction")!=null,"dialog actions "+state.code());
                JRootPane root=frame.getRootPane();root.validate();BufferedImage image=new BufferedImage(root.getWidth(),root.getHeight(),BufferedImage.TYPE_INT_RGB);
                Graphics2D g=image.createGraphics();root.printAll(g);g.dispose();ImageIO.write(image,"png",out.resolve(state.code()+".png").toFile());frame.dispose();return null;});
        }
        require(original.equals(new FriendBUS().load(user.getId())),"U08 previews preserve mock data");
    }
}
