package vn.chat.admin.dao;

import vn.chat.common.enums.ConversationType;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.admin.bus.AdminGroupBUS;
import vn.chat.common.enums.GroupRole;
import com.google.gson.*;
import java.util.ArrayList;
import java.util.HashSet;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Conversation;
import vn.chat.common.model.ConversationMember;
import vn.chat.common.model.User;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class AdminGroupDAO {

    private final boolean remote=AdminRuntime.enabled();
    private final Object session=AdminRuntime.sessionToken();
    private final MockDatabase db = remote?null:MockDatabase.getInstance();
    public boolean isRemote(){return remote;}
    public boolean currentSession(){return !remote||AdminRuntime.isCurrentSession(session);}

    private JsonObject pages(String command,JsonObject request,String array){
        var result=new JsonObject();var items=new JsonArray();var seen=new HashSet<String>();
        String cursor=null;
        do{
            if(cursor!=null)request.addProperty("cursor",cursor);
            var page=AdminRuntime.callForSession(session,command,request);
            for(var item:page.getAsJsonArray(array))items.add(item);
            if(page.has("group"))result.add("group",page.get("group"));
            cursor=AdminRuntime.text(page,"nextCursor");
            if(cursor!=null&&!seen.add(cursor))throw new AdminRuntime.RemoteFailure("INTERNAL_ERROR","Cursor không tiến.");
        }while(cursor!=null);
        result.add(array,items);return result;
    }
    private static Conversation group(JsonObject g){
        var value=new Conversation(g.get("id").getAsLong(),g.get("name").getAsString(),ConversationType.GROUP,g.has("cryptoMode")&&g.get("cryptoMode").getAsString().equals("GROUP_EPOCH_V1"));
        value.setCreatedAt(AdminRuntime.parseDateTime(g.get("createdAt").getAsString()));return value;
    }
    private static AdminGroupBUS.GroupSummary summary(JsonObject g){return new AdminGroupBUS.GroupSummary(group(g),g.get("memberCount").getAsInt(),g.get("adminCount").getAsInt());}
    public List<AdminGroupBUS.GroupSummary> searchRemote(String query,AdminGroupBUS.GroupSort sort){
        return searchRemote(query,null,null,sort);
    }
    public List<AdminGroupBUS.GroupSummary> searchRemote(String query,java.time.LocalDate from,java.time.LocalDate to,AdminGroupBUS.GroupSort sort){
        var p=pages("ADMIN_GROUP_LIST",AdminRuntime.data("query",query==null?"":query,"sort",sort==null?"CREATED_NEWEST":sort.name(),"fromDate",from,"toDate",to,"limit",15),"groups");
        var result=new ArrayList<AdminGroupBUS.GroupSummary>();for(var g:p.getAsJsonArray("groups"))result.add(summary(g.getAsJsonObject()));return List.copyOf(result);
    }
    public AdminGroupBUS.Detail detailRemote(long id,String query,boolean admins){
        var p=pages("ADMIN_GROUP_DETAIL",AdminRuntime.data("groupId",id,"query",query==null?"":query,"adminsOnly",admins,"limit",15),"members");
        var result=new ArrayList<AdminGroupBUS.GroupMember>();for(var item:p.getAsJsonArray("members")){
            var m=item.getAsJsonObject();var person=m.deepCopy();person.remove("role");User u=AdminRuntime.JSON.fromJson(person,User.class);
            result.add(new AdminGroupBUS.GroupMember(u,GroupRole.valueOf(m.get("role").getAsString())));
        }
        return new AdminGroupBUS.Detail(summary(p.getAsJsonObject("group")),List.copyOf(result));
    }

    public List<Conversation> findAllGroups() {
        if(remote)return searchRemote("",null).stream().map(AdminGroupBUS.GroupSummary::getGroup).toList();
        return db.getConversations().stream()
                .filter(c -> c.getType() == ConversationType.GROUP)
                .collect(Collectors.toList());
    }

    public Optional<Conversation> findGroupById(long groupId) {
        if(remote)return Optional.of(detailRemote(groupId,"",false).group().getGroup());
        return findAllGroups().stream().filter(c -> c.getId() != null && c.getId() == groupId).findFirst();
    }

    /** Thành viên còn trong nhóm (chưa rời nhóm). */
    public List<ConversationMember> findActiveMembers(long groupId) {
        if(remote)throw new UnsupportedOperationException("Dùng detailRemote cho DTO A03 V2.");
        return db.getConversationMembers().stream()
                .filter(m -> m.getConversationId() != null && m.getConversationId() == groupId)
                .filter(m -> m.getLeftAt() == null)
                .collect(Collectors.toList());
    }

    public Optional<User> findUserById(long userId) {
        if(remote)throw new UnsupportedOperationException("A03 V2 không tải hồ sơ user đầy đủ.");
        return db.getUsers().stream().filter(u -> u.getId() != null && u.getId() == userId).findFirst();
    }
}
