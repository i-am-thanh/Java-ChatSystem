package vn.chat.server.phase2;

import com.google.gson.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import vn.chat.common.crypto.EpochCrypto;
import vn.chat.user.e2ee.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class EpochTofuTest {
    @TempDir Path directory;
    private static final char[] PASSWORD="isolated-tofu-fixture-password".toCharArray();
    private LocalKeyVault vault(String name,long user)throws Exception{return LocalKeyVault.open(directory.resolve(name),PASSWORD,user,true);}
    private JsonObject device(String name,long user)throws Exception{try(var v=vault(name,user)){return v.snapshot().getAsJsonObject("device").deepCopy();}}
    private static final class Network implements EpochClient.Exchange {
        final Map<Long,JsonObject> devices=new ConcurrentHashMap<>();
        final Map<String,JsonObject> manifests=new ConcurrentHashMap<>();
        final AtomicInteger mutations=new AtomicInteger();
        public JsonObject call(String command,JsonObject p){
            JsonObject response=new JsonObject();
            switch(command){
                case "E2EE_DEVICE_GET"->response.add("device",devices.get(p.get("userId").getAsLong()).deepCopy());
                case "E2EE_GROUP_CREATE","E2EE_GROUP_ROTATE"->{mutations.incrementAndGet();var m=p.getAsJsonObject("manifest").deepCopy();manifests.put(m.get("groupId").getAsString(),m);response.add("manifest",m);response.addProperty("conversationId",77);}
                case "E2EE_GROUP_GET"->{response.add("manifest",manifests.get(p.get("groupId").getAsString()).deepCopy());response.addProperty("conversationId",77);}
                case "E2EE_MESSAGE_SEND"->{mutations.incrementAndGet();JsonObject m=new JsonObject(),cipher=p.getAsJsonObject("cipher");m.addProperty("content",EpochCrypto.PREFIX+cipher);m.addProperty("senderId",cipher.get("senderId").getAsLong());m.addProperty("id",101);m.addProperty("conversationId",77);m.addProperty("createdAt","2026-12-13T00:00:00Z");m.addProperty("recalled",false);response.add("message",m);}
                default->throw new AssertionError(command);
            }return response;
        }
    }
    @Test void twoClientsSendWithoutManualVerificationAndPinsSurviveRestartThenUpgrade()throws Exception{
        var net=new Network();String group;
        try(var av=vault("a",1);var bv=vault("b",2);var a=new EpochClient(av,net);var b=new EpochClient(bv,net)){
            net.devices.put(1L,a.device());net.devices.put(2L,b.device());
            assertEquals(EpochClient.TrustStatus.UNSEEN,a.trustStatus(2));
            group=a.create("TOFU",List.of(2L)).getAsJsonObject("manifest").get("groupId").getAsString();
            assertEquals("hello without fingerprint",b.accept(a.send(group,"hello without fingerprint").getAsJsonObject("message")));
            assertEquals(EpochClient.TrustStatus.TOFU,a.trustStatus(2));assertEquals(EpochClient.TrustStatus.TOFU,b.trustStatus(1));
            assertFalse(Files.readString(directory.resolve("a")).contains(EpochCrypto.fingerprint(b.device())));
        }
        try(var av=LocalKeyVault.open(directory.resolve("a"),PASSWORD,1,false);var bv=LocalKeyVault.open(directory.resolve("b"),PASSWORD,2,false);var a=new EpochClient(av,net);var b=new EpochClient(bv,net)){
            assertEquals(EpochClient.TrustStatus.TOFU,a.trustStatus(2));
            assertEquals("after restart",a.accept(b.send(group,"after restart").getAsJsonObject("message")));
            assertThrows(EpochClient.KeyChangedException.class,()->a.verifyDevice(2,"0".repeat(64)));
            assertEquals(EpochClient.TrustStatus.TOFU,a.trustStatus(2));
            a.verifyDevice(2,EpochCrypto.fingerprint(b.device()));assertEquals(EpochClient.TrustStatus.VERIFIED,a.trustStatus(2));
        }
        try(var av=LocalKeyVault.open(directory.resolve("a"),PASSWORD,1,false);var a=new EpochClient(av,net)){assertEquals(EpochClient.TrustStatus.VERIFIED,a.trustStatus(2));}
    }
    @Test void changedKeyBlocksFreshSendDurableOutboxAndPendingRotationWithoutRepinning()throws Exception{
        var net=new Network();JsonObject original=device("b",2);net.devices.put(2L,original);net.devices.put(3L,device("c",3));
        try(var av=vault("a",1);var a=new EpochClient(av,net)){
            net.devices.put(1L,a.device());String group=a.create("test",List.of(2L)).getAsJsonObject("manifest").get("groupId").getAsString();
            var cipher=a.prepare(group,"never sent");a.prepareRotation(group,"ADD",3);
            var pins=av.snapshot().getAsJsonObject("pins").deepCopy();var outbox=av.snapshot().getAsJsonObject("outbox").deepCopy();int before=net.mutations.get();
            JsonObject replacement=device("replacement",2);net.devices.put(2L,replacement);
            assertThrows(EpochClient.KeyChangedException.class,()->a.send(group,"blocked"));
            assertThrows(EpochClient.KeyChangedException.class,()->a.sendPrepared(cipher.get("messageId").getAsString()));
            String rotation=a.pendingOperations().stream().filter(v->v.startsWith("rotate:")).findFirst().orElseThrow();
            assertThrows(EpochClient.KeyChangedException.class,()->a.retryPending(rotation));
            assertThrows(EpochClient.KeyChangedException.class,()->a.verifyDevice(2,EpochCrypto.fingerprint(replacement)));
            assertEquals(before,net.mutations.get());assertEquals(pins,av.snapshot().getAsJsonObject("pins"));assertEquals(outbox,av.snapshot().getAsJsonObject("outbox"));
        }
        try(var av=LocalKeyVault.open(directory.resolve("a"),PASSWORD,1,false);var a=new EpochClient(av,net)){assertEquals(EpochCrypto.fingerprint(original),av.snapshot().getAsJsonObject("pins").get("2").getAsString());assertThrows(EpochClient.KeyChangedException.class,()->a.create("still blocked",List.of(2L)));}
    }
    @Test void concurrentFirstSightingsCannotOverwriteEachOther()throws Exception{
        var net=new Network();var first=device("first",2);var second=device("second",2);CountDownLatch lookedUp=new CountDownLatch(2);AtomicInteger lookups=new AtomicInteger();ThreadLocal<JsonObject> seen=new ThreadLocal<>();
        try(var av=vault("a",1);var a=new EpochClient(av,(cmd,p)->{
            if(cmd.equals("E2EE_DEVICE_GET")&&p.get("userId").getAsLong()==2){if(seen.get()==null){int slot=lookups.getAndIncrement();seen.set(slot==0?first:second);lookedUp.countDown();assertTrue(lookedUp.await(5,TimeUnit.SECONDS));}var r=new JsonObject();r.add("device",seen.get());return r;}
            return net.call(cmd,p);
        })){
            net.devices.put(1L,a.device());ExecutorService workers=Executors.newFixedThreadPool(2);
            try{Callable<Boolean> create=()->{try{a.create("race",List.of(2L));return true;}catch(EpochClient.KeyChangedException expected){return false;}};
                Future<Boolean> one=workers.submit(create),two=workers.submit(create);
                boolean x=one.get(15,TimeUnit.SECONDS),y=two.get(15,TimeUnit.SECONDS);assertNotEquals(x,y);
                String stored=av.snapshot().getAsJsonObject("pins").get("2").getAsString();assertTrue(stored.equals(EpochCrypto.fingerprint(first))||stored.equals(EpochCrypto.fingerprint(second)));
                assertEquals(1,net.mutations.get());
            }finally{workers.shutdownNow();}
        }
    }
    @Test void pinSaveFailureBlocksBeforeServerMutation()throws Exception{
        var net=new Network();net.devices.put(2L,device("b",2));Path file=directory.resolve("a"),backup=directory.resolve("saved");
        try(var av=vault("a",1);var a=new EpochClient(av,net)){
            net.devices.put(1L,a.device());Files.move(file,backup);Files.createDirectory(file);
            try{assertThrows(Exception.class,()->a.create("must fail",List.of(2L)));assertEquals(0,net.mutations.get());assertThrows(IllegalStateException.class,av::snapshot);}
            finally{Files.delete(file);Files.move(backup,file);}
        }
    }
    @Test void legacyManualPinsRemainVerifiedAndNewPinsAreNotMarkedVerified()throws Exception{
        var net=new Network();net.devices.put(2L,device("b",2));net.devices.put(3L,device("c",3));
        try(var av=vault("a",1);var a=new EpochClient(av,net)){
            net.devices.put(1L,a.device());av.update(s->{s.remove("verifiedPins");s.getAsJsonObject("pins").addProperty("2",EpochCrypto.fingerprint(net.devices.get(2L)));});
            assertEquals(EpochClient.TrustStatus.VERIFIED,a.trustStatus(2));a.create("new peer",List.of(3L));
            assertEquals(EpochClient.TrustStatus.VERIFIED,a.trustStatus(2));assertEquals(EpochClient.TrustStatus.TOFU,a.trustStatus(3));
        }
    }
}
