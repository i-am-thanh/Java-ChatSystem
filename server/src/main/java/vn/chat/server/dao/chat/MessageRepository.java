package vn.chat.server.dao.chat;

import java.sql.*;
import java.time.OffsetDateTime;
import java.util.List;

/** Writes use the same connection/transaction as permission checks. */
public final class MessageRepository {
    public boolean lockConversation(Connection c, long id) throws SQLException {
        try (var s=c.prepareStatement("SELECT id FROM conversations WHERE id=? FOR UPDATE")) {
            s.setLong(1,id);try(var r=s.executeQuery()){return r.next();}
        }
    }
    public record Inserted(long id, OffsetDateTime createdAt) { }
    public Inserted insert(Connection c,long conversation,long sender,String content,List<Long> members) throws SQLException {
        Inserted message;
        try(var s=c.prepareStatement("INSERT INTO messages(conversation_id,sender_id,content,created_at) VALUES (?,?,?,greatest(clock_timestamp(),(SELECT max(cleared_before)+interval '1 microsecond' FROM conversation_members WHERE conversation_id=?))) RETURNING id,created_at")) {
            s.setLong(1,conversation);s.setLong(2,sender);s.setString(3,content);s.setLong(4,conversation);
            try(var r=s.executeQuery()){r.next();message=new Inserted(r.getLong(1),r.getObject(2,OffsetDateTime.class));}
        }
        try(var s=c.prepareStatement("INSERT INTO message_receipts(message_id,recipient_id) VALUES (?,?)")) {
            for(long member:members)if(member!=sender){s.setLong(1,message.id);s.setLong(2,member);s.addBatch();}
            s.executeBatch();
        }
        try(var s=c.prepareStatement("UPDATE conversations SET updated_at=greatest(updated_at,?) WHERE id=?")) {
            s.setObject(1,message.createdAt);s.setLong(2,conversation);s.executeUpdate();
        }
        return message;
    }
}
