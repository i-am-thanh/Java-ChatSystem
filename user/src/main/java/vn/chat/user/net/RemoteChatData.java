package vn.chat.user.net;

import com.google.gson.*;
import vn.chat.common.enums.*;
import vn.chat.common.model.*;
import vn.chat.user.bus.ChatBUS.*;
import vn.chat.user.bus.GroupBUS.*;
import java.time.*;
import java.util.*;

/** V2 DTO adapter. No DAO/mock access; all network methods must run off EDT. */
public final class RemoteChatData {
    private final Object session=ClientRuntime.sessionToken();
    private volatile Map<Long,JsonObject> conversations=Map.of();
    private final java.util.concurrent.ConcurrentMap<Long,String> clearOperations=new java.util.concurrent.ConcurrentHashMap<>();
    public void observeMutation(JsonObject payload){
        if(payload.has("operationId"))clearOperations.remove(payload.get("conversationId").getAsLong(),payload.get("operationId").getAsString());
    }
    public JsonObject mutate(String command,long conversation,long actor,Collection<Long> ids){
        actor(actor);JsonObject p=data("conversationId",conversation);
        if(command.equals("CONVERSATION_CLEAR_HISTORY"))p.addProperty("operationId",clearOperations.computeIfAbsent(conversation,k->UUID.randomUUID().toString()));
        else{if(ids.isEmpty()||ids.size()>20)throw new IllegalArgumentException("Chọn từ 1 đến 20 tin.");JsonArray array=new JsonArray();ids.forEach(array::add);p.add("messageIds",array);}
        JsonObject result=call(command,p);
        if(command.equals("CONVERSATION_CLEAR_HISTORY"))clearOperations.remove(conversation,p.get("operationId").getAsString());
        return result;
    }
    /** Authoritative reload of the entire window already loaded by the UI, not a merge with stale rows. */
    public HistoryPage loadedHistory(long conversation,long actor,int count){
        List<ThreadMessage> result=new ArrayList<>();String cursor=null;Set<String> seen=new HashSet<>();
        do{var page=history(conversation,actor,cursor);result.addAll(page.messages());cursor=page.nextCursor();
            if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor không tiến.");
        }while(cursor!=null&&result.size()<count);
        result.sort(Comparator.comparing(ThreadMessage::createdAt).thenComparingLong(ThreadMessage::id));
        return new HistoryPage(List.copyOf(result),cursor);
    }
    public record HistoryPage(List<ThreadMessage> messages,String nextCursor) {}
    public record ContextPage(List<ThreadMessage> messages,String beforeCursor,String afterCursor) {}
    public ContextPage contextWindow(long conversation,long actor,long message,int count){
        var page=context(conversation,actor,message,null,null,20);Map<Long,ThreadMessage> rows=new HashMap<>();page.messages().forEach(m->rows.put(m.id(),m));
        String before=page.beforeCursor(),after=page.afterCursor();Set<String> seen=new HashSet<>();boolean older=true;
        while(rows.size()<count&&(before!=null||after!=null)){
            boolean useBefore=before!=null&&(older||after==null);String token=useBefore?before:after;
            if(!seen.add((useBefore?"b":"a")+token))throw new IllegalStateException("Cursor context không tiến.");
            page=context(conversation,actor,message,useBefore?token:null,useBefore?null:token,20);
            page.messages().forEach(m->rows.put(m.id(),m));if(useBefore)before=page.beforeCursor();else after=page.afterCursor();older=!older;
        }
        return new ContextPage(rows.values().stream().sorted(Comparator.comparing(ThreadMessage::createdAt).thenComparingLong(ThreadMessage::id)).toList(),before,after);
    }
    public JsonObject search(String command,long actor,JsonObject criteria){actor(actor);return call(command,criteria);}
    public ContextPage context(long conversation,long actor,long message,String before,String after,int limit){
        actor(actor);JsonObject p=data("conversationId",conversation,"messageId",message,"limit",limit);
        if(before!=null)p.addProperty("beforeCursor",before);if(after!=null)p.addProperty("afterCursor",after);
        var page=call("MESSAGE_CONTEXT",p);List<ThreadMessage> rows=new ArrayList<>();
        for(var e:page.getAsJsonArray("messages")){var m=e.getAsJsonObject();long id=m.get("id").getAsLong(),sender=m.get("senderId").getAsLong();
            rows.add(new ThreadMessage(id,sender,m.get("senderName").getAsString(),m.get("content").getAsString(),m.get("recalled").getAsBoolean(),time(m,"createdAt"),sender==actor?receipts(conversation,id,actor):List.of()));}
        return new ContextPage(List.copyOf(rows),token(page,"beforeCursor"),token(page,"afterCursor"));
    }
    public record GroupSnapshot(GroupInfo info,List<GroupEvent> events) {}
    private JsonObject call(String command,JsonObject data){return ClientRuntime.callForSession(session,command,data);}
    public void actor(long id){User user=ClientRuntime.currentUser();if(!ClientRuntime.isCurrentSession(session)||user==null||user.getId()!=id)throw new IllegalStateException("Phiên đăng nhập không còn hiệu lực.");}
    public static JsonObject data(Object... pairs){JsonObject p=new JsonObject();for(int i=0;i<pairs.length;i+=2){String key=(String)pairs[i];Object v=pairs[i+1];if(v==null)p.add(key,JsonNull.INSTANCE);else if(v instanceof Number n)p.addProperty(key,n);else if(v instanceof Boolean b)p.addProperty(key,b);else p.addProperty(key,v.toString());}return p;}
    private static String token(JsonObject p,String name){return p.get(name)==null||p.get(name).isJsonNull()?null:p.get(name).getAsString();}
    private static LocalDateTime time(JsonObject p,String name){String value=token(p,name);return value==null?null:OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDateTime();}
    public List<ConversationItem> conversations(long actor){
        actor(actor);Map<Long,JsonObject> next=new LinkedHashMap<>();Set<String> seen=new HashSet<>();String cursor=null;
        do{JsonObject page=call("CONVERSATION_LIST",data("limit",50,"cursor",cursor));for(JsonElement e:page.getAsJsonArray("items")){JsonObject item=e.getAsJsonObject();next.put(item.get("id").getAsLong(),item);}cursor=token(page,"nextCursor");if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor hội thoại không tiến.");}while(cursor!=null);
        conversations=Map.copyOf(next);return next.values().stream().map(RemoteChatData::item).toList();
    }
    private static ConversationItem item(JsonObject c){return new ConversationItem(c.get("id").getAsLong(),ConversationType.valueOf(c.get("type").getAsString()),c.get("title").getAsString(),c.get("online").getAsBoolean(),c.get("encrypted").getAsBoolean(),c.get("memberCount").getAsInt(),c.get("preview").getAsString(),time(c,"lastActivity"),c.get("unreadCount").getAsInt());}
    public SendPermission permission(long conversation,long actor){actor(actor);JsonObject c=conversations.get(conversation);if(c==null)return new SendPermission(false,"Bạn không còn quyền xem hội thoại.");JsonObject p=c.getAsJsonObject("sendPermission");return new SendPermission(p.get("allowed").getAsBoolean(),p.get("reason").getAsString());}
    public boolean contains(long conversation,long actor){actor(actor);return conversations.containsKey(conversation);}
    public Long peerId(long conversation){JsonObject c=conversations.get(conversation);return c==null||!c.has("peerId")||c.get("peerId").isJsonNull()?null:c.get("peerId").getAsLong();}
    public DirectState directState(long conversation,long actor){return permission(conversation,actor).allowed()?DirectState.READY:DirectState.UNAVAILABLE;}
    public static Conversation conversation(JsonObject c){String name=c.has("title")?c.get("title").getAsString():c.get("name").getAsString();return new Conversation(c.get("id").getAsLong(),name,c.has("type")?ConversationType.valueOf(c.get("type").getAsString()):ConversationType.GROUP,c.get("encrypted").getAsBoolean());}
    public Conversation open(long actor,long target){actor(actor);return conversation(call("CONVERSATION_OPEN_DIRECT",data("targetId",target)).getAsJsonObject("conversation"));}
    public void send(long conversation,long actor,String content){actor(actor);call("MESSAGE_SEND",data("conversationId",conversation,"content",content));}
    public HistoryPage history(long conversation,long actor,String cursor){
        actor(actor);JsonObject page=call("MESSAGE_LIST",data("conversationId",conversation,"beforeCursor",cursor,"limit",20));List<ThreadMessage> messages=new ArrayList<>();
        for(JsonElement e:page.getAsJsonArray("messages")){JsonObject m=e.getAsJsonObject();long id=m.get("id").getAsLong(),sender=m.get("senderId").getAsLong();messages.add(new ThreadMessage(id,sender,m.get("senderName").getAsString(),m.get("content").getAsString(),m.get("recalled").getAsBoolean(),time(m,"createdAt"),sender==actor?receipts(conversation,id,actor):List.of()));}
        messages.sort(Comparator.comparing(ThreadMessage::createdAt).thenComparingLong(ThreadMessage::id));return new HistoryPage(List.copyOf(messages),token(page,"nextCursor"));
    }
    /** Catch up until the last rendered message, so a burst larger than one frame has no gap. */
    public HistoryPage latest(long conversation,long actor,Set<Long> knownIds){
        HistoryPage page=history(conversation,actor,null);
        if(knownIds.isEmpty())return page;
        List<ThreadMessage> result=new ArrayList<>(page.messages());Set<String> seen=new HashSet<>();
        while(page.nextCursor()!=null&&!page.messages().isEmpty()
                &&page.messages().stream().noneMatch(m->knownIds.contains(m.id()))){
            if(!seen.add(page.nextCursor()))throw new IllegalStateException("Cursor lịch sử không tiến.");
            page=history(conversation,actor,page.nextCursor());result.addAll(page.messages());
        }
        return new HistoryPage(List.copyOf(result),page.nextCursor());
    }
    public static ThreadMessage withLiveReceipts(ThreadMessage message,List<JsonObject> updates){
        Map<Long,ReceiptDetail> receipts=new LinkedHashMap<>();for(var r:message.receipts())receipts.put(r.recipientId(),r);
        for(var r:updates)if(r.get("messageId").getAsLong()==message.id()){
            long id=r.get("recipientId").getAsLong();var old=receipts.get(id);
            LocalDateTime delivered=time(r,"deliveredAt"),read=time(r,"readAt");
            if(old!=null){if(old.deliveredAt()!=null)delivered=old.deliveredAt();if(old.readAt()!=null)read=old.readAt();}
            receipts.put(id,new ReceiptDetail(id,old==null?"Người dùng #"+id:old.name(),read!=null?MessageStatus.READ:delivered!=null?MessageStatus.DELIVERED:MessageStatus.SENT,delivered,read));
        }
        return new ThreadMessage(message.id(),message.senderId(),message.senderName(),message.content(),message.recalled(),message.createdAt(),List.copyOf(receipts.values()));
    }
    public List<ReceiptDetail> receipts(long conversation,long message,long actor){
        actor(actor);List<ReceiptDetail> result=new ArrayList<>();String cursor=null;Set<String> seen=new HashSet<>();
        do{var p=call("MESSAGE_LIST",data("conversationId",conversation,"receiptsMessageId",message,"receiptsCursor",cursor,"limit",50));for(var e:p.getAsJsonArray("receipts")){var r=e.getAsJsonObject();long recipient=r.get("recipientId").getAsLong();LocalDateTime delivered=time(r,"deliveredAt"),read=time(r,"readAt");JsonObject c=conversations.get(conversation);String name=c!=null&&!c.get("peerId").isJsonNull()&&c.get("peerId").getAsLong()==recipient?c.get("title").getAsString():"Người dùng #"+recipient;result.add(new ReceiptDetail(recipient,name,read!=null?MessageStatus.READ:delivered!=null?MessageStatus.DELIVERED:MessageStatus.SENT,delivered,read));}cursor=token(p,"receiptsNextCursor");if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor receipt không tiến.");}while(cursor!=null);return List.copyOf(result);
    }
    public List<Participant> contacts(long actor){actor(actor);return people("FRIEND_LIST",data(),"friends").stream().map(p->new Participant(p.get("id").getAsLong(),p.get("username").getAsString(),p.get("name").getAsString(),p.get("online").getAsBoolean(),AccountStatus.ACTIVE)).toList();}
    private List<JsonObject> people(String command,JsonObject payload,String array){List<JsonObject> result=new ArrayList<>();int offset=0;do{payload.addProperty("offset",offset);var page=call(command,payload);for(var e:page.getAsJsonArray(array))result.add(e.getAsJsonObject());int next=page.get("nextOffset").getAsInt();if(next!=-1&&next<=offset)throw new IllegalStateException("Phân trang không tiến.");offset=next;}while(offset>=0);return result;}
    public Candidate candidate(long actor,String username){actor(actor);if(username==null||username.isBlank())throw new IllegalArgumentException("Vui lòng nhập username.");for(var r:people("USER_SEARCH",data("keyword",username.trim()),"results")){var p=r.getAsJsonObject("person");if(p.get("username").getAsString().equalsIgnoreCase(username.trim()))return new Candidate(p.get("id").getAsLong(),p.get("username").getAsString(),p.get("name").getAsString());}throw new IllegalArgumentException("Không tìm thấy username này.");}
    public Candidate creator(long actor){actor(actor);User u=ClientRuntime.currentUser();return new Candidate(actor,u.getUsername(),u.getFullName());}
    public Conversation create(long actor,String name,List<Long> ids,boolean encrypted){actor(actor);if(encrypted)throw new IllegalArgumentException("E2EE thuộc Phase 2.");JsonObject p=data("name",name);JsonArray members=new JsonArray();ids.forEach(members::add);p.add("memberIds",members);return conversation(call("GROUP_CREATE",p).getAsJsonObject("group"));}
    public void mutate(String command,long group,long actor,Object... extra){actor(actor);JsonObject p=data(extra);p.addProperty("conversationId",group);call(command,p);}
    public GroupSnapshot group(long group,long actor){
        actor(actor);List<Member> members=new ArrayList<>();List<GroupEvent> events=new ArrayList<>();JsonObject request=data("conversationId",group,"limit",50),g=null;Set<String> seen=new HashSet<>();
        while(true){JsonObject p=call("GROUP_GET",request);g=p.getAsJsonObject("group");for(var e:p.getAsJsonArray("members")){var m=e.getAsJsonObject();members.add(new Member(m.get("id").getAsLong(),m.get("username").getAsString(),m.get("name").getAsString(),GroupRole.valueOf(m.get("role").getAsString()),AccountStatus.valueOf(m.get("status").getAsString())));}
            for(var e:p.getAsJsonArray("events")){var v=e.getAsJsonObject();events.add(new GroupEvent(v.get("id").getAsLong(),group,v.get("actorId").isJsonNull()?null:v.get("actorId").getAsLong(),v.get("targetId").isJsonNull()?null:v.get("targetId").getAsLong(),GroupEvent.Type.valueOf(v.get("eventType").getAsString()),v.get("content").getAsString(),time(v,"createdAt")));}
            String mc=token(p,"membersNextCursor"),ec=token(p,"eventsNextCursor");if(mc==null&&ec==null)break;if(!seen.add(mc+"/"+ec))throw new IllegalStateException("Cursor nhóm không tiến.");request=data("conversationId",group,"limit",50,"membersCursor",mc,"eventsCursor",ec);
        }
        members.sort(Comparator.comparing(Member::name,String.CASE_INSENSITIVE_ORDER).thenComparingLong(Member::id));events.sort(Comparator.comparing(GroupEvent::getCreatedAt).thenComparing(GroupEvent::getId));return new GroupSnapshot(new GroupInfo(group,g.get("name").getAsString(),g.get("encrypted").getAsBoolean(),time(g,"createdAt"),g.get("myRole").getAsString().equals("ADMIN"),g.get("adminCount").getAsInt(),List.copyOf(members)),List.copyOf(events));
    }
}
