package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresLoginAuditTest extends PostgresServerSupport {
    @Test void eachSuccessfulLoginCreatesExactlyOneAuditAndOpenEvent()throws Exception{
        long history=count("login_history"),events=count("app_open_events");
        try(var client=client()){
            assertEquals("INVALID_CREDENTIALS",login(client,"nguyenvana","wrong").error().code());
            assertEquals("LOCKED_ACCOUNT",login(client,"nguyenlocked","Pass@123").error().code());
            assertEquals(history,count("login_history"));assertEquals(events,count("app_open_events"));
            var payload=data("username","nguyenvana","password","Pass@123","ipAddress","evil-client-value","deviceInfo","Test device");
            assertTrue(request(client,"LOGIN",payload).successful());
            request(client,"WHOAMI",data());request(client,"PING",data());login(client,"nguyenvana","Pass@123");
            assertEquals(history+1,count("login_history"));assertEquals(events+1,count("app_open_events"));
            try(var connection=jdbc();var statement=connection.createStatement();var rows=statement.executeQuery("SELECT username,full_name,ip_address,device_info,login_time FROM login_history ORDER BY id DESC LIMIT 1")){
                rows.next();assertEquals("nguyenvana",rows.getString(1));assertEquals("Nguyễn Văn An",rows.getString(2));
                assertEquals("127.0.0.1",rows.getString(3));assertEquals("Test device",rows.getString(4));assertNotNull(rows.getObject(5));
            }
            request(client,"LOGOUT",data());assertTrue(login(client,"nguyenvana","Pass@123").successful());
            assertEquals(history+2,count("login_history"));assertEquals(events+2,count("app_open_events"));
        }
    }
    @Test void failureInAppOpenRollsBackHistoryOnlineAndSession()throws Exception{
        long history=count("login_history"),events=count("app_open_events");
        try(var connection=jdbc();var statement=connection.createStatement()){
            statement.execute("CREATE OR REPLACE FUNCTION test_reject_open() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'simulated audit failure'; END $$");
            statement.execute("CREATE TRIGGER test_reject_open BEFORE INSERT ON app_open_events FOR EACH ROW EXECUTE FUNCTION test_reject_open()");
        }
        try(var client=client()){
            assertEquals("INTERNAL_ERROR",login(client,"nguyenvana","Pass@123").error().code());
            assertEquals(history,count("login_history"));assertEquals(events,count("app_open_events"));
            assertFalse(online(2));assertEquals(0,application.sessions().size());
            assertEquals("UNAUTHENTICATED",request(client,"WHOAMI",data()).error().code());
        }finally{
            try(var connection=jdbc();var statement=connection.createStatement()){
                statement.execute("DROP TRIGGER IF EXISTS test_reject_open ON app_open_events");
                statement.execute("DROP FUNCTION IF EXISTS test_reject_open()");
            }
        }
    }
}
