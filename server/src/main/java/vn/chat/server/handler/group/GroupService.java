package vn.chat.server.handler.group;

import com.google.gson.*;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.common.protocol.*;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.chat.*;
import vn.chat.server.dao.group.GroupRepository;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.net.*;
import java.sql.*;
import java.time.*;
import java.util.*;

/** TV2 U11. DB locks enforce group invariants; events are published only after commit. */
public final class GroupService {
    private final GroupRepository groups=new GroupRepository();
    private final ChatReadRepository accounts=new ChatReadRepository();
    private final EventRouter router;
    private final Gson gson=new GsonBuilder().serializeNulls().create();
    private final Map<String,Cursor> cursors=new LinkedHashMap<>();
    private record Cursor(long actor,UUID connection,long group,String mode,long id,OffsetDateTime time,long expires) { }
    private record Result(Packet response,List<JsonObject> events,Set<Long> recipients) { }
    public GroupService(EventRouter router){this.router=router;}
    public static void register(Dispatcher dispatcher,EventRouter router){
        var service=new GroupService(router);
        for(String command:List.of(Commands.GROUP_CREATE,Commands.GROUP_GET,Commands.GROUP_RENAME,Commands.GROUP_ADD_MEMBER,
                Commands.GROUP_REMOVE_MEMBER,Commands.GROUP_ASSIGN_ADMIN,Commands.GROUP_REMOVE_ADMIN,Commands.GROUP_TRANSFER_ADMIN,Commands.GROUP_LEAVE))
            dispatcher.registerAuthenticated(command,service::handle);
    }
    public Packet handle(RequestContext context,Packet request){
        try{
            if(request.command().equals(Commands.GROUP_CREATE))return execute(context,request);
            return router.inConversation(positive(request.payload().get("conversationId")),()->execute(context,request));
        }catch(BusinessError e){return failure(request.id(),e);}
    }
    private Packet execute(RequestContext context,Packet request){
        try{
            Result result=HibernateUtil.inTransaction(s->s.doReturningWork(c->perform(c,context,request)));
            for(var event:result.events)router.publish(result.recipients,Long.MIN_VALUE,null,Packet.event(Events.GROUP_UPDATED,event));
            return result.response;
        }catch(BusinessError e){
            return failure(request.id(),e);
        }
    }
    private Result perform(Connection c,RequestContext context,Packet request) throws SQLException {
        try(var statement=c.createStatement()){statement.execute("SET TRANSACTION ISOLATION LEVEL READ COMMITTED");}
        long actor=context.userId();JsonObject p=request.payload();String command=request.command();
        boolean create=command.equals(Commands.GROUP_CREATE),get=command.equals(Commands.GROUP_GET);
        TreeSet<Long> lockedIds=new TreeSet<>();lockedIds.add(actor);List<Long> added=new ArrayList<>();
        Long target=null,successor=null;
        if(create){
            if(!p.has("memberIds")||!p.get("memberIds").isJsonArray())throw invalid("memberIds cần là mảng.");
            for(var value:p.getAsJsonArray("memberIds")){
                long id=positive(value);if(!lockedIds.add(id))throw invalid("memberIds trùng hoặc chứa người tạo.");added.add(id);
            }
            if(added.isEmpty())throw invalid("Cần ít nhất một thành viên khác.");
            if(p.has("encrypted")&&(!p.get("encrypted").isJsonPrimitive()||!p.getAsJsonPrimitive("encrypted").isBoolean()||p.get("encrypted").getAsBoolean()))
                throw invalid("E2EE chưa thuộc Phase 1.");
        }else if(List.of(Commands.GROUP_ADD_MEMBER,Commands.GROUP_REMOVE_MEMBER,Commands.GROUP_ASSIGN_ADMIN,Commands.GROUP_TRANSFER_ADMIN).contains(command)){
            target=positive(p.get("targetId"));lockedIds.add(target);
        }else if(command.equals(Commands.GROUP_REMOVE_ADMIN)&&p.has("targetId"))throw invalid("Chỉ được tự gỡ Admin.");
        if(command.equals(Commands.GROUP_LEAVE)&&p.has("successorId")&&!p.get("successorId").isJsonNull()){
            successor=positive(p.get("successorId"));lockedIds.add(successor);
        }
        Map<Long,ChatReadRepository.Account> locked=new HashMap<>();
        for(long id:lockedIds)locked.put(id,accounts.account(c,id,true)); // Same sorted users order as social/send.
        var current=locked.get(actor);
        if(current==null||!current.status().equals("ACTIVE"))throw error("LOCKED_ACCOUNT","Tài khoản không khả dụng.");
        List<JsonObject> events=new ArrayList<>();Set<Long> recipients=new LinkedHashSet<>();long id;
        if(create){
            String name=name(p);
            for(long user:added)validateAdded(c,actor,locked.get(user));
            id=groups.create(c,name);groups.add(c,id,actor,"ADMIN");for(long user:added)groups.add(c,id,user,"MEMBER");
            events.add(groups.event(c,id,actor,null,"CREATED",current.name()+" đã tạo nhóm \""+name+"\"."));
        }else{
            id=positive(p.get("conversationId"));
            if(!new MessageRepository().lockConversation(c,id)||groups.group(c,id)==null)throw error("NOT_FOUND","Không tìm thấy nhóm.");
            List<GroupRepository.Member> members=groups.members(c,id);var me=member(members,actor);
            if(get)return new Result(get(c,context,request,id,members),List.of(),Set.of());
            if(List.of(Commands.GROUP_ADD_MEMBER,Commands.GROUP_REMOVE_MEMBER,Commands.GROUP_LEAVE).contains(command)
                    &&groups.group(c,id).encrypted()&&EpochGroupService.isEpochGroup(c,id))
                throw error("E2EE_ROTATION_REQUIRED","Membership E2EE phải thay cùng phiên bản khóa.");
            members.forEach(m->recipients.add(m.id()));long admins=members.stream().filter(m->m.role().equals("ADMIN")).count();
            if(!command.equals(Commands.GROUP_LEAVE)&&!me.role().equals("ADMIN"))throw error("FORBIDDEN","Yêu cầu quyền Admin nhóm.");
            switch(command){
                case Commands.GROUP_RENAME -> {
                    String name=name(p),old=groups.group(c,id).name();
                    if(!name.equals(old)){groups.rename(c,id,name);events.add(groups.event(c,id,actor,null,"RENAMED",current.name()+" đã đổi tên nhóm từ \""+old+"\" thành \""+name+"\"."));}
                }
                case Commands.GROUP_ADD_MEMBER -> {
                    validateAdded(c,actor,locked.get(target));
                    if(members.stream().anyMatch(m->m.id()==positive(p.get("targetId"))))throw error("CONFLICT","Người này đã ở trong nhóm.");
                    groups.add(c,id,target,"MEMBER");events.add(groups.event(c,id,actor,target,"MEMBER_ADDED",current.name()+" đã thêm "+locked.get(target).name()+" vào nhóm."));
                }
                case Commands.GROUP_REMOVE_MEMBER -> {
                    var removed=member(members,target);
                    if(target==actor||removed.role().equals("ADMIN"))throw error("FORBIDDEN","Không được xóa bản thân/Admin khác; dùng luồng tự rời hoặc tự hạ quyền.");
                    groups.leave(c,id,target);events.add(groups.event(c,id,actor,target,"MEMBER_REMOVED",current.name()+" đã xóa "+removed.name()+" khỏi nhóm."));
                }
                case Commands.GROUP_ASSIGN_ADMIN -> {
                    var promoted=eligible(members,target,locked.get(target));
                    if(admins>=3)throw error("CONFLICT","Nhóm đã đủ ba Admin.");
                    groups.role(c,id,target,"ADMIN");events.add(groups.event(c,id,actor,target,"ADMIN_ASSIGNED",current.name()+" đã gán Admin cho "+promoted.name()+"."));
                }
                case Commands.GROUP_REMOVE_ADMIN -> {
                    if(admins<=1)throw error("CONFLICT","Không được tự gỡ Admin cuối cùng.");
                    groups.role(c,id,actor,"MEMBER");events.add(groups.event(c,id,actor,actor,"ADMIN_REMOVED",current.name()+" đã tự gỡ quyền Admin."));
                }
                case Commands.GROUP_TRANSFER_ADMIN -> transfer(c,id,actor,target,members,locked,events,current.name());
                case Commands.GROUP_LEAVE -> {
                    if(members.size()<=1)throw error("CONFLICT","Thành viên cuối cùng không được rời nhóm.");
                    boolean last=me.role().equals("ADMIN")&&admins==1;
                    if(last){if(successor==null)throw error("CONFLICT","Admin cuối cùng phải chọn người tiếp quản.");transfer(c,id,actor,successor,members,locked,events,current.name());}
                    else if(successor!=null)throw invalid("Chỉ chọn successorId khi Admin cuối cùng rời nhóm.");
                    groups.leave(c,id,actor);events.add(groups.event(c,id,actor,null,"MEMBER_LEFT",current.name()+" đã rời nhóm."));
                }
                default -> throw invalid("Lệnh nhóm không hợp lệ.");
            }
        }
        groups.members(c,id).forEach(m->recipients.add(m.id()));
        JsonObject payload=new JsonObject();
        if(command.equals(Commands.GROUP_LEAVE)){payload.addProperty("conversationId",id);payload.addProperty("left",true);}
        else payload.add("group",summary(c,id,actor));
        Packet response=checked(request.id(),payload,"GROUP_TOO_LARGE");
        for(var event:events)if(!fits(Packet.event(Events.GROUP_UPDATED,event)))throw invalid("Event nhóm vượt frame JSON.");
        return new Result(response,events,recipients);
    }
    private void transfer(Connection c,long id,long actor,long target,List<GroupRepository.Member> members,Map<Long,ChatReadRepository.Account> locked,List<JsonObject> events,String name) throws SQLException {
        var successor=eligible(members,target,locked.get(target));
        groups.role(c,id,actor,"MEMBER");groups.role(c,id,target,"ADMIN");
        events.add(groups.event(c,id,actor,target,"ADMIN_TRANSFERRED",name+" đã chuyển quyền Admin cho "+successor.name()+"."));
    }
    private void validateAdded(Connection c,long actor,ChatReadRepository.Account target) throws SQLException {
        if(target==null)throw error("NOT_FOUND","Không tìm thấy tài khoản.");
        if(target.id()==actor||!target.status().equals("ACTIVE")||accounts.blocked(c,actor,target.id()))throw error("FORBIDDEN","Không thể thêm tài khoản này vào nhóm.");
    }
    private GroupRepository.Member eligible(List<GroupRepository.Member> members,long id,ChatReadRepository.Account account){
        if(account==null)throw error("NOT_FOUND","Không tìm thấy tài khoản.");
        var candidate=member(members,id);
        if(!account.status().equals("ACTIVE")||!candidate.role().equals("MEMBER"))throw error("CONFLICT","Người tiếp nhận phải là MEMBER hiện tại, ACTIVE.");
        return candidate;
    }
    private GroupRepository.Member member(List<GroupRepository.Member> members,long actor){
        return members.stream().filter(m->m.id()==actor).findFirst().orElseThrow(()->error("FORBIDDEN","Không còn là thành viên nhóm."));
    }
    private JsonObject summary(Connection c,long id,long actor) throws SQLException {
        var group=groups.group(c,id);var members=groups.members(c,id);JsonObject json=new JsonObject();
        json.addProperty("id",id);json.addProperty("name",group.name());json.addProperty("encrypted",group.encrypted());
        boolean epochGroup=group.encrypted()&&EpochGroupService.isEpochGroup(c,id);
        json.addProperty("cryptoMode",epochGroup?"GROUP_EPOCH_V1":group.encrypted()?"LEGACY_PLAINTEXT":"PLAINTEXT");
        json.addProperty("createdAt",group.createdAt().toString());json.addProperty("updatedAt",group.updatedAt().toString());
        json.addProperty("memberCount",members.size());json.addProperty("adminCount",members.stream().filter(m->m.role().equals("ADMIN")).count());
        json.addProperty("myRole",member(members,actor).role());return json;
    }
    private Packet get(Connection c,RequestContext context,Packet request,long group,List<GroupRepository.Member> members) throws SQLException {
        JsonObject p=request.payload();int limit=p.has("limit")?(int)Math.min(positive(p.get("limit")),Integer.MAX_VALUE):20;
        if(limit>50)throw invalid("limit phải từ 1 đến 50.");
        Cursor mc=cursor(p,"membersCursor",context,group,"members"),ec=cursor(p,"eventsCursor",context,group,"events");
        boolean skipMembers=p.has("membersCursor")&&p.get("membersCursor").isJsonNull();
        boolean skipEvents=p.has("eventsCursor")&&p.get("eventsCursor").isJsonNull();
        var memberRows=skipMembers?List.<GroupRepository.Member>of():members.stream().filter(m->mc==null||m.id()>mc.id).limit(limit+1L).toList();
        var eventRows=skipEvents?List.<GroupRepository.Event>of():groups.events(c,group,context.userId(),ec==null?null:ec.time,ec==null?0:ec.id,limit+1);
        JsonObject result=new JsonObject();result.add("group",summary(c,group,context.userId()));
        JsonArray ms=new JsonArray(),es=new JsonArray();result.add("members",ms);result.add("events",es);
        String mt=UUID.randomUUID().toString(),et=UUID.randomUUID().toString();result.addProperty("membersNextCursor",mt);result.addProperty("eventsNextCursor",et);
        int mi=0,ei=0;boolean stopMembers=false,stopEvents=false;
        // Alternate arrays to guarantee progress for both under the shared frame budget.
        while(true){boolean progress=false;
            if(!stopMembers&&mi<memberRows.size()&&mi<limit){var row=memberRows.get(mi);JsonObject dto=memberJson(row);
                if(addFits(request.id(),result,ms,dto,"MEMBER_TOO_LARGE userId="+row.id())){mi++;progress=true;}else stopMembers=true;}
            if(!stopEvents&&ei<eventRows.size()&&ei<limit){var row=eventRows.get(ei);
                if(addFits(request.id(),result,es,row.data(),"GROUP_EVENT_TOO_LARGE eventId="+row.id())){ei++;progress=true;}else stopEvents=true;}
            if(!progress)break;
        }
        if(mi<memberRows.size()){
            long after=mi==0?(mc==null?0:mc.id):memberRows.get(mi-1).id();
            put(mt,new Cursor(context.userId(),context.connectionId(),group,"members",after,null,expires()));
        }else result.add("membersNextCursor",JsonNull.INSTANCE);
        if(ei<eventRows.size()){
            var last=ei==0?null:eventRows.get(ei-1);
            put(et,new Cursor(context.userId(),context.connectionId(),group,"events",last==null?(ec==null?0:ec.id):last.id(),last==null?(ec==null?null:ec.time):last.createdAt(),expires()));
        }else result.add("eventsNextCursor",JsonNull.INSTANCE);
        return checked(request.id(),result,"GROUP_TOO_LARGE");
    }
    private boolean addFits(String id,JsonObject result,JsonArray array,JsonObject value,String failure){
        array.add(value);if(fits(Packet.ok(id,result)))return true;array.remove(array.size()-1);
        JsonObject alone=result.deepCopy();alone.add("members",new JsonArray());alone.add("events",new JsonArray());
        JsonArray single=new JsonArray();single.add(value);alone.add(value.has("eventType")?"events":"members",single);
        if(!fits(Packet.ok(id,alone)))throw error("CONFLICT",failure);
        return false;
    }
    private JsonObject memberJson(GroupRepository.Member m){
        JsonObject p=new JsonObject();p.addProperty("id",m.id());p.addProperty("username",m.username());p.addProperty("name",m.name());p.addProperty("role",m.role());p.addProperty("status",m.status());return p;
    }
    private synchronized Cursor cursor(JsonObject p,String field,RequestContext context,long group,String mode){
        if(!p.has(field)||p.get(field).isJsonNull())return null;
        if(!p.get(field).isJsonPrimitive()||!p.getAsJsonPrimitive(field).isString())throw invalid("Cursor không hợp lệ.");
        Cursor cursor=cursors.get(p.get(field).getAsString());
        if(cursor==null||System.nanoTime()-cursor.expires>=0)throw error("CONFLICT","Cursor hết hạn; tải lại từ đầu.");
        if(cursor.actor!=context.userId()||!cursor.connection.equals(context.connectionId())||cursor.group!=group||!cursor.mode.equals(mode))throw invalid("Cursor không thuộc phiên/phạm vi này.");
        return cursor;
    }
    private synchronized void put(String key,Cursor cursor){
        cursors.values().removeIf(c->System.nanoTime()-c.expires>=0);while(cursors.size()>=1024)cursors.remove(cursors.keySet().iterator().next());cursors.put(key,cursor);
    }
    private static long expires(){return System.nanoTime()+Duration.ofMinutes(5).toNanos();}
    private boolean fits(Packet packet){return gson.toJson(packet.toJsonObject()).length()<=JsonLineChannel.MAX_LINE_CHARS;}
    private Packet failure(String id,BusinessError e){Packet packet=Packet.error(id,e.code(),e.getMessage());return fits(packet)?packet:Packet.error(id,"INVALID_REQUEST","Invalid request");}
    private Packet checked(String id,JsonObject p,String message){Packet packet=Packet.ok(id,p);if(!fits(packet))throw error("CONFLICT",message);return packet;}
    private static long positive(JsonElement v){try{if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException();long id=v.getAsBigDecimal().longValueExact();if(id<=0)throw new IllegalArgumentException();return id;}catch(RuntimeException e){throw invalid("ID/limit phải là số nguyên dương.");}}
    private static String name(JsonObject p){
        var value=p.get("name");if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isString())throw invalid("Tên nhóm không hợp lệ.");
        String name=value.getAsString().trim();if(name.isBlank()||name.codePointCount(0,name.length())>150)throw invalid("Tên nhóm phải từ 1 đến 150 ký tự.");return name;
    }
    private static BusinessError invalid(String text){return error("INVALID_REQUEST",text);}
    private static BusinessError error(String code,String text){return new BusinessError(code,text);}
}
