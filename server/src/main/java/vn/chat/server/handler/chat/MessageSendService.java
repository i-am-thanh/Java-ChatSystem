package vn.chat.server.handler.chat;

import com.google.gson.*;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.common.protocol.*;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.chat.*;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.net.*;
import java.sql.*;
import java.util.*;

/** TV2 milestone 2: commit first, fan-out second. No offline sync or receipt updates. */
public final class MessageSendService {
    private final ChatReadRepository reads=new ChatReadRepository();
    private final MessageRepository writes=new MessageRepository();
    private final EventRouter router;
    private final Gson gson=new GsonBuilder().serializeNulls().create();
    public MessageSendService(EventRouter router){this.router=Objects.requireNonNull(router);}
    private record Committed(Packet response,Packet event,List<Long> members,long sender) { }

    public Packet handle(RequestContext context,Packet request) {
        try{return router.inConversation(positive(request.payload(),"conversationId"),()->send(context,request));}
        catch(BusinessError error){return failure(request.id(),error);}
    }
    private Packet send(RequestContext context,Packet request) {
        try {
            Committed committed=HibernateUtil.inTransaction(s -> s.doReturningWork(c -> save(c,context,request)));
            // inTransaction has returned only after successful PostgreSQL commit.
            router.publish(committed.members,committed.sender,context.connectionId(),committed.event);
            return committed.response;
        }catch(BusinessError error){
            return failure(request.id(),error);
        }
    }
    private Committed save(Connection c,RequestContext context,Packet request) throws SQLException {
        try(var s=c.createStatement()){s.execute("SET TRANSACTION ISOLATION LEVEL READ COMMITTED");}
        long sender=context.userId(),conversation=positive(request.payload(),"conversationId");
        JsonElement input=request.payload().get("content");
        if(input==null||!input.isJsonPrimitive()||!input.getAsJsonPrimitive().isString()||input.getAsString().isBlank())
            throw error("INVALID_REQUEST","Nội dung không được trống.");
        String content=input.getAsString(); // Preserve exactly; never truncate/trim nonblank text.
        var observed=reads.conversation(c,conversation);
        if(observed==null)throw error("NOT_FOUND","Không tìm thấy hội thoại.");
        var observedMembers=reads.members(c,conversation);
        // Lock accounts before conversation, in the same order used by TV1 social mutations.
        Set<Long> accountIds=new TreeSet<>();accountIds.add(sender);
        if(observed.type().equals("DIRECT"))accountIds.addAll(observedMembers);
        Map<Long,ChatReadRepository.Account> accounts=new HashMap<>();
        for(long id:accountIds)accounts.put(id,reads.account(c,id,true));
        var actor=accounts.get(sender);
        if(actor==null||!actor.status().equals("ACTIVE"))throw error("LOCKED_ACCOUNT","Tài khoản không khả dụng.");
        if(!writes.lockConversation(c,conversation))throw error("NOT_FOUND","Không tìm thấy hội thoại.");
        var current=reads.conversation(c,conversation);var members=reads.members(c,conversation);
        if(!current.type().equals(observed.type())||current.type().equals("DIRECT")&&!members.equals(observedMembers))
            throw error("CONFLICT","Membership hội thoại đã thay đổi; tải lại.");
        if(!members.contains(sender))throw error("FORBIDDEN","Không còn là thành viên hội thoại.");
        if(current.encrypted())throw error("FORBIDDEN","Nhóm cũ có cờ mã hóa chỉ xem lịch sử. Hãy tạo nhóm mới để nhắn tin; không gửi plaintext vào nhóm có cờ mã hóa.");
        if(current.type().equals("DIRECT")){
            if(members.size()!=2)throw error("CONFLICT","Membership DIRECT không hợp lệ.");
            long peer=members.stream().filter(id->id!=sender).findFirst().orElseThrow();
            var recipient=accounts.get(peer);
            if(recipient==null||!recipient.status().equals("ACTIVE")||!reads.friends(c,sender,peer)||reads.blocked(c,sender,peer))
                throw error("FORBIDDEN","Gửi DIRECT cần hai tài khoản ACTIVE, là bạn và không chặn nhau.");
        }
        var stored=writes.insert(c,conversation,sender,content,members);
        JsonObject message=new JsonObject();message.addProperty("id",stored.id());message.addProperty("conversationId",conversation);
        message.addProperty("senderId",sender);message.addProperty("senderName",actor.name());message.addProperty("content",content);
        message.addProperty("recalled",false);message.addProperty("createdAt",stored.createdAt().toString());
        JsonObject payload=new JsonObject();payload.add("message",message);
        Packet response=Packet.ok(request.id(),payload),event=Packet.event(Events.NEW_MESSAGE,payload);
        check(response);check(event);
        // Reserve budget for the larger MESSAGE_LIST envelope, including a bounded cursor.
        JsonObject history=new JsonObject();JsonArray list=new JsonArray();list.add(message);history.add("messages",list);
        history.addProperty("nextCursor",UUID.randomUUID().toString());history.add("receipts",new JsonArray());history.add("receiptsNextCursor",JsonNull.INSTANCE);
        String readId=request.id().length()<36?UUID.randomUUID().toString():request.id();
        check(Packet.ok(readId,history));
        JsonObject pending=new JsonObject();pending.addProperty("pendingDelivery",true);pending.add("messages",list);
        pending.addProperty("nextCursor",UUID.randomUUID().toString());check(Packet.ok(readId,pending));
        return new Committed(response,event,List.copyOf(members),sender);
    }
    private void check(Packet packet){
        if(gson.toJson(packet.toJsonObject()).length()>JsonLineChannel.MAX_LINE_CHARS)
            throw error("INVALID_REQUEST","Tin nhắn vượt ngân sách frame JSON; hãy rút ngắn nội dung.");
    }
    private Packet failure(String id,BusinessError error){
        Packet response=Packet.error(id,error.code(),error.getMessage());
        if(gson.toJson(response.toJsonObject()).length()>JsonLineChannel.MAX_LINE_CHARS)
            response=Packet.error(id,"INVALID_REQUEST","Invalid request");
        return response;
    }
    private static long positive(JsonObject p,String name){
        try{var v=p.get(name);if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException();
            long id=v.getAsBigDecimal().longValueExact();if(id<=0)throw new IllegalArgumentException();return id;
        }catch(RuntimeException e){throw error("INVALID_REQUEST",name+" phải là số nguyên dương.");}
    }
    private static BusinessError error(String code,String message){return new BusinessError(code,message);}
}
