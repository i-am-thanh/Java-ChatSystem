package vn.chat.server.dao.friend;

import com.google.gson.*;
import org.hibernate.Session;
import vn.chat.common.enums.AccountStatus;
import vn.chat.server.entity.AccountEntity;
import java.util.*;

/** Truy vấn social qua Hibernate; tham số luôn được bind, không ghép dữ liệu người dùng vào SQL. */
public final class FriendRepository {
    public static final String VISIBLE = " NOT EXISTS (SELECT 1 FROM blocks b WHERE (b.blocker_id=:actor AND b.blocked_id=u.id) OR (b.blocked_id=:actor AND b.blocker_id=u.id)) ";
    public List<AccountEntity> users(Session s, long actor, String condition) {
        return s.createNativeQuery("SELECT u.* FROM users u WHERE "+condition+" ORDER BY lower(u.full_name),u.id", AccountEntity.class)
                .setParameter("actor",actor).getResultList();
    }
    public boolean blocked(Session s,long a,long b) {
        return scalar(s,"SELECT count(*) FROM blocks WHERE (blocker_id=:a AND blocked_id=:b) OR (blocker_id=:b AND blocked_id=:a)",a,b)>0;
    }
    public boolean friends(Session s,long a,long b) {
        return scalar(s,"SELECT count(*) FROM friendships WHERE user1_id=least(:a,:b) AND user2_id=greatest(:a,:b)",a,b)>0;
    }
    public long scalar(Session s,String sql,long a,long b) {
        return ((Number)s.createNativeQuery(sql,Object.class).setParameter("a",a).setParameter("b",b).getSingleResult()).longValue();
    }
    public JsonObject person(AccountEntity u) {
        JsonObject p=new JsonObject();p.addProperty("id",u.id);p.addProperty("name",u.fullName);
        p.addProperty("username",u.username);p.addProperty("online",u.online&&u.status==AccountStatus.ACTIVE);return p;
    }
    public JsonArray people(List<AccountEntity> users) { JsonArray result=new JsonArray();users.forEach(u->result.add(person(u)));return result; }
    public JsonObject snapshot(Session s,long actor) {
        JsonObject result=new JsonObject();
        result.add("friends",people(users(s,actor,"u.id IN (SELECT CASE WHEN user1_id=:actor THEN user2_id ELSE user1_id END FROM friendships WHERE user1_id=:actor OR user2_id=:actor) AND "+VISIBLE)));
        result.add("blocked",people(users(s,actor,"u.id IN (SELECT blocked_id FROM blocks WHERE blocker_id=:actor)")));
        long incoming=((Number)s.createNativeQuery("SELECT count(*) FROM friend_requests r JOIN users u ON u.id=r.sender_id WHERE r.receiver_id=:actor AND r.status='PENDING' AND "+VISIBLE,Object.class).setParameter("actor",actor).getSingleResult()).longValue();
        result.addProperty("incoming",incoming);return result;
    }
    public Object[] request(Session s,long id) {
        return s.createNativeQuery("SELECT id,sender_id,receiver_id,status FROM friend_requests WHERE id=:id",Object[].class)
                .setParameter("id",id).uniqueResult();
    }
    public JsonObject requests(Session s,long actor) {
        JsonObject result=new JsonObject();
        for(boolean received:new boolean[]{true,false}){
            JsonArray list=new JsonArray();
            var rows=s.createNativeQuery("SELECT r.id,u.id,to_char(r.created_at AT TIME ZONE 'Asia/Ho_Chi_Minh','YYYY-MM-DD\"T\"HH24:MI:SS.US') FROM friend_requests r JOIN users u ON u.id=r."+
                    (received?"sender_id":"receiver_id")+" WHERE r."+(received?"receiver_id":"sender_id")+"=:actor AND r.status='PENDING' AND "+VISIBLE+" ORDER BY r.created_at DESC,r.id",Object[].class)
                    .setParameter("actor",actor).getResultList();
            for(Object[] row:rows){JsonObject invite=new JsonObject();invite.addProperty("id",(Number)row[0]);
                invite.add("person",person(s.find(AccountEntity.class,((Number)row[1]).longValue())));invite.addProperty("createdAt",row[2].toString());list.add(invite);}
            result.add(received?"received":"sent",list);
        }
        return result;
    }
}
