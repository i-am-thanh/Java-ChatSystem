package vn.chat.common.crypto;

import com.google.gson.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.util.*;

/** GROUP_EPOCH_V1 wire encoding. All primitives are provided by Java 17 JCA/JCE. Not MLS. */
public final class EpochCrypto {
    public static final String PREFIX="E2EE1:";
    public static final int MAX_MEMBERS=6, MAX_TEXT_BYTES=2048;
    private static final SecureRandom RANDOM=new SecureRandom();
    private EpochCrypto(){}
    public static byte[] random(int size){byte[] b=new byte[size];RANDOM.nextBytes(b);return b;}
    public static String b64(byte[] b){return Base64.getEncoder().encodeToString(b);}
    public static byte[] decode(String s){byte[] b=Base64.getDecoder().decode(s);if(!b64(b).equals(s))throw new IllegalArgumentException("Noncanonical Base64");return b;}
    public static String str(JsonObject o,String name){var v=o.get(name);if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isString())throw new IllegalArgumentException(name);return v.getAsString();}
    public static long number(JsonObject o,String name){var v=o.get(name);if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException(name);long n=v.getAsBigDecimal().longValueExact();if(n<0)throw new IllegalArgumentException(name);return n;}
    public static String uuid(JsonObject o,String name){String s=str(o,name);if(!UUID.fromString(s).toString().equals(s))throw new IllegalArgumentException(name);return s;}
    public static void fields(JsonObject o,String... allowed){if(!o.keySet().equals(Set.of(allowed)))throw new IllegalArgumentException("Unexpected fields");}
    private static byte[] encode(String domain,Object... values){
        try{var bytes=new ByteArrayOutputStream();var out=new DataOutputStream(bytes);write(out,domain);for(Object v:values)write(out,String.valueOf(v));return bytes.toByteArray();}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static void write(DataOutputStream out,String v)throws IOException{byte[] bytes=v.getBytes(StandardCharsets.UTF_8);out.writeInt(bytes.length);out.write(bytes);}
    public static byte[] deviceBytes(JsonObject d){fields(d,"userId","deviceId","signKey","wrapKey");return encode("ChatSystem/device/v1",number(d,"userId"),uuid(d,"deviceId"),str(d,"signKey"),str(d,"wrapKey"));}
    public static String fingerprint(JsonObject d){return hash(deviceBytes(d));}
    public static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(GeneralSecurityException e){throw new IllegalStateException(e);}}
    public static PublicKey publicKey(String type,String encoded)throws GeneralSecurityException{return KeyFactory.getInstance(type).generatePublic(new X509EncodedKeySpec(decode(encoded)));}
    public static PrivateKey privateKey(String type,String encoded)throws GeneralSecurityException{return KeyFactory.getInstance(type).generatePrivate(new PKCS8EncodedKeySpec(decode(encoded)));}
    public static void validateDevice(JsonObject d)throws GeneralSecurityException{
        deviceBytes(d);if(number(d,"userId")==0)throw new IllegalArgumentException("userId");
        var rsa=(java.security.interfaces.RSAPublicKey)publicKey("RSA",str(d,"wrapKey"));
        if(rsa.getModulus().bitLength()!=3072||!rsa.getPublicExponent().equals(java.math.BigInteger.valueOf(65537)))throw new IllegalArgumentException("RSA-3072 required");
        PublicKey ed=publicKey("Ed25519",str(d,"signKey"));
        if(!b64(ed.getEncoded()).equals(str(d,"signKey"))||!b64(rsa.getEncoded()).equals(str(d,"wrapKey")))throw new IllegalArgumentException("Noncanonical SPKI");
    }
    public static String sign(PrivateKey key,byte[] bytes)throws GeneralSecurityException{var sig=Signature.getInstance("Ed25519");sig.initSign(key);sig.update(bytes);return b64(sig.sign());}
    public static void verify(JsonObject device,byte[] bytes,String signature)throws GeneralSecurityException{
        var sig=Signature.getInstance("Ed25519");sig.initVerify(publicKey("Ed25519",str(device,"signKey")));sig.update(bytes);
        if(!sig.verify(decode(signature)))throw new SignatureException("Invalid signature");
    }
    public static byte[] manifestBytes(JsonObject m){
        fields(m,"groupId","epoch","previousHash","actorId","action","targetId","members","signature");
        try{var bytes=new ByteArrayOutputStream();var out=new DataOutputStream(bytes);
            out.write(encode("ChatSystem/manifest/v1",uuid(m,"groupId"),number(m,"epoch"),str(m,"previousHash"),number(m,"actorId"),str(m,"action"),number(m,"targetId")));
            JsonArray members=m.getAsJsonArray("members");if(members.isEmpty()||members.size()>MAX_MEMBERS)throw new IllegalArgumentException("1..6 members required");
            out.writeInt(members.size());long previous=0;
            for(var value:members){var member=value.getAsJsonObject();fields(member,"userId","deviceId","fingerprint","wrappedKey");long id=number(member,"userId");if(id<=previous)throw new IllegalArgumentException("Sorted unique members required");previous=id;
                String fingerprint=str(member,"fingerprint");if(!fingerprint.matches("[0-9a-f]{64}")||decode(str(member,"wrappedKey")).length!=384)throw new IllegalArgumentException("Invalid capsule");
                out.write(encode("member",id,uuid(member,"deviceId"),fingerprint,str(member,"wrappedKey")));}
            return bytes.toByteArray();
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    public static String manifestHash(JsonObject m){return hash(encode("ChatSystem/signed-manifest/v1",b64(manifestBytes(m)),str(m,"signature")));}
    public static byte[] header(JsonObject c){return encode("ChatSystem/message/v1",number(c,"v"),uuid(c,"groupId"),number(c,"epoch"),uuid(c,"messageId"),number(c,"senderId"),uuid(c,"deviceId"));}
    public static byte[] cipherBytes(JsonObject c){fields(c,"v","groupId","epoch","messageId","senderId","deviceId","nonce","ciphertext","signature");
        if(number(c,"v")!=1||number(c,"epoch")==0||number(c,"senderId")==0||decode(str(c,"nonce")).length!=12)throw new IllegalArgumentException("Invalid header");
        byte[] data=decode(str(c,"ciphertext"));if(data.length<16||data.length>MAX_TEXT_BYTES+16)throw new IllegalArgumentException("Invalid content size");
        return encode("ChatSystem/signed-message/v1",b64(header(c)),str(c,"nonce"),str(c,"ciphertext"));}
    private static Cipher oaep(int mode,Key key)throws GeneralSecurityException{
        var cipher=Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
        cipher.init(mode,key,new OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA256,PSource.PSpecified.DEFAULT));return cipher;
    }
    public static String wrap(JsonObject d,byte[] key)throws GeneralSecurityException{return b64(oaep(Cipher.ENCRYPT_MODE,publicKey("RSA",str(d,"wrapKey"))).doFinal(key));}
    public static byte[] unwrap(PrivateKey key,String capsule)throws GeneralSecurityException{byte[] value=oaep(Cipher.DECRYPT_MODE,key).doFinal(decode(capsule));if(value.length!=32)throw new GeneralSecurityException("Invalid group key");return value;}
    public static byte[] aes(int mode,byte[] key,byte[] nonce,byte[] aad,byte[] content)throws GeneralSecurityException{
        if(key.length!=32||nonce.length!=12)throw new GeneralSecurityException("Invalid AES parameters");
        var cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));cipher.updateAAD(aad);return cipher.doFinal(content);
    }
}
