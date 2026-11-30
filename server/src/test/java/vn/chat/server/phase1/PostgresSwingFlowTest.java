package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.mock.MockDatabase;
import vn.chat.user.net.ClientRuntime;
import vn.chat.user.gui.account.*;
import vn.chat.user.gui.friend.*;
import vn.chat.user.navigation.MainFrame;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;

/** Thao tác trên component Swing thật; screenshot chỉ chứa fixture của database kiểm thử. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresSwingFlowTest extends PostgresServerSupport {
    @AfterEach void windows()throws Exception{ClientRuntime.disable();edt(()->{for(Window window:Window.getWindows())window.dispose();return null;});}
    @Test void loginSaveProfileSearchInviteAndLogoutThroughActualScreens()throws Exception{
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless());
        MockDatabase.getInstance().clear();ClientRuntime.enable(trustedContext,"localhost",server.port());
        LoginFrame login=edt(()->{vn.chat.common.ui.AppTheme.setup();var f=new LoginFrame();f.setVisible(true);return f;});
        edt(()->{((JTextField)find(login,"username")).setText("nguyenvana");((JPasswordField)find(login,"password")).setText("Pass@123");((JButton)find(login,"login")).doClick();return null;});
        waitUi(()->main()!=null);
        MainFrame frame=edt(PostgresSwingFlowTest::main);assertNotNull(frame);assertFalse(edt(login::isDisplayable));
        edt(()->{frame.showScreen(MainFrame.Screen.PROFILE);((JButton)find(frame,"editProfile")).doClick();
            ((JTextField)find(frame,"fullName")).setText("Hồ Sơ Swing Thật");((JButton)find(frame,"saveProfile")).doClick();return null;});
        CountDownLatch responsive=new CountDownLatch(1);SwingUtilities.invokeLater(responsive::countDown);assertTrue(responsive.await(1,TimeUnit.SECONDS));
        waitUi(()->((ProfilePanel)find(frame,"U04Content")).getProfileState()==ProfileState.PROFILE_SAVED);
        try(var db=jdbc();var st=db.createStatement();var rs=st.executeQuery("SELECT full_name FROM users WHERE id=2")){rs.next();assertEquals("Hồ Sơ Swing Thật",rs.getString(1));}
        edt(()->{capture(frame,"profile");frame.showScreen(MainFrame.Screen.FRIENDS);return null;});
        waitUi(()->find(frame,"friendRow_3")!=null);
        edt(()->{capture(frame,"friends");frame.showScreen(MainFrame.Screen.SEARCH);((JTextField)find(frame,"userSearchQuery")).setText("khac_demo");((JTextField)find(frame,"userSearchQuery")).postActionEvent();return null;});
        waitUi(()->find(frame,"sendRequest_18")!=null);
        edt(()->{((JButton)find(frame,"sendRequest_18")).doClick();return null;});
        waitUi(()->find(frame,"searchCancel_18")!=null);
        try(var peer=client()){
            login(peer,"khac_demo","Pass@123");var incoming=request(peer,"FRIEND_REQUEST_LIST",data()).payload().getAsJsonArray("received");
            assertEquals(1,incoming.size());var accept=data("requestId",incoming.get(0).getAsJsonObject().get("id").getAsString());accept.addProperty("accept",true);
            assertTrue(request(peer,"FRIEND_REQUEST_RESPOND",accept).successful());
            edt(()->{frame.showScreen(MainFrame.Screen.FRIENDS);((FriendListPanel)find(frame,"U05Content")).reload(true);return null;});
            waitUi(()->find(frame,"friendRow_18")!=null);
        }
        edt(()->{frame.confirmLogout();((JButton)find(frame,"confirmLogout")).doClick();return null;});
        waitUi(()->!frame.isDisplayable());awaitOffline(2);assertNull(ClientRuntime.currentUser());
    }
    private static MainFrame main(){for(Window w:Window.getWindows())if(w instanceof MainFrame f&&f.isShowing())return f;return null;}
    private static Component find(Component root,String name){if(name.equals(root.getName()))return root;if(root instanceof Container c)for(Component child:c.getComponents()){Component found=find(child,name);if(found!=null)return found;}return null;}
    private static <T>T edt(Callable<T> task)throws Exception{FutureTask<T> future=new FutureTask<>(task);SwingUtilities.invokeAndWait(future);return future.get();}
    private static void waitUi(BooleanSupplier condition)throws Exception{long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);while(System.nanoTime()<deadline){if(edt(condition::getAsBoolean))return;Thread.sleep(25);}fail("Swing flow timed out");}
    private static void capture(JFrame frame,String name)throws Exception{
        Path out=Path.of("target","phase1-ui");Files.createDirectories(out);Container content=frame.getContentPane();
        BufferedImage image=new BufferedImage(content.getWidth(),content.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();content.printAll(g);g.dispose();javax.imageio.ImageIO.write(image,"png",out.resolve(name+".png").toFile());
    }
}
