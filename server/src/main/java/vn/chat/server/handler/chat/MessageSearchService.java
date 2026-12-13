package vn.chat.server.handler.chat;

import com.google.gson.*;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.common.protocol.*;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.chat.*;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.net.*;
import java.sql.*;
import java.time.*;
import java.util.*;

/** U10 stable ID snapshots, fresh authorization/projections, and bidirectional context. */
public final class MessageSearchService {
    private final ChatReadRepository reads=new ChatReadRepository();
    private final Gson json=new GsonBuilder().serializeNulls().create();
    private final Map<String,Cursor> cursors=new LinkedHashMap<>();
    private record GroupCursor(long actor,UUID connection,MessageSearchRepository.Filters filters,List<Long> conversations,List<Long> messages,int position,long expires){}
    private final Map<String,GroupCursor> groupCursors=new LinkedHashMap<>();
    private record Scope(String command,MessageSearchRepository.Filters filters,long focus) {}
    private record Cursor(long actor,UUID connection,Scope scope,List<Long> ids,int position,
                          OffsetDateTime time,long id,boolean after,long expires) {}
    public static void register(Dispatcher dispatcher){
        var service=new MessageSearchService();
        for(String cmd:List.of(Commands.MESSAGE_SEARCH,Commands.MESSAGE_SEARCH_ALL,Commands.MESSAGE_SEARCH_SENDERS,Commands.MESSAGE_CONTEXT))dispatcher.registerAuthenticated(cmd,service::handle);
    }
    private Packet handle(RequestContext ctx,Packet request){
        try{return HibernateUtil.inTransaction(s->s.doReturningWork(c->{
            var account=reads.account(c,ctx.userId(),false);
            if(account==null||!account.status().equals("ACTIVE"))throw error("LOCKED_ACCOUNT","Tài khoản không khả dụng.");
            var repository=MessageSearchRepository.forConnection(c);
            var p=request.payload();long conversation=positive(p,"conversationId",0);
            boolean context=request.command().equals(Commands.MESSAGE_CONTEXT),senders=request.command().equals(Commands.MESSAGE_SEARCH_SENDERS);
            if((context||request.command().equals(Commands.MESSAGE_SEARCH))&&conversation==0)throw invalid("Thiếu conversationId.");
            if(request.command().equals(Commands.MESSAGE_SEARCH_ALL)&&p.has("conversationId"))throw invalid("SEARCH_ALL không nhận conversationId.");
            if(conversation>0){
                var group=reads.conversation(c,conversation);if(group==null)throw error("NOT_FOUND","Không tìm thấy hội thoại.");
                if(!reads.member(c,conversation,ctx.userId()))throw error("FORBIDDEN","Không còn quyền xem hội thoại.");
                if(repository.encrypted(c,conversation)){
                    if(context)throw error("FORBIDDEN","Nhóm E2EE dùng tìm kiếm phía client.");
                    // Search/facet naturally return empty after the encrypted predicate below.
                }
            }
            int limit=(int)positive(p,"limit",20);if(limit>50)throw invalid("limit từ 1 đến 50.");
            if(context)return context(repository,c,ctx,request,conversation,limit);
            String keyword=text(p,"keyword","").trim();long sender=positive(p,"senderId",0);
            if(senders&&p.has("senderId"))throw invalid("Facet không nhận senderId.");
            LocalDate from=date(p,"fromDate"),to=date(p,"toDate");
            if(from!=null&&to!=null&&from.isAfter(to))throw invalid("Ngày bắt đầu sau ngày kết thúc.");
            if(!senders&&keyword.isEmpty()&&sender==0&&from==null&&to==null)throw invalid("Nhập từ khóa hoặc chọn bộ lọc.");
            var filters=new MessageSearchRepository.Filters(conversation,keyword,sender,from,to);
            boolean grouped=false;
            if(p.has("groupByConversation")){
                if(!p.get("groupByConversation").isJsonPrimitive()||!p.getAsJsonPrimitive("groupByConversation").isBoolean())throw invalid("groupByConversation phải boolean.");
                grouped=p.get("groupByConversation").getAsBoolean();
            }
            if(grouped){if(!request.command().equals(Commands.MESSAGE_SEARCH_ALL))throw invalid("Chỉ SEARCH_ALL hỗ trợ nhóm kết quả.");return grouped(repository,c,ctx,request,filters,limit);}
            var scope=new Scope(request.command(),filters,0);Cursor page=cursor(p,"cursor",ctx,scope,null);
            List<JsonObject> fresh=page==null?repository.searchRows(c,ctx.userId(),filters,null,senders):null;
            List<Long> ids=page==null?fresh.stream().map(row->row.get("id").getAsLong()).toList():page.ids;
            int position=page==null?0:page.position;long expires=page==null?expiry():page.expires;
            JsonObject result=new JsonObject();JsonArray items=new JsonArray();result.add(senders?"senders":"messages",items);
            result.addProperty("encryptedExcluded",true);result.add("nextCursor",JsonNull.INSTANCE);String next=UUID.randomUUID().toString();
            Map<Long,JsonObject> available=new HashMap<>();if(fresh!=null)for(var row:fresh)available.put(row.get("id").getAsLong(),row);
            boolean full=false;
            while(position<ids.size()&&!full){
                int end=Math.min(position+50,ids.size());
                if(fresh==null){available.clear();for(var row:repository.searchRows(c,ctx.userId(),filters,ids.subList(position,end),senders))available.put(row.get("id").getAsLong(),row);}
                while(position<end){
                    var item=available.get(ids.get(position));
                    if(item==null){position++;continue;}
                    if(items.size()==limit){full=true;break;}
                    items.add(item);result.addProperty("nextCursor",next);
                    if(!fits(request.id(),result)){items.remove(items.size()-1);if(items.isEmpty())throw error("CONFLICT","SEARCH_ITEM_TOO_LARGE id="+ids.get(position));full=true;break;}
                    position++;
                }
            }
            if(position<ids.size())put(next,new Cursor(ctx.userId(),ctx.connectionId(),scope,ids,position,null,0,false,expires));
            else result.add("nextCursor",JsonNull.INSTANCE);
            return checked(request.id(),result);
        }));}catch(BusinessError e){return Packet.error(request.id(),e.code(),e.getMessage());}
    }
    private Packet grouped(MessageSearchRepository repository,Connection c,RequestContext ctx,Packet request,MessageSearchRepository.Filters filters,int limit)throws SQLException{
        GroupCursor cursor=null;String token=text(request.payload(),"cursor",null);
        if(token!=null){
            synchronized(groupCursors){cursor=groupCursors.get(token);}
            if(cursor==null||System.nanoTime()-cursor.expires>=0)throw error("CONFLICT","Cursor hết hạn; tải lại.");
            if(cursor.actor!=ctx.userId()||!cursor.connection.equals(ctx.connectionId())||!cursor.filters.equals(filters))throw invalid("Cursor sai phiên/phạm vi.");
        }
        var rows=repository.searchRows(c,ctx.userId(),filters,cursor==null?null:cursor.messages,false);
        var summaries=groupSummaries(rows);
        List<Long> ids=cursor==null?List.copyOf(summaries.keySet()):cursor.conversations;
        List<Long> messages=cursor==null?rows.stream().map(row->row.get("id").getAsLong()).toList():cursor.messages;
        int position=cursor==null?0:cursor.position;long expires=cursor==null?expiry():cursor.expires;
        JsonObject result=new JsonObject();JsonArray items=new JsonArray();result.add("conversations",items);result.add("nextCursor",JsonNull.INSTANCE);result.addProperty("encryptedExcluded",true);
        String next=UUID.randomUUID().toString();
        while(position<ids.size()){
            var item=summaries.get(ids.get(position));if(item==null){position++;continue;}
            if(items.size()==limit)break;
            items.add(item);result.addProperty("nextCursor",next);
            if(!fits(request.id(),result)){items.remove(items.size()-1);if(items.isEmpty())throw error("CONFLICT","SEARCH_ITEM_TOO_LARGE");break;}
            position++;
        }
        if(position<ids.size()){
            synchronized(groupCursors){groupCursors.values().removeIf(v->System.nanoTime()-v.expires>=0);while(groupCursors.size()>=1024)groupCursors.remove(groupCursors.keySet().iterator().next());groupCursors.put(next,new GroupCursor(ctx.userId(),ctx.connectionId(),filters,ids,messages,position,expires));}
        }else result.add("nextCursor",JsonNull.INSTANCE);
        return checked(request.id(),result);
    }
    private static Map<Long,JsonObject> groupSummaries(List<JsonObject> messages){
        Map<Long,JsonObject> groups=new LinkedHashMap<>();
        for(var message:messages){
            long id=message.get("conversationId").getAsLong();var group=groups.get(id);
            if(group==null){group=new JsonObject();group.addProperty("conversationId",id);group.add("conversationTitle",message.get("conversationTitle"));group.addProperty("matchCount",0L);group.add("lastMatchAt",message.get("createdAt"));group.add("lastMessageId",message.get("id"));groups.put(id,group);}
            group.addProperty("matchCount",group.get("matchCount").getAsLong()+1);
        }
        return groups;
    }
    private Packet context(MessageSearchRepository repository,Connection c,RequestContext ctx,Packet request,long conversation,int limit)throws SQLException{
        var p=request.payload();long focusId=positive(p,"messageId",0);if(focusId==0)throw invalid("Thiếu messageId.");
        var focus=repository.focus(c,ctx.userId(),conversation,focusId);
        if(focus==null)throw error("NOT_FOUND","Tin không còn hiển thị hoặc đã thu hồi. Hãy tìm lại.");
        focus.remove("conversationTitle");
        boolean before=p.has("beforeCursor")&&!p.get("beforeCursor").isJsonNull(),after=p.has("afterCursor")&&!p.get("afterCursor").isJsonNull();
        if(before&&after)throw invalid("Chỉ dùng một hướng cursor.");
        var scope=new Scope(request.command(),new MessageSearchRepository.Filters(conversation,"",0,null,null),focusId);
        Cursor cursor=cursor(p,after?"afterCursor":"beforeCursor",ctx,scope,after);
        var time=cursor==null?OffsetDateTime.parse(focus.get("createdAt").getAsString()):cursor.time;
        long boundary=cursor==null?focusId:cursor.id;
        var older=after?List.<JsonObject>of():repository.around(c,ctx.userId(),conversation,time,boundary,false,limit+1);
        var newer=before?List.<JsonObject>of():repository.around(c,ctx.userId(),conversation,time,boundary,true,limit+1);
        var result=new JsonObject();var messages=new JsonArray();result.add("messages",messages);result.addProperty("focusId",focusId);
        String bc=UUID.randomUUID().toString(),ac=UUID.randomUUID().toString();result.addProperty("beforeCursor",bc);result.addProperty("afterCursor",ac);
        if(cursor==null)messages.add(focus);
        if(!fits(request.id(),result))throw error("CONFLICT","CONTEXT_ITEM_TOO_LARGE messageId="+focusId);
        int bi=0,ai=0;boolean stopB=false,stopA=false;
        while(messages.size()<limit){
            boolean progress=false;
            if(!stopB&&bi<older.size()){
                messages.add(older.get(bi));if(fits(request.id(),result)){bi++;progress=true;}else{messages.remove(messages.size()-1);stopB=true;}
            }
            if(messages.size()<limit&&!stopA&&ai<newer.size()){
                messages.add(newer.get(ai));if(fits(request.id(),result)){ai++;progress=true;}else{messages.remove(messages.size()-1);stopA=true;}
            }
            if(!progress)break;
        }
        if(messages.isEmpty()&&(!older.isEmpty()||!newer.isEmpty()))throw error("CONFLICT","CONTEXT_ITEM_TOO_LARGE");
        long expires=cursor==null?expiry():cursor.expires;
        if(bi<older.size())put(bc,boundary(ctx,scope,bi==0?focus:older.get(bi-1),false,expires));else result.add("beforeCursor",JsonNull.INSTANCE);
        if(ai<newer.size())put(ac,boundary(ctx,scope,ai==0?focus:newer.get(ai-1),true,expires));else result.add("afterCursor",JsonNull.INSTANCE);
        var ordered=new ArrayList<JsonObject>();for(var m:messages)ordered.add(m.getAsJsonObject());
        ordered.sort(Comparator.comparing((JsonObject m)->OffsetDateTime.parse(m.get("createdAt").getAsString()).toInstant()).thenComparingLong(m->m.get("id").getAsLong()));
        var array=new JsonArray();ordered.forEach(array::add);result.add("messages",array);return checked(request.id(),result);
    }
    private Cursor boundary(RequestContext ctx,Scope scope,JsonObject row,boolean after,long expires){return new Cursor(ctx.userId(),ctx.connectionId(),scope,null,0,OffsetDateTime.parse(row.get("createdAt").getAsString()),row.get("id").getAsLong(),after,expires);}
    private synchronized Cursor cursor(JsonObject p,String field,RequestContext ctx,Scope scope,Boolean direction){
        String token=text(p,field,null);if(token==null)return null;Cursor cursor=cursors.get(token);
        if(cursor==null||System.nanoTime()-cursor.expires>=0)throw error("CONFLICT","Cursor hết hạn; tải lại.");
        if(cursor.actor!=ctx.userId()||!cursor.connection.equals(ctx.connectionId())||!cursor.scope.equals(scope)||direction!=null&&cursor.after!=direction)throw invalid("Cursor sai phiên/phạm vi/hướng.");return cursor;
    }
    private synchronized void put(String token,Cursor cursor){cursors.values().removeIf(c->System.nanoTime()-c.expires>=0);while(cursors.size()>=1024)cursors.remove(cursors.keySet().iterator().next());cursors.put(token,cursor);}
    private static long expiry(){return System.nanoTime()+Duration.ofMinutes(5).toNanos();}
    private boolean fits(String id,JsonObject p){return json.toJson(Packet.ok(id,p).toJsonObject()).length()<=JsonLineChannel.MAX_LINE_CHARS;}
    private Packet checked(String id,JsonObject p){if(!fits(id,p))throw error("CONFLICT","RESPONSE_TOO_LARGE");return Packet.ok(id,p);}
    private static String text(JsonObject p,String field,String fallback){var v=p.get(field);if(v==null||v.isJsonNull())return fallback;if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isString()||v.getAsString().length()>200)throw invalid(field+" phải chuỗi tối đa 200 ký tự.");return v.getAsString();}
    private static LocalDate date(JsonObject p,String field){String s=text(p,field,null);try{if(s==null||s.isBlank())return null;if(!s.matches("\\d{4}-\\d{2}-\\d{2}"))throw new IllegalArgumentException();return LocalDate.parse(s);}catch(RuntimeException e){throw invalid("Ngày phải YYYY-MM-DD hợp lệ.");}}
    private static long positive(JsonObject p,String field,long fallback){var v=p.get(field);if(v==null||v.isJsonNull())return fallback;try{if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException();long n=v.getAsBigDecimal().longValueExact();if(n<=0||field.equals("limit")&&n>50)throw new IllegalArgumentException();return n;}catch(RuntimeException e){throw invalid(field+" phải nguyên dương hợp lệ.");}}
    private static BusinessError invalid(String message){return error("INVALID_REQUEST",message);}
    private static BusinessError error(String code,String message){return new BusinessError(code,message);}
}
