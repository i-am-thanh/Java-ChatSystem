package vn.chat.server.handler.chat;

import com.google.gson.*;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.common.protocol.*;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.chat.*;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.net.*;
import java.sql.*;
import java.time.OffsetDateTime;
import java.util.*;

/** Actor-scoped, atomic and idempotent ACKs. READ is an explicit client assertion. */
public final class ReceiptService {
    private final EventRouter router;
    private final ChatReadRepository reads=new ChatReadRepository();
    private final Gson gson=new GsonBuilder().serializeNulls().create();
    private record Result(Packet response,Map<Long,JsonArray> events,long actor) { }
    public ReceiptService(EventRouter router){this.router=router;}
    public Packet handle(RequestContext context,Packet request){
        try{
            Result result=HibernateUtil.inTransaction(s->s.doReturningWork(c->ack(c,context,request)));
            result.events.forEach((sender,receipts)->{
                // A single receipt per packet is bounded independently of group size.
                for(var receipt:receipts){JsonArray one=new JsonArray();one.add(receipt);JsonObject p=new JsonObject();p.add("receipts",one);
                    router.publish(List.of(sender,result.actor),Long.MIN_VALUE,null,Packet.event(Events.RECEIPT_UPDATED,p));}
            });
            return result.response;
        }catch(BusinessError e){
            Packet error=Packet.error(request.id(),e.code(),e.getMessage());
            if(gson.toJson(error.toJsonObject()).length()>JsonLineChannel.MAX_LINE_CHARS)
                error=Packet.error(request.id(),"INVALID_REQUEST","Invalid request");
            return error;
        }
    }
    private Result ack(Connection c,RequestContext context,Packet request) throws SQLException {
        long actor=context.userId();JsonObject p=request.payload();long conversation=positive(p.get("conversationId"));
        if(!p.has("messageIds")||!p.get("messageIds").isJsonArray())throw invalid();
        JsonArray input=p.getAsJsonArray("messageIds");if(input.isEmpty()||input.size()>20)throw invalid();
        Set<Long> ids=new TreeSet<>();for(var id:input)if(!ids.add(positive(id)))throw invalid();
        var account=reads.account(c,actor,true);
        if(account==null||!account.status().equals("ACTIVE"))throw new BusinessError("LOCKED_ACCOUNT","Tài khoản không khả dụng.");
        if(!new MessageRepository().lockConversation(c,conversation))throw new BusinessError("NOT_FOUND","Không tìm thấy hội thoại.");
        if(!reads.member(c,conversation,actor))throw new BusinessError("FORBIDDEN","Không có quyền xem hội thoại.");
        boolean read=request.command().equals(Commands.MESSAGE_MARK_READ);
        JsonArray output=new JsonArray();Map<Long,JsonArray> events=new LinkedHashMap<>();
        for(long id:ids){
            long sender;OffsetDateTime delivered,readAt;
            try(var s=c.prepareStatement("""
                    SELECT m.sender_id,r.delivered_at,r.read_at FROM message_receipts r
                    JOIN messages m ON m.id=r.message_id
                    JOIN conversation_members cm ON cm.conversation_id=m.conversation_id AND cm.user_id=r.recipient_id
                    WHERE r.message_id=? AND r.recipient_id=? AND m.conversation_id=? AND cm.left_at IS NULL
                    AND (cm.cleared_before IS NULL OR m.created_at>cm.cleared_before)
                    AND NOT EXISTS (SELECT 1 FROM message_deletions d WHERE d.message_id=m.id AND d.user_id=r.recipient_id)
                    FOR UPDATE OF r
                    """)){
                s.setLong(1,id);s.setLong(2,actor);s.setLong(3,conversation);
                try(var rows=s.executeQuery()){
                    if(!rows.next())throw new BusinessError("FORBIDDEN","Không có receipt hợp lệ cho tài khoản/tin này.");
                    sender=rows.getLong(1);delivered=rows.getObject(2,OffsetDateTime.class);readAt=rows.getObject(3,OffsetDateTime.class);
                }
            }
            boolean changed=delivered==null||read&&readAt==null;
            try(var s=c.prepareStatement("UPDATE message_receipts SET delivered_at=coalesce(delivered_at,statement_timestamp()), read_at="
                    +(read?"coalesce(read_at,statement_timestamp())":"read_at")+" WHERE message_id=? AND recipient_id=? RETURNING delivered_at,read_at")){
                s.setLong(1,id);s.setLong(2,actor);
                try(var rows=s.executeQuery()){rows.next();delivered=rows.getObject(1,OffsetDateTime.class);readAt=rows.getObject(2,OffsetDateTime.class);}
            }
            JsonObject receipt=new JsonObject();receipt.addProperty("messageId",id);receipt.addProperty("recipientId",actor);
            receipt.addProperty("deliveredAt",delivered.toString());if(readAt==null)receipt.add("readAt",JsonNull.INSTANCE);else receipt.addProperty("readAt",readAt.toString());
            output.add(receipt);if(changed)events.computeIfAbsent(sender,key->new JsonArray()).add(receipt);
        }
        JsonObject response=new JsonObject();response.add("receipts",output);Packet packet=Packet.ok(request.id(),response);
        if(gson.toJson(packet.toJsonObject()).length()>JsonLineChannel.MAX_LINE_CHARS)throw new BusinessError("INVALID_REQUEST","Batch ACK vượt frame JSON.");
        // Events contain one of these bounded receipts, not content/profile data.
        return new Result(packet,events,actor);
    }
    private static long positive(JsonElement value){
        try{if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())throw invalid();
            long id=value.getAsBigDecimal().longValueExact();if(id<=0)throw invalid();return id;
        }catch(RuntimeException e){throw invalid();}
    }
    private static BusinessError invalid(){return new BusinessError("INVALID_REQUEST","ACK cần conversationId và 1–20 messageIds nguyên dương, không trùng.");}
}
