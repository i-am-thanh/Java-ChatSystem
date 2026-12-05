package vn.chat.server.dao.friend;

import vn.chat.server.config.HibernateUtil;
import java.util.List;

/** U05/U09: bạn bè và người cùng chat riêng còn tham gia; chặn hai chiều ẩn trạng thái. */
public final class PresenceRepository {
    public List<Long> recipients(long actor){
        return HibernateUtil.inTransaction(s->s.createNativeQuery("""
                SELECT u.id FROM users u
                WHERE u.id<>:actor AND u.status='ACTIVE' AND u.id IN (
                    SELECT CASE WHEN f.user1_id=:actor THEN f.user2_id ELSE f.user1_id END
                    FROM friendships f WHERE f.user1_id=:actor OR f.user2_id=:actor
                    UNION
                    SELECT peer.user_id FROM conversation_members mine
                    JOIN conversations c ON c.id=mine.conversation_id AND c.type='DIRECT'
                    JOIN conversation_members peer ON peer.conversation_id=c.id AND peer.left_at IS NULL
                    WHERE mine.user_id=:actor AND mine.left_at IS NULL
                ) AND NOT EXISTS (
                    SELECT 1 FROM blocks b WHERE
                    (b.blocker_id=:actor AND b.blocked_id=u.id) OR
                    (b.blocked_id=:actor AND b.blocker_id=u.id)
                ) ORDER BY u.id
                """,Long.class).setParameter("actor",actor).getResultList());
    }
}
