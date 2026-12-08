package vn.chat.server.dao.group;

import com.google.gson.*;
import java.sql.*;
import java.time.OffsetDateTime;
import java.util.*;

/** TV2 group projections and writes; caller owns the Hibernate transaction and parent row lock. */
public final class GroupRepository {
    public record Group(long id,String name,boolean encrypted,OffsetDateTime createdAt,OffsetDateTime updatedAt) { }
    public record Member(long id,String username,String name,String role,String status) { }
    public record Event(long id,OffsetDateTime createdAt,JsonObject data) { }
    public Group group(Connection c,long id) throws SQLException {
        try(var s=c.prepareStatement("SELECT name,is_encrypted,created_at,updated_at FROM conversations WHERE id=? AND type='GROUP'")){
            s.setLong(1,id);try(var r=s.executeQuery()){return r.next()?new Group(id,r.getString(1),r.getBoolean(2),r.getObject(3,OffsetDateTime.class),r.getObject(4,OffsetDateTime.class)):null;}
        }
    }
    public List<Member> members(Connection c,long group) throws SQLException {
        try(var s=c.prepareStatement("SELECT u.id,u.username,coalesce(nullif(u.full_name,''),u.username),m.role,u.status FROM conversation_members m JOIN users u ON u.id=m.user_id WHERE m.conversation_id=? AND m.left_at IS NULL ORDER BY u.id")){
            s.setLong(1,group);try(var r=s.executeQuery()){List<Member> result=new ArrayList<>();while(r.next())result.add(new Member(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)));return result;}
        }
    }
    public long create(Connection c,String name) throws SQLException {
        try(var s=c.prepareStatement("INSERT INTO conversations(name,type,is_encrypted) VALUES (?,'GROUP',false) RETURNING id")){
            s.setString(1,name);try(var r=s.executeQuery()){r.next();return r.getLong(1);}
        }
    }
    public void add(Connection c,long group,long user,String role) throws SQLException {
        // Reactivate the same membership; preserve joined_at, cleared_before, deletions and old receipts.
        execute(c,"INSERT INTO conversation_members(conversation_id,user_id,role) VALUES (?,?,?) ON CONFLICT (conversation_id,user_id) DO UPDATE SET left_at=NULL,role=excluded.role",group,user,role);
    }
    public void role(Connection c,long group,long user,String role) throws SQLException {
        execute(c,"UPDATE conversation_members SET role=? WHERE conversation_id=? AND user_id=? AND left_at IS NULL",role,group,user);
    }
    public void leave(Connection c,long group,long user) throws SQLException {
        execute(c,"UPDATE conversation_members SET left_at=clock_timestamp(),role='MEMBER' WHERE conversation_id=? AND user_id=? AND left_at IS NULL",group,user);
    }
    public void rename(Connection c,long group,String name) throws SQLException {execute(c,"UPDATE conversations SET name=? WHERE id=?",name,group);}
    private void execute(Connection c,String sql,Object... args) throws SQLException {
        try(var s=c.prepareStatement(sql)){for(int i=0;i<args.length;i++)s.setObject(i+1,args[i]);s.executeUpdate();}
    }
    public JsonObject event(Connection c,long group,long actor,Long target,String type,String content) throws SQLException {
        long id;OffsetDateTime time;
        try(var s=c.prepareStatement("INSERT INTO group_events(conversation_id,actor_id,target_id,event_type,content,created_at) VALUES (?,?,?,?,?,greatest(clock_timestamp(),(SELECT max(cleared_before)+interval '1 microsecond' FROM conversation_members WHERE conversation_id=?))) RETURNING id,created_at")){
            s.setLong(1,group);s.setLong(2,actor);s.setObject(3,target);s.setString(4,type);s.setString(5,content);s.setLong(6,group);
            try(var r=s.executeQuery()){r.next();id=r.getLong(1);time=r.getObject(2,OffsetDateTime.class);}
        }
        execute(c,"UPDATE conversations SET updated_at=greatest(updated_at,?) WHERE id=?",time,group);
        JsonObject result=new JsonObject();result.addProperty("conversationId",group);result.addProperty("eventId",id);result.addProperty("eventType",type);
        if(target==null)result.add("targetId",JsonNull.INSTANCE);else result.addProperty("targetId",target);return result;
    }
    public List<Event> events(Connection c,long group,long actor,OffsetDateTime before,long beforeId,int limit) throws SQLException {
        String sql="""
                SELECT g.id,g.actor_id,g.target_id,g.event_type,g.content,g.created_at FROM group_events g
                JOIN conversation_members m ON m.conversation_id=g.conversation_id
                WHERE g.conversation_id=? AND m.user_id=? AND m.left_at IS NULL
                AND (m.cleared_before IS NULL OR g.created_at>m.cleared_before)
                """+(before==null?"":" AND (g.created_at,g.id)<(?,?)")+" ORDER BY g.created_at DESC,g.id DESC LIMIT ?";
        try(var s=c.prepareStatement(sql)){
            int index=1;s.setLong(index++,group);s.setLong(index++,actor);
            if(before!=null){s.setObject(index++,before);s.setLong(index++,beforeId);}s.setInt(index,limit);
            try(var r=s.executeQuery()){List<Event> result=new ArrayList<>();while(r.next()){
                JsonObject event=new JsonObject();long id=r.getLong(1);OffsetDateTime time=r.getObject(6,OffsetDateTime.class);
                event.addProperty("id",id);event.addProperty("conversationId",group);
                for(int column=2;column<=3;column++){String key=column==2?"actorId":"targetId";Object value=r.getObject(column);if(value==null)event.add(key,JsonNull.INSTANCE);else event.addProperty(key,(Number)value);}
                event.addProperty("eventType",r.getString(4));event.addProperty("content",r.getString(5));event.addProperty("createdAt",time.toString());
                result.add(new Event(id,time,event));
            }return result;}
        }
    }
}
