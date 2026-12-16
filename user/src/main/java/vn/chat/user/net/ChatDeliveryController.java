package vn.chat.user.net;

import com.google.gson.*;
import vn.chat.common.net.ServerConnection;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/** TV2 per-session inbox: accepts messages before ACK; no Swing or mock/database dependency. */
public final class ChatDeliveryController implements AutoCloseable {
    @FunctionalInterface public interface Exchange { JsonObject call(String command,JsonObject payload); }
    private final Exchange exchange;
    private final Consumer<ServerConnection.Event> notify;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(task->{
        Thread t=new Thread(task,"chat-delivery");t.setDaemon(true);return t;
    });
    private final Map<Long,JsonObject> inbox=new LinkedHashMap<>();
    private final Map<String,JsonObject> receipts=new LinkedHashMap<>();
    private volatile boolean closed,started,paused;
    private long userId;
    private final Set<Long> deleted=new HashSet<>(),recalled=new HashSet<>();
    private final Map<Long,java.time.Instant> cleared=new HashMap<>();
    private final Set<CompletableFuture<JsonObject>> operations=ConcurrentHashMap.newKeySet();
    public ChatDeliveryController(Exchange exchange,Consumer<ServerConnection.Event> notify){this.exchange=exchange;this.notify=notify;}
    public synchronized void start(long userId){
        if(closed||started)return;this.userId=userId;started=true;
        worker.scheduleWithFixedDelay(this::syncSafely,0,10,TimeUnit.SECONDS);
    }
    public void event(ServerConnection.Event event){
        if(event.name().equals("NEW_MESSAGE")){try{JsonObject message=event.payload().getAsJsonObject("message");if(accept(message)&&started)submit(()->ack(message));}catch(RuntimeException e){report(e);}return;}
        if(event.name().equals("RECEIPT_UPDATED")){try{rememberReceipts(event.payload());if(!closed)notify.accept(event);}catch(RuntimeException e){report(e);}return;}
        if(Set.of("MESSAGE_RECALLED","MESSAGES_DELETED","HISTORY_CLEARED").contains(event.name())){
            if(closed)return;
            synchronized(inbox){
                if(event.name().equals("HISTORY_CLEARED")){
                    long conversation=event.payload().get("conversationId").getAsLong();
                    var cutoff=java.time.OffsetDateTime.parse(event.payload().get("clearedBefore").getAsString()).toInstant();
                    cleared.merge(conversation,cutoff,(a,b)->a.isAfter(b)?a:b);
                    inbox.values().removeIf(m->hidden(m));
                }else for(var v:event.payload().getAsJsonArray("messageIds")){
                    long id=v.getAsLong();
                    if(event.name().equals("MESSAGES_DELETED")){deleted.add(id);inbox.remove(id);}
                    else{recalled.add(id);if(inbox.containsKey(id))redact(inbox.get(id));}
                }
            }
            notify.accept(event);return;
        }
        submit(()->{
            if(event.name().equals("NEW_MESSAGE")){
                JsonObject message=event.payload().getAsJsonObject("message");if(accept(message)&&started)ack(message);
            }else{
                if(event.name().equals("RECEIPT_UPDATED"))rememberReceipts(event.payload());
                notify.accept(event);
            }
        });
    }
    private void submit(Runnable task){
        if(closed)return;
        try{worker.execute(()->{if(!closed)try{task.run();}catch(RuntimeException e){report(e);}});}catch(RejectedExecutionException ignored){}
    }
    private void syncSafely(){if(closed||paused)return;try{sync();}catch(RuntimeException e){report(e);}}
    private void sync(){
        // Two sweeps catch commits behind the first keyset; the timer repairs later missed events.
        for(int sweep=0;sweep<2&&!closed;sweep++){
            String cursor=null;Set<String> seen=new HashSet<>();
            do{
                JsonObject p=new JsonObject();p.addProperty("pendingDelivery",true);p.addProperty("limit",20);
                if(cursor!=null)p.addProperty("cursor",cursor);
                JsonObject page=exchange.call("MESSAGE_LIST",p);if(closed)return;
                for(var item:page.getAsJsonArray("messages")){
                    if(closed)return;JsonObject message=item.getAsJsonObject();if(accept(message))ack(message);
                }
                var next=page.get("nextCursor");cursor=next==null||next.isJsonNull()?null:next.getAsString();
                if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor đồng bộ không tiến triển.");
            }while(cursor!=null&&!closed);
        }
    }
    private boolean hidden(JsonObject m){
        var cutoff=cleared.get(m.get("conversationId").getAsLong());
        return deleted.contains(m.get("id").getAsLong())||cutoff!=null&&!java.time.OffsetDateTime.parse(m.get("createdAt").getAsString()).toInstant().isAfter(cutoff);
    }
    private static void redact(JsonObject m){m.addProperty("recalled",true);m.addProperty("content","Tin nhắn đã được thu hồi");}
    private boolean accept(JsonObject source){
        // Ciphertext belongs to the opt-in durable E2EE inbox, never ACK it from this plaintext path.
        if(source.has("content")&&source.get("content").getAsString().startsWith(vn.chat.common.crypto.EpochCrypto.PREFIX))return false;
        if(closed)return false;JsonObject message=source.deepCopy();long id=message.get("id").getAsLong();boolean fresh;
        synchronized(inbox){
            if(hidden(message))return false;
            if(message.has("recalled")&&message.get("recalled").getAsBoolean())recalled.add(id);
            if(recalled.contains(id))redact(message);
            fresh=!inbox.containsKey(id);
            if(fresh&&inbox.size()>=10000){paused=true;throw new IllegalStateException("Inbox đầy; cần xử lý trước khi tiếp nhận thêm tin.");}
            inbox.put(id,message.deepCopy());
            // Enqueue NEW_MESSAGE before a concurrent recall/delete can enqueue its tombstone.
            if(fresh){JsonObject payload=new JsonObject();payload.add("message",message.deepCopy());notify.accept(new ServerConnection.Event("NEW_MESSAGE",payload));}
        }
        return true;
    }
    private void ack(JsonObject message){
        if(closed||!started||message.get("senderId").getAsLong()==userId)return;
        JsonArray ids=new JsonArray();ids.add(message.get("id"));JsonObject p=new JsonObject();
        p.add("messageIds",ids);p.add("conversationId",message.get("conversationId"));
        rememberReceipts(exchange.call("MESSAGE_MARK_DELIVERED",p));
    }
    /** Caller invokes only after these messages have actually been displayed/read. No automatic read on LOGIN. */
    public CompletableFuture<JsonObject> markRead(long conversation,Collection<Long> ids){
        CompletableFuture<JsonObject> result=new CompletableFuture<>();
        if(closed||!started)return CompletableFuture.failedFuture(new IllegalStateException("Phiên chat đã đóng/chưa đăng nhập."));
        List<Long> copy=List.copyOf(ids);
        operations.add(result);result.whenComplete((value,error)->operations.remove(result));
        if(closed){result.completeExceptionally(new CancellationException());return result;}
        try{worker.execute(()->{
            if(closed){result.completeExceptionally(new CancellationException());return;}
            try{
                JsonObject p=new JsonObject();p.addProperty("conversationId",conversation);JsonArray array=new JsonArray();copy.forEach(array::add);p.add("messageIds",array);
                JsonObject reply=exchange.call("MESSAGE_MARK_READ",p);rememberReceipts(reply);result.complete(reply);
            }catch(RuntimeException e){result.completeExceptionally(e);}
        });}catch(RejectedExecutionException e){result.completeExceptionally(e);}return result;
    }
    private void rememberReceipts(JsonObject payload){
        if(closed)return;
        synchronized(receipts){for(var entry:payload.getAsJsonArray("receipts")){
            JsonObject value=entry.getAsJsonObject();String key=value.get("messageId")+":"+value.get("recipientId");
            JsonObject old=receipts.get(key);JsonObject merged=value.deepCopy();
            if(old!=null)for(String field:List.of("deliveredAt","readAt"))
                if(old.has(field)&&!old.get(field).isJsonNull())merged.add(field,old.get(field));
            receipts.put(key,merged);
        }}
    }
    public List<JsonObject> messages(){synchronized(inbox){return inbox.values().stream().map(JsonObject::deepCopy).toList();}}
    public List<JsonObject> receipts(){synchronized(receipts){return receipts.values().stream().map(JsonObject::deepCopy).toList();}}
    private void report(RuntimeException e){
        if(closed)return;
        if(e instanceof ClientRuntime.RemoteFailure remote&&remote.code().equals("CONFLICT")&&remote.getMessage().contains("TOO_LARGE"))paused=true;
        JsonObject p=new JsonObject();p.addProperty("code",e instanceof ClientRuntime.RemoteFailure remote?remote.code():"SYNC_ERROR");
        p.addProperty("message",paused?"Đồng bộ tạm dừng: inbox đầy hoặc dữ liệu vượt frame; cần xử lý trước khi thử lại.":"Đồng bộ chưa hoàn tất; tin chưa ACK sẽ được thử lại.");
        if(e instanceof ClientRuntime.RemoteFailure remote)p.addProperty("detail",remote.getMessage());
        notify.accept(new ServerConnection.Event("CHAT_SYNC_ERROR",p));
    }
    @Override public void close(){closed=true;worker.shutdownNow();operations.forEach(f->f.completeExceptionally(new CancellationException()));synchronized(inbox){inbox.clear();}synchronized(receipts){receipts.clear();}}
}
