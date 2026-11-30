package vn.chat.server.handler.friend;

import com.google.gson.*;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.friend.FriendRepository;
import vn.chat.server.handler.auth.*;
import vn.chat.server.net.RequestContext;
import org.hibernate.Session;
import vn.chat.server.dao.account.AccountRepository;
import vn.chat.common.enums.AccountStatus;
import java.util.function.*;

/** U05/U07: đọc dữ liệu thật, chỉ lấy actor từ phiên đã xác thực. */
public final class FriendService {
    private final LoginService login;
    private final FriendRepository dao=new FriendRepository();
    private final AccountRepository accounts=new AccountRepository();
    private BiConsumer<Long,String> events=(id,event)->{};
    public FriendService(LoginService login){this.login=login;}
    public void events(BiConsumer<Long,String> sink){events=sink;}
    private void changed(long actor,long target,String event){events.accept(actor,"FRIEND_UPDATED");events.accept(target,event);}
    private <T>T pair(long actor,long target,Function<Session,T> action){
        if(actor==target)throw new BusinessError("INVALID_REQUEST","Không thể chọn chính mình.");
        return HibernateUtil.inTransaction(s->{
            var first=accounts.locked(s,Math.min(actor,target));var second=accounts.locked(s,Math.max(actor,target));
            if(first==null||second==null)throw new BusinessError("NOT_FOUND","Người dùng không tồn tại.");
            LoginService.requireActive(actor==first.id?first:second);
            return action.apply(s);
        });
    }
    public static long id(JsonObject payload,String key){
        try{var value=payload.get(key);if(value==null||!value.isJsonPrimitive()||!value.getAsString().matches("[1-9][0-9]{0,18}"))throw new IllegalArgumentException();
            return Long.parseLong(value.getAsString());
        }catch(RuntimeException e){throw new BusinessError("INVALID_REQUEST","ID không hợp lệ.");}
    }
    public JsonObject requests(RequestContext ctx,JsonObject payload){long actor=login.current(ctx).id;int offset=offset(payload);return HibernateUtil.inTransaction(s->dao.requests(s,actor,offset));}
    public JsonObject send(RequestContext ctx,JsonObject payload){
        long actor=login.current(ctx).id,target=id(payload,"targetId");
        JsonObject result=pair(actor,target,s->{
            if(s.find(vn.chat.server.entity.AccountEntity.class,target).status!=AccountStatus.ACTIVE)
                throw new BusinessError("UNAVAILABLE","Người dùng hiện không thể nhận lời mời.");
            if(dao.blocked(s,actor,target)||dao.friends(s,actor,target)||dao.scalar(s,"SELECT count(*) FROM friend_requests WHERE status='PENDING' AND ((sender_id=:a AND receiver_id=:b) OR (sender_id=:b AND receiver_id=:a))",actor,target)>0)
                throw new BusinessError("CONFLICT","Quan hệ hiện tại không cho phép gửi lời mời.");
            s.createNativeMutationQuery("INSERT INTO friend_requests(sender_id,receiver_id) VALUES(:a,:b)").setParameter("a",actor).setParameter("b",target).executeUpdate();
            return dao.requests(s,actor);
        });changed(actor,target,"FRIEND_REQUEST_RECEIVED");return result;
    }
    public JsonObject respond(RequestContext ctx,JsonObject payload,boolean cancel){
        long actor=login.current(ctx).id,requestId=id(payload,"requestId");
        boolean accept=false;
        if(!cancel){var value=payload.get("accept");if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isBoolean())throw new BusinessError("INVALID_REQUEST","Thiếu lựa chọn chấp nhận/từ chối.");accept=value.getAsBoolean();}
        Object[] initial=HibernateUtil.inTransaction(s->dao.request(s,requestId));
        if(initial==null)throw stale();
        long sender=((Number)initial[1]).longValue(),receiver=((Number)initial[2]).longValue();
        if(actor!=(cancel?sender:receiver))throw new BusinessError("FORBIDDEN","Bạn không có quyền xử lý lời mời này.");
        long target=actor==sender?receiver:sender;final boolean accepted=accept;
        JsonObject result=pair(actor,target,s->{
            Object[] current=dao.request(s,requestId);
            if(current==null||!"PENDING".equals(current[3]))throw stale();
            if(dao.blocked(s,actor,target)||s.find(vn.chat.server.entity.AccountEntity.class,target).status!=AccountStatus.ACTIVE)throw stale();
            if(cancel)s.createNativeMutationQuery("DELETE FROM friend_requests WHERE id=:id").setParameter("id",requestId).executeUpdate();
            else {
                if(accepted)s.createNativeMutationQuery("INSERT INTO friendships(user1_id,user2_id) VALUES(least(:a,:b),greatest(:a,:b)) ON CONFLICT DO NOTHING").setParameter("a",actor).setParameter("b",target).executeUpdate();
                s.createNativeMutationQuery("UPDATE friend_requests SET status=:status WHERE id=:id").setParameter("status",accepted?"ACCEPTED":"REJECTED").setParameter("id",requestId).executeUpdate();
            }
            return dao.requests(s,actor);
        });changed(actor,target,"FRIEND_UPDATED");return result;
    }
    private static BusinessError stale(){return new BusinessError("CONFLICT","Lời mời không còn khả dụng. Vui lòng tải lại.");}
    public JsonObject relationship(RequestContext ctx,JsonObject payload,String command){
        long actor=login.current(ctx).id,target=id(payload,"targetId");
        JsonObject result=pair(actor,target,s->{
            if("USER_UNBLOCK".equals(command)){
                s.createNativeMutationQuery("DELETE FROM blocks WHERE blocker_id=:a AND blocked_id=:b").setParameter("a",actor).setParameter("b",target).executeUpdate();
            }else{
                int removed=s.createNativeMutationQuery("DELETE FROM friendships WHERE user1_id=least(:a,:b) AND user2_id=greatest(:a,:b)").setParameter("a",actor).setParameter("b",target).executeUpdate();
                if("FRIEND_REMOVE".equals(command)&&removed==0)throw new BusinessError("CONFLICT","Quan hệ bạn bè không còn khả dụng.");
                if("USER_BLOCK".equals(command)){
                    s.createNativeMutationQuery("INSERT INTO blocks(blocker_id,blocked_id) VALUES(:a,:b) ON CONFLICT DO NOTHING").setParameter("a",actor).setParameter("b",target).executeUpdate();
                    s.createNativeMutationQuery("DELETE FROM friend_requests WHERE status='PENDING' AND ((sender_id=:a AND receiver_id=:b) OR (sender_id=:b AND receiver_id=:a))").setParameter("a",actor).setParameter("b",target).executeUpdate();
                }
            }
            return dao.snapshot(s,actor);
        });changed(actor,target,"FRIEND_UPDATED");return result;
    }
    public JsonObject list(RequestContext ctx,JsonObject payload){
        long actor=login.current(ctx).id;
        int offset=offset(payload);return HibernateUtil.inTransaction(s->dao.snapshot(s,actor,offset));
    }
    private static int offset(JsonObject payload){
        if(!payload.has("offset"))return 0;
        try{if(!payload.get("offset").isJsonPrimitive())throw new IllegalArgumentException();String value=payload.get("offset").getAsString();if(!value.matches("0|[1-9][0-9]{0,6}"))throw new IllegalArgumentException();return Integer.parseInt(value);}
        catch(RuntimeException e){throw new BusinessError("INVALID_REQUEST","Offset không hợp lệ.");}
    }
    public JsonObject search(RequestContext ctx,JsonObject payload){
        long actor=login.current(ctx).id;
        int offset=offset(payload);
        String term=AccountRules.required(payload,"keyword",100);
        boolean email=term.contains("@");
        if(email&&!term.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))
            throw new BusinessError("INVALID_REQUEST","Email chưa đúng định dạng.");
        String pattern=term.replace("!","!!").replace("%","!%").replace("_","!_");
        return HibernateUtil.inTransaction(s->{
            var users=s.createNativeQuery("SELECT u.* FROM users u WHERE u.id<>:actor AND u.status='ACTIVE' AND "+FriendRepository.VISIBLE+
                    (email?" AND lower(u.email)=lower(:term)":" AND lower(u.username) LIKE lower(:term) ESCAPE '!'")+" ORDER BY lower(u.username),u.id",vn.chat.server.entity.AccountEntity.class)
                    .setParameter("actor",actor).setParameter("term",email?term:"%"+pattern+"%").setFirstResult(Math.min(offset,50)).setMaxResults(offset>=50?0:Math.min(4,50-offset)).getResultList();
            boolean more=users.size()>FriendRepository.PAGE_SIZE;
            users=users.stream().limit(FriendRepository.PAGE_SIZE).toList();
            JsonArray results=new JsonArray();
            for(var user:users){
                var pending=s.createNativeQuery("SELECT id,sender_id FROM friend_requests WHERE status='PENDING' AND ((sender_id=:a AND receiver_id=:b) OR (sender_id=:b AND receiver_id=:a))",Object[].class)
                        .setParameter("a",actor).setParameter("b",user.id).getResultList();
                String relation=dao.friends(s,actor,user.id)?"FRIEND":pending.isEmpty()?"NONE":((Number)pending.get(0)[1]).longValue()==actor?"SENT":"RECEIVED";
                JsonObject entry=new JsonObject();entry.add("person",dao.person(user));entry.addProperty("relation",relation);
                entry.addProperty("requestId",pending.isEmpty()?-1:((Number)pending.get(0)[0]).longValue());results.add(entry);
            }
            JsonObject result=new JsonObject();result.add("results",results);result.addProperty("nextOffset",more?offset+FriendRepository.PAGE_SIZE:-1);return result;
        });
    }
}
