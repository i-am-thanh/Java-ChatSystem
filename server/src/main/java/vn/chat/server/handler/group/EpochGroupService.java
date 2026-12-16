package vn.chat.server.handler.group;

import com.google.gson.*;
import vn.chat.common.crypto.EpochCrypto;
import vn.chat.common.net.JsonLineChannel;
import vn.chat.common.protocol.Packet;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.chat.*;
import vn.chat.server.dao.group.GroupRepository;
import vn.chat.server.handler.auth.BusinessError;
import vn.chat.server.net.*;
import java.sql.*;
import java.security.*;
import java.util.*;

/** TV2 opt-in GROUP_EPOCH_V1. Stores public metadata/ciphertext only. No automatic DDL. */
public final class EpochGroupService {
    private final EventRouter router;
    private final ChatReadRepository reads=new ChatReadRepository();
    private final MessageRepository messages=new MessageRepository();
    private final GroupRepository groups=new GroupRepository();
    private static final Gson JSON=new GsonBuilder().serializeNulls().create();
    private record Result(Packet response,Packet event,List<Long> recipients){}
    private record Group(long conversation,long epoch){}
    public EpochGroupService(EventRouter router){this.router=router;}
    /** A disabled feature flag must never permit plaintext membership paths to bypass rotation. */
    public static boolean isEpochGroup(Connection c,long conversation)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery("SELECT to_regclass('e2ee_groups') IS NOT NULL")){r.next();if(!r.getBoolean(1))return false;}
        try(var s=c.prepareStatement("SELECT 1 FROM e2ee_groups WHERE conversation_id=?")){s.setLong(1,conversation);try(var r=s.executeQuery()){return r.next();}}
    }
    public static void register(Dispatcher dispatcher,EventRouter router){
        var service=new EpochGroupService(router);
        for(String command:List.of("E2EE_DEVICE_REGISTER","E2EE_DEVICE_GET","E2EE_GROUP_CREATE","E2EE_GROUP_GET","E2EE_GROUP_ROTATE","E2EE_MESSAGE_SEND","E2EE_GROUP_LEAVE","E2EE_LEAVE_LIST"))dispatcher.registerAuthenticated(command,service::handle);
    }
    public Packet handle(RequestContext context,Packet request){
        try{
            check(request);
            Result result=HibernateUtil.inTransaction(s->s.doReturningWork(c->{try{return execute(c,context.userId(),request);}catch(GeneralSecurityException e){throw error("INVALID_CIPHERTEXT","Invalid cryptographic envelope");}catch(IllegalArgumentException|NullPointerException|ClassCastException e){throw error("INVALID_REQUEST","Invalid E2EE payload");}}));
            if(result.event!=null)router.publish(result.recipients,Long.MIN_VALUE,null,result.event);
            return result.response;
        }catch(BusinessError e){return Packet.error(request.id(),e.code(),e.getMessage());}
    }
    private Result execute(Connection c,long actor,Packet request)throws SQLException,GeneralSecurityException{
        JsonObject p=request.payload();String command=request.command();TreeSet<Long> lockIds=new TreeSet<>();lockIds.add(actor);
        if(command.equals("E2EE_GROUP_CREATE")||command.equals("E2EE_GROUP_ROTATE"))for(var member:p.getAsJsonObject("manifest").getAsJsonArray("members"))lockIds.add(EpochCrypto.number(member.getAsJsonObject(),"userId"));
        Set<Long> activeIds=Set.copyOf(lockIds);String scope=null;
        if(p.has("manifest"))scope=EpochCrypto.uuid(p.getAsJsonObject("manifest"),"groupId");else if(p.has("cipher"))scope=EpochCrypto.uuid(p.getAsJsonObject("cipher"),"groupId");else if(p.has("groupId"))scope=EpochCrypto.uuid(p,"groupId");
        if(scope!=null){Group observed=group(c,scope,false);if(observed!=null)lockIds.addAll(reads.members(c,observed.conversation));}
        if(lockIds.size()>7)throw error("INVALID_REQUEST","At most six members plus a leaving actor");
        // Lock every current participant before conversation/receipt FK locks. A reader taking only
        // its own user lock could otherwise block INSERT receipt while waiting for the conversation.
        for(long id:lockIds){var account=reads.account(c,id,true);if(activeIds.contains(id)&&(account==null||!account.status().equals("ACTIVE")))throw error("LOCKED_ACCOUNT","Account unavailable");}
        if(scope!=null){try(var s=c.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?,0))")){s.setString(1,scope);s.execute();}
            Group locked=group(c,scope,true);if(locked!=null&&!lockIds.containsAll(reads.members(c,locked.conversation)))throw error("EPOCH_CONFLICT","Membership changed while locking; reload");}
        if(command.equals("E2EE_DEVICE_REGISTER")){
            EpochCrypto.fields(p,"device","proof");JsonObject d=p.getAsJsonObject("device");EpochCrypto.validateDevice(d);
            if(EpochCrypto.number(d,"userId")!=actor)throw error("FORBIDDEN","Device owner differs from session");
            EpochCrypto.verify(d,EpochCrypto.deviceBytes(d),EpochCrypto.str(p,"proof"));
            JsonObject old=device(c,actor,false);if(old!=null&&!old.equals(d))throw error("KEY_CHANGED","Device replacement not supported");
            if(old==null)execute(c,"INSERT INTO e2ee_devices(user_id,device_id,device) VALUES (?,?::uuid,?::jsonb)",actor,EpochCrypto.str(d,"deviceId"),d.toString());
            JsonObject out=new JsonObject();out.add("device",d);return result(request,out);
        }
        if(command.equals("E2EE_DEVICE_GET")){EpochCrypto.fields(p,"userId");JsonObject out=new JsonObject();out.add("device",device(c,EpochCrypto.number(p,"userId"),true));return result(request,out);}
        if(command.equals("E2EE_GROUP_LEAVE")||command.equals("E2EE_LEAVE_LIST"))return leaveRequest(c,actor,request);
        if(command.equals("E2EE_MESSAGE_SEND")){EpochCrypto.fields(p,"cipher");return send(c,actor,request,p.getAsJsonObject("cipher"));}
        boolean create=command.equals("E2EE_GROUP_CREATE"),get=command.equals("E2EE_GROUP_GET");
        JsonObject manifest=get?null:p.getAsJsonObject("manifest");
        String id=get?EpochCrypto.uuid(p,"groupId"):EpochCrypto.uuid(manifest,"groupId");
        // PostgreSQL advisory transaction lock also serializes absent-group CREATE/retry.
        try(var s=c.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?,0))")){s.setString(1,id);s.execute();}
        Group current=group(c,id,true);
        if(get){
            if(current==null||!reads.member(c,current.conversation,actor))throw error("FORBIDDEN","Not a current member");
            long epoch=p.has("epoch")?EpochCrypto.number(p,"epoch"):current.epoch;
            JsonObject saved=manifest(c,id,epoch);if(saved==null||!roster(saved).contains(actor))throw error("KEY_NOT_FOUND","Epoch not granted");
            return groupResult(request,current.conversation,saved);
        }
        EpochCrypto.manifestBytes(manifest);
        if(EpochCrypto.number(manifest,"actorId")!=actor)throw error("FORBIDDEN","Manifest actor differs from session");
        var actorDevice=device(c,actor,true);EpochCrypto.verify(actorDevice,EpochCrypto.manifestBytes(manifest),EpochCrypto.str(manifest,"signature"));
        List<Long> roster=roster(manifest);
        for(var v:manifest.getAsJsonArray("members")){var m=v.getAsJsonObject();var d=device(c,EpochCrypto.number(m,"userId"),true);
            if(!EpochCrypto.str(m,"deviceId").equals(EpochCrypto.str(d,"deviceId"))||!EpochCrypto.str(m,"fingerprint").equals(EpochCrypto.fingerprint(d)))throw error("KEY_CHANGED","Registry differs from capsule");}
        String action=EpochCrypto.str(manifest,"action");long epoch=EpochCrypto.number(manifest,"epoch"),conversation;
        List<Long> oldMembers=List.of();
        if(create){
            String name=EpochCrypto.str(p,"name").trim();if(name.isEmpty()||name.codePointCount(0,name.length())>150)throw error("INVALID_REQUEST","Invalid name");
            if(roster.size()<2||!action.equals("CREATE")||epoch!=1||!EpochCrypto.str(manifest,"previousHash").isEmpty()||EpochCrypto.number(manifest,"targetId")!=0||!roster.contains(actor))throw error("INVALID_REQUEST","Invalid initial manifest");
            if(current!=null){if(manifest.equals(manifest(c,id,1))&&Objects.equals(groups.group(c,current.conversation).name(),name))return groupResult(request,current.conversation,manifest);throw error("CONFLICT","Group ID already used");}
            for(long member:roster)if(member!=actor&&reads.blocked(c,actor,member))throw error("FORBIDDEN","Blocked member");
            conversation=groups.create(c,name);execute(c,"UPDATE conversations SET is_encrypted=true WHERE id=?",conversation);
            for(long member:roster)groups.add(c,conversation,member,member==actor?"ADMIN":"MEMBER");
            execute(c,"INSERT INTO e2ee_groups(conversation_id,group_id,epoch) VALUES (?,?::uuid,?)",conversation,id,epoch);
            groups.event(c,conversation,actor,null,"CREATED","Nhóm mã hóa đã được tạo");
        }else{
            if(current==null||!reads.member(c,current.conversation,actor))throw error("FORBIDDEN","Not a current member");conversation=current.conversation;
            var members=groups.members(c,conversation);boolean admin=members.stream().anyMatch(m->m.id()==actor&&m.role().equals("ADMIN"));
            if(!admin&&!action.equals("LEAVE"))throw error("FORBIDDEN","Group admin required");
            JsonObject old=manifest(c,id,current.epoch);
            if(epoch==current.epoch&&manifest.equals(old))return groupResult(request,conversation,old);
            if(epoch!=current.epoch+1||!EpochCrypto.str(manifest,"previousHash").equals(EpochCrypto.manifestHash(old)))throw error("EPOCH_CONFLICT","Reload current epoch");
            long target=EpochCrypto.number(manifest,"targetId");oldMembers=reads.members(c,conversation);var expected=new TreeSet<>(oldMembers);
            if(action.equals("ADD")){
                if(!expected.add(target)||reads.blocked(c,actor,target))throw error("CONFLICT","Invalid add");groups.add(c,conversation,target,"MEMBER");
                groups.event(c,conversation,actor,target,"MEMBER_ADDED","Đã thêm thành viên và đổi khóa nhóm");
            }else if(action.equals("REMOVE")){
                if(target==actor||members.stream().anyMatch(m->m.id()==target&&m.role().equals("ADMIN"))||!expected.remove(target))throw error("FORBIDDEN","Cannot remove admin/self/nonmember");
                groups.leave(c,conversation,target);groups.event(c,conversation,actor,target,"MEMBER_REMOVED","Đã xóa thành viên và đổi khóa nhóm");
            }else if(action.equals("LEAVE")){
                long approver=-1,expectedEpoch=-1;
                try(var s=c.prepareStatement("SELECT approver_id,epoch FROM e2ee_leave_requests WHERE group_id=?::uuid AND leaving_id=? FOR UPDATE")){s.setString(1,id);s.setLong(2,target);try(var r=s.executeQuery()){if(r.next()){approver=r.getLong(1);expectedEpoch=r.getLong(2);}}}
                if(actor==target||approver!=actor||expectedEpoch!=current.epoch||!expected.remove(target))throw error("EPOCH_CONFLICT","Leave request changed; refresh");
                var leaving=members.stream().filter(m->m.id()==target).findFirst().orElseThrow();
                if(leaving.role().equals("ADMIN")&&members.stream().filter(m->m.role().equals("ADMIN")).count()==1){
                    groups.role(c,conversation,actor,"ADMIN");groups.role(c,conversation,target,"MEMBER");
                    groups.event(c,conversation,target,actor,"ADMIN_TRANSFERRED","Đã chuyển quyền quản trị khi rời nhóm");
                }else if(!admin)throw error("FORBIDDEN","Group admin required");
                groups.leave(c,conversation,target);groups.event(c,conversation,target,null,"MEMBER_LEFT","Thành viên đã rời nhóm và khóa nhóm đã đổi");
                execute(c,"DELETE FROM e2ee_leave_requests WHERE group_id=?::uuid AND leaving_id=?",id,target);
            }else throw error("INVALID_REQUEST","ADD/REMOVE/LEAVE required");
            if(!new ArrayList<>(expected).equals(roster))throw error("CONFLICT","Manifest roster differs from mutation");
            execute(c,"UPDATE e2ee_groups SET epoch=? WHERE group_id=?::uuid",epoch,id);
        }
        execute(c,"INSERT INTO e2ee_epochs(group_id,epoch,manifest) VALUES (?::uuid,?,?::jsonb)",id,epoch,manifest.toString());
        JsonObject out=new JsonObject();out.addProperty("conversationId",conversation);out.add("manifest",manifest);
        JsonObject notice=new JsonObject();notice.addProperty("groupId",id);notice.addProperty("conversationId",conversation);
        var recipients=new TreeSet<>(oldMembers);recipients.addAll(roster);Packet event=Packet.event("E2EE_GROUP_UPDATED",notice);check(event);
        var result=result(request,out);return new Result(result.response,event,List.copyOf(recipients));
    }
    private Result send(Connection c,long actor,Packet request,JsonObject cipher)throws SQLException,GeneralSecurityException{
        EpochCrypto.cipherBytes(cipher);String id=EpochCrypto.uuid(cipher,"groupId");Group group=group(c,id,true);
        if(group==null||!reads.member(c,group.conversation,actor))throw error("FORBIDDEN","Not a current member");
        if(EpochCrypto.number(cipher,"senderId")!=actor)throw error("FORBIDDEN","Sender differs from session");
        JsonObject d=device(c,actor,true);if(!EpochCrypto.str(d,"deviceId").equals(EpochCrypto.str(cipher,"deviceId")))throw error("KEY_CHANGED","Unknown device");
        EpochCrypto.verify(d,EpochCrypto.cipherBytes(cipher),EpochCrypto.str(cipher,"signature"));
        String clientId=EpochCrypto.uuid(cipher,"messageId");
        try(var s=c.prepareStatement("SELECT cipher::text,message_db_id FROM e2ee_messages WHERE message_id=?::uuid")){s.setString(1,clientId);try(var r=s.executeQuery()){if(r.next()){
            if(!JsonParser.parseString(r.getString(1)).equals(cipher))throw error("CONFLICT","Message ID already used");
            return result(request,messagePayload(c,r.getLong(2)));
        }}}
        if(EpochCrypto.number(cipher,"epoch")!=group.epoch)throw error("EPOCH_CONFLICT","Reload current epoch");
        if(!roster(manifest(c,id,group.epoch)).equals(reads.members(c,group.conversation)))throw error("EPOCH_CONFLICT","Membership differs from signed epoch");
        if(reads.count(c,"SELECT count(*) FROM e2ee_messages WHERE group_id=?::uuid AND epoch=?",id,group.epoch)>=100000)throw error("EPOCH_CONFLICT","Rotate exhausted epoch");
        String content=EpochCrypto.PREFIX+cipher;
        var stored=messages.insert(c,group.conversation,actor,content,reads.members(c,group.conversation));
        execute(c,"INSERT INTO e2ee_messages(message_id,group_id,epoch,message_db_id,cipher) VALUES (?::uuid,?::uuid,?,?,?::jsonb)",clientId,id,group.epoch,stored.id(),cipher.toString());
        JsonObject payload=messagePayload(c,stored.id());Result result=result(request,payload);Packet event=Packet.event("NEW_MESSAGE",payload);check(event);
        // Reserve substantially more space than normal history/pending envelope + bounded cursor.
        if(JSON.toJson(Packet.ok("0".repeat(128),payload).toJsonObject()).length()>JsonLineChannel.MAX_LINE_CHARS-1024)throw error("FRAME_TOO_LARGE","Cipher cannot fit history");
        return new Result(result.response,event,reads.members(c,group.conversation));
    }
    private Result leaveRequest(Connection c,long actor,Packet request)throws SQLException{
        JsonObject p=request.payload();
        if(request.command().equals("E2EE_LEAVE_LIST")){
            long after=0;String afterGroup="00000000-0000-0000-0000-000000000000";
            if(p.has("cursor")){try{String[] parts=new String(Base64.getUrlDecoder().decode(EpochCrypto.str(p,"cursor")),java.nio.charset.StandardCharsets.UTF_8).split("/",-1);if(parts.length!=2)throw new IllegalArgumentException();afterGroup=UUID.fromString(parts[0]).toString();after=Long.parseLong(parts[1]);if(after<=0)throw new IllegalArgumentException();}catch(RuntimeException e){throw error("INVALID_REQUEST","Invalid leave cursor");}}
            var list=new JsonArray();String last=null;boolean more=false;
            try(var s=c.prepareStatement("SELECT r.group_id::text,r.leaving_id,r.epoch,c.name FROM e2ee_leave_requests r JOIN e2ee_groups g ON g.group_id=r.group_id JOIN conversations c ON c.id=g.conversation_id JOIN conversation_members cm ON cm.conversation_id=c.id AND cm.user_id=r.approver_id AND cm.left_at IS NULL WHERE r.approver_id=? AND (r.leaving_id,r.group_id)>(?,?::uuid) ORDER BY r.leaving_id,r.group_id LIMIT 6")){
                s.setLong(1,actor);s.setLong(2,after);s.setString(3,afterGroup);try(var r=s.executeQuery()){while(r.next()){if(list.size()==5){more=true;break;}var v=new JsonObject();v.addProperty("groupId",r.getString(1));v.addProperty("leavingId",r.getLong(2));v.addProperty("epoch",r.getLong(3));v.addProperty("name",r.getString(4));list.add(v);last=Base64.getUrlEncoder().withoutPadding().encodeToString((r.getString(1)+"/"+r.getLong(2)).getBytes(java.nio.charset.StandardCharsets.UTF_8));}}}
            JsonObject out=new JsonObject();out.add("requests",list);if(more)out.addProperty("nextCursor",last);else out.add("nextCursor",JsonNull.INSTANCE);return result(request,out);
        }
        String id=EpochCrypto.uuid(p,"groupId");Group group=group(c,id,true);if(group==null||!reads.member(c,group.conversation,actor))throw error("FORBIDDEN","Not a member");
        var members=groups.members(c,group.conversation);if(members.size()<=1)throw error("CONFLICT","Last member cannot leave");
        boolean lastAdmin=members.stream().anyMatch(m->m.id()==actor&&m.role().equals("ADMIN"))&&members.stream().filter(m->m.role().equals("ADMIN")).count()==1;
        long approver;
        if(lastAdmin){approver=EpochCrypto.number(p,"successorId");if(members.stream().noneMatch(m->m.id()==approver&&m.id()!=actor&&m.status().equals("ACTIVE")))throw error("FORBIDDEN","Choose an active remaining successor");}
        else approver=members.stream().filter(m->m.id()!=actor&&m.role().equals("ADMIN")&&m.status().equals("ACTIVE")).mapToLong(m->m.id()).findFirst().orElseThrow(()->error("CONFLICT","No online-capable active admin"));
        execute(c,"INSERT INTO e2ee_leave_requests(group_id,leaving_id,approver_id,epoch) VALUES (?::uuid,?,?,?) ON CONFLICT(group_id,leaving_id) DO UPDATE SET approver_id=excluded.approver_id,epoch=excluded.epoch",id,actor,approver,group.epoch);
        JsonObject out=new JsonObject();out.addProperty("pending",true);out.addProperty("groupId",id);out.addProperty("leavingId",actor);out.addProperty("approverId",approver);
        var response=result(request,out);return new Result(response.response,Packet.event("E2EE_LEAVE_REQUESTED",out),List.of(approver));
    }
    private JsonObject messagePayload(Connection c,long id)throws SQLException{
        try(var s=c.prepareStatement("SELECT m.conversation_id,m.sender_id,u.full_name,CASE WHEN recalled_at IS NULL THEN m.content ELSE 'Tin nhắn đã được thu hồi' END,m.recalled_at IS NOT NULL,m.created_at FROM messages m JOIN users u ON u.id=m.sender_id WHERE m.id=?")){
            s.setLong(1,id);try(var r=s.executeQuery()){r.next();var m=new JsonObject();m.addProperty("id",id);m.addProperty("conversationId",r.getLong(1));m.addProperty("senderId",r.getLong(2));m.addProperty("senderName",r.getString(3));m.addProperty("content",r.getString(4));m.addProperty("recalled",r.getBoolean(5));m.addProperty("createdAt",r.getObject(6,java.time.OffsetDateTime.class).toString());var p=new JsonObject();p.add("message",m);return p;}}
    }
    private Group group(Connection c,String id,boolean lock)throws SQLException{
        try(var s=c.prepareStatement("SELECT g.conversation_id,g.epoch FROM e2ee_groups g JOIN conversations c ON c.id=g.conversation_id WHERE g.group_id=?::uuid"+(lock?" FOR UPDATE OF c,g":""))){s.setString(1,id);try(var r=s.executeQuery()){return r.next()?new Group(r.getLong(1),r.getLong(2)):null;}}
    }
    private JsonObject manifest(Connection c,String id,long epoch)throws SQLException{try(var s=c.prepareStatement("SELECT manifest::text FROM e2ee_epochs WHERE group_id=?::uuid AND epoch=?")){s.setString(1,id);s.setLong(2,epoch);try(var r=s.executeQuery()){return r.next()?JsonParser.parseString(r.getString(1)).getAsJsonObject():null;}}}
    private JsonObject device(Connection c,long user,boolean required)throws SQLException{try(var s=c.prepareStatement("SELECT device::text FROM e2ee_devices WHERE user_id=?")){s.setLong(1,user);try(var r=s.executeQuery()){if(r.next())return JsonParser.parseString(r.getString(1)).getAsJsonObject();if(required)throw error("KEY_NOT_FOUND","Device not registered");return null;}}}
    private static List<Long> roster(JsonObject m){List<Long> ids=new ArrayList<>();for(var v:m.getAsJsonArray("members"))ids.add(EpochCrypto.number(v.getAsJsonObject(),"userId"));return ids;}
    private static void execute(Connection c,String sql,Object... values)throws SQLException{try(var s=c.prepareStatement(sql)){for(int i=0;i<values.length;i++)s.setObject(i+1,values[i]);s.executeUpdate();}}
    private static Result groupResult(Packet r,long conversation,JsonObject m){JsonObject p=new JsonObject();p.addProperty("conversationId",conversation);p.add("manifest",m);return result(r,p);}
    private static Result result(Packet request,JsonObject p){Packet response=Packet.ok(request.id(),p);check(response);return new Result(response,null,List.of());}
    private static void check(Packet p){if(JSON.toJson(p.toJsonObject()).length()>JsonLineChannel.MAX_LINE_CHARS)throw error("FRAME_TOO_LARGE","Packet exceeds frame");}
    private static BusinessError error(String code,String message){return new BusinessError(code,message);}
}
