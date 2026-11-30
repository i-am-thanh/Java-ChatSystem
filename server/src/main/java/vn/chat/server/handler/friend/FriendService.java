package vn.chat.server.handler.friend;

import com.google.gson.*;
import vn.chat.server.config.HibernateUtil;
import vn.chat.server.dao.friend.FriendRepository;
import vn.chat.server.handler.auth.*;
import vn.chat.server.net.RequestContext;

/** U05/U07: đọc dữ liệu thật, chỉ lấy actor từ phiên đã xác thực. */
public final class FriendService {
    private final LoginService login;
    private final FriendRepository dao=new FriendRepository();
    public FriendService(LoginService login){this.login=login;}
    public JsonObject list(RequestContext ctx){
        long actor=login.current(ctx).id;
        return HibernateUtil.inTransaction(s->dao.snapshot(s,actor));
    }
    public JsonObject search(RequestContext ctx,JsonObject payload){
        long actor=login.current(ctx).id;
        String term=AccountRules.required(payload,"keyword",100);
        boolean email=term.contains("@");
        if(email&&!term.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))
            throw new BusinessError("INVALID_REQUEST","Email chưa đúng định dạng.");
        String pattern=term.replace("!","!!").replace("%","!%").replace("_","!_");
        return HibernateUtil.inTransaction(s->{
            var users=s.createNativeQuery("SELECT u.* FROM users u WHERE u.id<>:actor AND u.status='ACTIVE' AND "+FriendRepository.VISIBLE+
                    (email?" AND lower(u.email)=lower(:term)":" AND lower(u.username) LIKE lower(:term) ESCAPE '!'")+" ORDER BY lower(u.username),u.id",vn.chat.server.entity.AccountEntity.class)
                    .setParameter("actor",actor).setParameter("term",email?term:"%"+pattern+"%").setMaxResults(50).getResultList();
            JsonArray results=new JsonArray();
            for(var user:users){
                var pending=s.createNativeQuery("SELECT id,sender_id FROM friend_requests WHERE status='PENDING' AND ((sender_id=:a AND receiver_id=:b) OR (sender_id=:b AND receiver_id=:a))",Object[].class)
                        .setParameter("a",actor).setParameter("b",user.id).getResultList();
                String relation=dao.friends(s,actor,user.id)?"FRIEND":pending.isEmpty()?"NONE":((Number)pending.get(0)[1]).longValue()==actor?"SENT":"RECEIVED";
                JsonObject entry=new JsonObject();entry.add("person",dao.person(user));entry.addProperty("relation",relation);
                entry.addProperty("requestId",pending.isEmpty()?-1:((Number)pending.get(0)[0]).longValue());results.add(entry);
            }
            JsonObject result=new JsonObject();result.add("results",results);return result;
        });
    }
}
