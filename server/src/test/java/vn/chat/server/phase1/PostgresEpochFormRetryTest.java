package vn.chat.server.phase1;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.chat.common.net.ServerConnection;
import vn.chat.server.handler.group.EpochGroupService;
import vn.chat.server.net.EventRouter;
import vn.chat.user.e2ee.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeoutException;
import static org.junit.jupiter.api.Assertions.*;

/** Calls the same create/rotate API as GroupDialog against real PostgreSQL/TLS.
 * Lost request/response is injected at the client's Exchange boundary. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:55433/chatme_phase1_test")
class PostgresEpochFormRetryTest extends PostgresServerSupport {
    @TempDir Path directory;
    static final char[] PASSWORD="private-retry-test-vault-password".toCharArray();
    @Override @BeforeEach void resetPostgres()throws Exception{
        try(var c=jdbc();var s=c.createStatement()){
            s.execute(Files.readString(root.resolve("script/08_group_epoch_v1.sql")));
            s.execute(Files.readString(root.resolve("script/09_e2ee_leave_requests.sql")));
            s.execute("TRUNCATE users,conversations RESTART IDENTITY CASCADE");
            String hash=org.mindrot.jbcrypt.BCrypt.hashpw("Pass@123",org.mindrot.jbcrypt.BCrypt.gensalt(4));
            try(var p=c.prepareStatement("INSERT INTO users(id,username,password_hash,full_name,email) VALUES (?,?,?,? ,?)")){
                for(int i=1;i<=3;i++){p.setLong(1,i);p.setString(2,"retry"+i);p.setString(3,hash);p.setString(4,"Retry "+i);p.setString(5,"retry"+i+"@example.test");p.executeUpdate();}
            }
        }
    }
    static final class Loss implements EpochClient.Exchange {
        final ServerConnection connection;String command;boolean after;String captured;
        Loss(ServerConnection connection){this.connection=connection;}
        public JsonObject call(String cmd,JsonObject p)throws Exception{
            if(cmd.equals(command)){command=null;captured=p.toString();if(after)ok(cmd,p);throw new TimeoutException("injected lost "+(after?"response":"request"));}
            if((cmd.equals("E2EE_GROUP_CREATE")||cmd.equals("E2EE_GROUP_ROTATE"))&&captured!=null){assertEquals(captured,p.toString(),"retry must retain exact signed payload");captured=null;}
            return ok(cmd,p);
        }
        JsonObject ok(String cmd,JsonObject p)throws Exception{var r=request(connection,cmd,p);assertTrue(r.successful(),()->cmd+": "+r.error());return r.payload();}
    }
    long scalar(String query)throws Exception{try(var c=jdbc();var s=c.createStatement();var r=s.executeQuery(query)){r.next();return r.getLong(1);}}
    @ParameterizedTest @ValueSource(booleans={false,true})
    void formRetryRetainsCreateAndRemoveAcrossRestart(boolean afterCommit)throws Exception{
        EpochGroupService.register(application.dispatcher(),new EventRouter());
        try(var ca=client();var cb=client();var cc=client()){
            assertTrue(login(ca,"retry1","Pass@123").successful());assertTrue(login(cb,"retry2","Pass@123").successful());assertTrue(login(cc,"retry3","Pass@123").successful());
            var loss=new Loss(ca);String group;
            try(var bv=LocalKeyVault.open(directory.resolve("b"),PASSWORD,2,true);var cv=LocalKeyVault.open(directory.resolve("c"),PASSWORD,3,true);
                var b=new EpochClient(bv,(cmd,p)->new Loss(cb).ok(cmd,p));var other=new EpochClient(cv,(cmd,p)->new Loss(cc).ok(cmd,p))){
                b.register();other.register();
                try(var av=LocalKeyVault.open(directory.resolve("a"),PASSWORD,1,true);var a=new EpochClient(av,loss)){
                    a.register();loss.command="E2EE_GROUP_CREATE";loss.after=afterCommit;
                    assertThrows(TimeoutException.class,()->a.create("Retry group",List.of(2L,3L)));
                    assertEquals(afterCommit?1:0,scalar("SELECT count(*) FROM e2ee_groups"));
                    assertEquals(1,a.pendingOperations().size());
                }
                try(var av=LocalKeyVault.open(directory.resolve("a"),PASSWORD,1,false);var a=new EpochClient(av,loss)){
                    assertThrows(IllegalStateException.class,()->a.create("Changed form",List.of(2L)));
                    var created=a.create("Retry group",List.of(3L,2L));group=created.getAsJsonObject("manifest").get("groupId").getAsString();
                    assertEquals(1,scalar("SELECT count(*) FROM e2ee_groups"));assertTrue(a.pendingOperations().isEmpty());
                    loss.command="E2EE_GROUP_ROTATE";loss.after=afterCommit;
                    assertThrows(TimeoutException.class,()->a.rotate(group,"REMOVE",3));
                    assertThrows(IllegalStateException.class,()->a.rotate(group,"ADD",3));
                    assertEquals(1,a.pendingOperations().size());
                }
                try(var av=LocalKeyVault.open(directory.resolve("a"),PASSWORD,1,false);var a=new EpochClient(av,loss)){
                    a.rotate(group,"REMOVE",3);assertTrue(a.pendingOperations().isEmpty());
                    assertEquals(2,scalar("SELECT epoch FROM e2ee_groups"));
                    assertEquals(2,av.snapshot().getAsJsonObject("epochs").size());
                    assertThrows(IllegalStateException.class,()->a.rotate(group,"REMOVE",3));
                    assertEquals(2,av.snapshot().getAsJsonObject("epochs").size());
                    a.resolveConflict(group);a.rotate(group,"ADD",3);assertTrue(a.pendingOperations().isEmpty());
                    assertEquals(3,scalar("SELECT epoch FROM e2ee_groups"));
                    assertEquals(3,scalar("SELECT count(*) FROM group_events"));
                    assertEquals(3,av.snapshot().getAsJsonObject("epochs").size());
                    for(var e:av.snapshot().getAsJsonObject("epochs").entrySet())assertFalse(e.getValue().getAsJsonObject().get("candidate").getAsBoolean());
                    var sent=a.send(group,"after retry").getAsJsonObject("message");assertEquals("after retry",b.accept(sent));
                }
            }
        }
    }
}
