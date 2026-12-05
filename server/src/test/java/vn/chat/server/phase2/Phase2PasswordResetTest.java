package vn.chat.server.phase2;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.server.phase1.PostgresServerSupport;
import vn.chat.server.config.AppConfig;
import vn.chat.server.handler.auth.PasswordResetService;
import vn.chat.server.dao.account.AccountRepository;
import vn.chat.server.mail.SmtpPasswordMailer;
import vn.chat.server.app.Phase1Application;
import vn.chat.common.protocol.Packet;
import vn.chat.user.bus.*;
import vn.chat.user.net.ClientRuntime;
import vn.chat.user.dao.PasswordMailDAO;
import vn.chat.user.gui.account.ForgotPasswordDialog;
import vn.chat.user.gui.account.ForgotPasswordState;
import javax.swing.*;
import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(35)
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class Phase2PasswordResetTest extends PostgresServerSupport {
    @BeforeEach void email()throws Exception{sql("UPDATE users SET email='recover@example.test' WHERE id=2");PasswordMailDAO.clearMockDeliveries();}
    @AfterEach void runtime(){ClientRuntime.disable();}
    private void configure(LocalSmtpFixture smtp,String host)throws Exception{
        Properties p=new Properties();p.setProperty("mail.smtp.host",host);p.setProperty("mail.smtp.port",Integer.toString(smtp.port()));
        p.setProperty("mail.smtp.username","sender@example.test");p.setProperty("mail.smtp.password","local-smtp-fixture");p.setProperty("mail.from","sender@example.test");p.setProperty("mail.smtp.timeoutMillis","600");
        var path=root.resolve(".local/phase2-test-mail.properties");try(var out=Files.newBufferedWriter(path)){p.store(out,"Isolated SMTP fixture, no real credentials");}
        var service=new PasswordResetService(new AccountRepository(),application.sessions(),new SmtpPasswordMailer(AppConfig.load(path),trustedContext.getSocketFactory()));service.events(server::sendEventToUser);
        application.dispatcher().registerPublic("FORGOT_PASSWORD",Phase1Application.safe((ctx,req)->Packet.ok(req.id(),service.reset(ctx,req.payload()))));
    }
    @Test void checkOnlyValidatesWithoutMailOrPasswordMutation()throws Exception{
        String before=hash(2);
        try(var smtp=new LocalSmtpFixture(serverContext,LocalSmtpFixture.Mode.ACCEPT);var c=client()){
            configure(smtp,"localhost");var p=data("email","RECOVER@example.test");p.addProperty("checkOnly",true);
            var r=request(c,"FORGOT_PASSWORD",p);assertTrue(r.successful());assertEquals("recover@example.test",r.payload().get("email").getAsString());
            assertEquals(before,hash(2));assertEquals(0,smtp.connections.get());
            assertEquals("INVALID_REQUEST",request(c,"FORGOT_PASSWORD",data("email","bad@","checkOnly","true")).error().code());
            assertEquals("NOT_FOUND",request(c,"FORGOT_PASSWORD",data("email","missing@example.test")).error().code());
            sql("UPDATE users SET status='LOCKED' WHERE id=2");assertEquals("LOCKED_ACCOUNT",request(c,"FORGOT_PASSWORD",p).error().code());
        }
    }
    @Test void realStartTlsEmailContainsStrongPasswordOnlyDbStoresHashAndOldSessionsEnd()throws Exception{
        String other=hash(3);
        try(var smtp=new LocalSmtpFixture(serverContext,LocalSmtpFixture.Mode.ACCEPT);var c=client();var old=client()){
            configure(smtp,"localhost");assertTrue(login(old,"nguyenvana","Pass@123").successful());
            var payload=data("email","recover@example.test","userId","3","password","Injected@123");
            var result=request(c,"FORGOT_PASSWORD",payload);assertTrue(result.successful());
            var mail=smtp.messages.poll(3,TimeUnit.SECONDS);assertNotNull(mail);String body=(String)mail.getContent();
            String password=body.lines().filter(s->s.startsWith("Mật khẩu mới: ")).findFirst().orElseThrow().substring("Mật khẩu mới: ".length());
            assertTrue(AccountBUS.isStrongPassword(password));assertEquals(16,password.length());assertTrue(smtp.authenticated.get());assertFalse(smtp.authBeforeTls.get());
            assertEquals("recover@example.test",mail.getAllRecipients()[0].toString());assertTrue(org.mindrot.jbcrypt.BCrypt.checkpw(password,hash(2)));
            assertFalse(result.payload().toString().contains(password));assertFalse(result.payload().toString().contains("passwordHash"));assertEquals(other,hash(3));
            assertEquals(0,application.sessions().countForUser(2));awaitOffline(2);
            assertFalse(login(c,"nguyenvana","Pass@123").successful());assertTrue(login(c,"nguyenvana",password).successful());
            assertTrue(new PasswordMailDAO().findLastDelivery("recover@example.test").isEmpty());
        }
    }
    @Test void smtpFailureTimeoutMissingTlsAndUntrustedHostnameKeepOldPassword()throws Exception{
        String before=hash(2);
        for(var mode:List.of(LocalSmtpFixture.Mode.REJECT_AUTH,LocalSmtpFixture.Mode.REJECT_DATA,LocalSmtpFixture.Mode.NO_STARTTLS,LocalSmtpFixture.Mode.HANG_GREETING,LocalSmtpFixture.Mode.ACCEPT)){
            try(var smtp=new LocalSmtpFixture(serverContext,mode);var c=client()){
                configure(smtp,mode==LocalSmtpFixture.Mode.ACCEPT?"127.0.0.1":"localhost");
                assertEquals("MAIL_UNAVAILABLE",request(c,"FORGOT_PASSWORD",data("email","recover@example.test")).error().code());
                assertEquals(before,hash(2));assertEquals(0,smtp.messages.size());assertFalse(smtp.authBeforeTls.get());
                assertTrue(login(c,"nguyenvana","Pass@123").successful());
            }
        }
    }
    @Test void databaseErrorBeforeSmtpSendsNothingAndRollsBack()throws Exception{
        String before=hash(2);
        try(var smtp=new LocalSmtpFixture(serverContext,LocalSmtpFixture.Mode.ACCEPT);var c=client()){
            configure(smtp,"localhost");
            sql("CREATE OR REPLACE FUNCTION phase2_reject_password() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.password_hash<>OLD.password_hash THEN RAISE EXCEPTION 'intentional test failure'; END IF; RETURN NEW; END $$; CREATE TRIGGER phase2_reject_password BEFORE UPDATE ON users FOR EACH ROW EXECUTE FUNCTION phase2_reject_password()");
            try{assertEquals("INTERNAL_ERROR",request(c,"FORGOT_PASSWORD",data("email","recover@example.test")).error().code());assertEquals(0,smtp.connections.get());assertEquals(before,hash(2));}
            finally{sql("DROP TRIGGER IF EXISTS phase2_reject_password ON users; DROP FUNCTION IF EXISTS phase2_reject_password()");}
        }
    }
    @Test void parallelRequestsSendOnlyOneMailAndCooldownRejectsDuplicates()throws Exception{
        try(var smtp=new LocalSmtpFixture(serverContext,LocalSmtpFixture.Mode.ACCEPT);var a=client();var b=client()){
            configure(smtp,"localhost");var barrier=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
            try{
                var first=pool.submit(()->{barrier.await();return request(a,"FORGOT_PASSWORD",data("email","recover@example.test"));});
                var second=pool.submit(()->{barrier.await();return request(b,"FORGOT_PASSWORD",data("email","RECOVER@example.test"));});barrier.countDown();
                var results=List.of(first.get(10,TimeUnit.SECONDS),second.get(10,TimeUnit.SECONDS));assertEquals(1,results.stream().filter(r->r.successful()).count());
                assertEquals("CONFLICT",results.stream().filter(r->!r.successful()).findFirst().orElseThrow().error().code());assertEquals(1,smtp.messages.size());
            }finally{pool.shutdownNow();}
        }
    }
    @Test void remoteBusUsesServerAndCannotFallbackAfterSessionChanges()throws Exception{
        try(var smtp=new LocalSmtpFixture(serverContext,LocalSmtpFixture.Mode.ACCEPT)){
            configure(smtp,"localhost");ClientRuntime.enable(trustedContext,"localhost",server.port());PasswordResetBUS bus=new PasswordResetBUS();
            assertEquals(PasswordResetBUS.CheckStatus.READY,bus.checkEmail("recover@example.test").status());assertEquals(0,smtp.connections.get());
            assertEquals(PasswordResetBUS.ResetStatus.SENT,bus.sendReset("recover@example.test").status());assertEquals(1,smtp.messages.size());
            assertEquals(PasswordResetBUS.ResetStatus.SEND_FAILED,bus.sendReset("recover@example.test").status());
            ClientRuntime.logout();assertThrows(CancellationException.class,()->bus.sendReset("recover@example.test"));
            ClientRuntime.disable();assertThrows(CancellationException.class,()->bus.checkEmail("recover@example.test"));
        }
    }
    @Test void missingSmtpAndRepeatedFailedAttemptsLeavePasswordUsable()throws Exception{
        String before=hash(2);
        try(var c=client()){
            assertEquals("MAIL_UNAVAILABLE",request(c,"FORGOT_PASSWORD",data("email","recover@example.test")).error().code());
            assertEquals(before,hash(2));
        }
        try(var smtp=new LocalSmtpFixture(serverContext,LocalSmtpFixture.Mode.REJECT_AUTH);var c=client()){
            configure(smtp,"localhost");
            for(int i=0;i<3;i++)assertEquals("MAIL_UNAVAILABLE",request(c,"FORGOT_PASSWORD",data("email","recover@example.test")).error().code());
            int connections=smtp.connections.get();
            assertEquals("CONFLICT",request(c,"FORGOT_PASSWORD",data("email","recover@example.test")).error().code());
            assertEquals(connections,smtp.connections.get());assertEquals(before,hash(2));assertTrue(login(c,"nguyenvana","Pass@123").successful());
        }
    }
    @Test void realSwingRequiresConfirmationAndCancelDoesNotSendThenShowsSuccess()throws Exception{
        try(var smtp=new LocalSmtpFixture(serverContext,LocalSmtpFixture.Mode.ACCEPT)){
            configure(smtp,"localhost");ClientRuntime.enable(trustedContext,"localhost",server.port());String before=hash(2);
            var dialog=edt(()->{var d=new ForgotPasswordDialog(null);d.setModal(false);d.setVisible(true);return d;});
            try{
                edt(()->{((JTextField)find(dialog,"recoveryEmail")).setText("recover@example.test");((AbstractButton)find(dialog,"continueRecovery")).doClick();return null;});
                awaitState(dialog,ForgotPasswordState.CONFIRM_RESET);assertEquals(0,smtp.connections.get());assertEquals(before,hash(2));
                edt(()->{((AbstractButton)find(dialog,"cancelRecovery")).doClick();return null;});
                awaitState(dialog,ForgotPasswordState.DEFAULT);assertEquals(0,smtp.connections.get());assertEquals(before,hash(2));
                edt(()->{((AbstractButton)find(dialog,"continueRecovery")).doClick();return null;});awaitState(dialog,ForgotPasswordState.CONFIRM_RESET);
                edt(()->{((AbstractButton)find(dialog,"confirmRecovery")).doClick();return null;});
                assertEquals(ForgotPasswordState.SENDING,edt(dialog::getForgotPasswordState)); // EDT remains free while network runs.
                awaitState(dialog,ForgotPasswordState.SENT);assertEquals(1,smtp.messages.size());assertNotEquals(before,hash(2));
                var image=edt(()->{var b=new BufferedImage(dialog.getWidth(),dialog.getHeight(),BufferedImage.TYPE_INT_RGB);var g=b.createGraphics();dialog.printAll(g);g.dispose();return b;});
                var path=root.resolve("server/target/phase2-ui/u03-success.png");Files.createDirectories(path.getParent());ImageIO.write(image,"png",path.toFile());
            }finally{edt(()->{dialog.dispose();return null;});}
        }
    }
    static <T>T edt(Callable<T> task)throws Exception{if(SwingUtilities.isEventDispatchThread())return task.call();var result=new FutureTask<T>(task);SwingUtilities.invokeAndWait(result);return result.get();}
    static Component find(Container parent,String name){for(Component c:parent.getComponents()){if(name.equals(c.getName()))return c;if(c instanceof Container nested){var found=find(nested,name);if(found!=null)return found;}}return null;}
    private static void awaitState(ForgotPasswordDialog dialog,ForgotPasswordState state)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(System.nanoTime()<end){if(edt(dialog::getForgotPasswordState)==state)return;Thread.sleep(25);}assertEquals(state,edt(dialog::getForgotPasswordState));}
    private static String hash(long id)throws Exception{try(var c=jdbc();var st=c.prepareStatement("SELECT password_hash FROM users WHERE id=?")){st.setLong(1,id);try(var rs=st.executeQuery()){rs.next();return rs.getString(1);}}}
    private static void sql(String query)throws Exception{try(var c=jdbc();var st=c.createStatement()){st.execute(query);}}
}
