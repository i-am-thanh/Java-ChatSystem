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
    /** A successful pending request is not a completed membership change. */
    public static final class PendingGroupLeave extends IllegalStateException {
        public PendingGroupLeave(){super("Đã gửi yêu cầu rời nhóm. Bạn vẫn là thành viên cho đến khi quản trị viên hoặc người tiếp quản xác nhận.");}
    }
    private final Object session=ClientRuntime.sessionToken();
    private volatile Map<Long,JsonObject> conversations=Map.of();
    private final java.util.concurrent.ConcurrentMap<Long,JsonObject> openedDirect=new java.util.concurrent.ConcurrentHashMap<>();
    private JsonObject metadata(long id){JsonObject c=conversations.get(id);return c==null?openedDirect.get(id):c;}
    public ConversationItem openedDirectItem(long id){JsonObject c=openedDirect.get(id);return c==null?null:item(c);}
    private final Set<Long> epochScopes=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private record LocalPage(String binding,long expires,List<JsonObject> rows,int position,boolean senders){}
    private final Map<String,LocalPage> localPages=new LinkedHashMap<>();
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
        do{var page=history(conversation,actor,cursor,Math.max(1,Math.min(20,count-result.size())));result.addAll(page.messages());cursor=page.nextCursor();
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
    public JsonObject search(String command,long actor,JsonObject criteria){actor(actor);
        boolean explicitlyLocal=criteria.has("localE2ee")&&criteria.get("localE2ee").getAsBoolean();
        if(explicitlyLocal&&!criteria.has("cursor")||criteria.has("conversationId")&&!conversations.containsKey(criteria.get("conversationId").getAsLong()))conversations(actor);
        boolean local=explicitlyLocal||criteria.has("conversationId")&&isEpoch(criteria.get("conversationId").getAsLong());
        if(local)return localSearch(command,actor,criteria);return call(command,criteria);
    }
    private boolean isEpoch(long id){return epochScopes.contains(id);}
    private synchronized JsonObject localSearch(String command,long actor,JsonObject p){
        JsonObject binding=p.deepCopy();binding.remove("cursor");String key=command+binding;boolean facet=command.equals("MESSAGE_SEARCH_SENDERS"),grouped=p.has("groupByConversation")&&p.get("groupByConversation").getAsBoolean();List<JsonObject> hits;int start=0;
        if(p.has("cursor")){LocalPage cursor=localPages.get(p.get("cursor").getAsString());if(cursor==null||cursor.expires<System.currentTimeMillis()||!cursor.binding.equals(key))throw new IllegalStateException("Trang tìm cục bộ hết hạn; tìm lại.");hits=cursor.rows;start=cursor.position;}
        else{
            String keyword=p.has("keyword")?p.get("keyword").getAsString().toLowerCase(Locale.ROOT):"";
            LocalDate from=p.has("fromDate")?LocalDate.parse(p.get("fromDate").getAsString()):null,to=p.has("toDate")?LocalDate.parse(p.get("toDate").getAsString()):null;
            if(from!=null&&to!=null&&to.isBefore(from))throw new IllegalArgumentException("Khoảng ngày không hợp lệ.");
            if(!facet&&keyword.isBlank()&&!p.has("senderId")&&from==null&&to==null)throw new IllegalArgumentException("Nhập từ khóa hoặc chọn bộ lọc.");
            var cached=ClientRuntime.groupKeysForSession(session).decryptedMessages();Set<Long> cachedIds=new HashSet<>();cached.forEach(m->cachedIds.add(m.get("id").getAsLong()));hits=new ArrayList<>();
            for(var entry:conversations.entrySet()){
                long conversation=entry.getKey();if(!isEpoch(conversation)||p.has("conversationId")&&p.get("conversationId").getAsLong()!=conversation)continue;
                String cursor=null;Set<String> seen=new HashSet<>();do{
                    JsonObject page=call("MESSAGE_LIST",data("conversationId",conversation,"limit",50,"beforeCursor",cursor));
                    for(var value:page.getAsJsonArray("messages")){JsonObject m=value.getAsJsonObject();if(!cachedIds.contains(m.get("id").getAsLong())||m.get("recalled").getAsBoolean())continue;
                        String text=content(m);if(text.startsWith("[E2EE: "))continue;LocalDate date=OffsetDateTime.parse(m.get("createdAt").getAsString()).atZoneSameInstant(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate();
                        if(!text.toLowerCase(Locale.ROOT).contains(keyword)||from!=null&&date.isBefore(from)||to!=null&&date.isAfter(to)||!facet&&p.has("senderId")&&m.get("senderId").getAsLong()!=p.get("senderId").getAsLong())continue;
                        JsonObject hit=m.deepCopy();hit.addProperty("content",text);hit.addProperty("conversationTitle",entry.getValue().get("title").getAsString());hits.add(hit);
                    }
                    cursor=token(page,"nextCursor");if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor không tiến.");
                }while(cursor!=null);
            }
            hits.sort(Comparator.<JsonObject,Instant>comparing(m->OffsetDateTime.parse(m.get("createdAt").getAsString()).toInstant()).thenComparingLong(m->m.get("id").getAsLong()).reversed());
            if(facet){Map<Long,JsonObject> senders=new TreeMap<>();for(var h:hits){long id=h.get("senderId").getAsLong();senders.put(id,data("id",id,"username",Long.toString(id),"name",h.get("senderName").getAsString(),"status","UNKNOWN"));}hits=new ArrayList<>(senders.values());}
            else if(grouped){Map<Long,JsonObject> groups=new LinkedHashMap<>();for(var hit:hits){long id=hit.get("conversationId").getAsLong();var group=groups.computeIfAbsent(id,k->data("conversationId",id,"conversationTitle",hit.get("conversationTitle").getAsString(),"matchCount",0,"lastMatchAt",hit.get("createdAt").getAsString(),"lastMessageId",hit.get("id").getAsLong()));group.addProperty("matchCount",group.get("matchCount").getAsLong()+1);}hits=new ArrayList<>(groups.values());}
        }
        JsonObject result=new JsonObject();var rows=new JsonArray();int end=Math.min(start+20,hits.size());for(int i=start;i<end;i++)rows.add(hits.get(i));result.add(facet?"senders":grouped?"conversations":"messages",rows);result.addProperty("localE2ee",true);
        if(end<hits.size()){String cursor=UUID.randomUUID().toString();while(localPages.size()>=32)localPages.remove(localPages.keySet().iterator().next());localPages.put(cursor,new LocalPage(key,System.currentTimeMillis()+180000,List.copyOf(hits),end,facet));result.addProperty("nextCursor",cursor);}else result.add("nextCursor",JsonNull.INSTANCE);return result;
    }
    public ContextPage context(long conversation,long actor,long message,String before,String after,int limit){
        actor(actor);JsonObject p=data("conversationId",conversation,"messageId",message,"limit",limit);
        if(isEpoch(conversation)){
            List<ThreadMessage> loaded=new ArrayList<>();String cursor=null;Set<String> seen=new HashSet<>();boolean found=false;HistoryPage page;
            do{page=history(conversation,actor,cursor);loaded.addAll(page.messages());found=page.messages().stream().anyMatch(m->m.id()==message&&!m.recalled()&&!m.content().startsWith("[E2EE: "));cursor=page.nextCursor();if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor không tiến.");if(loaded.size()>10000)throw new IllegalStateException("Vùng lịch sử vượt giới hạn cục bộ.");}while(!found&&cursor!=null);
            if(!found)throw new IllegalStateException("Tin không còn hiển thị hoặc chưa được cấp khóa.");
            if(before!=null){page=history(conversation,actor,before);return new ContextPage(page.messages(),page.nextCursor(),null);}
            return new ContextPage(List.copyOf(loaded),cursor,null);
        }
        if(before!=null)p.addProperty("beforeCursor",before);if(after!=null)p.addProperty("afterCursor",after);
        var page=call("MESSAGE_CONTEXT",p);List<ThreadMessage> rows=new ArrayList<>();
        for(var e:page.getAsJsonArray("messages")){var m=e.getAsJsonObject();long id=m.get("id").getAsLong(),sender=m.get("senderId").getAsLong();
            rows.add(new ThreadMessage(id,sender,m.get("senderName").getAsString(),m.get("content").getAsString(),m.get("recalled").getAsBoolean(),time(m,"createdAt"),List.of()));}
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
        JsonObject initial=ClientRuntime.initialConversationsForSession(session);
        do{JsonObject page=initial!=null?initial:call("CONVERSATION_LIST",data("limit",50,"cursor",cursor));initial=null;for(JsonElement e:page.getAsJsonArray("items")){JsonObject item=e.getAsJsonObject();next.put(item.get("id").getAsLong(),item);}cursor=token(page,"nextCursor");if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor hội thoại không tiến.");}while(cursor!=null);
        next.forEach((id,c)->{if(c.has("cryptoGroupId"))epochScopes.add(id);});conversations=Map.copyOf(next);return next.values().stream().map(RemoteChatData::item).toList();
    }
    private static boolean epochGroup(JsonObject c){return c.has("cryptoMode")&&c.get("cryptoMode").getAsString().equals("GROUP_EPOCH_V1");}
    private static ConversationItem item(JsonObject c){return new ConversationItem(c.get("id").getAsLong(),ConversationType.valueOf(c.get("type").getAsString()),c.get("title").getAsString(),c.get("online").getAsBoolean(),epochGroup(c),c.get("memberCount").getAsInt(),c.get("preview").getAsString(),time(c,"lastActivity"),c.get("unreadCount").getAsInt());}
    public SendPermission permission(long conversation,long actor){actor(actor);JsonObject c=metadata(conversation);if(c==null)return new SendPermission(false,"Bạn không còn quyền xem hội thoại.");if(c.has("cryptoMode")&&c.get("cryptoMode").getAsString().equals("LEGACY_PLAINTEXT"))return new SendPermission(false,"Nhóm cũ có cờ mã hóa nhưng tin cũ chưa được mã hóa. Nhóm này chỉ xem lịch sử; hãy tạo nhóm mới để nhắn tin.");JsonObject p=c.getAsJsonObject("sendPermission");return new SendPermission(p.get("allowed").getAsBoolean(),p.get("reason").getAsString());}
    public boolean contains(long conversation,long actor){actor(actor);return metadata(conversation)!=null;}
    public Long peerId(long conversation){JsonObject c=metadata(conversation);return c==null||!c.has("peerId")||c.get("peerId").isJsonNull()?null:c.get("peerId").getAsLong();}
    public DirectState directState(long conversation,long actor){actor(actor);JsonObject c=metadata(conversation);return c!=null&&c.has("directState")?DirectState.valueOf(c.get("directState").getAsString()):permission(conversation,actor).allowed()?DirectState.READY:DirectState.UNAVAILABLE;}
    public static Conversation conversation(JsonObject c){String name=c.has("title")?c.get("title").getAsString():c.get("name").getAsString();return new Conversation(c.get("id").getAsLong(),name,c.has("type")?ConversationType.valueOf(c.get("type").getAsString()):ConversationType.GROUP,c.get("encrypted").getAsBoolean());}
    public Conversation open(long actor,long target){actor(actor);JsonObject response=call("CONVERSATION_OPEN_DIRECT",data("targetId",target)),c=response.getAsJsonObject("conversation");if(response.has("temporary")&&response.get("temporary").getAsBoolean())openedDirect.put(c.get("id").getAsLong(),c.deepCopy());else openedDirect.remove(c.get("id").getAsLong());return conversation(c);}
    public void send(long conversation,long actor,String content){sendAndGet(conversation,actor,content);}
    public ThreadMessage sendAndGet(long conversation,long actor,String content){actor(actor);JsonObject c=metadata(conversation);
        // A newly opened DIRECT or a fresh BUS has no snapshot yet. Resolve its mode through
        // the authenticated server before choosing the wire command; lookup failure is fatal.
        if(c==null){conversations(actor);c=conversations.get(conversation);}
        if(c==null)throw new IllegalStateException("Hội thoại chưa có metadata hiện tại hoặc bạn đã mất quyền xem; tải lại trước khi gửi.");
        if(c.has("cryptoMode")&&c.get("cryptoMode").getAsString().equals("LEGACY_PLAINTEXT"))throw new IllegalStateException("Nhóm cũ chỉ xem lịch sử. Hãy tạo nhóm mới để nhắn tin; không gửi plaintext vào nhóm có cờ mã hóa.");
        if(isEpoch(conversation)||epochGroup(c)){if(!c.has("cryptoGroupId"))throw new IllegalStateException("Thiếu định danh E2EE; không gửi plaintext.");String cryptoId=c.get("cryptoGroupId").getAsString();return decode(crypto(()->ClientRuntime.groupKeysForSession(session).send(cryptoId,content)).getAsJsonObject("message"));}
        ThreadMessage sent=decode(call("MESSAGE_SEND",data("conversationId",conversation,"content",content)).getAsJsonObject("message"));if(c.get("type").getAsString().equals("DIRECT")&&c.has("peerId")&&!c.get("peerId").isJsonNull())return new ThreadMessage(sent.id(),sent.senderId(),sent.senderName(),sent.content(),sent.recalled(),sent.createdAt(),List.of(new ReceiptDetail(c.get("peerId").getAsLong(),c.get("title").getAsString(),MessageStatus.SENT,null,null)));return sent;}
    private static <T>T crypto(java.util.concurrent.Callable<T> operation){try{return operation.call();}catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException("E2EE: "+e.getMessage()+". Không gửi plaintext.",e);}}
    public ThreadMessage decode(JsonObject m){return new ThreadMessage(m.get("id").getAsLong(),m.get("senderId").getAsLong(),m.get("senderName").getAsString(),content(m),m.get("recalled").getAsBoolean(),time(m,"createdAt"),List.of());}
    private String content(JsonObject message){String text=message.get("content").getAsString();if(!text.startsWith(vn.chat.common.crypto.EpochCrypto.PREFIX))return text;
        try{return ClientRuntime.groupKeysForSession(session).accept(message);}catch(ClientRuntime.RemoteFailure e){if(e.code().equals("KEY_NOT_FOUND"))return "[E2EE: chưa được cấp khóa phiên bản này]";throw e;}catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException("Không đọc được tin nhắn mã hóa do thông tin bảo mật không khớp. Vào Cài đặt → Bảo mật để kiểm tra.",e);}}
    public HistoryPage history(long conversation,long actor,String cursor){
        return history(conversation,actor,cursor,20);
    }
    private HistoryPage history(long conversation,long actor,String cursor,int limit){
        actor(actor);JsonObject page=call("MESSAGE_LIST",data("conversationId",conversation,"beforeCursor",cursor,"limit",limit));List<ThreadMessage> messages=new ArrayList<>();
        for(JsonElement e:page.getAsJsonArray("messages")){JsonObject m=e.getAsJsonObject();long id=m.get("id").getAsLong(),sender=m.get("senderId").getAsLong();messages.add(new ThreadMessage(id,sender,m.get("senderName").getAsString(),content(m),m.get("recalled").getAsBoolean(),time(m,"createdAt"),List.of()));}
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
            receipts.put(id,new ReceiptDetail(id,r.has("recipientName")&&!r.get("recipientName").isJsonNull()?r.get("recipientName").getAsString():old==null?"Người dùng #"+id:old.name(),read!=null?MessageStatus.READ:delivered!=null?MessageStatus.DELIVERED:MessageStatus.SENT,delivered,read));
        }
        return new ThreadMessage(message.id(),message.senderId(),message.senderName(),message.content(),message.recalled(),message.createdAt(),List.copyOf(receipts.values()));
    }
    public List<ReceiptDetail> receipts(long conversation,long message,long actor){
        actor(actor);List<ReceiptDetail> result=new ArrayList<>();String cursor=null;Set<String> seen=new HashSet<>();
        do{var p=call("MESSAGE_LIST",data("conversationId",conversation,"receiptsMessageId",message,"receiptsCursor",cursor,"limit",50));for(var e:p.getAsJsonArray("receipts")){var r=e.getAsJsonObject();long recipient=r.get("recipientId").getAsLong();LocalDateTime delivered=time(r,"deliveredAt"),read=time(r,"readAt");JsonObject c=conversations.get(conversation);String name=r.has("recipientName")&&!r.get("recipientName").isJsonNull()?r.get("recipientName").getAsString():c!=null&&!c.get("peerId").isJsonNull()&&c.get("peerId").getAsLong()==recipient?c.get("title").getAsString():"Người dùng #"+recipient;result.add(new ReceiptDetail(recipient,name,read!=null?MessageStatus.READ:delivered!=null?MessageStatus.DELIVERED:MessageStatus.SENT,delivered,read));}cursor=token(p,"receiptsNextCursor");if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor receipt không tiến.");}while(cursor!=null);return List.copyOf(result);
    }
    public List<ThreadMessage> loadReceipts(long conversation,long actor,List<ThreadMessage> messages){
        actor(actor);List<JsonObject> updates=new ArrayList<>();
        List<Long> ids=messages.stream().filter(m->m.senderId()==actor).map(ThreadMessage::id).distinct().toList();
        for(int start=0;start<ids.size();start+=20){
            JsonArray batch=new JsonArray();ids.subList(start,Math.min(start+20,ids.size())).forEach(batch::add);
            String cursor=null;Set<String> seen=new HashSet<>();
            do{
                JsonObject payload=data("conversationId",conversation,"limit",50,"receiptsCursor",cursor);payload.add("receiptsMessageIds",batch);
                var page=call("MESSAGE_LIST",payload);page.getAsJsonArray("receipts").forEach(row->updates.add(row.getAsJsonObject()));
                cursor=token(page,"receiptsNextCursor");if(cursor!=null&&!seen.add(cursor))throw new IllegalStateException("Cursor receipt không tiến.");
            }while(cursor!=null);
        }
        return messages.stream().map(m->withLiveReceipts(m,updates)).toList();
    }
    public List<Participant> contacts(long actor){actor(actor);return people("FRIEND_LIST",data(),"friends").stream().map(p->new Participant(p.get("id").getAsLong(),p.get("username").getAsString(),p.get("name").getAsString(),p.get("online").getAsBoolean(),AccountStatus.ACTIVE)).toList();}
    private List<JsonObject> people(String command,JsonObject payload,String array){List<JsonObject> result=new ArrayList<>();int offset=0;do{payload.addProperty("offset",offset);var page=call(command,payload);for(var e:page.getAsJsonArray(array))result.add(e.getAsJsonObject());int next=page.get("nextOffset").getAsInt();if(next!=-1&&next<=offset)throw new IllegalStateException("Phân trang không tiến.");offset=next;}while(offset>=0);return result;}
    public Candidate candidate(long actor,String username){actor(actor);if(username==null||username.isBlank())throw new IllegalArgumentException("Vui lòng nhập username.");for(var r:people("USER_SEARCH",data("keyword",username.trim()),"results")){var p=r.getAsJsonObject("person");if(p.get("username").getAsString().equalsIgnoreCase(username.trim()))return new Candidate(p.get("id").getAsLong(),p.get("username").getAsString(),p.get("name").getAsString());}throw new IllegalArgumentException("Không tìm thấy username này.");}
    public Candidate creator(long actor){actor(actor);User u=ClientRuntime.currentUser();return new Candidate(actor,u.getUsername(),u.getFullName());}
    public Conversation create(long actor,String name,List<Long> ids,boolean encrypted){actor(actor);if(encrypted){if(!ClientRuntime.e2eeGuiEnabled())throw new IllegalStateException("E2EE GUI chưa bật trong cấu hình.");JsonObject result=crypto(()->ClientRuntime.groupKeysForSession(session).create(name,ids));return new Conversation(result.get("conversationId").getAsLong(),name,ConversationType.GROUP,true);}JsonObject p=data("name",name);JsonArray members=new JsonArray();ids.forEach(members::add);p.add("memberIds",members);return conversation(call("GROUP_CREATE",p).getAsJsonObject("group"));}
    public void mutate(String command,long group,long actor,Object... extra){actor(actor);JsonObject p=data(extra);p.addProperty("conversationId",group);conversations(actor);
        if(isEpoch(group)){if(!conversations.containsKey(group))throw new IllegalStateException("Bạn không còn là thành viên nhóm.");String id=conversations.get(group).get("cryptoGroupId").getAsString();
            if(command.equals("GROUP_ADD_MEMBER")||command.equals("GROUP_REMOVE_MEMBER")){crypto(()->ClientRuntime.groupKeysForSession(session).rotate(id,command.equals("GROUP_ADD_MEMBER")?"ADD":"REMOVE",p.get("targetId").getAsLong()));return;}
            if(command.equals("GROUP_LEAVE")){crypto(()->ClientRuntime.groupKeysForSession(session).requestLeave(id,p.has("successorId")?p.get("successorId").getAsLong():null));throw new PendingGroupLeave();}
        }call(command,p);}
    public GroupSnapshot group(long group,long actor){
        actor(actor);List<Member> members=new ArrayList<>();List<GroupEvent> events=new ArrayList<>();JsonObject request=data("conversationId",group,"limit",50),g=null;Set<String> seen=new HashSet<>();
        while(true){JsonObject p=call("GROUP_GET",request);g=p.getAsJsonObject("group");for(var e:p.getAsJsonArray("members")){var m=e.getAsJsonObject();members.add(new Member(m.get("id").getAsLong(),m.get("username").getAsString(),m.get("name").getAsString(),GroupRole.valueOf(m.get("role").getAsString()),AccountStatus.valueOf(m.get("status").getAsString())));}
            for(var e:p.getAsJsonArray("events")){var v=e.getAsJsonObject();events.add(new GroupEvent(v.get("id").getAsLong(),group,v.get("actorId").isJsonNull()?null:v.get("actorId").getAsLong(),v.get("targetId").isJsonNull()?null:v.get("targetId").getAsLong(),GroupEvent.Type.valueOf(v.get("eventType").getAsString()),v.get("content").getAsString(),time(v,"createdAt")));}
            String mc=token(p,"membersNextCursor"),ec=token(p,"eventsNextCursor");if(mc==null&&ec==null)break;if(!seen.add(mc+"/"+ec))throw new IllegalStateException("Cursor nhóm không tiến.");request=data("conversationId",group,"limit",50,"membersCursor",mc,"eventsCursor",ec);
        }
        members.sort(Comparator.comparing(Member::name,String.CASE_INSENSITIVE_ORDER).thenComparingLong(Member::id));events.sort(Comparator.comparing(GroupEvent::getCreatedAt).thenComparing(GroupEvent::getId));return new GroupSnapshot(new GroupInfo(group,g.get("name").getAsString(),epochGroup(g),time(g,"createdAt"),g.get("myRole").getAsString().equals("ADMIN"),g.get("adminCount").getAsInt(),List.copyOf(members)),List.copyOf(events));
    }
    private String encryptedGroupId(long group,long actor){actor(actor);JsonObject g=conversations.get(group);if(g==null||!g.has("cryptoGroupId")){conversations(actor);g=conversations.get(group);}if(g==null||!epochGroup(g)||!g.has("cryptoGroupId"))throw new IllegalStateException("Nhóm không có yêu cầu bảo mật này.");return g.get("cryptoGroupId").getAsString();}
    public List<Long> pendingGroupLeaves(long group,long actor){actor(actor);JsonObject result=crypto(()->ClientRuntime.groupKeysForSession(session).leaveRequests());if(result.getAsJsonArray("requests").isEmpty())return List.of();String id=encryptedGroupId(group,actor);List<Long> users=new ArrayList<>();for(var value:result.getAsJsonArray("requests")){var r=value.getAsJsonObject();if(r.get("groupId").getAsString().equals(id))users.add(r.get("leavingId").getAsLong());}return List.copyOf(users);}
    public void approveGroupLeave(long group,long actor,long user){String id=encryptedGroupId(group,actor);crypto(()->ClientRuntime.groupKeysForSession(session).rotate(id,"LEAVE",user));}
}
