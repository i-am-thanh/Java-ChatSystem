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

/** AES-GCM vault with password v1 or DPAPI CurrentUser v2 wrapping. Never replaces an unreadable vault. */
public final class LocalKeyVault implements AutoCloseable {
    private final Path file;
    private final FileChannel lockChannel;
    private final FileLock lock;
    private byte[] key,salt;
    private byte[] protectedKey;
    private String binding;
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
                JsonObject initial=initial(user);
                vault.write(initial);vault.state=initial;
            }
            return vault;
        }catch(Exception e){vault.close();throw e;}
    }
    public static LocalKeyVault openAutomatic(Path path,long user,String binding,boolean create)throws Exception{
        return automatic(path,user,binding,create,null);
    }
    /** One-time copy preserves device identity, pins, epochs, counters, inbox and pending requests. */
    public static LocalKeyVault importAutomatic(Path path,long user,String binding,JsonObject old)throws Exception{
        if(old.get("userId").getAsLong()!=user)throw new IOException("KEYSTORE_ERROR: wrong account");
        return automatic(path,user,binding,true,old);
    }
    private static LocalKeyVault automatic(Path path,long user,String binding,boolean create,JsonObject imported)throws Exception{
        WindowsKeyProtector.requireAvailable();
        if(binding==null||binding.isBlank()||binding.length()>256||user<=0)throw new IOException("KEYSTORE_ERROR: invalid vault binding");
        LocalKeyVault vault=new LocalKeyVault(path);vault.binding=binding;
        try{
            if(Files.exists(vault.file,LinkOption.NOFOLLOW_LINKS)){
                if(imported!=null)throw new IOException("KEYSTORE_ERROR: kho tự động đã tồn tại; không ghi đè.");
                if(!Files.isRegularFile(vault.file,LinkOption.NOFOLLOW_LINKS)||Files.size(vault.file)>32*1024*1024)throw new IOException("KEYSTORE_ERROR: invalid vault file");
                JsonObject record=JsonParser.parseString(Files.readString(vault.file)).getAsJsonObject();
                EpochCrypto.fields(record,"v","protection","binding","protectedKey","nonce","ciphertext");
                if(EpochCrypto.number(record,"v")!=2||!"DPAPI_CURRENT_USER".equals(EpochCrypto.str(record,"protection"))||!binding.equals(EpochCrypto.str(record,"binding")))throw new IOException("KEYSTORE_ERROR: wrong server/account or legacy vault; không tự thay kho.");
                vault.protectedKey=EpochCrypto.decode(EpochCrypto.str(record,"protectedKey"));
                if(vault.protectedKey.length==0||vault.protectedKey.length>65536)throw new IOException("KEYSTORE_ERROR: invalid protected key");
                vault.key=WindowsKeyProtector.unprotect(vault.protectedKey,binding);
                if(vault.key.length!=32)throw new IOException("KEYSTORE_ERROR: invalid key length");
                byte[] plain=EpochCrypto.aes(Cipher.DECRYPT_MODE,vault.key,EpochCrypto.decode(EpochCrypto.str(record,"nonce")),vault.aad(),EpochCrypto.decode(EpochCrypto.str(record,"ciphertext")));
                try{vault.state=JsonParser.parseString(new String(plain,StandardCharsets.UTF_8)).getAsJsonObject();}finally{Arrays.fill(plain,(byte)0);}
                if(vault.state.get("userId").getAsLong()!=user||EpochCrypto.number(vault.state.getAsJsonObject("device"),"userId")!=user)throw new IOException("KEYSTORE_ERROR: wrong account");
            }else{
                if(!create)throw new IOException("KEY_MISSING: thiếu kho; không tạo thiết bị thay thế.");
                vault.key=EpochCrypto.random(32);vault.protectedKey=WindowsKeyProtector.protect(vault.key,binding);
                JsonObject state=imported==null?initial(user):imported.deepCopy();vault.write(state);vault.state=state;
            }
            return vault;
        }catch(Exception e){vault.close();throw e;}
    }
    private static JsonObject initial(long user)throws GeneralSecurityException{
        var ed=KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var generator=KeyPairGenerator.getInstance("RSA");generator.initialize(3072);var rsa=generator.generateKeyPair();
        JsonObject d=new JsonObject();d.addProperty("userId",user);d.addProperty("deviceId",UUID.randomUUID().toString());d.addProperty("signKey",EpochCrypto.b64(ed.getPublic().getEncoded()));d.addProperty("wrapKey",EpochCrypto.b64(rsa.getPublic().getEncoded()));
        JsonObject initial=new JsonObject();initial.addProperty("userId",user);initial.add("device",d);initial.addProperty("signPrivate",EpochCrypto.b64(ed.getPrivate().getEncoded()));initial.addProperty("wrapPrivate",EpochCrypto.b64(rsa.getPrivate().getEncoded()));
        for(String name:List.of("pins","verifiedPins","epochs","outbox","inbox"))initial.add(name,new JsonObject());
        initial.getAsJsonObject("pins").addProperty(Long.toString(user),EpochCrypto.fingerprint(d));initial.getAsJsonObject("verifiedPins").addProperty(Long.toString(user),EpochCrypto.fingerprint(d));return initial;
    }
    private byte[] aad(){return binding==null?aad(salt):("ChatSystem/vault/v2:"+binding).getBytes(StandardCharsets.UTF_8);}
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
            byte[] nonce=EpochCrypto.random(12),cipher=EpochCrypto.aes(Cipher.ENCRYPT_MODE,key,nonce,aad(),plain);
            JsonObject record=new JsonObject();
            if(binding==null){record.addProperty("v",1);record.addProperty("salt",EpochCrypto.b64(salt));}
            else{record.addProperty("v",2);record.addProperty("protection","DPAPI_CURRENT_USER");record.addProperty("binding",binding);record.addProperty("protectedKey",EpochCrypto.b64(protectedKey));}
            record.addProperty("nonce",EpochCrypto.b64(nonce));record.addProperty("ciphertext",EpochCrypto.b64(cipher));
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
