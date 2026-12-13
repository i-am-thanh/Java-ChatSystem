package vn.chat.server.dao.chat;

import com.google.gson.*;
import java.sql.*;
import java.time.*;
import java.util.*;

/** Read-only U10 projections. No plaintext indexes, no queries against encrypted groups. */
public final class MessageSearchRepository {
    private final boolean epochTables;
    private MessageSearchRepository(boolean epochTables){this.epochTables=epochTables;}
    public static MessageSearchRepository forConnection(Connection c)throws SQLException{
        try(var s=c.createStatement();var r=s.executeQuery("SELECT to_regclass('e2ee_groups') IS NOT NULL")){
            r.next();return new MessageSearchRepository(r.getBoolean(1));
        }
    }
    public boolean encrypted(Connection c,long conversation)throws SQLException{
        if(!epochTables)return false;
        try(var s=c.prepareStatement("SELECT 1 FROM e2ee_groups WHERE conversation_id=?")){
            s.setLong(1,conversation);try(var r=s.executeQuery()){return r.next();}
        }
    }
    private String visible(){
        return VISIBLE.replace("AND NOT c.is_encrypted",epochTables?"AND NOT EXISTS (SELECT 1 FROM e2ee_groups eg WHERE eg.conversation_id=c.id)":"");
    }
    public record Filters(long conversation,String keyword,long sender,LocalDate from,LocalDate to) {}
    private static final ZoneId VN=ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String VISIBLE="""
        FROM messages m JOIN conversations c ON c.id=m.conversation_id
        JOIN conversation_members cm ON cm.conversation_id=c.id
        JOIN users u ON u.id=m.sender_id
        WHERE cm.user_id=? AND cm.left_at IS NULL AND NOT c.is_encrypted
        AND (cm.cleared_before IS NULL OR m.created_at>cm.cleared_before)
        AND NOT EXISTS(SELECT 1 FROM message_deletions d WHERE d.message_id=m.id AND d.user_id=cm.user_id)
        """;
    private static final String SELECT="""
        SELECT m.id,m.conversation_id,m.sender_id,coalesce(nullif(u.full_name,''),u.username),
        CASE WHEN m.recalled_at IS NULL THEN m.content ELSE 'Tin nhắn đã được thu hồi' END,
        m.recalled_at IS NOT NULL,m.created_at,
        CASE WHEN c.type='GROUP' THEN coalesce(c.name,'') ELSE coalesce((SELECT coalesce(nullif(p.full_name,''),p.username)
            FROM conversation_members peer JOIN users p ON p.id=peer.user_id
            WHERE peer.conversation_id=c.id AND peer.user_id<>cm.user_id AND peer.left_at IS NULL ORDER BY peer.user_id LIMIT 1),'DIRECT') END
        """;
    private String filter(Filters f,List<Object> args){
        String sql=" AND m.recalled_at IS NULL";
        if(f.conversation>0){sql+=" AND c.id=?";args.add(f.conversation);}
        if(f.sender>0){sql+=" AND m.sender_id=?";args.add(f.sender);}
        if(f.from!=null){sql+=" AND m.created_at>=?";args.add(f.from.atStartOfDay(VN).toOffsetDateTime());}
        if(f.to!=null){sql+=" AND m.created_at<?";args.add(f.to.plusDays(1).atStartOfDay(VN).toOffsetDateTime());}
        return sql;
    }
    private PreparedStatement statement(Connection c,String sql,List<Object> args)throws SQLException{
        var s=c.prepareStatement(sql);for(int i=0;i<args.size();i++)s.setObject(i+1,args.get(i));return s;
    }
    public List<Long> ids(Connection c,long actor,Filters f,boolean senders)throws SQLException{
        var args=new ArrayList<Object>();args.add(actor);String where=visible()+filter(f,args);
        // DB locales (notably Windows/C) differ on Vietnamese upper/lower. Fold in Java;
        // only authorized plaintext rows are scanned and only IDs enter the cursor cache.
        String sql=senders?"SELECT m.sender_id,m.content "+where+" ORDER BY m.sender_id":"SELECT m.id,m.content "+where+" ORDER BY m.created_at DESC,m.id DESC";
        Set<Long> ids=new LinkedHashSet<>();try(var s=statement(c,sql,args);var r=s.executeQuery()){while(r.next())if(matches(r.getString(2),f.keyword))ids.add(r.getLong(1));}return List.copyOf(ids);
    }
    public JsonObject searchItem(Connection c,long actor,Filters f,long id,boolean sender)throws SQLException{
        var args=new ArrayList<Object>();args.add(actor);String where=visible()+filter(f,args)+(sender?" AND m.sender_id=?":" AND m.id=?");args.add(id);
        String sql=sender?"SELECT u.id,coalesce(nullif(u.full_name,''),u.username),u.username,u.status,m.content "+where:SELECT+where;
        try(var s=statement(c,sql,args);var r=s.executeQuery()){
            while(r.next()){
                if(!matches(r.getString(5),f.keyword))continue;
                if(!sender)return message(r,true);
                var p=new JsonObject();p.addProperty("id",r.getLong(1));p.addProperty("name",r.getString(2));p.addProperty("username",r.getString(3));p.addProperty("status",r.getString(4));return p;
            }return null;
        }
    }
    /** One round trip for a search snapshot or a whole page, never one query per hit. */
    public List<JsonObject> searchRows(Connection c,long actor,Filters f,List<Long> ids,boolean senders)throws SQLException{
        if(ids!=null&&ids.isEmpty())return List.of();
        var args=new ArrayList<Object>();args.add(actor);String where=visible()+filter(f,args);
        if(ids!=null){where+=" AND "+(senders?"m.sender_id":"m.id")+"=ANY(?::bigint[])";
            args.add("{"+String.join(",",ids.stream().map(String::valueOf).toList())+"}");}
        String sql=senders?"SELECT u.id,coalesce(nullif(u.full_name,''),u.username),u.username,u.status,m.content "+where+" ORDER BY u.id":SELECT+where+" ORDER BY m.created_at DESC,m.id DESC";
        Map<Long,JsonObject> rows=new LinkedHashMap<>();
        try(var s=statement(c,sql,args);var r=s.executeQuery()){
            while(r.next()){
                if(!matches(r.getString(5),f.keyword))continue;
                JsonObject row;
                if(senders){row=new JsonObject();row.addProperty("id",r.getLong(1));row.addProperty("name",r.getString(2));row.addProperty("username",r.getString(3));row.addProperty("status",r.getString(4));}
                else row=message(r,true);
                rows.putIfAbsent(r.getLong(1),row);
            }
        }
        return List.copyOf(rows.values());
    }
    private static boolean matches(String content,String keyword){return keyword.isEmpty()||content.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT));}
    public JsonObject focus(Connection c,long actor,long conversation,long id)throws SQLException{
        return searchItem(c,actor,new Filters(conversation,"",0,null,null),id,false);
    }
    public List<JsonObject> around(Connection c,long actor,long conversation,OffsetDateTime time,long id,boolean after,int limit)throws SQLException{
        var args=new ArrayList<Object>(List.of(actor,conversation,time,id,limit));
        String sql=SELECT+visible()+" AND c.id=? AND (m.created_at,m.id)"+(after?">":"<")+"(?,?) ORDER BY m.created_at "+(after?"ASC":"DESC")+",m.id "+(after?"ASC":"DESC")+" LIMIT ?";
        List<JsonObject> result=new ArrayList<>();try(var s=statement(c,sql,args);var r=s.executeQuery()){while(r.next())result.add(message(r,false));}return result;
    }
    private JsonObject message(ResultSet r,boolean title)throws SQLException{
        var m=new JsonObject();m.addProperty("id",r.getLong(1));m.addProperty("conversationId",r.getLong(2));m.addProperty("senderId",r.getLong(3));m.addProperty("senderName",r.getString(4));m.addProperty("content",r.getString(5));m.addProperty("recalled",r.getBoolean(6));m.addProperty("createdAt",r.getObject(7,OffsetDateTime.class).toString());if(title)m.addProperty("conversationTitle",r.getString(8));return m;
    }
}
