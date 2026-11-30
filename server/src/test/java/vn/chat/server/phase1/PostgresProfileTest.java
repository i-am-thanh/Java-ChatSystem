package vn.chat.server.phase1;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class PostgresProfileTest extends PostgresServerSupport {
    @Test void ownProfileUpdatesPersistAndIgnoreForgedIdentityAndRole()throws Exception{
        try(var client=client()){
            assertEquals("UNAUTHENTICATED",request(client,"PROFILE_GET",data()).error().code());
            login(client,"nguyenvana","Pass@123");
            var payload=data("fullName","Họ Tên Mới","email","changed@example.com","address","Địa chỉ mới",
                    "birthDate","2000-02-29","gender","OTHER","userId","1","role","ADMIN","password","hacked","status","LOCKED");
            var response=request(client,"PROFILE_UPDATE",payload);assertTrue(response.successful());
            var user=request(client,"PROFILE_GET",data()).payload().getAsJsonObject("user");
            assertEquals(2,user.get("id").getAsLong());assertEquals("Họ Tên Mới",user.get("fullName").getAsString());
            assertEquals("USER",user.get("role").getAsString());assertEquals("ACTIVE",user.get("status").getAsString());
            assertEquals("2000-02-29",user.get("dateOfBirth").getAsString());
            assertFalse(user.has("password"));
        }
        try(var other=client()){assertTrue(login(other,"nguyenvana","Pass@123").successful());}
    }
    @Test void invalidAndDuplicateProfileWritesAreAtomic()throws Exception{
        try(var client=client()){
            login(client,"nguyenvana","Pass@123");
            var original=request(client,"PROFILE_GET",data()).payload().getAsJsonObject("user").get("fullName").getAsString();
            var payload=data("fullName","Must not persist","email","ADMIN@CHAT.VN","gender","MALE");
            assertEquals("DUPLICATE_EMAIL",request(client,"PROFILE_UPDATE",payload).error().code());
            payload.addProperty("email","invalid-email");
            assertEquals("INVALID_REQUEST",request(client,"PROFILE_UPDATE",payload).error().code());
            payload.addProperty("email","valid@example.com");payload.addProperty("birthDate","2025-02-29");
            assertEquals("INVALID_REQUEST",request(client,"PROFILE_UPDATE",payload).error().code());
            assertEquals(original,request(client,"PROFILE_GET",data()).payload().getAsJsonObject("user").get("fullName").getAsString());
        }
    }
    @Test void usernameCheckDoesNotWriteAndCommitRefreshesSessions()throws Exception{
        try(var client=client();var other=client()){
            login(client,"nguyenvana","Pass@123");login(other,"nguyenvana","Pass@123");
            var payload=data("username","renamed-vy","currentPassword","wrong");
            assertEquals("WRONG_PASSWORD",request(client,"USERNAME_CHANGE",payload).error().code());
            payload.addProperty("currentPassword","Pass@123");payload.addProperty("username","ADMIN");
            assertEquals("DUPLICATE_USERNAME",request(client,"USERNAME_CHANGE",payload).error().code());
            payload.addProperty("username","renamed-vy");payload.addProperty("commit",false);
            assertTrue(request(client,"USERNAME_CHANGE",payload).successful());
            assertEquals("nguyenvana",request(client,"WHOAMI",data()).payload().getAsJsonObject("session").get("username").getAsString());
            payload.addProperty("commit",true);assertTrue(request(client,"USERNAME_CHANGE",payload).successful());
            assertEquals("renamed-vy",request(other,"WHOAMI",data()).payload().getAsJsonObject("session").get("username").getAsString());
        }
        try(var client=client()){
            assertEquals("INVALID_CREDENTIALS",login(client,"nguyenvana","Pass@123").error().code());
            assertTrue(login(client,"renamed-vy","Pass@123").successful());
        }
    }
}
