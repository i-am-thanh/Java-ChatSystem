package vn.chat.server.phase2;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.*;
import org.junit.jupiter.api.io.TempDir;
import vn.chat.common.crypto.EpochCrypto;
import vn.chat.user.e2ee.LocalKeyVault;
import java.nio.file.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledOnOs(OS.WINDOWS)
class AutomaticVaultTest {
    @TempDir Path directory;
    private static String digest(JsonObject state){return EpochCrypto.hash(state.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    @Test void dpapiVaultRestartsInIndependentJava17ProcessWithoutPassword()throws Exception{
        Path file=directory.resolve("automatic.vault");String fingerprint;
        try(var v=LocalKeyVault.openAutomatic(file,71,"test-server:user:71",true)){
            fingerprint=EpochCrypto.fingerprint(v.snapshot().getAsJsonObject("device"));v.update(s->s.addProperty("fixture","never-store-plain-state"));
            String encoded=Files.readString(file);assertFalse(encoded.contains("never-store-plain-state"));assertFalse(encoded.contains(v.snapshot().get("signPrivate").getAsString()));
            assertThrows(Exception.class,()->LocalKeyVault.openAutomatic(file,71,"test-server:user:71",false));
        }
        String cp=System.getProperty("surefire.test.class.path",System.getProperty("java.class.path"));
        Process process=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java.exe").toString(),"-cp",cp,AutomaticVaultProbe.class.getName(),file.toString()).redirectError(directory.resolve("child-error.txt").toFile()).start();
        assertTrue(process.waitFor(20,TimeUnit.SECONDS));assertEquals(0,process.exitValue());assertEquals(fingerprint,new String(process.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).trim());
    }
    @Test void changedBindingAccountCorruptionAndMissingVaultNeverOverwrite()throws Exception{
        Path file=directory.resolve("automatic.vault");try(var v=LocalKeyVault.openAutomatic(file,71,"server:user:71",true)){}
        byte[] original=Files.readAllBytes(file);
        assertThrows(Exception.class,()->LocalKeyVault.openAutomatic(file,71,"different-server:user:71",true));assertArrayEquals(original,Files.readAllBytes(file));
        assertThrows(Exception.class,()->LocalKeyVault.openAutomatic(file,72,"server:user:71",true));assertArrayEquals(original,Files.readAllBytes(file));
        var record=JsonParser.parseString(Files.readString(file)).getAsJsonObject();String protectedKey=record.get("protectedKey").getAsString();byte[] bytes=EpochCrypto.decode(protectedKey);bytes[bytes.length/2]^=1;record.addProperty("protectedKey",EpochCrypto.b64(bytes));Files.writeString(file,record.toString());byte[] bad=Files.readAllBytes(file);
        assertThrows(Exception.class,()->LocalKeyVault.openAutomatic(file,71,"server:user:71",true));assertArrayEquals(bad,Files.readAllBytes(file));
        Files.write(file,original);record=JsonParser.parseString(Files.readString(file)).getAsJsonObject();byte[] cipher=EpochCrypto.decode(record.get("ciphertext").getAsString());cipher[0]^=1;record.addProperty("ciphertext",EpochCrypto.b64(cipher));Files.writeString(file,record.toString());bad=Files.readAllBytes(file);
        assertThrows(Exception.class,()->LocalKeyVault.openAutomatic(file,71,"server:user:71",true));assertArrayEquals(bad,Files.readAllBytes(file));
        Path absent=directory.resolve("absent");assertThrows(Exception.class,()->LocalKeyVault.openAutomatic(absent,71,"server:user:71",false));assertFalse(Files.exists(absent));
    }
    @Test void explicitLegacyImportPreservesAllStateAndOriginalFile()throws Exception{
        Path old=directory.resolve("password.vault"),target=directory.resolve("automatic.vault");char[] password="isolated-legacy-vault-password".toCharArray();String hash;
        try(var v=LocalKeyVault.open(old,password,71,true)){
            v.update(s->{s.getAsJsonObject("pins").addProperty("99","fixture-pin");s.getAsJsonObject("outbox").addProperty("pending-fixture","saved-ciphertext");s.getAsJsonObject("inbox").addProperty("inbox-fixture","saved-history");});
            hash=digest(v.snapshot());try(var imported=LocalKeyVault.importAutomatic(target,71,"server:user:71",v.snapshot())){assertEquals(hash,digest(imported.snapshot()));}
        }
        byte[] before=Files.readAllBytes(old);try(var v=LocalKeyVault.openAutomatic(target,71,"server:user:71",false)){assertEquals(hash,digest(v.snapshot()));assertThrows(Exception.class,()->LocalKeyVault.importAutomatic(target,71,"server:user:71",v.snapshot()));}
        assertArrayEquals(before,Files.readAllBytes(old));try(var v=LocalKeyVault.open(old,password,71,false)){assertEquals(hash,digest(v.snapshot()));}
    }
    @Test void invalidTargetFailsWithoutReplacingIt()throws Exception{
        Path file=directory.resolve("directory-instead-of-vault");Files.createDirectory(file);
        assertThrows(Exception.class,()->LocalKeyVault.openAutomatic(file,71,"server:user:71",true));assertTrue(Files.isDirectory(file));
    }
    public static class AutomaticVaultProbe {
        public static void main(String[] args)throws Exception{
            try(var v=LocalKeyVault.openAutomatic(Path.of(args[0]),71,"test-server:user:71",false)){
                if(!"never-store-plain-state".equals(v.snapshot().get("fixture").getAsString()))throw new AssertionError("State did not survive restart");
                System.out.println(EpochCrypto.fingerprint(v.snapshot().getAsJsonObject("device")));
            }
        }
    }
}
