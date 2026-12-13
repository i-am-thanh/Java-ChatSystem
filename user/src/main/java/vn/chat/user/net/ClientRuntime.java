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
    private record Settings(String host,int port,Callable<SSLContext> tls,boolean e2eeGui){}
    private static final class State {
        final Settings settings;
        volatile ServerConnection connection;
        volatile ClientHeartbeat heartbeat;
        volatile JsonObject user;
        volatile vn.chat.user.e2ee.EpochClient epochClient;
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
    public static void enable(SSLContext tls,String host,int port){replace(new Settings(host,port,()->tls,false));}
    public static boolean e2eeGuiEnabled(){State s=active;return s!=null&&s.settings.e2eeGui;}
    public static boolean groupKeysUnlocked(){State s=active;return s!=null&&!s.closed&&s.epochClient!=null;}
    public static void enable(Path path)throws Exception{
        Properties p=new Properties();try(var reader=Files.newBufferedReader(path,StandardCharsets.UTF_8)){p.load(reader);}
        String host=setting(p,"server.host","CHAT_SERVER_HOST","localhost");
        int port=Integer.parseInt(setting(p,"server.port","CHAT_SERVER_PORT","8443"));
        Path trust=Path.of(setting(p,"tls.truststore","CHAT_TLS_TRUSTSTORE",".tls/client-truststore.p12"));
        String password=setting(p,"tls.storePassword","CHAT_TLS_STORE_PASSWORD","");
        if(password.isEmpty())throw new IllegalArgumentException("Thiếu mật khẩu TLS trong cấu hình client.");
        replace(new Settings(host,port,()->{char[] secret=password.toCharArray();try{return TlsContexts.client(trust,secret);}finally{Arrays.fill(secret,'\0');}},Boolean.parseBoolean(p.getProperty("e2ee.gui.enabled","false"))));
    }
    private static String setting(Properties p,String key,String env,String fallback){String value=System.getenv(env);return value==null||value.isBlank()?p.getProperty(key,fallback).trim():value;}
    private static void replace(Settings settings){State old=active;active=new State(settings);retire(old,false);}
    public static void disable(){State old=active;active=null;retire(old,false);}
    public static void logout(){State old=active;if(old!=null){active=new State(old.settings);retire(old,true);}}
    private static void retire(State old,boolean logout){
        if(old==null)return;old.closed=true;old.user=null;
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
    /** Optional E2EE unlock after LOGIN; UI captures password on EDT then calls this on a worker.
     * Does not auto-provision a missing vault or auto-trust a remote fingerprint. */
    public static void unlockGroupKeys(Path vaultPath,char[] password,boolean provision)throws Exception{
        if(SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Unlock keys on a worker");
        State state=active;if(state==null||state.closed||state.user==null)throw new IllegalStateException("LOGIN required");
        synchronized(state){
            if(state.epochClient!=null)throw new IllegalStateException("Vault already unlocked");
            var vault=vn.chat.user.e2ee.LocalKeyVault.open(vaultPath,password,currentUser().getId(),provision);
            var client=new vn.chat.user.e2ee.EpochClient(vault,(cmd,p)->callForSession(state,cmd,p));
            try{
                client.register();state.epochClient=client;
                client.start(state.connection(),m->{JsonObject p=new JsonObject();p.add("message",m);emitPacket(state,new ServerConnection.Event("NEW_MESSAGE",p));},e->{
                    JsonObject p=new JsonObject();p.addProperty("code","E2EE_KEY_ERROR");p.addProperty("message","Không giải mã/lưu được tin. Kiểm tra kho và fingerprint; chưa ACK tin lỗi.");emitPacket(state,new ServerConnection.Event("CHAT_SYNC_ERROR",p));
                });
                emitPacket(state,new ServerConnection.Event("E2EE_KEYS_UNLOCKED",new JsonObject()));
            }catch(Exception e){state.epochClient=null;client.close();throw e;}
        }
    }
    public static vn.chat.user.e2ee.EpochClient groupKeys(){State state=active;if(state==null||state.closed||state.epochClient==null)throw new IllegalStateException("KEY_MISSING: cần mở khóa kho E2EE của tài khoản trên máy này.");return state.epochClient;}
    public static vn.chat.user.e2ee.EpochClient groupKeysForSession(Object token){if(!isCurrentSession(token))throw new CancellationException("Phiên đăng nhập đã thay đổi.");return ((State)token).epochClient==null?missingKeys():((State)token).epochClient;}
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
            if(!command.equals("REGISTER")&&response.payload().has("user"))state.user=response.payload().getAsJsonObject("user").deepCopy();
            if(command.equals("LOGIN"))state.delivery.start(response.payload().getAsJsonObject("session").get("userId").getAsLong());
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
