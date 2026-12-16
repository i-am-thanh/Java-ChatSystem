package vn.chat.user.net;

import com.google.gson.*;
import vn.chat.common.model.User;
import vn.chat.common.net.*;
import javax.net.ssl.SSLContext;
import javax.swing.SwingUtilities;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Runtime TV1: một kết nối TLS cho phiên GUI; chỉ giữ snapshot không có mật khẩu. */
public final class ClientRuntime {
    public static final Gson JSON=new GsonBuilder()
            .registerTypeAdapter(LocalDate.class,(JsonDeserializer<LocalDate>)(v,t,c)->LocalDate.parse(v.getAsString()))
            .registerTypeAdapter(LocalDateTime.class,(JsonDeserializer<LocalDateTime>)(v,t,c)->LocalDateTime.parse(v.getAsString())).create();
    private static volatile State active;
    private static final CopyOnWriteArrayList<Consumer<String>> listeners=new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<Consumer<ServerConnection.Event>> packetListeners=new CopyOnWriteArrayList<>();
    private ClientRuntime(){}
    private record Settings(String host,int port,Callable<SSLContext> tls,boolean e2eeGui,String vaultNamespace,String vaultDirectory){}
    private static final class State {
        final Settings settings;
        volatile ServerConnection connection;
        volatile ClientHeartbeat heartbeat;
        volatile JsonObject user;
        volatile vn.chat.user.e2ee.EpochClient epochClient;
        volatile CompletableFuture<Void> keyStartup;
        volatile String keyFailure="";
        volatile CompletableFuture<JsonObject> initialConversations;
        final java.util.concurrent.atomic.AtomicBoolean initialTaken=new java.util.concurrent.atomic.AtomicBoolean();
        final java.util.concurrent.atomic.AtomicBoolean backgroundStarted=new java.util.concurrent.atomic.AtomicBoolean();
        volatile boolean closed;
        final java.util.concurrent.atomic.AtomicBoolean invalidated=new java.util.concurrent.atomic.AtomicBoolean();
        final ChatDeliveryController delivery;
        State(Settings settings){this.settings=settings;delivery=new ChatDeliveryController((command,payload)->call(this,command,payload),event->emitPacket(this,event));}
        synchronized ServerConnection connection()throws Exception{
            if(closed)throw new CancellationException();
            if(connection!=null)return connection; // Kết nối cũ phải qua logout/login; không tự gửi lại mutation.
            ServerConnection connected=ServerConnection.connect(settings.tls.call(),settings.host,settings.port).get(16,TimeUnit.SECONDS);
            if(closed){connected.close();throw new CancellationException();}
            connection=connected;
            connection.addEventListener(event->{if(active==this&&!closed){
                if(Set.of("NEW_MESSAGE","RECEIPT_UPDATED","MESSAGE_RECALLED","MESSAGES_DELETED","HISTORY_CLEARED","GROUP_UPDATED","E2EE_GROUP_UPDATED","FRIEND_UPDATED","USER_UPDATED","USER_STATUS_CHANGED").contains(event.name()))initialTaken.set(true);
                if(event.name().equals("ACCOUNT_LOCKED"))endSession(this,"ACCOUNT_LOCKED");
                else if(java.util.Set.of("NEW_MESSAGE","RECEIPT_UPDATED","MESSAGE_RECALLED","MESSAGES_DELETED","HISTORY_CLEARED").contains(event.name()))delivery.event(event);
                else emitPacket(this,event); // Social/account events must not wait behind a backlog sweep.
            }});
            heartbeat=new ClientHeartbeat(connection,()->{
                endSession(this,"CONNECTION_LOST");
            });
            return connection;
        }
    }
    public static boolean enabled(){return active!=null;}
    /** Opaque session identity: a detached screen must never send as the next login. */
    public static Object sessionToken(){return active;}
    public static boolean isCurrentSession(Object token){State state=active;return token!=null&&state==token&&!state.closed;}
    public static JsonObject callForSession(Object token,String command,JsonObject payload){
        if(SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Tác vụ mạng phải chạy trong SwingWorker.");
        if(!isCurrentSession(token))throw new CancellationException("Phiên đăng nhập đã thay đổi.");
        return call((State)token,command,payload);
    }
    /** Test/nhúng ứng dụng có thể cung cấp SSLContext đã tin cậy. Không tắt kiểm tra hostname. */
    public static void enable(SSLContext tls,String host,int port){replace(new Settings(host,port,()->tls,false,"",""));}
    public static boolean e2eeGuiEnabled(){State s=active;return s!=null&&s.settings.e2eeGui;}
    public static boolean groupKeysUnlocked(){State s=active;return s!=null&&!s.closed&&s.epochClient!=null;}
    public static String groupKeyFailure(){State s=active;return s==null?"":s.keyFailure;}
    /** Share the startup read with the first screen, rather than issuing the same list twice. */
    public static JsonObject initialConversationsForSession(Object token){
        if(SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Load conversations on a worker");
        if(!isCurrentSession(token))throw new CancellationException();State state=(State)token;
        if(state.initialConversations==null||!state.initialTaken.compareAndSet(false,true))return null;
        try{return state.initialConversations.get(30,TimeUnit.SECONDS).deepCopy();}
        catch(Exception e){if(e instanceof InterruptedException)Thread.currentThread().interrupt();throw new IllegalStateException("Chưa tải được danh sách trò chuyện. Vui lòng thử lại.",e);}
    }
    public static void conversationsDisplayed(Object token){if(isCurrentSession(token))startBackground((State)token);}
    private static void startBackground(State state){
        if(active!=state||state.closed||state.user==null||!state.backgroundStarted.compareAndSet(false,true))return;
        state.delivery.start(state.user.get("id").getAsLong());beginAutomaticKeys(state);
    }
    private static void beginStartup(State state){
        var result=new CompletableFuture<JsonObject>();state.initialConversations=result;
        CompletableFuture.runAsync(()->{
            try{
                JsonObject all=new JsonObject();JsonArray items=new JsonArray();all.add("items",items);all.add("nextCursor",JsonNull.INSTANCE);String cursor=null;Set<String> seen=new HashSet<>();
                do{JsonObject p=RemoteChatData.data("limit",50,"cursor",cursor);JsonObject page=call(state,"CONVERSATION_LIST",p);page.getAsJsonArray("items").forEach(items::add);cursor=page.get("nextCursor").isJsonNull()?null:page.get("nextCursor").getAsString();if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor không tiến.");}while(cursor!=null);
                result.complete(all);
            }catch(Exception e){result.completeExceptionally(e);}
            // A headless/login-only session still auto-syncs; GUI starts immediately after painting its list.
            CompletableFuture.delayedExecutor(2,TimeUnit.SECONDS).execute(()->startBackground(state));
        });
    }
    public static void enable(Path path)throws Exception{
        Properties p=new Properties();try(var reader=Files.newBufferedReader(path,StandardCharsets.UTF_8)){p.load(reader);}
        String host=setting(p,"server.host","CHAT_SERVER_HOST","localhost");
        int port=Integer.parseInt(setting(p,"server.port","CHAT_SERVER_PORT","8443"));
        Path trust=Path.of(setting(p,"tls.truststore","CHAT_TLS_TRUSTSTORE",".tls/client-truststore.p12"));
        String password=setting(p,"tls.storePassword","CHAT_TLS_STORE_PASSWORD","");
        if(password.isEmpty())throw new IllegalArgumentException("Thiếu mật khẩu TLS trong cấu hình client.");
        replace(new Settings(host,port,()->{char[] secret=password.toCharArray();try{return TlsContexts.client(trust,secret);}finally{Arrays.fill(secret,'\0');}},Boolean.parseBoolean(p.getProperty("e2ee.gui.enabled","false")),p.getProperty("e2ee.server.id","").trim(),p.getProperty("e2ee.vault.dir","").trim()));
    }
    private static String setting(Properties p,String key,String env,String fallback){String value=System.getenv(env);return value==null||value.isBlank()?p.getProperty(key,fallback).trim():value;}
    private static void replace(Settings settings){State old=active;active=new State(settings);retire(old,false);}
    public static void disable(){State old=active;active=null;retire(old,false);}
    public static void logout(){State old=active;if(old!=null){active=new State(old.settings);retire(old,true);}}
    private static void retire(State old,boolean logout){
        if(old==null)return;old.closed=true;old.user=null;
        if(old.initialConversations!=null)old.initialConversations.completeExceptionally(new CancellationException("Phiên đăng nhập đã kết thúc."));
        if(old.keyStartup!=null)old.keyStartup.completeExceptionally(new CancellationException("Phiên đăng nhập đã kết thúc."));
        old.delivery.close();
        if(old.heartbeat!=null)old.heartbeat.close();
        CompletableFuture.runAsync(()->{synchronized(old){
            if(old.epochClient!=null)try{old.epochClient.close();}catch(Exception ignored){}
            if(old.connection==null)return;
            try{if(logout&&old.connection.isOpen())old.connection.request("LOGOUT",new JsonObject(),Duration.ofSeconds(2)).get(3,TimeUnit.SECONDS);}
            catch(Exception ignored){}finally{old.connection.close();}
        }});
    }
    public static JsonObject call(String command,JsonObject payload){
        if(SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Tác vụ mạng phải chạy trong SwingWorker.");
        State state=active;if(state==null)throw new IllegalStateException("Client runtime chưa bật.");
        return call(state,command,payload);
    }
    /** Legacy/password vault API retained for embedded clients/tests. Normal GUI uses automatic DPAPI.
     * EpochClient persists first-use TOFU pins; changed keys remain blocked. */
    public static void unlockGroupKeys(Path vaultPath,char[] password,boolean provision)throws Exception{
        if(SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Unlock keys on a worker");
        State state=active;if(state==null||state.closed||state.user==null)throw new IllegalStateException("LOGIN required");
        synchronized(state){
            if(state.epochClient!=null)throw new IllegalStateException("Vault already unlocked");
            var vault=vn.chat.user.e2ee.LocalKeyVault.open(vaultPath,password,state.user.get("id").getAsLong(),provision);
            installKeys(state,vault);
        }
    }
    private static void installKeys(State state,vn.chat.user.e2ee.LocalKeyVault vault)throws Exception{
            var client=new vn.chat.user.e2ee.EpochClient(vault,(cmd,p)->callForSession(state,cmd,p));
            try{
                if(active!=state||state.closed)throw new CancellationException();
                client.register();if(active!=state||state.closed)throw new CancellationException();state.epochClient=client;state.keyFailure="";
                client.start(state.connection(),m->{JsonObject p=new JsonObject();p.add("message",m);emitPacket(state,new ServerConnection.Event("NEW_MESSAGE",p));},e->{
                    JsonObject p=new JsonObject();p.addProperty("code",e instanceof vn.chat.user.e2ee.EpochClient.KeyChangedException?"E2EE_KEY_CHANGED":"E2EE_KEY_ERROR");p.addProperty("message",e instanceof vn.chat.user.e2ee.EpochClient.KeyChangedException?e.getMessage():"Không giải mã/lưu được tin. Kiểm tra kho và Bảo mật; chưa ACK tin lỗi.");emitPacket(state,new ServerConnection.Event("CHAT_SYNC_ERROR",p));
                });
                emitPacket(state,new ServerConnection.Event("E2EE_KEYS_UNLOCKED",new JsonObject()));
            }catch(Exception e){state.epochClient=null;client.close();throw e;}
    }
    private static Path automaticPath(State state){
        if(state.settings.vaultNamespace.isBlank())throw new IllegalStateException("E2EE: cấu hình thiếu e2ee.server.id; không tự tạo kho không rõ máy chủ.");
        String namespace=vn.chat.common.crypto.EpochCrypto.hash(state.settings.vaultNamespace.getBytes(StandardCharsets.UTF_8));
        String directory=state.settings.vaultDirectory.isBlank()?Path.of(System.getProperty("user.home"),".chatme","keys").toString():state.settings.vaultDirectory;
        return Path.of(System.getProperty("chat.e2ee.vaultDir",directory),namespace,"user-"+state.user.get("id").getAsLong()+".vault");
    }
    private static String vaultBinding(State state){return "server:"+vn.chat.common.crypto.EpochCrypto.hash(state.settings.vaultNamespace.getBytes(StandardCharsets.UTF_8))+":user:"+state.user.get("id").getAsLong();}
    public static Path automaticGroupVaultPath(){State state=active;if(state==null||state.user==null)throw new IllegalStateException("LOGIN required");return automaticPath(state);}
    private static void beginAutomaticKeys(State state){
        if(!state.settings.e2eeGui)return;
        CompletableFuture<Void> future=new CompletableFuture<>();state.keyStartup=future;
        CompletableFuture.runAsync(()->{try{
            synchronized(state){
                if(active!=state||state.closed||state.user==null)throw new CancellationException();
                Path path=automaticPath(state);long user=state.user.get("id").getAsLong();boolean exists=Files.exists(path,LinkOption.NOFOLLOW_LINKS);
                if(!exists){
                    try{callForSession(state,"E2EE_DEVICE_GET",RemoteChatData.data("userId",user));throw new IllegalStateException("KEY_MISSING: tài khoản đã có khóa trên server nhưng thiếu kho tự động. Vào Bảo mật để chuyển kho cũ một lần; không tạo thiết bị thay thế.");}
                    catch(RemoteFailure e){if(!e.code().equals("KEY_NOT_FOUND"))throw e;}
                }
                installKeys(state,vn.chat.user.e2ee.LocalKeyVault.openAutomatic(path,user,vaultBinding(state),!exists));
            }
            future.complete(null);
        }catch(Exception e){
            state.keyFailure=e instanceof RemoteFailure?"E2EE: "+((RemoteFailure)e).code()+" — "+e.getMessage():e instanceof IllegalStateException&&e.getMessage()!=null?e.getMessage():"KEYSTORE_ERROR: Không mở được kho E2EE tự động (hỏng, sai tài khoản Windows hoặc không ghi được). Không tạo khóa thay thế; vào Bảo mật để kiểm tra.";future.completeExceptionally(e);
            if(active==state&&!state.closed){JsonObject p=new JsonObject();p.addProperty("message",state.keyFailure);emitPacket(state,new ServerConnection.Event("E2EE_KEYS_ERROR",p));}
        }});
    }
    /** Nonblocking replay for screens mounted after key initialization has already completed. */
    public static void announceGroupKeyStatus(){State state=active;if(state==null||!state.settings.e2eeGui)return;
        if(state.epochClient!=null)emitPacket(state,new ServerConnection.Event("E2EE_KEYS_UNLOCKED",new JsonObject()));
        else if(!state.keyFailure.isBlank()){JsonObject p=new JsonObject();p.addProperty("message",state.keyFailure);emitPacket(state,new ServerConnection.Event("E2EE_KEYS_ERROR",p));}
    }
    /** Explicit legacy import only; preserves old encrypted file and refuses an existing target. */
    public static void migrateGroupKeys(Path oldPath,char[] password)throws Exception{
        if(SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Migrate keys on a worker");
        State state=active;if(state==null||state.user==null||state.closed)throw new IllegalStateException("LOGIN required");
        synchronized(state){
            if(state.epochClient!=null)throw new IllegalStateException("Kho đã được mở tự động.");
            long user=state.user.get("id").getAsLong();Path target=automaticPath(state);
            try(var old=vn.chat.user.e2ee.LocalKeyVault.open(oldPath,password,user,false)){
                var remote=callForSession(state,"E2EE_DEVICE_GET",RemoteChatData.data("userId",user)).getAsJsonObject("device");
                vn.chat.common.crypto.EpochCrypto.validateDevice(remote);
                if(!vn.chat.common.crypto.EpochCrypto.fingerprint(remote).equals(vn.chat.common.crypto.EpochCrypto.fingerprint(old.snapshot().getAsJsonObject("device"))))throw new IllegalStateException("KEY_CHANGED: kho cũ không khớp khóa đã đăng ký. Không thay pin/thiết bị.");
                installKeys(state,vn.chat.user.e2ee.LocalKeyVault.importAutomatic(target,user,vaultBinding(state),old.snapshot()));
            }
            state.keyStartup=CompletableFuture.completedFuture(null);
        }
    }
    public static vn.chat.user.e2ee.EpochClient groupKeys(){State state=active;if(state==null||state.closed||state.epochClient==null)throw new IllegalStateException("KEY_MISSING: cần mở khóa kho E2EE của tài khoản trên máy này.");return state.epochClient;}
    public static vn.chat.user.e2ee.EpochClient groupKeysForSession(Object token){if(!isCurrentSession(token))throw new CancellationException("Phiên đăng nhập đã thay đổi.");State state=(State)token;
        if(state.epochClient==null&&state.keyStartup!=null&&!SwingUtilities.isEventDispatchThread())try{state.keyStartup.get(30,TimeUnit.SECONDS);}catch(Exception e){if(e instanceof InterruptedException)Thread.currentThread().interrupt();throw new IllegalStateException(state.keyFailure.isBlank()?"E2EE: đang chuẩn bị khóa hoặc đã hủy. Không gửi plaintext.":state.keyFailure,e);}
        if(!isCurrentSession(token))throw new CancellationException("Phiên đăng nhập đã thay đổi.");
        return state.epochClient==null?missingKeys():state.epochClient;}
    private static vn.chat.user.e2ee.EpochClient missingKeys(){throw new IllegalStateException("KEY_MISSING: cần mở khóa kho E2EE trên máy này.");}
    private static JsonObject call(State state,String command,JsonObject payload){
        if(active!=state||state.closed)throw new CancellationException();
        try{
            boolean slow=command.equals("FORGOT_PASSWORD")||command.equals("LLM_REWRITE");
            boolean search=command.startsWith("MESSAGE_SEARCH")||command.equals("MESSAGE_CONTEXT");
            int timeout=slow?30:search?20:10;
            var response=state.connection().request(command,payload,Duration.ofSeconds(timeout)).get(timeout+2,TimeUnit.SECONDS);
            if(active!=state||state.closed)throw new CancellationException();
            if(!response.successful()){
                String code=response.error().code();
                if(!Set.of("LOGIN","REGISTER","FORGOT_PASSWORD").contains(command)&&(code.equals("LOCKED_ACCOUNT")||code.equals("UNAUTHENTICATED")))endSession(state,"ACCOUNT_LOCKED");
                throw new RemoteFailure(code,response.error().message());
            }
            if(Set.of("CONVERSATION_OPEN_DIRECT","MESSAGE_SEND","E2EE_MESSAGE_SEND","MESSAGE_RECALL","MESSAGE_DELETE_FOR_ME","MESSAGE_MARK_READ","CONVERSATION_CLEAR_HISTORY").contains(command)
                    ||command.startsWith("GROUP_")&&!command.equals("GROUP_GET")||command.startsWith("E2EE_GROUP_")&&!command.equals("E2EE_GROUP_GET"))
                state.initialTaken.set(true); // Do not reuse a pre-mutation startup snapshot.
            if(!command.equals("REGISTER")&&response.payload().has("user"))state.user=response.payload().getAsJsonObject("user").deepCopy();
            if(command.equals("LOGIN"))beginStartup(state);
            if(command.equals("LOGOUT")){state.user=null;state.delivery.close();}
            return response.payload();
        }catch(RemoteFailure e){throw e;}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("Đã hủy thao tác.",e);}
        catch(Exception e){
            Throwable cause=e;while((cause instanceof ExecutionException||cause instanceof CompletionException)&&cause.getCause()!=null)cause=cause.getCause();
            if(cause instanceof TimeoutException)throw new IllegalStateException("Yêu cầu quá thời gian chờ. Kết nối có thể vẫn hoạt động; vui lòng thử lại.",cause);
            throw new IllegalStateException("Không kết nối được server. Vui lòng thử lại.",e);
        }
    }
    public static User currentUser(){State state=active;return state==null||state.user==null?null:JSON.fromJson(state.user,User.class);}
    public static User currentUserForSession(Object token){
        if(!isCurrentSession(token))throw new CancellationException("Phiên đăng nhập đã thay đổi.");
        JsonObject snapshot=((State)token).user;
        User user=snapshot==null?null:JSON.fromJson(snapshot,User.class);
        if(!isCurrentSession(token))throw new CancellationException("Phiên đăng nhập đã thay đổi.");
        return user;
    }
    /** Ghép các trang đọc, không retry bất kỳ request ghi nào. */
    public static JsonObject pages(String command,JsonObject payload,String... arrays){
        return pagesForSession(active,command,payload,arrays);
    }
    public static JsonObject pagesForSession(Object token,String command,JsonObject payload,String... arrays){
        if(!isCurrentSession(token))throw new CancellationException("Phiên đăng nhập đã thay đổi.");
        State state=(State)token;
        payload=payload.deepCopy();
        JsonObject result=new JsonObject();for(String name:arrays)result.add(name,new JsonArray());
        java.util.Map<String,java.util.Set<String>> seen=new java.util.HashMap<>();for(String name:arrays)seen.put(name,new java.util.HashSet<>());
        int offset=0;
        do{
            if(active!=state)throw new CancellationException();
            payload.addProperty("offset",offset);JsonObject page=callForSession(state,command,payload);
            if(active!=state)throw new CancellationException();
            for(String name:arrays)for(JsonElement item:page.getAsJsonArray(name)){
                JsonObject object=item.getAsJsonObject();String key=(object.has("id")?object.get("id"):object.getAsJsonObject("person").get("id")).getAsString();
                if(seen.get(name).add(key))result.getAsJsonArray(name).add(item);
            }
            for(var entry:page.entrySet())if(!seen.containsKey(entry.getKey()))result.add(entry.getKey(),entry.getValue());
            int next=page.get("nextOffset").getAsInt();if(next!=-1&&next<=offset)throw new IllegalStateException("Phân trang không hợp lệ.");offset=next;
        }while(offset>=0);
        return result;
    }
    public static JsonObject data(String... values){JsonObject data=new JsonObject();for(int i=0;i<values.length;i+=2)if(values[i+1]!=null)data.addProperty(values[i],values[i+1]);return data;}
    public static AutoCloseable listen(Consumer<String> listener){listeners.add(listener);return ()->listeners.remove(listener);}
    public static AutoCloseable listenPackets(Consumer<ServerConnection.Event> listener){packetListeners.add(listener);return ()->packetListeners.remove(listener);}
    public static List<JsonObject> chatMessages(){State state=active;return state==null?List.of():state.delivery.messages();}
    public static List<JsonObject> chatReceipts(){State state=active;return state==null?List.of():state.delivery.receipts();}
    public static CompletableFuture<JsonObject> markMessagesRead(long conversation,Collection<Long> ids){
        return markMessagesReadForSession(active,conversation,ids);
    }
    public static CompletableFuture<JsonObject> markMessagesReadForSession(Object token,long conversation,Collection<Long> ids){
        State state=active;
        return state==null||state!=token||state.closed?CompletableFuture.failedFuture(new IllegalStateException("Phiên đăng nhập đã thay đổi.")):state.delivery.markRead(conversation,ids);
    }
    private static void emitPacket(State state,ServerConnection.Event event){
        SwingUtilities.invokeLater(()->{if(active!=state||state.closed)return;
            for(var listener:packetListeners)try{listener.accept(new ServerConnection.Event(event.name(),event.payload().deepCopy()));}catch(RuntimeException ignored){}
            for(var listener:listeners)try{listener.accept(event.name());}catch(RuntimeException ignored){}
        });
    }
    private static void endSession(State state,String reason){
        if(active!=state||state.closed||!state.invalidated.compareAndSet(false,true))return;
        state.closed=true;state.user=null;state.delivery.close();
        if(state.epochClient!=null)CompletableFuture.runAsync(()->{try{state.epochClient.close();}catch(Exception ignored){}});
        if(state.heartbeat!=null)state.heartbeat.close();
        if(state.connection!=null)state.connection.close();
        SwingUtilities.invokeLater(()->{if(active!=state)return;
            for(var listener:listeners)try{listener.accept(reason);}catch(RuntimeException ignored){}
        });
    }
    public static final class RemoteFailure extends IllegalStateException{
        private final String code;
        RemoteFailure(String code,String message){super(message);this.code=code;}
        public String code(){return code;}
    }
}
