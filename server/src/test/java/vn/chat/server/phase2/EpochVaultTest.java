package vn.chat.server.phase2;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import vn.chat.user.e2ee.LocalKeyVault;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

final class EpochVaultTest {
    @TempDir Path directory;
    @Test void encryptedRestartAndWrongPasswordDoNotOverwriteVault()throws Exception{
        Path path=directory.resolve("keys.vault");char[] password="isolated-vault-password-17".toCharArray();String device;
        try(var vault=LocalKeyVault.open(path,password,71,true)){
            var snapshot=vault.snapshot();device=snapshot.getAsJsonObject("device").get("deviceId").getAsString();
            String file=Files.readString(path);
            assertFalse(file.contains(snapshot.get("signPrivate").getAsString()));assertFalse(file.contains(snapshot.get("wrapPrivate").getAsString()));
            vault.update(s->s.addProperty("fixture","secret-visible-only-after-unlock"));assertFalse(Files.readString(path).contains("secret-visible-only-after-unlock"));
            assertThrows(Exception.class,()->LocalKeyVault.open(path,password,71,false));
        }
        byte[] before=Files.readAllBytes(path);
        assertThrows(Exception.class,()->LocalKeyVault.open(path,"incorrect-vault-password".toCharArray(),71,false));assertArrayEquals(before,Files.readAllBytes(path));
        assertThrows(Exception.class,()->LocalKeyVault.open(path,password,72,false));assertArrayEquals(before,Files.readAllBytes(path));
        try(var reopened=LocalKeyVault.open(path,password,71,false)){assertEquals(device,reopened.snapshot().getAsJsonObject("device").get("deviceId").getAsString());assertEquals("secret-visible-only-after-unlock",reopened.snapshot().get("fixture").getAsString());}
        var corrupted=JsonParser.parseString(Files.readString(path)).getAsJsonObject();String cipher=corrupted.get("ciphertext").getAsString();corrupted.addProperty("ciphertext",(cipher.charAt(0)=='A'?"B":"A")+cipher.substring(1));Files.writeString(path,corrupted.toString());
        byte[] damaged=Files.readAllBytes(path);assertThrows(Exception.class,()->LocalKeyVault.open(path,password,71,true));assertArrayEquals(damaged,Files.readAllBytes(path));
    }
    @Test void missingVaultNeedsExplicitProvisioning()throws Exception{
        Path path=directory.resolve("absent.vault");assertThrows(Exception.class,()->LocalKeyVault.open(path,"isolated-vault-password-17".toCharArray(),1,false));assertFalse(Files.exists(path));
    }
}
