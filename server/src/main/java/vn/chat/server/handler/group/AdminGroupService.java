package vn.chat.server.handler.group;

import com.google.gson.*;
import vn.chat.common.protocol.*;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.group.AdminGroupRepository;
import vn.chat.server.handler.admin.AdminJson;
import vn.chat.server.handler.auth.*;
import vn.chat.server.net.*;
import java.text.*;
import java.time.*;
import java.util.*;

/** TV2 A03: global filtering/sorting before bounded snapshot pages. */
public final class AdminGroupService {
    private final LoginService login;
    private final AdminGroupRepository repository=new AdminGroupRepository();
    private final Map<String,Page> cursors=new LinkedHashMap<>();
    private final Gson gson=new GsonBuilder().serializeNulls().create();
    private record Scope(String command,String query,String sort,long group,boolean admins,LocalDate from,LocalDate to) {}
    private record Page(long actor,UUID connection,Scope scope,List<JsonObject> rows,
                        JsonObject group,int position,long expires) {}
    public AdminGroupService(LoginService login){this.login=login;}
    public static void register(Dispatcher dispatcher,LoginService login){
        var service=new AdminGroupService(login);
        dispatcher.registerAdmin(Commands.ADMIN_GROUP_LIST,service::respond);
        dispatcher.registerAdmin(Commands.ADMIN_GROUP_DETAIL,service::respond);
    }
    private Packet respond(RequestContext ctx,Packet request){
        try{return handle(ctx,request);}catch(BusinessError e){return Packet.error(request.id(),e.code(),e.getMessage());}
    }
    private Packet handle(RequestContext ctx,Packet request){
        AdminJson.requireAdmin(login,ctx);
        JsonObject p=request.payload();boolean detail=request.command().equals(Commands.ADMIN_GROUP_DETAIL);
        String query=text(p,"query","").trim(),sort=text(p,"sort","CREATED_NEWEST");
        if(!Set.of("CREATED_NEWEST","CREATED_OLDEST","NAME_AZ","NAME_ZA").contains(sort))throw invalid("Sort không hợp lệ.");
        long group=detail?number(p,"groupId",-1):0;
        boolean admins=false;
        if(p.has("adminsOnly")){var v=p.get("adminsOnly");if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isBoolean())throw invalid("adminsOnly phải boolean.");admins=v.getAsBoolean();}
        int limit=(int)number(p,"limit",15);if(limit>50)throw invalid("limit từ 1 đến 50.");
        LocalDate from=detail?null:AdminJson.optionalDate(p,"fromDate");
        LocalDate to=detail?null:AdminJson.optionalDate(p,"toDate");
        if(from!=null && to!=null && from.isAfter(to))throw invalid("Từ ngày không được sau Đến ngày.");
        if(to!=null && to.equals(LocalDate.MAX))throw invalid("Đến ngày ngoài phạm vi hỗ trợ.");
        Scope scope=new Scope(request.command(),normalize(query),sort,group,admins,from,to);
        String token=text(p,"cursor",null);Page page;
        if(token==null){
            page=HibernateUtil.inTransaction(s->s.doReturningWork(c->{
                try(var statement=c.createStatement()){statement.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ");}
                var groups=repository.groups(c);JsonObject summary=null;List<JsonObject> rows;
                Collator collator=Collator.getInstance(Locale.forLanguageTag("vi-VN"));
                if(detail){
                    summary=groups.stream().filter(g->g.get("id").getAsLong()==group).findFirst()
                            .orElseThrow(()->new BusinessError("NOT_FOUND","Không tìm thấy nhóm."));
                    rows=new ArrayList<>(repository.members(c,group));
                    rows.removeIf(m->scope.admins&&!m.get("role").getAsString().equals("ADMIN")
                            ||!(normalize(m.get("fullName").getAsString()).contains(scope.query)
                            ||normalize(m.get("username").getAsString()).contains(scope.query)));
                    rows.sort(Comparator.comparing((JsonObject m)->!m.get("role").getAsString().equals("ADMIN"))
                            .thenComparing(m->m.get("fullName").getAsString(),collator)
                            .thenComparingLong(m->m.get("id").getAsLong()));
                }else{
                    rows=new ArrayList<>(groups);rows.removeIf(g->{
                        Instant created=OffsetDateTime.parse(g.get("createdAt").getAsString()).toInstant();
                        ZoneId zone=ZoneId.of("Asia/Ho_Chi_Minh");
                        return !normalize(g.get("name").getAsString()).contains(scope.query)
                                || scope.from!=null && created.isBefore(scope.from.atStartOfDay(zone).toInstant())
                                || scope.to!=null && !created.isBefore(scope.to.plusDays(1).atStartOfDay(zone).toInstant());
                    });
                    Comparator<JsonObject> order=sort.startsWith("NAME")
                            ?Comparator.comparing(g->g.get("name").getAsString(),collator)
                            :Comparator.comparing(g->OffsetDateTime.parse(g.get("createdAt").getAsString()).toInstant());
                    if(sort.equals("NAME_ZA")||sort.equals("CREATED_NEWEST"))order=order.reversed();
                    rows.sort(order.thenComparingLong(g->g.get("id").getAsLong()));
                }
                return new Page(ctx.userId(),ctx.connectionId(),scope,List.copyOf(rows),summary,0,System.nanoTime()+Duration.ofMinutes(5).toNanos());
            }));
        }else{
            synchronized(cursors){page=cursors.get(token);}
            if(page==null||System.nanoTime()-page.expires>=0)throw new BusinessError("CONFLICT","Cursor hết hạn; tải lại.");
            if(page.actor!=ctx.userId()||!page.connection.equals(ctx.connectionId())||!page.scope.equals(scope))throw invalid("Cursor sai phiên/phạm vi.");
        }
        JsonObject result=new JsonObject();JsonArray items=new JsonArray();result.add(detail?"members":"groups",items);
        if(detail)result.add("group",page.group.deepCopy());result.addProperty("total",page.rows.size());
        result.add("nextCursor",JsonNull.INSTANCE);String next=UUID.randomUUID().toString();int position=page.position;
        while(position<page.rows.size()&&items.size()<limit){
            items.add(page.rows.get(position));result.addProperty("nextCursor",next);
            if(!fits(request.id(),result)){items.remove(items.size()-1);if(items.isEmpty())throw new BusinessError("CONFLICT","METADATA_TOO_LARGE");break;}
            position++;
        }
        if(position<page.rows.size()){
            synchronized(cursors){
                cursors.values().removeIf(v->System.nanoTime()-v.expires>=0);
                while(cursors.size()>=128)cursors.remove(cursors.keySet().iterator().next());
                cursors.put(next,new Page(page.actor,page.connection,page.scope,page.rows,page.group,position,page.expires));
            }
        }else result.add("nextCursor",JsonNull.INSTANCE);
        if(!fits(request.id(),result))throw new BusinessError("CONFLICT","METADATA_TOO_LARGE");
        return Packet.ok(request.id(),result);
    }
    private boolean fits(String id,JsonObject p){return gson.toJson(Packet.ok(id,p).toJsonObject()).length()<=JsonLineChannel.MAX_LINE_CHARS;}
    private static String text(JsonObject p,String key,String fallback){
        var v=p.get(key);if(v==null||v.isJsonNull())return fallback;
        if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isString())throw invalid(key+" phải string.");
        if(v.getAsString().length()>200)throw invalid(key+" quá dài.");return v.getAsString();
    }
    private static long number(JsonObject p,String key,long fallback){
        if(!p.has(key)){if(fallback<0)throw invalid("Thiếu "+key);return fallback;}
        try{var v=p.get(key);if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException();long n=v.getAsBigDecimal().longValueExact();if(n<=0||key.equals("limit")&&n>50)throw new IllegalArgumentException();return n;}
        catch(RuntimeException e){throw invalid(key+" phải số nguyên dương hợp lệ.");}
    }
    private static String normalize(String s){return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").replace('đ','d').replace('Đ','D').toLowerCase(Locale.ROOT);}
    private static BusinessError invalid(String message){return new BusinessError("INVALID_REQUEST",message);}
}
