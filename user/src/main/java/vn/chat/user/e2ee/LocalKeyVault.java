package vn.chat.user.e2ee;

import com.google.gson.*;
import vn.chat.common.crypto.EpochCrypto;
import javax.crypto.*;
import javax.crypto.spec.PBEKeySpec;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.*;
import java.util.*;
import java.util.function.Consumer;

/** Password-protected, single-process vault. Never automatically replaces an unreadable vault. */
public final class LocalKeyVault implements AutoCloseable {
    private final Path file;
    private final FileChannel lockChannel;
    private final FileLock lock;
    private byte[] key,salt;
    private JsonObject state;
    private boolean failed,closed;
    private LocalKeyVault(Path path)throws IOException{
        file=path.toAbsolutePath();Files.createDirectories(file.getParent());
        lockChannel=FileChannel.open(file.resolveSibling(file.getFileName()+".lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);
        try{lock=lockChannel.tryLock();if(lock==null)throw new IOException("KEYSTORE_ERROR: vault already open");}
        catch(IOException|RuntimeException e){lockChannel.close();throw e;}
    }
    public static LocalKeyVault open(Path path,char[] password,long user,boolean create)throws Exception{
        if(password.length<12)throw new IllegalArgumentException("Vault password needs at least 12 characters");
        LocalKeyVault vault=new LocalKeyVault(path);
        try{
            if(Files.exists(vault.file)){
                if(Files.size(vault.file)>32*1024*1024)throw new IOException("KEYSTORE_ERROR: vault too large");
                JsonObject record=JsonParser.parseString(Files.readString(vault.file)).getAsJsonObject();
                EpochCrypto.fields(record,"v","salt","nonce","ciphertext");if(EpochCrypto.number(record,"v")!=1)throw new IOException("Vault version");
                vault.salt=EpochCrypto.decode(EpochCrypto.str(record,"salt"));if(vault.salt.length!=16)throw new IOException("Vault salt");
                vault.key=derive(password,vault.salt);
                byte[] plain=EpochCrypto.aes(Cipher.DECRYPT_MODE,vault.key,EpochCrypto.decode(EpochCrypto.str(record,"nonce")),aad(vault.salt),EpochCrypto.decode(EpochCrypto.str(record,"ciphertext")));
                try{vault.state=JsonParser.parseString(new String(plain,StandardCharsets.UTF_8)).getAsJsonObject();}finally{Arrays.fill(plain,(byte)0);}
                if(vault.state.get("userId").getAsLong()!=user)throw new IOException("KEYSTORE_ERROR: wrong account");
            }else{
                if(!create)throw new IOException("KEY_MISSING: explicit provisioning required");
                vault.salt=EpochCrypto.random(16);vault.key=derive(password,vault.salt);
                var ed=KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
                var generator=KeyPairGenerator.getInstance("RSA");generator.initialize(3072);var rsa=generator.generateKeyPair();
                JsonObject d=new JsonObject();d.addProperty("userId",user);d.addProperty("deviceId",UUID.randomUUID().toString());d.addProperty("signKey",EpochCrypto.b64(ed.getPublic().getEncoded()));d.addProperty("wrapKey",EpochCrypto.b64(rsa.getPublic().getEncoded()));
                JsonObject initial=new JsonObject();initial.addProperty("userId",user);initial.add("device",d);initial.addProperty("signPrivate",EpochCrypto.b64(ed.getPrivate().getEncoded()));initial.addProperty("wrapPrivate",EpochCrypto.b64(rsa.getPrivate().getEncoded()));
                for(String name:List.of("pins","epochs","outbox","inbox"))initial.add(name,new JsonObject());
                initial.getAsJsonObject("pins").addProperty(Long.toString(user),EpochCrypto.fingerprint(d));
                vault.write(initial);vault.state=initial;
            }
            return vault;
        }catch(Exception e){vault.close();throw e;}
    }
    private static byte[] aad(byte[] salt){return ("ChatSystem/vault/v1:"+EpochCrypto.b64(salt)).getBytes(StandardCharsets.UTF_8);}
    private static byte[] derive(char[] password,byte[] salt)throws GeneralSecurityException{
        var spec=new PBEKeySpec(password,salt,600000,256);try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}finally{spec.clearPassword();}
    }
    private static void protect(Path path)throws IOException{
        var posix=Files.getFileAttributeView(path,PosixFileAttributeView.class);
        if(posix!=null){posix.setPermissions(Set.of(PosixFilePermission.OWNER_READ,PosixFilePermission.OWNER_WRITE));return;}
        var acl=Files.getFileAttributeView(path,AclFileAttributeView.class);
        if(acl!=null){var owner=Files.getOwner(path);acl.setAcl(List.of(AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(owner).setPermissions(EnumSet.allOf(AclEntryPermission.class)).build()));}
        else throw new IOException("KEYSTORE_ERROR: unsupported file permissions");
    }
    private void write(JsonObject next)throws Exception{
        byte[] plain=next.toString().getBytes(StandardCharsets.UTF_8);Path temporary=null;
        try{
            if(plain.length>24*1024*1024)throw new IOException("KEYSTORE_ERROR: vault full");
            byte[] nonce=EpochCrypto.random(12),cipher=EpochCrypto.aes(Cipher.ENCRYPT_MODE,key,nonce,aad(salt),plain);
            JsonObject record=new JsonObject();record.addProperty("v",1);record.addProperty("salt",EpochCrypto.b64(salt));record.addProperty("nonce",EpochCrypto.b64(nonce));record.addProperty("ciphertext",EpochCrypto.b64(cipher));
            temporary=Files.createTempFile(file.getParent(),".vault-",".tmp");protect(temporary);
            try(var channel=FileChannel.open(temporary,StandardOpenOption.WRITE)){ByteBuffer bytes=StandardCharsets.UTF_8.encode(record.toString());while(bytes.hasRemaining())channel.write(bytes);channel.force(true);}
            Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);temporary=null;
        }catch(Exception e){failed=true;throw e;}
        finally{Arrays.fill(plain,(byte)0);if(temporary!=null)Files.deleteIfExists(temporary);}
    }
    public synchronized JsonObject snapshot(){usable();return state.deepCopy();}
    public synchronized void update(Consumer<JsonObject> mutation)throws Exception{usable();var next=state.deepCopy();mutation.accept(next);write(next);state=next;}
    private void usable(){if(closed||failed)throw new IllegalStateException("KEYSTORE_ERROR: vault closed or failed");}
    @Override public synchronized void close()throws IOException{if(closed)return;closed=true;state=null;if(key!=null)Arrays.fill(key,(byte)0);try{lock.release();}finally{lockChannel.close();}}
}
