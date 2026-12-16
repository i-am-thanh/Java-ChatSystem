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

/** TV2 reads: conversation snapshots, history and pending keysets. Never writes receipts. */
public final class ChatReadService {
    private final ChatReadRepository repository=new ChatReadRepository();
    private final Gson gson=new GsonBuilder().serializeNulls().create();
    private final Map<String,Cursor> cursors=new LinkedHashMap<>();
    private static final long TTL=Duration.ofMinutes(5).toNanos();
    private record ReceiptCursor(long actor,UUID connection,long conversation,List<Long> ids,long message,long recipient,long expires) {}
    private final Map<String,ReceiptCursor> receiptCursors=new LinkedHashMap<>();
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
                        ? conversations(connection,context,request,payload) : messageList(connection,context,request,payload);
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
        result.addProperty("temporary",repository.count(c,"SELECT count(*) FROM (SELECT 1 FROM messages WHERE conversation_id=? LIMIT 1) ever",id)==0);
        return checked(request.id(),result); // Check before Hibernate commits a newly created DIRECT.
    }
    private Packet messageList(Connection c,RequestContext context,Packet request,JsonObject payload) throws SQLException {
        boolean pending=false;
        if(payload.has("pendingDelivery")){
            var mode=payload.get("pendingDelivery");
            if(!mode.isJsonPrimitive()||!mode.getAsJsonPrimitive().isBoolean())throw error("INVALID_REQUEST","pendingDelivery phải là boolean.");
            pending=mode.getAsBoolean();
        }
        if(pending){
            for(String field:List.of("conversationId","beforeCursor","receiptsMessageId","receiptsMessageIds","receiptsCursor"))
                if(payload.has(field))throw error("INVALID_REQUEST","Không trộn pending với lịch sử.");
            return pending(c,context,request,payload);
        }
        if(payload.has("receiptsMessageIds"))return receiptBatch(c,context,request,payload);
        return payload.has("receiptsMessageId")?receipts(c,context,request,payload):history(c,context,request,payload);
    }
    private Packet receiptBatch(Connection c,RequestContext context,Packet request,JsonObject payload)throws SQLException {
        for(String field:List.of("cursor","beforeCursor","receiptsMessageId","pendingDelivery"))
            if(payload.has(field))throw error("INVALID_REQUEST","Không trộn chế độ receipt batch.");
        long conversation=positive(payload,"conversationId"),actor=context.userId();requireMember(c,conversation,actor);
        if(!payload.get("receiptsMessageIds").isJsonArray())throw error("INVALID_REQUEST","receiptsMessageIds phải là mảng.");
        List<Long> ids=new ArrayList<>();
        for(var value:payload.getAsJsonArray("receiptsMessageIds")){
            JsonObject id=new JsonObject();id.add("id",value);ids.add(positive(id,"id"));
        }
        if(ids.isEmpty()||ids.size()>20||new HashSet<>(ids).size()!=ids.size())throw error("INVALID_REQUEST","Chọn 1–20 ID khác nhau.");
        ids.sort(Long::compare);
        ReceiptCursor after=null;
        if(payload.has("receiptsCursor")&&!payload.get("receiptsCursor").isJsonNull()){
            synchronized(receiptCursors){after=receiptCursors.get(payload.get("receiptsCursor").getAsString());}
            if(after==null||System.nanoTime()-after.expires>=0)throw error("CONFLICT","Cursor hết hạn.");
            if(after.actor!=actor||!after.connection.equals(context.connectionId())||after.conversation!=conversation||!after.ids.equals(ids))throw error("INVALID_REQUEST","Cursor sai phiên/phạm vi.");
        }
        var rows=repository.receiptBatch(c,actor,conversation,ids,after==null?0:after.message,after==null?0:after.recipient,limit(payload)+1);
        JsonObject result=new JsonObject();result.add("messages",new JsonArray());result.add("nextCursor",JsonNull.INSTANCE);
        JsonArray receipts=new JsonArray();result.add("receipts",receipts);result.add("receiptsNextCursor",JsonNull.INSTANCE);
        String next=UUID.randomUUID().toString();int taken=0;
        for(var row:rows){
            if(taken==limit(payload))break;
            receipts.add(row);result.addProperty("receiptsNextCursor",next);
            if(!fits(request.id(),result)){receipts.remove(receipts.size()-1);if(taken==0)throw error("CONFLICT","RECEIPT_TOO_LARGE");break;}
            taken++;
        }
        if(taken<rows.size()){
            var last=rows.get(taken-1);
            synchronized(receiptCursors){
                receiptCursors.values().removeIf(item->System.nanoTime()-item.expires>=0);
                while(receiptCursors.size()>=1024)receiptCursors.remove(receiptCursors.keySet().iterator().next());
                receiptCursors.put(next,new ReceiptCursor(actor,context.connectionId(),conversation,List.copyOf(ids),last.get("messageId").getAsLong(),last.get("recipientId").getAsLong(),expiry()));
            }
        }else result.add("receiptsNextCursor",JsonNull.INSTANCE);
        return checked(request.id(),result);
    }
    /** Sender-only receipt pages, including SENT, survive client restarts. */
    private Packet receipts(Connection c,RequestContext context,Packet request,JsonObject payload)throws SQLException {
        for(String field:List.of("cursor","beforeCursor"))if(payload.has(field))throw error("INVALID_REQUEST","Không trộn chế độ receipt và lịch sử.");
        long conversation=positive(payload,"conversationId"),message=positive(payload,"receiptsMessageId"),actor=context.userId();
        requireMember(c,conversation,actor);
        if(!repository.visibleOwnMessage(c,actor,conversation,message))throw error("FORBIDDEN","Chỉ người gửi được xem receipt của tin còn hiển thị.");
        Cursor after=cursor(payload,"receiptsCursor",context,-message-1);
        var rows=repository.receipts(c,message,after==null?0:after.beforeId,limit(payload)+1);
        JsonObject result=new JsonObject();result.add("messages",new JsonArray());result.add("nextCursor",JsonNull.INSTANCE);
        JsonArray receipts=new JsonArray();result.add("receipts",receipts);result.add("receiptsNextCursor",JsonNull.INSTANCE);
        String next=UUID.randomUUID().toString();int taken=0;long last=0;
        for(JsonObject row:rows){
            if(taken==limit(payload))break;
            receipts.add(row);result.addProperty("receiptsNextCursor",next);
            if(!fits(request.id(),result)){receipts.remove(receipts.size()-1);if(taken==0)throw error("CONFLICT","RECEIPT_TOO_LARGE");break;}
            taken++;last=row.get("recipientId").getAsLong();
        }
        if(taken<rows.size())put(next,new Cursor(actor,context.connectionId(),-message-1,null,0,null,last,expiry()));
        else result.add("receiptsNextCursor",JsonNull.INSTANCE);
        return checked(request.id(),result);
    }
    private Packet pending(Connection c,RequestContext context,Packet request,JsonObject payload) throws SQLException {
        try(var s=c.prepareStatement("SELECT id FROM conversation_members WHERE user_id=? AND left_at IS NULL ORDER BY conversation_id FOR SHARE")){
            s.setLong(1,context.userId());try(var rows=s.executeQuery()){while(rows.next()){ /* Hold visibility cutoffs through projection. */ }}
        }
        int limit=limit(payload);Cursor after=cursor(payload,"cursor",context,-1);
        var rows=repository.pending(c,context.userId(),after==null?null:after.before,after==null?0:after.beforeId,limit+1);
        JsonObject result=new JsonObject();result.addProperty("pendingDelivery",true);JsonArray messages=new JsonArray();result.add("messages",messages);
        result.add("nextCursor",JsonNull.INSTANCE);String next=UUID.randomUUID().toString();int taken=0;
        for(var row:rows){
            if(taken==limit)break;
            // Hold membership against leave/clear until this page's transaction ends.
            requireMember(c,row.conversationId(),context.userId());
            messages.add(message(row));result.addProperty("nextCursor",next);
            if(!fits(request.id(),result)){
                messages.remove(messages.size()-1);
                if(messages.isEmpty())throw error("CONFLICT","MESSAGE_TOO_LARGE messageId="+row.id());break;
            }
            taken++;
        }
        if(taken<rows.size()){
            var last=rows.get(taken-1);put(next,new Cursor(context.userId(),context.connectionId(),-1,null,0,last.createdAt(),last.id(),expiry()));
        }else result.add("nextCursor",JsonNull.INSTANCE);
        return checked(request.id(),result);
    }
    private Packet history(Connection c,RequestContext context,Packet request,JsonObject payload) throws SQLException {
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
        // One ordered lock query protects current memberships/clear cutoffs until commit.
        try(var lock=c.prepareStatement("SELECT id FROM conversation_members WHERE user_id=? AND left_at IS NULL ORDER BY conversation_id FOR SHARE")){lock.setLong(1,actor);try(var rows=lock.executeQuery()){while(rows.next()){} }}
        var summaries=repository.conversationSummaries(c,actor);
        Map<Long,JsonObject> byId=new LinkedHashMap<>();summaries.forEach(item->byId.put(item.get("id").getAsLong(),item));
        List<Long> ids=cursor==null?List.copyOf(byId.keySet()):cursor.ids;
        int position=cursor==null?0:cursor.position;
        JsonObject result=new JsonObject();JsonArray items=new JsonArray();result.add("items",items);result.add("nextCursor",JsonNull.INSTANCE);
        String next=UUID.randomUUID().toString();
        while(position<ids.size()&&items.size()<limit){
            long id=ids.get(position);
            // Recheck membership, do not expose a removed conversation from a cached snapshot.
            if(!byId.containsKey(id)){position++;continue;}
            items.add(byId.get(id));result.addProperty("nextCursor",next);
            if(!fits(request.id(),result)){
                items.remove(items.size()-1);
                if(items.isEmpty())throw error("CONFLICT","CONVERSATION_TOO_LARGE conversationId="+id);
                break;
            }
            position++;
        }
        // Scan revoked memberships so a terminal page never spins on an empty cursor.
        while(position<ids.size()&&!byId.containsKey(ids.get(position)))position++;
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
        boolean ownBlock=direct&&peerId!=null&&repository.count(c,"SELECT count(*) FROM blocks WHERE blocker_id=? AND blocked_id=?",actor,peerId)>0;
        result.addProperty("directState",!direct?"READY":ownBlock?"BLOCKED":peerId!=null&&repository.blocked(c,actor,peerId)?"BLOCKED_BY_PEER":peer==null||members.size()!=2||!peer.status().equals("ACTIVE")?"UNAVAILABLE":!repository.friends(c,actor,peerId)?"NOT_FRIENDS":"READY");
        result.addProperty("title",direct?(peer==null?"Tài khoản không còn khả dụng":peer.name()):conversation.name());
        if(peerId==null)result.add("peerId",JsonNull.INSTANCE);else result.addProperty("peerId",peerId);
        result.addProperty("online",direct&&peer!=null&&peer.online()&&peer.status().equals("ACTIVE"));
        result.addProperty("encrypted",conversation.encrypted());result.addProperty("memberCount",members.size());
        boolean epochGroup=conversation.encrypted()&&vn.chat.server.handler.group.EpochGroupService.isEpochGroup(c,id);
        result.addProperty("cryptoMode",epochGroup?"GROUP_EPOCH_V1":conversation.encrypted()?"LEGACY_PLAINTEXT":"PLAINTEXT");
        if(epochGroup)try(var s=c.prepareStatement("SELECT group_id::text FROM e2ee_groups WHERE conversation_id=?")){
            s.setLong(1,id);try(var row=s.executeQuery()){row.next();result.addProperty("cryptoGroupId",row.getString(1));}
        }
        result.addProperty("preview",activity.preview().startsWith(vn.chat.common.crypto.EpochCrypto.PREFIX)?"Tin nhắn mã hóa":activity.preview());result.addProperty("lastActivity",activity.time().toString());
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
