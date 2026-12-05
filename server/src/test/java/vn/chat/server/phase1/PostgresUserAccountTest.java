package vn.chat.server.phase1;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.enums.Gender;
import vn.chat.user.bus.*;
import vn.chat.user.net.ClientRuntime;
import javax.swing.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresUserAccountTest extends PostgresServerSupport {
    @BeforeEach void realClient(){MockDatabase.getInstance().clear();ClientRuntime.enable(trustedContext,"localhost",server.port());}
    @AfterEach void closeClient(){ClientRuntime.disable();}
    @Test void registrationBusPersistsWithoutMockOrAutomaticSession(){
        var bus=new AccountBUS();var input=new AccountBUS.RegistrationInput("swing-vy","Người Dùng Swing","swing@example.com","HCM","29/02/2000",Gender.FEMALE,"Swing@123","Swing@123",true);
        var result=bus.register(input);assertEquals(AccountBUS.RegistrationStatus.SUCCESS,result.status());
        assertNull(result.user().getPassword());assertNull(ClientRuntime.currentUser());
        assertEquals(AccountBUS.RegistrationStatus.DUPLICATE_USERNAME,bus.register(input).status());
        var logged=bus.authenticate("swing-vy","Swing@123");assertEquals(AccountBUS.LoginStatus.SUCCESS,logged.status());assertEquals("Người Dùng Swing",logged.user().getFullName());
    }
    @Test void accountAndProfileBusUseTlsAndCachedProfileDoesNotBlockEdt()throws Exception{
        var bus=new AccountBUS();assertEquals(AccountBUS.LoginStatus.INVALID_CREDENTIALS,bus.authenticate("nguyenvana","wrong").status());
        assertEquals(AccountBUS.LoginStatus.LOCKED_ACCOUNT,bus.authenticate("nguyenlocked","Pass@123").status());
        var user=bus.authenticate("nguyenvana","Pass@123").user();assertNotNull(user);assertNull(user.getPassword());
        var profile=new ProfileBUS(999L); // ID truyền từ GUI không thể thay actor của server.
        var result=profile.saveProfile(new ProfileBUS.ProfileInput("Swing Đã Lưu","swing-updated@example.com","HCM","20/05/2003",Gender.MALE));
        assertEquals(ProfileBUS.Status.SUCCESS,result.status());assertEquals(2,result.profile().id());
        assertEquals(ProfileBUS.Status.DUPLICATE_EMAIL,profile.saveProfile(new ProfileBUS.ProfileInput("Bad","admin@chat.vn","","",Gender.OTHER)).status());
        var panel=new AtomicReference<vn.chat.user.gui.account.ProfilePanel>();
        SwingUtilities.invokeAndWait(()->{
            assertEquals("Swing Đã Lưu",profile.getProfile().fullName());
            assertThrows(IllegalStateException.class,()->ClientRuntime.call("PROFILE_GET",ClientRuntime.data()));
            panel.set(new vn.chat.user.gui.account.ProfilePanel(user));panel.get().close();
        });
    }
    @Test void usernameAndPasswordBusPreserveUiResultsAndPersist()throws Exception{
        new AccountBUS().authenticate("nguyenvana","Pass@123");var profile=new ProfileBUS(2L);
        assertEquals(ProfileBUS.Status.WRONG_PASSWORD,profile.changeUsername("vy-renamed","wrong").status());
        assertEquals(ProfileBUS.Status.SUCCESS,profile.checkUsername("vy-renamed","Pass@123").status());
        assertEquals("nguyenvana",ClientRuntime.currentUser().getUsername());
        assertEquals(ProfileBUS.Status.SUCCESS,profile.changeUsername("vy-renamed","Pass@123").status());
        assertEquals(ProfileBUS.Status.SUCCESS,profile.changePassword("Pass@123","Changed@123","Changed@123").status());
        ClientRuntime.logout();awaitOffline(2);
        assertEquals(AccountBUS.LoginStatus.INVALID_CREDENTIALS,new AccountBUS().authenticate("vy-renamed","Pass@123").status());
        assertEquals(AccountBUS.LoginStatus.SUCCESS,new AccountBUS().authenticate("vy-renamed","Changed@123").status());
        assertEquals(PasswordResetBUS.CheckStatus.READY,new PasswordResetBUS().checkEmail("nguyenvana@gmail.com").status()); // U03 Phase 2 đã có handler kiểm tra readonly.
    }
}
