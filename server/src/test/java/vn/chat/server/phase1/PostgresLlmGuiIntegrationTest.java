package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.user.net.ClientRuntime;
import vn.chat.user.bus.*;
import vn.chat.user.gui.chat.*;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import static vn.chat.server.phase1.PostgresSpamIntegrationTest.*;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(35)
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresLlmGuiIntegrationTest extends PostgresServerSupport {
    @BeforeEach void runtime(){ClientRuntime.enable(trustedContext,"localhost",server.port());new AccountBUS().authenticate("nguyenvana","Pass@123");}
    @AfterEach void cleanup()throws Exception{edt(()->{for(var w:Window.getWindows())if(w.isDisplayable())w.dispose();return null;});ClientRuntime.disable();}

    @Test void validatesDraftAndShowsLiveApiResultWithoutSendingMessage()throws Exception{
        try(var api=new PostgresLlmTransportTest.Api(200,"Bạn gửi lại bản phân công giúp mình nhé.",11000)){
            PostgresLlmTransportTest.configure(application,root,api);
            long before=messages();AtomicReference<String> applied=new AtomicReference<>();
            var dialog=edt(()->new LlmAssistDialog(null,"Trần Thị Bích","",applied::set));
            edt(()->{dialog.setModal(false);dialog.setVisible(true);button(dialog,"llmGenerate").doClick();assertFalse(button(dialog,"llmApply").isEnabled());assertTrue(labels((Container)find(dialog,"llmFeedback")).contains("Vui lòng nhập"));((JTextArea)find(dialog,"llmDraft")).setText("Bản phân công đâu?");button(dialog,"llmGenerate").doClick();return null;});
            assertTrue(edt(()->!button(dialog,"llmGenerate").isEnabled())); // EDT vẫn xử lý trong lúc API chậm.
            await(()->edtUnchecked(()->button(dialog,"llmApply").isEnabled()),20);
            assertTrue(edt(()->labels((Container)find(dialog,"llmMode"))).contains("Gợi ý từ dịch vụ AI"));
            edt(()->{capture(dialog,"llm-live.png");button(dialog,"llmApply").doClick();return null;});
            assertEquals("Bạn gửi lại bản phân công giúp mình nhé.",applied.get());assertEquals(before,messages());
        }
    }

    @Test void chatOpensWithCurrentDraftCancelPreservesAndApplyOnlyChangesComposer()throws Exception{
        long before=messages();AtomicReference<ChatPanel> panel=new AtomicReference<>();
        edt(()->{var frame=new JFrame("Kiểm thử tích hợp U12");var chat=new ChatPanel(ClientRuntime.currentUser());panel.set(chat);frame.setContentPane(chat);frame.setSize(1280,800);frame.setVisible(true);chat.openDirectChat(3);return null;});
        try{await(()->edtUnchecked(()->{var c=find(panel.get(),"chatComposer");return c!=null&&c.isShowing()&&c.isEnabled();}));}
        catch(AssertionError e){fail(edt(()->labels(panel.get())),e);}
        edt(()->{((JTextArea)find(panel.get(),"chatComposer")).setText("Gửi mình bản phân công nhé");return null;});
        SwingUtilities.invokeLater(()->button(panel.get(),"chatAi").doClick());await(()->openDialog()!=null);
        edt(()->{var dialog=openDialog();assertEquals("Gửi mình bản phân công nhé",((JTextArea)find(dialog,"llmDraft")).getText());dialog.dispose();return null;});
        assertEquals("Gửi mình bản phân công nhé",edt(()->((JTextArea)find(panel.get(),"chatComposer")).getText()));
        SwingUtilities.invokeLater(()->button(panel.get(),"chatAi").doClick());await(()->openDialog()!=null);
        edt(()->{button(openDialog(),"llmGenerate").doClick();return null;});
        await(()->edtUnchecked(()->openDialog()!=null&&button(openDialog(),"llmApply").isEnabled()));
        edt(()->{var dialog=openDialog();assertTrue(labels((Container)find(dialog,"llmMode")).contains("gợi ý mô phỏng"));capture(dialog,"llm-fallback.png");button(dialog,"llmApply").doClick();return null;});
        assertTrue(edt(()->((JTextArea)find(panel.get(),"chatComposer")).getText()).startsWith("Dạ, Gửi mình"));
        assertEquals(before,messages());
    }

    @Test void oldAssistantCannotUseNextLoginOrSilentlyFallbackToMock(){
        LlmAssistBUS bus=new LlmAssistBUS();ClientRuntime.logout();new AccountBUS().authenticate("tranthib","Pass@123");
        assertThrows(CancellationException.class,()->bus.suggest("Bản nháp cũ",LlmAssistBUS.Tone.POLITE));
        ClientRuntime.disable();assertThrows(CancellationException.class,()->bus.suggest("Bản nháp cũ",LlmAssistBUS.Tone.POLITE));
    }
    private static JButton button(Container c,String name){return (JButton)find(c,name);}
    private static LlmAssistDialog openDialog(){return edtUnchecked(()->{for(var w:Window.getWindows())if(w instanceof LlmAssistDialog d&&d.isShowing())return d;return null;});}
    private static String labels(Container c){StringBuilder b=new StringBuilder();for(var child:c.getComponents()){if(child instanceof JLabel l)b.append(l.getText());if(child instanceof Container nested)b.append(labels(nested));}return b.toString();}
    private static long messages()throws Exception{try(var c=jdbc();var st=c.createStatement();var rs=st.executeQuery("SELECT count(*) FROM messages")){rs.next();return rs.getLong(1);}}
    private static void capture(JDialog dialog,String filename)throws Exception{var image=new BufferedImage(dialog.getWidth(),dialog.getHeight(),BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();dialog.paint(g);g.dispose();var path=Path.of("target/team-integration/"+filename);Files.createDirectories(path.getParent());javax.imageio.ImageIO.write(image,"png",path.toFile());}
}
