package vn.chat.server.dao.group;

import com.google.gson.JsonObject;
import java.sql.*;
import java.time.OffsetDateTime;
import java.util.*;

/** A03 metadata projections only; the service owns the transaction. */
public final class AdminGroupRepository {
    public List<JsonObject> groups(Connection c) throws SQLException {
        List<JsonObject> result = new ArrayList<>();
        try (var s = c.prepareStatement("""
                SELECT c.id,coalesce(c.name,''),c.created_at,c.is_encrypted,
                  count(m.id),count(m.id) FILTER (WHERE m.role='ADMIN')
                FROM conversations c LEFT JOIN conversation_members m
                  ON m.conversation_id=c.id AND m.left_at IS NULL
                WHERE c.type='GROUP' GROUP BY c.id ORDER BY c.id
                """); var rows = s.executeQuery()) {
            while (rows.next()) {
                var g = new JsonObject();
                g.addProperty("id", rows.getLong(1));g.addProperty("name", rows.getString(2));
                g.addProperty("createdAt", rows.getObject(3, OffsetDateTime.class).toString());
                g.addProperty("encrypted", rows.getBoolean(4));
                boolean epoch=rows.getBoolean(4)&&vn.chat.server.handler.group.EpochGroupService.isEpochGroup(c,rows.getLong(1));
                g.addProperty("cryptoMode",epoch?"GROUP_EPOCH_V1":rows.getBoolean(4)?"LEGACY_PLAINTEXT":"PLAINTEXT");
                g.addProperty("memberCount", rows.getLong(5));g.addProperty("adminCount", rows.getLong(6));
                result.add(g);
            }
        }
        return result;
    }
    public List<JsonObject> members(Connection c,long group) throws SQLException {
        List<JsonObject> result = new ArrayList<>();
        try (var s=c.prepareStatement("""
                SELECT u.id,coalesce(nullif(u.full_name,''),u.username),u.username,m.role,u.status
                FROM conversation_members m JOIN users u ON u.id=m.user_id
                WHERE m.conversation_id=? AND m.left_at IS NULL
                """)) {
            s.setLong(1,group);
            try(var rows=s.executeQuery()) {
                while(rows.next()) {
                    var m=new JsonObject();m.addProperty("id",rows.getLong(1));
                    m.addProperty("fullName",rows.getString(2));m.addProperty("username",rows.getString(3));
                    m.addProperty("role",rows.getString(4));m.addProperty("status",rows.getString(5));result.add(m);
                }
            }
        }
        return result;
    }
}
