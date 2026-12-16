package vn.chat.server.dao.chat;

import java.sql.*;
import java.time.OffsetDateTime;
import java.util.*;

/** TV2 SQL projections on the connection owned by the current Hibernate transaction. */
public final class ChatReadRepository {
    /** One PostgreSQL round trip for all list projections; no per-conversation JDBC requests. */
    public List<com.google.gson.JsonObject> conversationSummaries(Connection c,long actor)throws SQLException{
        boolean crypto;try(var s=c.createStatement();var r=s.executeQuery("SELECT to_regclass('public.e2ee_groups') IS NOT NULL")){r.next();crypto=r.getBoolean(1);}
        String epoch=crypto?"LEFT JOIN e2ee_groups eg ON eg.conversation_id=c.id":"LEFT JOIN (SELECT NULL::bigint conversation_id,NULL::uuid group_id) eg ON false";
        return query(c,"""
            SELECT c.id,c.type,c.name,c.is_encrypted,cm.cleared_before,
              members.total,peer.id peer_id,coalesce(nullif(peer.full_name,''),peer.username) peer_name,peer.status,peer.is_online,
              EXISTS(SELECT 1 FROM friendships f WHERE f.user1_id=least(cm.user_id,peer.id) AND f.user2_id=greatest(cm.user_id,peer.id)) friends,
              EXISTS(SELECT 1 FROM blocks b WHERE (b.blocker_id=cm.user_id AND b.blocked_id=peer.id) OR (b.blocker_id=peer.id AND b.blocked_id=cm.user_id)) blocked,
              EXISTS(SELECT 1 FROM blocks b WHERE b.blocker_id=cm.user_id AND b.blocked_id=peer.id) own_block,
              coalesce(activity.preview,'Chưa có tin nhắn') preview,coalesce(activity.created_at,c.created_at) activity_at,
              (SELECT count(*) FROM messages m JOIN message_receipts r ON r.message_id=m.id AND r.recipient_id=cm.user_id AND r.read_at IS NULL
               WHERE m.conversation_id=c.id AND (cm.cleared_before IS NULL OR m.created_at>cm.cleared_before)
               AND NOT EXISTS(SELECT 1 FROM message_deletions d WHERE d.message_id=m.id AND d.user_id=cm.user_id)) unread,
              eg.group_id::text crypto_id
            FROM conversation_members cm JOIN conversations c ON c.id=cm.conversation_id
            LEFT JOIN LATERAL (SELECT count(*) total,min(user_id) FILTER(WHERE user_id<>cm.user_id) peer_id
                FROM conversation_members WHERE conversation_id=c.id AND left_at IS NULL) members ON true
            LEFT JOIN users peer ON c.type='DIRECT' AND peer.id=members.peer_id
            """+epoch+" "+"""
            LEFT JOIN LATERAL (
              SELECT preview,created_at FROM (
                SELECT left(CASE WHEN m.recalled_at IS NULL THEN m.content ELSE 'Tin nhắn đã được thu hồi' END,200) preview,m.created_at,m.id,0 kind
                FROM messages m WHERE m.conversation_id=c.id AND (cm.cleared_before IS NULL OR m.created_at>cm.cleared_before)
                AND NOT EXISTS(SELECT 1 FROM message_deletions d WHERE d.message_id=m.id AND d.user_id=cm.user_id)
                UNION ALL SELECT left(g.content,200),g.created_at,g.id,1 FROM group_events g WHERE g.conversation_id=c.id
                AND (cm.cleared_before IS NULL OR g.created_at>cm.cleared_before)
              ) a ORDER BY created_at DESC,kind DESC,id DESC LIMIT 1
            ) activity ON true WHERE cm.user_id=? AND cm.left_at IS NULL
            AND (c.type<>'DIRECT' OR EXISTS(SELECT 1 FROM messages ever WHERE ever.conversation_id=c.id))
            ORDER BY activity_at DESC,c.id DESC
            """,r->{
            var j=new com.google.gson.JsonObject();boolean direct=r.getString("type").equals("DIRECT"),hasPeer=r.getObject("peer_id")!=null;
            boolean allowed=!direct||r.getLong("total")==2&&hasPeer&&"ACTIVE".equals(r.getString("status"))&&r.getBoolean("friends")&&!r.getBoolean("blocked");
            String state=!direct?"READY":r.getBoolean("own_block")?"BLOCKED":r.getBoolean("blocked")?"BLOCKED_BY_PEER":!hasPeer||r.getLong("total")!=2||!"ACTIVE".equals(r.getString("status"))?"UNAVAILABLE":!r.getBoolean("friends")?"NOT_FRIENDS":"READY";
            j.addProperty("id",r.getLong("id"));j.addProperty("type",r.getString("type"));
            j.addProperty("directState",state);
            j.addProperty("title",direct?(hasPeer?r.getString("peer_name"):"Tài khoản không còn khả dụng"):r.getString("name"));
            if(direct&&hasPeer)j.addProperty("peerId",r.getLong("peer_id"));else j.add("peerId",com.google.gson.JsonNull.INSTANCE);
            j.addProperty("online",direct&&hasPeer&&"ACTIVE".equals(r.getString("status"))&&r.getBoolean("is_online"));
            boolean encrypted=r.getBoolean("is_encrypted"),modern=encrypted&&r.getString("crypto_id")!=null;
            j.addProperty("encrypted",encrypted);j.addProperty("memberCount",r.getLong("total"));j.addProperty("cryptoMode",modern?"GROUP_EPOCH_V1":encrypted?"LEGACY_PLAINTEXT":"PLAINTEXT");
            if(modern)j.addProperty("cryptoGroupId",r.getString("crypto_id"));String preview=r.getString("preview");
            j.addProperty("preview",preview.startsWith(vn.chat.common.crypto.EpochCrypto.PREFIX)?"Tin nhắn mã hóa":preview);
            j.addProperty("lastActivity",r.getObject("activity_at",OffsetDateTime.class).toString());j.addProperty("unreadCount",r.getLong("unread"));
            var permission=new com.google.gson.JsonObject();permission.addProperty("allowed",allowed);permission.addProperty("reason",allowed?"":"Không thể gửi: tài khoản/quan hệ bạn bè/chặn hoặc membership DIRECT không hợp lệ.");j.add("sendPermission",permission);return j;
        },actor);
    }
    public record Account(long id, String name, boolean online, String status) { }
    public record Message(long id, long conversationId, long senderId, String senderName,
                          String content, boolean recalled, OffsetDateTime createdAt) { }
    public record Conversation(long id, String type, String name, boolean encrypted, OffsetDateTime createdAt) { }
    @FunctionalInterface private interface Mapper<T> { T read(ResultSet row) throws SQLException; }

    private <T> List<T> query(Connection c, String sql, Mapper<T> mapper, Object... args) throws SQLException {
        try (PreparedStatement statement = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
            try (ResultSet rows = statement.executeQuery()) {
                List<T> result = new ArrayList<>();
                while (rows.next()) result.add(mapper.read(rows));
                return result;
            }
        }
    }
    public Account account(Connection c, long id, boolean lock) throws SQLException {
        var rows = query(c, "SELECT id,coalesce(nullif(full_name,''),username),is_online,status FROM users WHERE id=?"
                + (lock ? " FOR UPDATE" : ""), r -> new Account(r.getLong(1),r.getString(2),r.getBoolean(3),r.getString(4)),id);
        return rows.isEmpty() ? null : rows.get(0);
    }
    public boolean friends(Connection c, long a, long b) throws SQLException {
        return count(c,"SELECT count(*) FROM friendships WHERE user1_id=? AND user2_id=?",Math.min(a,b),Math.max(a,b))>0;
    }
    public boolean blocked(Connection c, long a, long b) throws SQLException {
        return count(c,"SELECT count(*) FROM blocks WHERE (blocker_id=? AND blocked_id=?) OR (blocker_id=? AND blocked_id=?)",a,b,b,a)>0;
    }
    public long count(Connection c, String sql, Object... args) throws SQLException {
        return query(c,sql,r -> r.getLong(1),args).get(0);
    }
    public List<Long> direct(Connection c, long a, long b) throws SQLException {
        return query(c,"""
                SELECT c.id FROM conversations c
                WHERE c.type='DIRECT'
                AND EXISTS (SELECT 1 FROM conversation_members m WHERE m.conversation_id=c.id AND m.user_id=?)
                AND EXISTS (SELECT 1 FROM conversation_members m WHERE m.conversation_id=c.id AND m.user_id=?)
                ORDER BY c.id
                """,r -> r.getLong(1),a,b);
    }
    public long createDirect(Connection c, long a, long b) throws SQLException {
        long id=query(c,"INSERT INTO conversations(type) VALUES ('DIRECT') RETURNING id",r -> r.getLong(1)).get(0);
        try (var statement=c.prepareStatement("INSERT INTO conversation_members(conversation_id,user_id) VALUES (?,?),(?,?)")) {
            statement.setLong(1,id); statement.setLong(2,a); statement.setLong(3,id); statement.setLong(4,b); statement.executeUpdate();
        }
        return id;
    }
    public Conversation conversation(Connection c, long id) throws SQLException {
        var rows=query(c,"SELECT id,type,name,is_encrypted,created_at FROM conversations WHERE id=?",
                r -> new Conversation(r.getLong(1),r.getString(2),r.getString(3),r.getBoolean(4),r.getObject(5,OffsetDateTime.class)),id);
        return rows.isEmpty()?null:rows.get(0);
    }
    /** Shared row lock prevents removal/clear-history until this read transaction completes. */
    public boolean member(Connection c, long conversation, long actor) throws SQLException {
        return !query(c,"SELECT id FROM conversation_members WHERE conversation_id=? AND user_id=? AND left_at IS NULL FOR SHARE",
                r -> r.getLong(1),conversation,actor).isEmpty();
    }
    public List<Long> members(Connection c,long conversation) throws SQLException {
        return query(c,"SELECT user_id FROM conversation_members WHERE conversation_id=? AND left_at IS NULL ORDER BY user_id",
                r -> r.getLong(1),conversation);
    }
    private static final String VISIBLE = """
            FROM messages m JOIN conversation_members cm ON cm.conversation_id=m.conversation_id
            WHERE cm.user_id=? AND cm.left_at IS NULL AND m.conversation_id=?
            AND (cm.cleared_before IS NULL OR m.created_at>cm.cleared_before)
            AND NOT EXISTS (SELECT 1 FROM message_deletions d WHERE d.message_id=m.id AND d.user_id=cm.user_id)
            """;
    public List<Message> messages(Connection c,long actor,long conversation,OffsetDateTime before,long beforeId,int limit) throws SQLException {
        String sql="""
                SELECT m.id,m.conversation_id,m.sender_id,
                (SELECT coalesce(nullif(u.full_name,''),u.username) FROM users u WHERE u.id=m.sender_id),
                CASE WHEN m.recalled_at IS NULL THEN m.content ELSE 'Tin nhắn đã được thu hồi' END,
                m.recalled_at IS NOT NULL,m.created_at
                """+VISIBLE;
        List<Object> args=new ArrayList<>(List.of(actor,conversation));
        if(before!=null){sql+=" AND (m.created_at,m.id)<(?,?)"; args.add(before);args.add(beforeId);}
        sql+=" ORDER BY m.created_at DESC,m.id DESC LIMIT ?";args.add(limit);
        return query(c,sql,r -> new Message(r.getLong(1),r.getLong(2),r.getLong(3),r.getString(4),r.getString(5),
                r.getBoolean(6),r.getObject(7,OffsetDateTime.class)),args.toArray());
    }
    public long unread(Connection c,long actor,long conversation) throws SQLException {
        return count(c,"SELECT count(*) "+VISIBLE+" AND EXISTS (SELECT 1 FROM message_receipts r WHERE r.message_id=m.id AND r.recipient_id=cm.user_id AND r.read_at IS NULL)",actor,conversation);
    }
    public boolean visibleOwnMessage(Connection c,long actor,long conversation,long message)throws SQLException {
        return count(c,"SELECT count(*) "+VISIBLE+" AND m.id=? AND m.sender_id=?",actor,conversation,message,actor)>0;
    }
    /** One query for the visible sender-owned messages in a GUI window. */
    public List<com.google.gson.JsonObject> receiptBatch(Connection c,long actor,long conversation,List<Long> ids,long afterMessage,long afterRecipient,int limit)throws SQLException {
        String placeholders=String.join(",",Collections.nCopies(ids.size(),"?"));
        List<Object> args=new ArrayList<>(List.of(actor,conversation,actor));args.addAll(ids);
        args.add(afterMessage);args.add(afterRecipient);args.add(limit);
        return query(c,"SELECT m.id,r.recipient_id,r.delivered_at,r.read_at,coalesce(nullif(recipient.full_name,''),recipient.username) "+VISIBLE.replace("WHERE cm.user_id", "JOIN message_receipts r ON r.message_id=m.id JOIN users recipient ON recipient.id=r.recipient_id WHERE cm.user_id")+
                " AND m.sender_id=? AND m.id IN ("+placeholders+") AND (m.id,r.recipient_id)>(?,?) ORDER BY m.id,r.recipient_id LIMIT ?",r->{
            var row=new com.google.gson.JsonObject();row.addProperty("messageId",r.getLong(1));row.addProperty("recipientId",r.getLong(2));
            row.addProperty("recipientName",r.getString(5));
            for(int i=3;i<=4;i++){var time=r.getObject(i,OffsetDateTime.class);if(time==null)row.add(i==3?"deliveredAt":"readAt",com.google.gson.JsonNull.INSTANCE);else row.addProperty(i==3?"deliveredAt":"readAt",time.toString());}
            return row;
        },args.toArray());
    }
    public List<com.google.gson.JsonObject> receipts(Connection c,long message,long after,int limit)throws SQLException {
        return query(c,"SELECT r.recipient_id,r.delivered_at,r.read_at,coalesce(nullif(u.full_name,''),u.username) FROM message_receipts r JOIN users u ON u.id=r.recipient_id WHERE r.message_id=? AND r.recipient_id>? ORDER BY r.recipient_id LIMIT ?",r->{
            var row=new com.google.gson.JsonObject();row.addProperty("messageId",message);row.addProperty("recipientId",r.getLong(1));
            row.addProperty("recipientName",r.getString(4));
            for(int i=2;i<=3;i++){var time=r.getObject(i,OffsetDateTime.class);if(time==null)row.add(i==2?"deliveredAt":"readAt",com.google.gson.JsonNull.INSTANCE);else row.addProperty(i==2?"deliveredAt":"readAt",time.toString());}
            return row;
        },message,after,limit);
    }
    public List<Message> pending(Connection c,long actor,OffsetDateTime after,long afterId,int limit) throws SQLException {
        String sql="""
                SELECT m.id,m.conversation_id,m.sender_id,coalesce(nullif(u.full_name,''),u.username),
                CASE WHEN m.recalled_at IS NULL THEN m.content ELSE 'Tin nhắn đã được thu hồi' END,
                m.recalled_at IS NOT NULL,m.created_at
                FROM messages m JOIN users u ON u.id=m.sender_id
                JOIN message_receipts r ON r.message_id=m.id
                JOIN conversation_members cm ON cm.conversation_id=m.conversation_id AND cm.user_id=r.recipient_id
                WHERE r.recipient_id=? AND r.delivered_at IS NULL AND cm.left_at IS NULL
                AND (cm.cleared_before IS NULL OR m.created_at>cm.cleared_before)
                AND NOT EXISTS (SELECT 1 FROM message_deletions d WHERE d.message_id=m.id AND d.user_id=r.recipient_id)
                """;
        List<Object> args=new ArrayList<>(List.of(actor));
        if(after!=null){sql+=" AND (m.created_at,m.id)>(?,?)";args.add(after);args.add(afterId);}
        sql+=" ORDER BY m.created_at,m.id LIMIT ?";args.add(limit);
        return query(c,sql,r->new Message(r.getLong(1),r.getLong(2),r.getLong(3),r.getString(4),r.getString(5),r.getBoolean(6),r.getObject(7,OffsetDateTime.class)),args.toArray());
    }
    public record Activity(String preview,OffsetDateTime time) { }
    public Activity activity(Connection c,long actor,long conversation,OffsetDateTime fallback) throws SQLException {
        // Truncate previews only, never the content returned by MESSAGE_LIST.
        var rows=query(c,"""
                SELECT preview,created_at FROM (
                SELECT left(CASE WHEN m.recalled_at IS NULL THEN m.content ELSE 'Tin nhắn đã được thu hồi' END,200) AS preview,m.created_at,m.id,0 AS kind
                """+VISIBLE+"""
                UNION ALL
                SELECT left(g.content,200),g.created_at,g.id,1 FROM group_events g
                JOIN conversation_members cm ON cm.conversation_id=g.conversation_id
                WHERE cm.user_id=? AND cm.left_at IS NULL AND g.conversation_id=?
                AND (cm.cleared_before IS NULL OR g.created_at>cm.cleared_before)
                ) activity ORDER BY created_at DESC,kind DESC,id DESC LIMIT 1
                """,r -> new Activity(r.getString(1),r.getObject(2,OffsetDateTime.class)),actor,conversation,actor,conversation);
        return rows.isEmpty()?new Activity("Chưa có tin nhắn",fallback):rows.get(0);
    }
    public List<Long> conversationIds(Connection c,long actor) throws SQLException {
        return query(c,"SELECT conversation_id FROM conversation_members WHERE user_id=? AND left_at IS NULL",r -> r.getLong(1),actor);
    }
}
