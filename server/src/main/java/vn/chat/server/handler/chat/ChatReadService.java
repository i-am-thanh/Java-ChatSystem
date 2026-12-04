package vn.chat.server.handler.chat;

import com.google.gson.*;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.common.protocol.*;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.chat.ChatReadRepository;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.net.*;
import java.sql.*;
import java.time.*;
import java.util.*;

/** TV2 milestone 1: open/list/history only. No receipt mutation, replay or events. */
public final class ChatReadService {
    private final ChatReadRepository repository=new ChatReadRepository();
    private final Gson gson=new GsonBuilder().serializeNulls().create();
    private final Map<String,Cursor> cursors=new LinkedHashMap<>();
    private static final long TTL=Duration.ofMinutes(5).toNanos();
    private record Cursor(long actor,UUID connection,long conversation,List<Long> ids,int position,
                          OffsetDateTime before,long beforeId,long expires) { }

    public static void register(Dispatcher dispatcher) {
        ChatReadService service=new ChatReadService();
        for(String command:List.of(Commands.CONVERSATION_OPEN_DIRECT,Commands.CONVERSATION_LIST,Commands.MESSAGE_LIST))
            dispatcher.registerAuthenticated(command,service::handle);
    }
    private Packet handle(RequestContext context,Packet request) {
        try {
            return HibernateUtil.inTransaction(session -> session.doReturningWork(connection -> {
                try(var statement=connection.createStatement()) {
                    statement.execute("SET TRANSACTION ISOLATION LEVEL READ COMMITTED");
                }
                // Account status and all projections are read in this transaction; DTO JSON only leaves it.
                long actor=context.userId();
                JsonObject payload=request.payload();
                if(request.command().equals(Commands.CONVERSATION_OPEN_DIRECT)) return open(connection,context,request);
                active(repository.account(connection,actor,false));
                return request.command().equals(Commands.CONVERSATION_LIST)
                        ? conversations(connection,context,request,payload) : history(connection,context,request,payload);
            }));
        } catch(BusinessError error) {
            return boundedError(request.id(),error.code(),error.getMessage());
        }
    }
    private Packet open(Connection c,RequestContext context,Packet request) throws SQLException {
        long actor=context.userId(),target=positive(request.payload(),"targetId");
        if(actor==target)throw error("INVALID_REQUEST","Không thể mở DIRECT với chính mình.");
        // Mandatory sorted DB locks serialize A->B and B->A, including across server JVMs.
        var low=repository.account(c,Math.min(actor,target),true);
        var high=repository.account(c,Math.max(actor,target),true);
        active(actor<target?low:high);
        var peer=actor<target?high:low;
        if(peer==null)throw error("NOT_FOUND","Không tìm thấy tài khoản.");
        List<Long> existing=repository.direct(c,actor,target);
        if(existing.size()>1)throw error("CONFLICT","Có nhiều DIRECT cho cặp tài khoản; cần kiểm tra dữ liệu.");
        boolean created=existing.isEmpty();
        long id;
        if(created){
            if(!peer.status().equals("ACTIVE")||!repository.friends(c,actor,target)||repository.blocked(c,actor,target))
                throw error("FORBIDDEN","Tạo DIRECT cần hai tài khoản ACTIVE, là bạn và không chặn nhau.");
            id=repository.createDirect(c,actor,target);
        }else{
            id=existing.get(0);
            var members=repository.members(c,id);
            if(members.size()!=2||!members.contains(actor)||!members.contains(target))
                throw error("CONFLICT","Membership DIRECT không hợp lệ.");
        }
        requireMember(c,id,actor);
        JsonObject result=new JsonObject();result.add("conversation",summary(c,id,actor));result.addProperty("created",created);
        return checked(request.id(),result); // Check before Hibernate commits a newly created DIRECT.
    }
    private Packet history(Connection c,RequestContext context,Packet request,JsonObject payload) throws SQLException {
        if(payload.has("pendingDelivery") && (!payload.get("pendingDelivery").isJsonPrimitive()
                || !payload.getAsJsonPrimitive("pendingDelivery").isBoolean() || payload.get("pendingDelivery").getAsBoolean()))
            throw error("INVALID_REQUEST","Mốc 1 chỉ hỗ trợ lịch sử theo conversationId; chưa hỗ trợ pendingDelivery.");
        for(String unsupported:List.of("cursor","receiptsMessageId","receiptsCursor"))
            if(payload.has(unsupported))throw error("INVALID_REQUEST","Chế độ MESSAGE_LIST chưa hỗ trợ tại mốc 1.");
        long conversation=positive(payload,"conversationId"),actor=context.userId();
        requireMember(c,conversation,actor);
        int limit=limit(payload);
        Cursor before=cursor(payload,"beforeCursor",context,conversation);
        var rows=repository.messages(c,actor,conversation,before==null?null:before.before,
                before==null?0:before.beforeId,limit+1);
        JsonObject result=new JsonObject();JsonArray messages=new JsonArray();result.add("messages",messages);
        result.add("receipts",new JsonArray());result.add("receiptsNextCursor",JsonNull.INSTANCE);result.add("nextCursor",JsonNull.INSTANCE);
        String next=UUID.randomUUID().toString();int taken=0;
        for(var message:rows){
            if(taken==limit)break;
            messages.add(message(message));result.addProperty("nextCursor",next);
            if(!fits(request.id(),result)){
                messages.remove(messages.size()-1);
                if(messages.isEmpty())throw error("CONFLICT","MESSAGE_TOO_LARGE messageId="+message.id());
                break;
            }
            taken++;
        }
        if(taken<rows.size()){
            var last=rows.get(taken-1);
            put(next,new Cursor(actor,context.connectionId(),conversation,null,0,last.createdAt(),last.id(),expiry()));
        }else result.add("nextCursor",JsonNull.INSTANCE);
        return checked(request.id(),result);
    }
    private Packet conversations(Connection c,RequestContext context,Packet request,JsonObject payload) throws SQLException {
        int limit=limit(payload);long actor=context.userId();
        Cursor cursor=cursor(payload,"cursor",context,0);
        List<Long> ids;
        if(cursor==null){
            record Item(long id,OffsetDateTime activity) { }
            List<Item> items=new ArrayList<>();
            for(long id:repository.conversationIds(c,actor)){
                var conversation=repository.conversation(c,id);
                if(conversation!=null)items.add(new Item(id,repository.activity(c,actor,id,conversation.createdAt()).time()));
            }
            items.sort(Comparator.comparing(Item::activity).thenComparingLong(Item::id).reversed());
            ids=items.stream().map(Item::id).toList();
        }else ids=cursor.ids;
        int position=cursor==null?0:cursor.position;
        JsonObject result=new JsonObject();JsonArray items=new JsonArray();result.add("items",items);result.add("nextCursor",JsonNull.INSTANCE);
        String next=UUID.randomUUID().toString();
        while(position<ids.size()&&items.size()<limit){
            long id=ids.get(position);
            // Recheck membership, do not expose a removed conversation from a cached snapshot.
            if(!repository.member(c,id,actor)){position++;continue;}
            items.add(summary(c,id,actor));result.addProperty("nextCursor",next);
            if(!fits(request.id(),result)){
                items.remove(items.size()-1);
                if(items.isEmpty())throw error("CONFLICT","CONVERSATION_TOO_LARGE conversationId="+id);
                break;
            }
            position++;
        }
        // Scan revoked memberships so a terminal page never spins on an empty cursor.
        while(position<ids.size()&&!repository.member(c,ids.get(position),actor))position++;
        if(position<ids.size())put(next,new Cursor(actor,context.connectionId(),0,ids,position,null,0,cursor==null?expiry():cursor.expires));
        else result.add("nextCursor",JsonNull.INSTANCE);
        return checked(request.id(),result);
    }
    private JsonObject summary(Connection c,long id,long actor) throws SQLException {
        var conversation=repository.conversation(c,id);
        var members=repository.members(c,id);boolean direct=conversation.type().equals("DIRECT");
        Long peerId=direct?members.stream().filter(member->member!=actor).findFirst().orElse(null):null;
        var peer=peerId==null?null:repository.account(c,peerId,false);
        boolean allowed=direct?members.size()==2&&peer!=null&&peer.status().equals("ACTIVE")
                &&repository.friends(c,actor,peerId)&&!repository.blocked(c,actor,peerId):true;
        var activity=repository.activity(c,actor,id,conversation.createdAt());
        JsonObject result=new JsonObject();result.addProperty("id",id);result.addProperty("type",conversation.type());
        result.addProperty("title",direct?(peer==null?"Tài khoản không còn khả dụng":peer.name()):conversation.name());
        if(peerId==null)result.add("peerId",JsonNull.INSTANCE);else result.addProperty("peerId",peerId);
        result.addProperty("online",direct&&peer!=null&&peer.online()&&peer.status().equals("ACTIVE"));
        result.addProperty("encrypted",conversation.encrypted());result.addProperty("memberCount",members.size());
        result.addProperty("preview",activity.preview());result.addProperty("lastActivity",activity.time().toString());
        result.addProperty("unreadCount",repository.unread(c,actor,id));
        JsonObject permission=new JsonObject();permission.addProperty("allowed",allowed);
        permission.addProperty("reason",allowed?"":"Không thể gửi: tài khoản/quan hệ bạn bè/chặn hoặc membership DIRECT không hợp lệ.");
        result.add("sendPermission",permission);return result;
    }
    private JsonObject message(ChatReadRepository.Message row){
        JsonObject m=new JsonObject();m.addProperty("id",row.id());m.addProperty("conversationId",row.conversationId());
        m.addProperty("senderId",row.senderId());m.addProperty("senderName",row.senderName());m.addProperty("content",row.content());
        m.addProperty("recalled",row.recalled());m.addProperty("createdAt",row.createdAt().toString());return m;
    }
    private void requireMember(Connection c,long conversation,long actor) throws SQLException {
        if(repository.conversation(c,conversation)==null)throw error("NOT_FOUND","Không tìm thấy hội thoại.");
        if(!repository.member(c,conversation,actor))throw error("FORBIDDEN","Không có quyền xem hội thoại.");
    }
    private static void active(ChatReadRepository.Account account){
        if(account==null||!account.status().equals("ACTIVE"))throw error("LOCKED_ACCOUNT","Tài khoản không khả dụng.");
    }
    private static long positive(JsonObject payload,String field){
        try{
            JsonElement value=payload.get(field);
            if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException();
            long n=value.getAsBigDecimal().longValueExact();if(n<=0)throw new IllegalArgumentException();return n;
        }catch(RuntimeException e){throw error("INVALID_REQUEST",field+" phải là số nguyên dương.");}
    }
    private static int limit(JsonObject payload){
        if(!payload.has("limit"))return 20;
        long n=positive(payload,"limit");if(n>50)throw error("INVALID_REQUEST","limit phải từ 1 đến 50.");return (int)n;
    }
    private synchronized Cursor cursor(JsonObject payload,String field,RequestContext context,long scope){
        JsonElement token=payload.get(field);if(token==null||token.isJsonNull())return null;
        if(!token.isJsonPrimitive()||!token.getAsJsonPrimitive().isString())throw error("INVALID_REQUEST","Cursor không hợp lệ.");
        Cursor cursor=cursors.get(token.getAsString());
        if(cursor==null||System.nanoTime()-cursor.expires>=0)throw error("CONFLICT","Cursor hết hạn; tải lại từ đầu.");
        if(cursor.actor!=context.userId()||!cursor.connection.equals(context.connectionId())||cursor.conversation!=scope)
            throw error("INVALID_REQUEST","Cursor không thuộc phiên/phạm vi này.");
        return cursor;
    }
    private synchronized void put(String token,Cursor cursor){
        cursors.values().removeIf(item->System.nanoTime()-item.expires>=0);
        while(cursors.size()>=1024)cursors.remove(cursors.keySet().iterator().next());
        cursors.put(token,cursor);
    }
    private static long expiry(){return System.nanoTime()+TTL;}
    private boolean fits(String id,JsonObject payload){return gson.toJson(Packet.ok(id,payload).toJsonObject()).length()<=JsonLineChannel.MAX_LINE_CHARS;}
    private Packet checked(String id,JsonObject payload){
        if(!fits(id,payload))throw error("CONFLICT","RESPONSE_TOO_LARGE");return Packet.ok(id,payload);
    }
    private Packet boundedError(String id,String code,String message){
        Packet error=Packet.error(id,code,message);
        if(gson.toJson(error.toJsonObject()).length()>JsonLineChannel.MAX_LINE_CHARS)
            error=Packet.error(id,"INVALID_REQUEST","Invalid request");
        return error;
    }
    private static BusinessError error(String code,String message){return new BusinessError(code,message);}
}
