package vn.chat.server.phase2;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.server.phase1.PostgresServerSupport;
import vn.chat.common.enums.Gender;
import vn.chat.user.bus.*;
import vn.chat.user.net.ClientRuntime;
import vn.chat.user.gui.account.*;
import javax.swing.*;
import java.util.concurrent.CancellationException;
import static org.junit.jupiter.api.Assertions.*;
import static vn.chat.server.phase2.Phase2PasswordResetTest.*;
import static vn.chat.server.phase2.Phase2FriendActionsTest.*;

@Timeout(25)
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class Phase2AccountReviewTest extends PostgresServerSupport {
    @BeforeEach void runtime(){ClientRuntime.enable(trustedContext,"localhost",server.port());}
    @AfterEach void closeRuntime(){ClientRuntime.disable();}
    private static AccountBUS.RegistrationInput registration(){return new AccountBUS.RegistrationInput("detached-account","Detached","detached@example.test","","",Gender.OTHER,"Valid@123","Valid@123",true);}
    @Test void oldAccountAndProfileBusCannotReadOrMutateNextLogin()throws Exception{
        var account=new AccountBUS();var user=account.authenticate("nguyenvana","Pass@123").user();var profile=new ProfileBUS(2L);
        assertEquals(2,profile.getProfile().id());ClientRuntime.logout();new AccountBUS().authenticate("tranthib","Pass@123");
        assertThrows(CancellationException.class,()->account.register(registration()));
        assertThrows(CancellationException.class,()->account.forgotPassword("tranthib@gmail.com"));
        assertThrows(CancellationException.class,()->account.updateProfile(user));
        assertThrows(CancellationException.class,()->profile.saveProfile(new ProfileBUS.ProfileInput("Must not save","detached@example.test","","",Gender.OTHER)));
        assertThrows(CancellationException.class,profile::getProfile);
        edt(()->{assertThrows(CancellationException.class,profile::getProfile);return null;});
        assertEquals("Trần Thị Bích",new ProfileBUS(3L).getProfile().fullName());assertEquals(0,queryCount("SELECT count(*) FROM users WHERE username='detached-account' OR email='detached@example.test'"));
        ClientRuntime.disable();assertThrows(CancellationException.class,()->account.authenticate("nguyenvana","Pass@123"));assertThrows(CancellationException.class,()->profile.changePassword("Pass@123","Changed@123","Changed@123"));
    }
    @Test void publicRecoveryForLockedAccountDoesNotInvalidateLoginConnection(){
        var recovery=new PasswordResetBUS();var failure=assertThrows(ClientRuntime.RemoteFailure.class,()->recovery.checkEmail("locked@gmail.com"));assertEquals("LOCKED_ACCOUNT",failure.code());
        assertTrue(ClientRuntime.isCurrentSession(ClientRuntime.sessionToken()));assertEquals(AccountBUS.LoginStatus.SUCCESS,new AccountBUS().authenticate("nguyenvana","Pass@123").status());
        assertEquals(PasswordResetBUS.CheckStatus.EMAIL_NOT_FOUND,recovery.checkEmail("missing@example.test").status());
        assertEquals(PasswordResetBUS.CheckStatus.INVALID_EMAIL,recovery.checkEmail("bad@").status());
    }
    @Test void u03ShowsLockedAccountMessageAndKeepsFormResponsive()throws Exception{
        var dialog=edt(()->{var d=new ForgotPasswordDialog(null);d.setModal(false);d.setVisible(true);return d;});
        try{
            edt(()->{((JTextField)find(dialog,"recoveryEmail")).setText("locked@gmail.com");return null;});click(dialog,"continueRecovery");
            await(()->dialog.getForgotPasswordState()==ForgotPasswordState.SEND_FAILED);
            assertTrue(edt(()->((JLabel)find(dialog,"recoveryAlertText")).getText()).contains("Tài khoản đã bị khóa"));
            assertTrue(edt(()->find(dialog,"recoveryEmail").isEnabled()));
            edt(()->{((JTextField)find(dialog,"recoveryEmail")).setText("nguyenvana@gmail.com");return null;});click(dialog,"continueRecovery");
            await(()->dialog.getForgotPasswordState()==ForgotPasswordState.CONFIRM_RESET);
            assertTrue(new AccountBUS().authenticate("nguyenvana","Pass@123").status()==AccountBUS.LoginStatus.SUCCESS);
        }finally{edt(()->{dialog.dispose();return null;});}
    }
}
