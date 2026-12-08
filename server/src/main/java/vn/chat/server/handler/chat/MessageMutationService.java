package vn.chat.server.handler.chat;

import com.google.gson.*;
import vn.chat.common.protocol.*;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.chat.*;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.net.*;
import java.sql.*;
import java.time.OffsetDateTime;
import java.util.*;

/** U10 atomic writes. Original recalled content stays exclusively for existing spam evidence. */
public final class MessageMutationService {
    private final EventRouter router;
    private final ChatReadRepository reads=new ChatReadRepository();
    private final Gson json=new GsonBuilder().serializeNulls().create();
    private record Result(Packet response,Packet event,List<Long> recipients) {}
    public MessageMutationService(EventRouter router){this.router=router;}
    public static void register(Dispatcher dispatcher,EventRouter router){
        var service=new MessageMutationService(router);
        for(String command:List.of(Commands.MESSAGE_DELETE_FOR_ME,Commands.MESSAGE_RECALL,Commands.CONVERSATION_CLEAR_HISTORY))dispatcher.registerAuthenticated(command,service::handle);
    }
    private Packet handle(RequestContext ctx,Packet request){
        try{return router.inConversation(positive(request.payload().get("conversationId")),()->{
            Result result=HibernateUtil.inTransaction(s->s.doReturningWork(c->write(c,ctx,request)));
            router.publish(result.recipients,Long.MIN_VALUE,null,result.event);
            return result.response;
        });}catch(BusinessError e){return Packet.error(request.id(),e.code(),e.getMessage());}
    }
    private Result write(Connection c,RequestContext ctx,Packet request)throws SQLException {
        long actor=ctx.userId(),conversation=positive(request.payload().get("conversationId"));
        var account=reads.account(c,actor,true);
        if(account==null||!account.status().equals("ACTIVE"))throw error("LOCKED_ACCOUNT","Tài khoản không khả dụng.");
        if(!new MessageRepository().lockConversation(c,conversation))throw error("NOT_FOUND","Không tìm thấy hội thoại.");
        if(!reads.member(c,conversation,actor))throw error("FORBIDDEN","Không có quyền truy cập hội thoại.");
        JsonObject result=new JsonObject();result.addProperty("conversationId",conversation);
        String event;List<Long> recipients=List.of(actor);
        if(request.command().equals(Commands.CONVERSATION_CLEAR_HISTORY)){
            UUID operation;
            try{var v=request.payload().get("operationId");if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isString())throw new IllegalArgumentException();operation=UUID.fromString(v.getAsString());}
            catch(RuntimeException e){throw error("INVALID_REQUEST","operationId phải là UUID.");}
            OffsetDateTime cutoff=null;
            try(var s=c.prepareStatement("SELECT conversation_id,cleared_before FROM chat_clear_operations WHERE actor_id=? AND operation_id=?")){
                s.setLong(1,actor);s.setObject(2,operation);try(var r=s.executeQuery()){if(r.next()){
                    if(r.getLong(1)!=conversation)throw error("CONFLICT","operationId đã dùng cho hội thoại khác.");cutoff=r.getObject(2,OffsetDateTime.class);
                }}
            }
            if(cutoff==null){
                try(var s=c.prepareStatement("INSERT INTO chat_clear_operations(actor_id,operation_id,conversation_id,cleared_before) VALUES (?,?,?,clock_timestamp()) RETURNING cleared_before")){
                    s.setLong(1,actor);s.setObject(2,operation);s.setLong(3,conversation);try(var r=s.executeQuery()){r.next();cutoff=r.getObject(1,OffsetDateTime.class);}
                }
                try(var s=c.prepareStatement("UPDATE conversation_members SET cleared_before=greatest(cleared_before,?) WHERE conversation_id=? AND user_id=?")){
                    s.setObject(1,cutoff);s.setLong(2,conversation);s.setLong(3,actor);s.executeUpdate();
                }
            }
            result.addProperty("operationId",operation.toString());result.addProperty("clearedBefore",cutoff.toString());event=Events.HISTORY_CLEARED;
        }else{
            var input=request.payload().get("messageIds");if(input==null||!input.isJsonArray()||input.getAsJsonArray().isEmpty()||input.getAsJsonArray().size()>20)throw error("INVALID_REQUEST","Cần 1–20 messageIds.");
            Set<Long> ids=new TreeSet<>();for(var v:input.getAsJsonArray())if(!ids.add(positive(v)))throw error("INVALID_REQUEST","messageIds trùng.");
            boolean recall=request.command().equals(Commands.MESSAGE_RECALL);
            for(long id:ids)try(var s=c.prepareStatement("SELECT sender_id FROM messages WHERE id=? AND conversation_id=? FOR UPDATE")){
                s.setLong(1,id);s.setLong(2,conversation);try(var r=s.executeQuery()){
                    if(!r.next())throw error("NOT_FOUND","Không tìm thấy tin trong hội thoại.");
                    if(recall&&r.getLong(1)!=actor)throw error("FORBIDDEN","Chỉ tác giả được thu hồi tin.");
                }
            }
            JsonArray output=new JsonArray();
            for(long id:ids){
                String sql=recall?"UPDATE messages SET recalled_at=coalesce(recalled_at,clock_timestamp()),recalled_by=coalesce(recalled_by,?) WHERE id=?"
                        :"INSERT INTO message_deletions(user_id,message_id) VALUES (?,?) ON CONFLICT (message_id,user_id) DO NOTHING";
                try(var s=c.prepareStatement(sql)){s.setLong(1,actor);s.setLong(2,id);s.executeUpdate();}output.add(id);
            }
            result.add("messageIds",output);event=recall?Events.MESSAGE_RECALLED:Events.MESSAGES_DELETED;
            if(recall)recipients=reads.members(c,conversation);
        }
        Packet response=Packet.ok(request.id(),result),notification=Packet.event(event,result.deepCopy());
        for(Packet p:List.of(response,notification))if(json.toJson(p.toJsonObject()).length()>JsonLineChannel.MAX_LINE_CHARS)throw error("INVALID_REQUEST","Mutation vượt frame JSON.");
        return new Result(response,notification,recipients);
    }
    private static long positive(JsonElement v){try{if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException();long n=v.getAsBigDecimal().longValueExact();if(n<=0)throw new IllegalArgumentException();return n;}catch(RuntimeException e){throw error("INVALID_REQUEST","ID phải nguyên dương.");}}
    private static BusinessError error(String code,String message){return new BusinessError(code,message);}
}
