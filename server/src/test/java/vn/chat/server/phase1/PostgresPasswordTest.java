package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mindrot.jbcrypt.BCrypt;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresPasswordTest extends PostgresServerSupport {
    private String hash()throws Exception{
        try(var connection=jdbc();var statement=connection.createStatement();var rows=statement.executeQuery("SELECT password_hash FROM users WHERE id=2")){
            rows.next();return rows.getString(1);
        }
    }
    @Test void changePasswordPersistsHashAndOnlyNewPasswordCanLogin()throws Exception{
        try(var client=client()){
            login(client,"nguyenvana","Pass@123");String original=hash();
            var response=request(client,"PASSWORD_CHANGE",data("currentPassword","Pass@123","newPassword","Changed@123","confirmation","Changed@123","userId","1"));
            assertTrue(response.successful());assertNotEquals(original,hash());
            assertTrue(hash().startsWith("$2a$12$"));assertTrue(BCrypt.checkpw("Changed@123",hash()));
            assertFalse(BCrypt.checkpw("Pass@123",hash()));assertFalse(response.payload().toString().contains("password"));
            assertTrue(request(client,"PROFILE_GET",data()).successful());request(client,"LOGOUT",data());
            assertEquals("INVALID_CREDENTIALS",login(client,"nguyenvana","Pass@123").error().code());
            assertTrue(login(client,"nguyenvana","Changed@123").successful());
        }
        try(var admin=client()){assertTrue(login(admin,"admin","Admin@123").successful());}
    }
    @Test void wrongPasswordMismatchWeakAndUtf8OverflowDoNotChangeHash()throws Exception{
        try(var client=client()){
            assertEquals("UNAUTHENTICATED",request(client,"PASSWORD_CHANGE",data()).error().code());
            login(client,"nguyenvana","Pass@123");String original=hash();
            assertEquals("WRONG_PASSWORD",request(client,"PASSWORD_CHANGE",data("currentPassword","wrong","newPassword","Changed@123","confirmation","Changed@123")).error().code());
            for(String value:new String[]{"weak", "Aa1!"+"ệ".repeat(30)}){
                assertEquals("INVALID_REQUEST",request(client,"PASSWORD_CHANGE",data("currentPassword","Pass@123","newPassword",value,"confirmation",value)).error().code());
            }
            assertEquals("INVALID_REQUEST",request(client,"PASSWORD_CHANGE",data("currentPassword","Pass@123","newPassword","Changed@123","confirmation","mismatch")).error().code());
            assertEquals(original,hash());
        }
    }
}
