package vn.chat.user.e2ee;

import com.google.gson.*;
import vn.chat.common.crypto.EpochCrypto;
import vn.chat.common.net.ServerConnection;
import javax.crypto.Cipher;
import javax.swing.SwingUtilities;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Opt-in TV2 client API. Construct/unlock and call synchronous operations off Swing EDT. */
public final class EpochClient implements AutoCloseable {
    @FunctionalInterface public interface Exchange { JsonObject call(String command,JsonObject payload)throws Exception; }
    private final LocalKeyVault vault;
    private final Exchange exchange;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r->{var t=new Thread(r,"e2ee-inbox");t.setDaemon(true);return t;});
    private volatile boolean closed;
    private final java.util.concurrent.atomic.AtomicBoolean closing=new java.util.concurrent.atomic.AtomicBoolean();
    private AutoCloseable subscription;
    private Consumer<Exception> failures=e->{};
    public EpochClient(LocalKeyVault vault,Exchange exchange){this.vault=vault;this.exchange=exchange;}
    private static void offEdt(){if(SwingUtilities.isEventDispatchThread())throw new IllegalStateException("E2EE I/O must run off EDT");}
    private JsonObject call(String command,JsonObject p)throws Exception{offEdt();if(closed)throw new IllegalStateException("Closed");return exchange.call(command,p);}
    public JsonObject device(){return vault.snapshot().getAsJsonObject("device").deepCopy();}
    private long me(){return EpochCrypto.number(device(),"userId");}
    private PrivateKey signing()throws GeneralSecurityException{return EpochCrypto.privateKey("Ed25519",EpochCrypto.str(vault.snapshot(),"signPrivate"));}
    public void register()throws Exception{JsonObject p=new JsonObject(),d=device();p.add("device",d);p.addProperty("proof",EpochCrypto.sign(signing(),EpochCrypto.deviceBytes(d)));call("E2EE_DEVICE_REGISTER",p);}
    public static final class KeyChangedException extends GeneralSecurityException {
        private KeyChangedException(long user){super("KEY_CHANGED: Khóa bảo mật của tài khoản #"+user+" đã thay đổi hoặc không khớp. Đã chặn gửi/nhận tin mới. Mở Bảo mật để đối chiếu; ứng dụng không tự thay khóa đã ghi nhớ.");}
    }
    public enum TrustStatus { UNSEEN, TOFU, VERIFIED }
    public JsonObject lookup(long user)throws Exception{JsonObject p=new JsonObject();p.addProperty("userId",user);JsonObject d;
        try{d=call("E2EE_DEVICE_GET",p).getAsJsonObject("device");}
        catch(vn.chat.user.net.ClientRuntime.RemoteFailure e){if(e.code().equals("KEY_NOT_FOUND"))throw new GeneralSecurityException("KEY_MISSING: Tài khoản #"+user+" chưa có thiết bị E2EE. Người đó cần đăng nhập ứng dụng để chuẩn bị khóa; không thể bỏ qua thành viên hoặc gửi plaintext.",e);throw e;}
        EpochCrypto.validateDevice(d);if(EpochCrypto.number(d,"userId")!=user)throw new KeyChangedException(user);return d;}
    /** expectedFingerprint must come from a trusted OUT-OF-BAND comparison, never from the same lookup. */
    public void verifyDevice(long user,String expectedFingerprint)throws Exception{
        JsonObject d=lookup(user);String actual=EpochCrypto.fingerprint(d);
        if(!MessageDigest.isEqual(actual.getBytes(StandardCharsets.US_ASCII),expectedFingerprint.getBytes(StandardCharsets.US_ASCII)))throw new KeyChangedException(user);
        remember(user,d,true);
    }
    private JsonObject trusted(long user)throws Exception{
        JsonObject d=lookup(user);remember(user,d,false);return d;
    }
    private void remember(long user,JsonObject device,boolean verified)throws Exception{
        String name=Long.toString(user),actual=EpochCrypto.fingerprint(device);
        if(user==me()&&!actual.equals(EpochCrypto.fingerprint(device())))throw new KeyChangedException(user);
        synchronized(vault){
            var old=vault.snapshot().getAsJsonObject("pins").get(name);
            if(old!=null&&!old.getAsString().equals(actual))throw new KeyChangedException(user);
            if(old!=null&&!verified)return;
            // Same vault lock covers compare and durable write, including concurrent first sightings.
            vault.update(s->{
                var pins=s.getAsJsonObject("pins");
                if(!s.has("verifiedPins"))s.add("verifiedPins",pins.deepCopy()); // Legacy pins were manually verified.
                pins.addProperty(name,actual);
                if(verified)s.getAsJsonObject("verifiedPins").addProperty(name,actual);
            });
        }
    }
    public TrustStatus trustStatus(long user){
        var state=vault.snapshot();String name=Long.toString(user);var pin=state.getAsJsonObject("pins").get(name);
        if(pin==null)return TrustStatus.UNSEEN;
        return !state.has("verifiedPins")||pin.equals(state.getAsJsonObject("verifiedPins").get(name))?TrustStatus.VERIFIED:TrustStatus.TOFU;
    }
    public JsonArray trustedDevices(){
        var state=vault.snapshot();JsonArray result=new JsonArray();
        state.getAsJsonObject("pins").entrySet().stream().sorted(Comparator.comparingLong(e->Long.parseLong(e.getKey()))).forEach(entry->{
            JsonObject row=new JsonObject();row.addProperty("userId",Long.parseLong(entry.getKey()));row.addProperty("fingerprint",entry.getValue().getAsString());
            row.addProperty("verified",!state.has("verifiedPins")||entry.getValue().equals(state.getAsJsonObject("verifiedPins").get(entry.getKey())));result.add(row);
        });return result;
    }
    private String epochName(String id,long epoch){return id+":"+epoch;}
    private JsonObject epoch(String id,long epoch){var record=vault.snapshot().getAsJsonObject("epochs").getAsJsonObject(epochName(id,epoch));if(record==null)throw new IllegalStateException("KEY_MISSING");return record;}
    public JsonObject create(String name,List<Long> users)throws Exception{
        offEdt();TreeSet<Long> roster=new TreeSet<>(users);roster.add(me());
        // Trust comparison keeps its own vault lock; do not serialize concurrent registry lookups.
        for(long user:roster)trusted(user);
        return createTracked(name,users);
    }
    private synchronized JsonObject createTracked(String name,List<Long> users)throws Exception{
        offEdt();TreeSet<Long> roster=new TreeSet<>(users);roster.add(me());
        for(var entry:vault.snapshot().getAsJsonObject("outbox").entrySet()){
            var saved=entry.getValue().getAsJsonObject();if(!saved.has("manifest"))continue;
            var manifest=saved.getAsJsonObject("manifest");if(!EpochCrypto.str(manifest,"action").equals("CREATE"))continue;
            TreeSet<Long> previous=new TreeSet<>();for(var member:manifest.getAsJsonArray("members"))previous.add(EpochCrypto.number(member.getAsJsonObject(),"userId"));
            if(saved.get("name").getAsString().equals(name)&&previous.equals(roster))return retryPending(entry.getKey());
            throw new IllegalStateException("Còn thao tác tạo nhóm chưa xác nhận. Hãy gửi lại đúng tên và thành viên cũ hoặc xử lý tác vụ đã lưu trong Bảo mật.");
        }
        String id=UUID.randomUUID().toString();
        JsonObject manifest=build(id,1,"","CREATE",0,roster);JsonObject p=new JsonObject();p.addProperty("name",name);p.add("manifest",manifest);
        // Key is already durable before server mutation. Retain exact pending request for timeout retry.
        String operation="create:"+id;vault.update(s->s.getAsJsonObject("outbox").add(operation,p));
        JsonObject result=call("E2EE_GROUP_CREATE",p);install(result.getAsJsonObject("manifest"));vault.update(s->s.getAsJsonObject("outbox").remove(operation));return result;
    }
    public synchronized JsonObject rotate(String groupId,String action,long target)throws Exception{
        offEdt();
        for(var entry:vault.snapshot().getAsJsonObject("outbox").entrySet()){
            var saved=entry.getValue().getAsJsonObject();if(!saved.has("manifest"))continue;
            var manifest=saved.getAsJsonObject("manifest");if(!EpochCrypto.str(manifest,"groupId").equals(groupId))continue;
            if(EpochCrypto.str(manifest,"action").equals(action)&&EpochCrypto.number(manifest,"targetId")==target)return retryPending(entry.getKey());
            throw new IllegalStateException("Nhóm còn thay đổi chưa xác nhận. Hãy hoàn tất tác vụ đã lưu trước khi đổi thành viên.");
        }
        JsonObject manifest=prepareRotation(groupId,action,target);
        JsonObject p=new JsonObject();p.add("manifest",manifest);
        JsonObject result=call("E2EE_GROUP_ROTATE",p);install(manifest);
        vault.update(s->s.getAsJsonObject("outbox").remove("rotate:"+groupId+":"+EpochCrypto.number(manifest,"epoch")));return result;
    }
    public synchronized JsonObject prepareRotation(String groupId,String action,long target)throws Exception{
        offEdt();
        for(var entry:vault.snapshot().getAsJsonObject("outbox").entrySet()){
            var saved=entry.getValue().getAsJsonObject();if(!saved.has("manifest"))continue;
            var pending=saved.getAsJsonObject("manifest");if(EpochCrypto.str(pending,"groupId").equals(groupId))throw new IllegalStateException("Nhóm còn thay đổi chưa xác nhận. Hãy gửi lại đúng tác vụ đã lưu.");
        }
        JsonObject current=fetch(groupId,0).getAsJsonObject("manifest");install(current);
        TreeSet<Long> users=new TreeSet<>();for(var m:current.getAsJsonArray("members"))users.add(EpochCrypto.number(m.getAsJsonObject(),"userId"));
        if(action.equals("ADD")&&users.contains(target)||!action.equals("ADD")&&!users.contains(target))throw new IllegalStateException("Thành viên đã thay đổi. Tải lại nhóm trước khi tiếp tục.");
        if(action.equals("ADD"))users.add(target);else if(action.equals("REMOVE")||action.equals("LEAVE"))users.remove(target);else throw new IllegalArgumentException("ADD/REMOVE/LEAVE only");
        JsonObject manifest=build(groupId,EpochCrypto.number(current,"epoch")+1,EpochCrypto.manifestHash(current),action,target,users);
        JsonObject p=new JsonObject();p.add("manifest",manifest);String operation="rotate:"+groupId+":"+EpochCrypto.number(manifest,"epoch");
        vault.update(s->{if(s.getAsJsonObject("outbox").has(operation))throw new IllegalStateException("Resolve pending rotation first");s.getAsJsonObject("outbox").add(operation,p);});
        return manifest;
    }
    private JsonObject build(String id,long version,String previous,String action,long target,SortedSet<Long> users)throws Exception{
        if(users.isEmpty()||users.size()>EpochCrypto.MAX_MEMBERS)throw new IllegalArgumentException("1..6 members required");
        byte[] key=EpochCrypto.random(32);
        try{
            JsonObject m=new JsonObject();m.addProperty("groupId",id);m.addProperty("epoch",version);m.addProperty("previousHash",previous);m.addProperty("actorId",me());m.addProperty("action",action);m.addProperty("targetId",target);var capsules=new JsonArray();m.add("members",capsules);
            for(long user:users){var d=trusted(user);var c=new JsonObject();c.addProperty("userId",user);c.add("deviceId",d.get("deviceId"));c.addProperty("fingerprint",EpochCrypto.fingerprint(d));c.addProperty("wrappedKey",EpochCrypto.wrap(d,key));capsules.add(c);}
            m.addProperty("signature","");m.addProperty("signature",EpochCrypto.sign(signing(),EpochCrypto.manifestBytes(m)));
            JsonObject saved=new JsonObject();saved.add("manifest",m);saved.addProperty("key",EpochCrypto.b64(key));saved.addProperty("sent",0);saved.addProperty("candidate",true);
            // Never overwrite an earlier candidate key with the same epoch (concurrent/timeout retry).
            vault.update(s->{String n=epochName(id,version);if(s.getAsJsonObject("epochs").has(n))throw new IllegalStateException("Resolve epoch candidate first");s.getAsJsonObject("epochs").add(n,saved);});return m;
        }finally{Arrays.fill(key,(byte)0);}
    }
    public JsonObject fetch(String id,long version)throws Exception{JsonObject p=new JsonObject();p.addProperty("groupId",id);if(version>0)p.addProperty("epoch",version);return call("E2EE_GROUP_GET",p);}
    public void install(JsonObject m)throws Exception{
        install(m,false);
    }
    private synchronized void install(JsonObject m,boolean resolve)throws Exception{
        offEdt();EpochCrypto.manifestBytes(m);String id=EpochCrypto.uuid(m,"groupId");long version=EpochCrypto.number(m,"epoch");
        JsonObject mine=validateTrustedManifest(m);
        if(mine==null)throw new GeneralSecurityException("KEY_MISSING");
        JsonObject prior=vault.snapshot().getAsJsonObject("epochs").getAsJsonObject(epochName(id,version-1));
        if(prior!=null&&!EpochCrypto.str(m,"previousHash").equals(EpochCrypto.manifestHash(prior.getAsJsonObject("manifest"))))throw new GeneralSecurityException("Epoch chain mismatch");
        JsonObject old=vault.snapshot().getAsJsonObject("epochs").getAsJsonObject(epochName(id,version));
        if(old!=null&&old.getAsJsonObject("manifest").equals(m)){
            if(old.has("candidate")&&old.get("candidate").getAsBoolean())vault.update(s->s.getAsJsonObject("epochs").getAsJsonObject(epochName(id,version)).addProperty("candidate",false));return;
        }
        if(old!=null&&(!resolve||!old.has("candidate")||!old.get("candidate").getAsBoolean()))throw new GeneralSecurityException("Epoch conflict: resolve candidate explicitly in key manager");
        byte[] key=EpochCrypto.unwrap(EpochCrypto.privateKey("RSA",EpochCrypto.str(vault.snapshot(),"wrapPrivate")),EpochCrypto.str(mine,"wrappedKey"));
        try{var record=new JsonObject();record.add("manifest",m.deepCopy());record.addProperty("key",EpochCrypto.b64(key));record.addProperty("sent",0);record.addProperty("candidate",false);vault.update(s->{
            if(old!=null){if(!s.has("conflicts"))s.add("conflicts",new JsonArray());var archive=new JsonObject();archive.add("epoch",old);JsonObject pending=new JsonObject();
                s.getAsJsonObject("outbox").entrySet().removeIf(e->{JsonObject v=e.getValue().getAsJsonObject(),body=v.has("manifest")?v.getAsJsonObject("manifest"):v;boolean match=body.has("groupId")&&EpochCrypto.str(body,"groupId").equals(id)&&EpochCrypto.number(body,"epoch")==version;if(match)pending.add(e.getKey(),v.deepCopy());return match;});
                archive.add("pending",pending);s.getAsJsonArray("conflicts").add(archive);}
            s.getAsJsonObject("epochs").add(epochName(id,version),record);
        });}
        finally{Arrays.fill(key,(byte)0);}
    }
    private JsonObject validateTrustedManifest(JsonObject m)throws Exception{
        EpochCrypto.manifestBytes(m);JsonObject signer=trusted(EpochCrypto.number(m,"actorId"));
        EpochCrypto.verify(signer,EpochCrypto.manifestBytes(m),EpochCrypto.str(m,"signature"));JsonObject mine=null;
        for(var value:m.getAsJsonArray("members")){
            JsonObject member=value.getAsJsonObject();long user=EpochCrypto.number(member,"userId");JsonObject d=trusted(user);
            if(!EpochCrypto.str(member,"deviceId").equals(EpochCrypto.str(d,"deviceId"))||!EpochCrypto.str(member,"fingerprint").equals(EpochCrypto.fingerprint(d)))throw new KeyChangedException(user);
            if(user==me())mine=member;
        }return mine;
    }
    public void resolveConflict(String groupId)throws Exception{install(fetch(groupId,0).getAsJsonObject("manifest"),true);}
    public JsonObject requestLeave(String groupId,Long successor)throws Exception{var p=new JsonObject();p.addProperty("groupId",groupId);if(successor!=null)p.addProperty("successorId",successor);return call("E2EE_GROUP_LEAVE",p);}
    public JsonObject leaveRequests()throws Exception{var all=new JsonArray();String cursor=null;Set<String> seen=new HashSet<>();do{var p=new JsonObject();if(cursor!=null)p.addProperty("cursor",cursor);var page=call("E2EE_LEAVE_LIST",p);page.getAsJsonArray("requests").forEach(all::add);cursor=page.get("nextCursor").isJsonNull()?null:page.get("nextCursor").getAsString();if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Leave cursor not advancing");}while(cursor!=null);var result=new JsonObject();result.add("requests",all);return result;}
    public List<JsonObject> decryptedMessages(){return vault.snapshot().getAsJsonObject("inbox").entrySet().stream().map(e->{var r=e.getValue().getAsJsonObject();var m=r.getAsJsonObject("message").deepCopy();m.addProperty("content",EpochCrypto.str(r,"text"));return m;}).toList();}
    public synchronized JsonObject prepare(String groupId,String text)throws Exception{
        offEdt();byte[] plain=text.getBytes(StandardCharsets.UTF_8);if(text.isBlank()||plain.length>EpochCrypto.MAX_TEXT_BYTES)throw new IllegalArgumentException("Message needs 1..2048 UTF-8 bytes");
        var current=fetch(groupId,0).getAsJsonObject("manifest");install(current);long version=EpochCrypto.number(current,"epoch");var record=epoch(groupId,version);
        if(record.get("sent").getAsLong()>=100000)throw new IllegalStateException("Rotate exhausted epoch");
        JsonObject c=new JsonObject();c.addProperty("v",1);c.addProperty("groupId",groupId);c.addProperty("epoch",version);String messageId=UUID.randomUUID().toString();c.addProperty("messageId",messageId);c.addProperty("senderId",me());c.add("deviceId",device().get("deviceId"));byte[] nonce=EpochCrypto.random(12),key=EpochCrypto.decode(EpochCrypto.str(record,"key"));
        try{c.addProperty("nonce",EpochCrypto.b64(nonce));c.addProperty("ciphertext",EpochCrypto.b64(EpochCrypto.aes(Cipher.ENCRYPT_MODE,key,nonce,EpochCrypto.header(c),plain)));c.addProperty("signature","");c.addProperty("signature",EpochCrypto.sign(signing(),EpochCrypto.cipherBytes(c)));}
        finally{Arrays.fill(key,(byte)0);Arrays.fill(plain,(byte)0);}
        vault.update(s->{s.getAsJsonObject("outbox").add(messageId,c);s.getAsJsonObject("epochs").getAsJsonObject(epochName(groupId,version)).addProperty("sent",record.get("sent").getAsLong()+1);});return c;
    }
    public JsonObject sendPrepared(String messageId)throws Exception{
        JsonObject cipher=vault.snapshot().getAsJsonObject("outbox").getAsJsonObject(messageId);if(cipher==null)throw new IllegalStateException("Missing durable outbox");
        install(fetch(EpochCrypto.str(cipher,"groupId"),0).getAsJsonObject("manifest"));
        JsonObject p=new JsonObject();p.add("cipher",cipher);JsonObject response=call("E2EE_MESSAGE_SEND",p);accept(response.getAsJsonObject("message"));vault.update(s->s.getAsJsonObject("outbox").remove(messageId));return response;
    }
    public JsonObject send(String groupId,String text)throws Exception{return sendPrepared(EpochCrypto.str(prepare(groupId,text),"messageId"));}
    public List<String> pendingOperations(){return List.copyOf(vault.snapshot().getAsJsonObject("outbox").keySet());}
    /** Explicit retry only: exact saved ciphertext/manifest, never a replacement key after timeout. */
    public JsonObject retryPending(String operation)throws Exception{
        JsonObject p=vault.snapshot().getAsJsonObject("outbox").getAsJsonObject(operation);if(p==null)throw new IllegalArgumentException("Unknown operation");
        if(!p.has("manifest"))return sendPrepared(operation);
        JsonObject m=p.getAsJsonObject("manifest");validateTrustedManifest(m);JsonObject response=call(EpochCrypto.str(m,"action").equals("CREATE")?"E2EE_GROUP_CREATE":"E2EE_GROUP_ROTATE",p);
        install(response.getAsJsonObject("manifest"));vault.update(s->s.getAsJsonObject("outbox").remove(operation));return response;
    }
    public String accept(JsonObject message)throws Exception{
        offEdt();String content=EpochCrypto.str(message,"content");if(message.get("recalled").getAsBoolean()){
            JsonObject payload=new JsonObject();JsonArray ids=new JsonArray();ids.add(message.get("id"));payload.add("messageIds",ids);invalidate("MESSAGE_RECALLED",payload);return "Tin nhắn đã được thu hồi";
        }
        if(!content.startsWith(EpochCrypto.PREFIX))throw new GeneralSecurityException("Not an E2EE envelope");
        JsonObject c=JsonParser.parseString(content.substring(EpochCrypto.PREFIX.length())).getAsJsonObject();EpochCrypto.cipherBytes(c);
        if(EpochCrypto.number(c,"senderId")!=EpochCrypto.number(message,"senderId"))throw new GeneralSecurityException("Sender mismatch");
        JsonObject d=trusted(EpochCrypto.number(c,"senderId"));if(!EpochCrypto.str(c,"deviceId").equals(EpochCrypto.str(d,"deviceId")))throw new KeyChangedException(EpochCrypto.number(c,"senderId"));
        EpochCrypto.verify(d,EpochCrypto.cipherBytes(c),EpochCrypto.str(c,"signature"));String id=EpochCrypto.uuid(c,"groupId"),mid=EpochCrypto.uuid(c,"messageId");long version=EpochCrypto.number(c,"epoch");
        JsonObject response=fetch(id,version);if(EpochCrypto.number(response,"conversationId")!=EpochCrypto.number(message,"conversationId"))throw new GeneralSecurityException("Conversation mismatch");install(response.getAsJsonObject("manifest"));
        var members=epoch(id,version).getAsJsonObject("manifest").getAsJsonArray("members");boolean authorized=false;for(var member:members)if(EpochCrypto.number(member.getAsJsonObject(),"userId")==EpochCrypto.number(c,"senderId"))authorized=true;
        if(!authorized)throw new GeneralSecurityException("Sender not in epoch");
        JsonObject previous=vault.snapshot().getAsJsonObject("inbox").getAsJsonObject(mid);String digest=EpochCrypto.hash(EpochCrypto.cipherBytes(c));
        if(previous!=null){if(!EpochCrypto.str(previous,"digest").equals(digest))throw new GeneralSecurityException("Message ID conflict");return EpochCrypto.str(previous,"text");}
        byte[] key=EpochCrypto.decode(EpochCrypto.str(epoch(id,version),"key")),plain;
        try{plain=EpochCrypto.aes(Cipher.DECRYPT_MODE,key,EpochCrypto.decode(EpochCrypto.str(c,"nonce")),EpochCrypto.header(c),EpochCrypto.decode(EpochCrypto.str(c,"ciphertext")));}finally{Arrays.fill(key,(byte)0);}
        String text;try{text=new String(plain,StandardCharsets.UTF_8);}finally{Arrays.fill(plain,(byte)0);}
        JsonObject saved=new JsonObject();saved.addProperty("digest",digest);saved.addProperty("text",text);saved.add("message",message.deepCopy());
        vault.update(s->s.getAsJsonObject("inbox").add(mid,saved));return text;
    }
    /** Called after LOGIN, registration of event listener and vault unlock; first-use pins are durable before ACK. */
    public synchronized void start(ServerConnection connection,Consumer<JsonObject> received){
        start(connection,received,e->{});
    }
    public synchronized void start(ServerConnection connection,Consumer<JsonObject> received,Consumer<Exception> failures){
        if(subscription!=null)throw new IllegalStateException("Already started");
        this.failures=failures;
        subscription=connection.addEventListener(event->{if(closed)return;
            try{if(event.name().equals("NEW_MESSAGE")){var m=event.payload().getAsJsonObject("message");if(EpochCrypto.str(m,"content").startsWith(EpochCrypto.PREFIX))worker.execute(()->deliver(m,received));}
                else if(Set.of("MESSAGE_RECALLED","MESSAGES_DELETED","HISTORY_CLEARED").contains(event.name()))worker.execute(()->{try{invalidate(event.name(),event.payload());}catch(Exception e){report(e);}});
            }catch(RejectedExecutionException ignored){}
        });
        worker.scheduleWithFixedDelay(()->{try{sync(received);}catch(Exception e){report(e);}},0,10,TimeUnit.SECONDS);
    }
    private synchronized void deliver(JsonObject m,Consumer<JsonObject> received){try{
        JsonObject cipher=JsonParser.parseString(EpochCrypto.str(m,"content").substring(EpochCrypto.PREFIX.length())).getAsJsonObject();
        boolean fresh=!vault.snapshot().getAsJsonObject("inbox").has(EpochCrypto.uuid(cipher,"messageId"));
        String text=accept(m);ack(m);if(fresh){JsonObject dto=m.deepCopy();dto.addProperty("content",text);SwingUtilities.invokeLater(()->{if(!closed)try{received.accept(dto);}catch(RuntimeException ignored){}});}
    }catch(Exception e){report(e);}}
    private void report(Exception e){SwingUtilities.invokeLater(()->{if(!closed)try{failures.accept(e);}catch(RuntimeException ignored){}});}
    public void invalidate(String event,JsonObject p)throws Exception{
        offEdt();Set<Long> ids=new HashSet<>();if(p.has("messageIds"))p.getAsJsonArray("messageIds").forEach(v->ids.add(v.getAsLong()));
        vault.update(s->s.getAsJsonObject("inbox").entrySet().removeIf(entry->{JsonObject m=entry.getValue().getAsJsonObject().getAsJsonObject("message");
            if(event.equals("HISTORY_CLEARED"))return EpochCrypto.number(m,"conversationId")==EpochCrypto.number(p,"conversationId")&&!java.time.OffsetDateTime.parse(EpochCrypto.str(m,"createdAt")).isAfter(java.time.OffsetDateTime.parse(EpochCrypto.str(p,"clearedBefore")));
            return ids.contains(EpochCrypto.number(m,"id"));
        }));
    }
    public void sync(Consumer<JsonObject> received)throws Exception{
        offEdt();String cursor=null;Set<String> seen=new HashSet<>();do{JsonObject p=new JsonObject();p.addProperty("pendingDelivery",true);p.addProperty("limit",20);if(cursor!=null)p.addProperty("cursor",cursor);JsonObject page=call("MESSAGE_LIST",p);
            for(var value:page.getAsJsonArray("messages")){var m=value.getAsJsonObject();if(EpochCrypto.str(m,"content").startsWith(EpochCrypto.PREFIX))deliver(m,received);}
            var next=page.get("nextCursor");cursor=next==null||next.isJsonNull()?null:next.getAsString();if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor not advancing");
        }while(cursor!=null&&!closed);
    }
    private void ack(JsonObject m)throws Exception{if(EpochCrypto.number(m,"senderId")==me())return;JsonObject p=new JsonObject();p.add("conversationId",m.get("conversationId"));var ids=new JsonArray();ids.add(m.get("id"));p.add("messageIds",ids);call("MESSAGE_MARK_DELIVERED",p);}
    @Override public void close()throws Exception{
        if(!closing.compareAndSet(false,true))return;
        closed=true;
        Exception failure=null;
        try{
            if(subscription!=null)try{subscription.close();}catch(Exception e){failure=e;}
            worker.shutdownNow();
            try{
                if(!worker.awaitTermination(5,TimeUnit.SECONDS)){
                    var timeout=new IllegalStateException("E2EE worker not stopped");
                    if(failure==null)failure=timeout;else failure.addSuppressed(timeout);
                }
            }catch(InterruptedException e){Thread.currentThread().interrupt();if(failure==null)failure=e;else failure.addSuppressed(e);}
        }finally{
            // A blocked exchange must not retain keys/file locks. Work returning later
            // sees a closed client/vault. Already transmitted requests may still commit.
            try{vault.close();}catch(Exception e){if(failure==null)failure=e;else failure.addSuppressed(e);}
        }
        if(failure!=null)throw failure;
    }
}
