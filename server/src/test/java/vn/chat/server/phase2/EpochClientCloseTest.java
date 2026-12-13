package vn.chat.server.phase2;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import vn.chat.server.phase1.PostgresServerSupport;
import vn.chat.user.e2ee.*;
import java.nio.file.Path;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Real connection subscription; deliberately uninterruptible exchange, no private-field access. */
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
@Timeout(25)
class EpochClientCloseTest extends PostgresServerSupport {
    @TempDir Path directory;
    @Test void workerTimeoutStillReleasesVaultAndLateResponseCannotPersist()throws Exception{checkClose(false);}
    @Test void interruptedCloseStillReleasesVaultAndPreservesInterrupt()throws Exception{checkClose(true);}
    private void checkClose(boolean interrupt)throws Exception{
        char[] password="close-regression-vault-password".toCharArray();Path path=directory.resolve("close.vault");
        var vault=LocalKeyVault.open(path,password,1,true);String device=vault.snapshot().getAsJsonObject("device").toString();
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var returned=new CountDownLatch(1);
        var keys=new EpochClient(vault,(command,payload)->{
            entered.countDown();
            // Simulates a transport that ignores cancellation until its own network timeout.
            for(;;)try{release.await();break;}catch(InterruptedException ignored){}
            returned.countDown();throw new IllegalStateException("late transport response");
        });
        try(var connection=client()){
            keys.start(connection,m->fail("No callback after close"));assertTrue(entered.await(3,TimeUnit.SECONDS));
            if(interrupt)Thread.currentThread().interrupt();
            try{
                if(interrupt)assertThrows(InterruptedException.class,keys::close);
                else assertThrows(IllegalStateException.class,keys::close);
                assertEquals(interrupt,Thread.currentThread().isInterrupted());
            }finally{Thread.interrupted();}
            assertThrows(IllegalStateException.class,vault::snapshot);
            // The worker remains blocked: cleanup cannot depend on its cooperation.
            try(var reopened=LocalKeyVault.open(path,password,1,false)){
                assertEquals(device,reopened.snapshot().getAsJsonObject("device").toString());
                keys.close(); // Idempotent even after the first close reported a timeout.
                release.countDown();assertTrue(returned.await(3,TimeUnit.SECONDS));
            }
            try(var reopened=LocalKeyVault.open(path,password,1,false)){
                assertEquals(device,reopened.snapshot().getAsJsonObject("device").toString());
                assertTrue(reopened.snapshot().getAsJsonObject("inbox").isEmpty());
            }
        }finally{release.countDown();keys.close();}
    }
}
