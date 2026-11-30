package vn.chat.server.phase1;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mindrot.jbcrypt.BCrypt;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresRegistrationTest extends PostgresServerSupport {
    private JsonObject registration(String username,String email){
        JsonObject payload=data("username",username,"email",email,"password","NewPass@123","confirmation","NewPass@123",
                "fullName","Người dùng mới","birthDate","2003-05-20","gender","OTHER");
        payload.addProperty("acceptedTerms",true);payload.addProperty("role","ADMIN");return payload;
    }
    @Test void registrationPersistsBcryptAndCannotEscalateRole() throws Exception {
        try(var client=client()){
            var response=request(client,"REGISTER",registration(" newaccount ","newaccount@example.com"));
            assertTrue(response.successful());assertEquals(27,count("users"));
            var user=response.payload().getAsJsonObject("user");
            assertEquals("USER",user.get("role").getAsString());assertFalse(user.get("online").getAsBoolean());
            assertEquals("2003-05-20",user.get("dateOfBirth").getAsString());
            assertFalse(response.payload().toString().contains("password"));
            try(var connection=jdbc();var statement=connection.createStatement();var rows=statement.executeQuery("SELECT password_hash FROM users WHERE username='newaccount'")){
                assertTrue(rows.next());String hash=rows.getString(1);assertTrue(hash.startsWith("$2a$12$"));
                assertTrue(BCrypt.checkpw("NewPass@123",hash));assertFalse(hash.contains("NewPass@123"));
            }
            assertEquals("UNAUTHENTICATED",request(client,"WHOAMI",data()).error().code());
            assertTrue(login(client,"newaccount","NewPass@123").successful());
        }
    }
    @Test void validationAndDuplicatesDoNotWriteRows() throws Exception {
        try(var client=client()){
            assertEquals("DUPLICATE_USERNAME",request(client,"REGISTER",registration("NGUYENVANA","unique@example.com")).error().code());
            assertEquals("DUPLICATE_EMAIL",request(client,"REGISTER",registration("uniqueaccount","NGUYENVANA@GMAIL.COM")).error().code());
            for(String field:new String[]{"password","email","birthDate","gender","confirmation","fullName"}){
                var bad=registration("validaccount","valid@example.com");bad.addProperty(field,field.equals("birthDate")?"2999-01-01":"bad");
                if(field.equals("fullName"))bad.addProperty(field," ");
                assertEquals("INVALID_REQUEST",request(client,"REGISTER",bad).error().code(),field);
            }
            var consent=registration("validaccount","valid@example.com");consent.addProperty("acceptedTerms",false);
            assertEquals("INVALID_REQUEST",request(client,"REGISTER",consent).error().code());
            assertEquals(26,count("users"));
        }
    }
    @Test void concurrentRegistrationCreatesOnlyOneCaseInsensitiveIdentity() throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try(var first=client();var second=client()){
            CountDownLatch start=new CountDownLatch(1);
            var a=pool.submit(()->{start.await();return request(first,"REGISTER",registration("raceaccount","race1@example.com"));});
            var b=pool.submit(()->{start.await();return request(second,"REGISTER",registration("RACEACCOUNT","race2@example.com"));});
            start.countDown();var ra=a.get(10,TimeUnit.SECONDS);var rb=b.get(10,TimeUnit.SECONDS);
            assertNotEquals(ra.successful(),rb.successful());
            assertEquals("DUPLICATE_USERNAME",(ra.successful()?rb:ra).error().code());
            assertEquals(27,count("users"));
        }finally{pool.shutdownNow();}
    }
}
