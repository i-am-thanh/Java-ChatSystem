package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.common.mock.MockDatabase;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresLoginTest extends PostgresServerSupport {
    @Test void bcryptLoginUsesDatabaseAndSafeResponse() throws Exception {
        MockDatabase.getInstance().clear();
        try(var client=client()){
            var payload=data("username"," NGUYENVANA ","password","Pass@123","role","ADMIN","userId","1");
            var response=request(client,"LOGIN",payload);
            assertTrue(response.successful());
            var session=response.payload().getAsJsonObject("session");
            assertEquals(2,session.get("userId").getAsLong());
            assertEquals("USER",session.get("role").getAsString());
            assertEquals("nguyenvana",response.payload().getAsJsonObject("user").get("username").getAsString());
            assertFalse(response.payload().toString().contains("password"));
            assertFalse(response.payload().toString().contains("Pass@123"));
            assertTrue(online(2));
            assertTrue(request(client,"WHOAMI",data()).successful());
            assertEquals("ALREADY_AUTHENTICATED",login(client,"admin","Admin@123").error().code());
            assertEquals("FORBIDDEN",request(client,"ADMIN_PING",data()).error().code());
        }
        awaitOffline(2);
    }
    @Test void invalidLockedAndOversizedCredentialsCreateNoSession() throws Exception {
        try(var client=client()){
            assertEquals("INVALID_CREDENTIALS",login(client,"nguyenvana","wrong").error().code());
            assertEquals("INVALID_CREDENTIALS",login(client,"missing","Pass@123").error().code());
            assertEquals("LOCKED_ACCOUNT",login(client,"nguyenlocked","Pass@123").error().code());
            assertEquals("INVALID_REQUEST",login(client," ","Pass@123").error().code());
            assertEquals("INVALID_CREDENTIALS",login(client,"nguyenvana","a".repeat(73)).error().code());
            assertEquals(0,application.sessions().size());
            assertFalse(online(2));
        }
    }
    @Test void multipleSessionsKeepPresenceUntilLastDisconnect() throws Exception {
        try(var first=client();var second=client()){
            assertTrue(login(first,"nguyenvana","Pass@123").successful());
            assertTrue(login(second,"nguyenvana","Pass@123").successful());
            assertEquals(2,application.sessions().countForUser(2));
            assertTrue(request(first,"LOGOUT",data()).successful());
            assertTrue(online(2));
            assertEquals("UNAUTHENTICATED",request(first,"WHOAMI",data()).error().code());
            assertTrue(request(second,"WHOAMI",data()).successful());
        }
        awaitOffline(2);
    }
    @Test void roleAndAccountStatusAreReadFromPostgres() throws Exception {
        try(var connection=jdbc();var sql=connection.createStatement()){
            sql.executeUpdate("UPDATE users SET username='operator-renamed' WHERE id=1");
        }
        try(var admin=client()){
            assertTrue(login(admin,"operator-renamed","Admin@123").successful());
            assertTrue(request(admin,"ADMIN_PING",data()).successful());
            try(var connection=jdbc();var sql=connection.createStatement()){
                sql.executeUpdate("UPDATE users SET status='LOCKED' WHERE id=1");
            }
            assertEquals("LOCKED_ACCOUNT",request(admin,"WHOAMI",data()).error().code());
            assertEquals(0,application.sessions().size());
        }
        awaitOffline(1);
    }
}
