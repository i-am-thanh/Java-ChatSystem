package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.user.net.ClientRuntime;
import vn.chat.user.net.RemoteChatData;
import vn.chat.user.bus.AccountBUS;
import vn.chat.user.bus.SpamReportBUS;
import vn.chat.user.gui.chat.ReportSpamDialog;
import vn.chat.admin.net.AdminRuntime;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(30)
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresSpamIntegrationTest extends PostgresServerSupport {
    @BeforeEach void runtimes() throws Exception {
        ClientRuntime.enable(trustedContext,"localhost",server.port());
        AdminRuntime.enable(trustedContext,"localhost",server.port());
        new AccountBUS().authenticate("nguyenvana","Pass@123");AdminRuntime.login("admin","Admin@123");
        sql("DELETE FROM spam_reports; DELETE FROM conversations WHERE id=99");
    }
    @AfterEach void cleanup(){ClientRuntime.disable();AdminRuntime.disable();}

    @Test void reportFromUserBusAppearsInAdminWithServerActorAndCannotBeDuplicated(){
        SpamReportBUS bus=new SpamReportBUS();assertFalse(bus.hasPendingReport(99,3));
        var report=bus.report(99,3,1L,"  Liên kết quảng cáo không mong muốn  ");
        assertEquals(2,report.getReporterId());assertTrue(bus.hasPendingReport(99,3));
        var detail=AdminRuntime.call("ADMIN_SPAM_DETAIL",AdminRuntime.data("reportId",report.getId())).getAsJsonObject("detail");
        assertEquals(2,detail.getAsJsonObject("reporter").get("id").getAsLong());
        assertEquals(3,detail.getAsJsonObject("reportedUser").get("id").getAsLong());
        assertEquals(1,detail.getAsJsonObject("evidenceMessage").get("id").getAsLong());
        assertEquals("Liên kết quảng cáo không mong muốn",detail.get("reason").getAsString());
        assertEquals("CONFLICT",assertThrows(ClientRuntime.RemoteFailure.class,()->bus.report(2,3,1L,"Lặp lại")).code());
        AdminRuntime.call("ADMIN_SPAM_DISMISS",AdminRuntime.data("reportId",report.getId()));
        assertFalse(bus.hasPendingReport(2,3));assertNotNull(bus.report(2,3,null,"Báo cáo không đính kèm"));
        ClientRuntime.disable();assertThrows(CancellationException.class,()->bus.hasPendingReport(2,3));
    }

    @Test void rejectsEvidenceFromWrongAuthorOutsideMembershipHiddenOrCleared()throws Exception{
        SpamReportBUS bus=new SpamReportBUS();
        assertEvidenceRejected(bus,2); // Tin của chính reporter, không phải target 3.
        sql("INSERT INTO conversations(id,type) VALUES(99,'DIRECT'); INSERT INTO conversation_members(conversation_id,user_id,role) VALUES(99,3,'MEMBER'),(99,4,'MEMBER'); INSERT INTO messages(id,conversation_id,sender_id,content) VALUES(99,99,3,'Riêng tư')");
        assertEvidenceRejected(bus,99);
        sql("INSERT INTO message_deletions(message_id,user_id) VALUES(1,2)");assertEvidenceRejected(bus,1);
        sql("DELETE FROM message_deletions WHERE message_id=1 AND user_id=2; UPDATE conversation_members SET cleared_before=now() WHERE conversation_id=1 AND user_id=2");
        assertEvidenceRejected(bus,1);
        try(var c=jdbc();var st=c.createStatement();var rs=st.executeQuery("SELECT count(*) FROM spam_reports")){rs.next();assertEquals(0,rs.getLong(1));}
        assertFalse(ClientRuntime.call("PING",new com.google.gson.JsonObject()).isEmpty());
    }
    private static void assertEvidenceRejected(SpamReportBUS bus,long message){
        assertEquals("NOT_FOUND",assertThrows(ClientRuntime.RemoteFailure.class,()->bus.report(2,3,message,"Báo cáo kiểm thử")).code());
    }

    @Test void dialogValidatesThenSubmitsInBackgroundAndShowsSuccess()throws Exception{
        ReportSpamDialog dialog=edt(()->new ReportSpamDialog(null,"Trần Thị Bích","tranthib","Tin nhắn đính kèm","09:42",2,3,1L));
        try{
            edt(()->{dialog.setModal(false);dialog.setVisible(true);button(dialog,"spamNext").doClick();return null;});
            assertNull(edt(()->find(dialog,"spamSubmit")));
            edt(()->{((JTextArea)find(dialog,"spamReason")).setText("Gửi quảng cáo liên tục");button(dialog,"spamNext").doClick();button(dialog,"spamSubmit").doClick();assertFalse(button(dialog,"spamSubmit").isEnabled());return null;});
            await(()->edtUnchecked(()->!button(dialog,"spamSubmit").isVisible()));
            var list=AdminRuntime.call("ADMIN_SPAM_LIST",AdminRuntime.data());assertEquals(1,list.get("pendingCount").getAsLong());
            edt(()->{BufferedImage shot=new BufferedImage(dialog.getWidth(),dialog.getHeight(),BufferedImage.TYPE_INT_RGB);var g=shot.createGraphics();dialog.paint(g);g.dispose();Path p=Path.of("target/team-integration/spam-success.png");Files.createDirectories(p.getParent());javax.imageio.ImageIO.write(shot,"png",p.toFile());return null;});
        }finally{edt(()->{dialog.dispose();return null;});}
    }

    private static JButton button(Container c,String name){return (JButton)find(c,name);}
    static Component find(Container c,String name){for(Component child:c.getComponents()){if(name.equals(child.getName()))return child;if(child instanceof Container nested){var found=find(nested,name);if(found!=null)return found;}}return null;}
    static <T>T edt(Callable<T> action)throws Exception{if(SwingUtilities.isEventDispatchThread())return action.call();FutureTask<T> task=new FutureTask<>(action);SwingUtilities.invokeAndWait(task);return task.get(3,TimeUnit.SECONDS);}
    static <T>T edtUnchecked(Callable<T> action){try{return edt(action);}catch(Exception e){throw new RuntimeException(e);}}
    static void await(BooleanSupplier ready)throws Exception{await(ready,8);}
    static void await(BooleanSupplier ready,long seconds)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(seconds);while(!ready.getAsBoolean()&&System.nanoTime()<end)Thread.sleep(25);assertTrue(ready.getAsBoolean());}
    static void sql(String text)throws Exception{try(var c=jdbc();var st=c.createStatement()){st.execute(text);}}
}
