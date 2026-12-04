package vn.chat.server.dao.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.hibernate.Session;
import vn.chat.common.enums.AccountStatus;
import vn.chat.server.entity.AccountEntity;
import vn.chat.server.handler.auth.AccountJson;

import java.util.*;

/**
 * DAO PostgreSQL/Hibernate cho A01 (Quản lý người dùng: tìm, lọc, sắp xếp, bạn bè, lịch sử đăng nhập).
 * Tham số luôn được bind, phân trang nhỏ để đảm bảo mỗi frame TLS <= 8192 ký tự.
 * Phân công: [TV3].
 */
public final class AdminUserRepository {

    public static final int DEFAULT_PAGE_SIZE = 8;
    public static final int MAX_PAGE_SIZE = 15;

    public JsonObject searchUsers(Session session, String query, String field, AccountStatus status,
                                  String sort, int offset, int limit) {
        int safeOffset = Math.max(0, offset);
        int safeLimit = Math.max(1, Math.min(limit <= 0 ? DEFAULT_PAGE_SIZE : limit, MAX_PAGE_SIZE));

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        Map<String, Object> params = new LinkedHashMap<>();

        if (status != null) {
            where.append(" AND u.status = :status ");
            params.put("status", status.name());
        }
        if (query != null && !query.isBlank()) {
            String escaped = escapeLike(query.trim().toLowerCase(Locale.ROOT));
            String pattern = "%" + escaped + "%";
            params.put("q", pattern);
            String mode = field == null ? "ALL" : field.trim().toUpperCase(Locale.ROOT);
            switch (mode) {
                case "FULL_NAME" -> where.append(" AND lower(u.full_name) LIKE :q ESCAPE '\\' ");
                case "USERNAME" -> where.append(" AND lower(u.username) LIKE :q ESCAPE '\\' ");
                default -> where.append(
                        " AND (lower(u.full_name) LIKE :q ESCAPE '\\' OR lower(u.username) LIKE :q ESCAPE '\\' "
                                + "OR lower(u.email) LIKE :q ESCAPE '\\' OR lower(coalesce(u.address, '')) LIKE :q ESCAPE '\\') ");
            }
        }

        String orderBy = switch (sort == null ? "CREATED_DESC" : sort.trim().toUpperCase(Locale.ROOT)) {
            case "CREATED_ASC" -> " ORDER BY u.created_at ASC, u.id ASC ";
            case "NAME_ASC" -> " ORDER BY lower(u.full_name) ASC, u.id ASC ";
            case "NAME_DESC" -> " ORDER BY lower(u.full_name) DESC, u.id DESC ";
            case "USERNAME_ASC" -> " ORDER BY lower(u.username) ASC, u.id ASC ";
            default -> " ORDER BY u.created_at DESC, u.id DESC ";
        };

        var listQuery = session.createNativeQuery("SELECT u.* FROM users u " + where + orderBy, AccountEntity.class);
        params.forEach(listQuery::setParameter);
        List<AccountEntity> rows = listQuery.setFirstResult(safeOffset).setMaxResults(safeLimit + 1).getResultList();

        boolean hasMore = rows.size() > safeLimit;
        List<AccountEntity> page = hasMore ? rows.subList(0, safeLimit) : rows;

        var countQuery = session.createNativeQuery(
                "SELECT count(*), "
                        + "coalesce(sum(CASE WHEN u.status = 'ACTIVE' THEN 1 ELSE 0 END), 0), "
                        + "coalesce(sum(CASE WHEN u.status = 'LOCKED' THEN 1 ELSE 0 END), 0) "
                        + "FROM users u " + where,
                Object[].class);
        params.forEach(countQuery::setParameter);
        Object[] counts = countQuery.getSingleResult();

        JsonArray items = new JsonArray();
        for (AccountEntity entity : page) {
            items.add(AccountJson.user(entity));
        }

        JsonObject result = new JsonObject();
        result.add("users", items);
        result.addProperty("total", ((Number) counts[0]).longValue());
        result.addProperty("activeCount", ((Number) counts[1]).longValue());
        result.addProperty("lockedCount", ((Number) counts[2]).longValue());
        result.addProperty("offset", safeOffset);
        result.addProperty("nextOffset", hasMore ? safeOffset + safeLimit : -1);
        return result;
    }

    public long countActiveAdmins(Session session) {
        return ((Number) session.createNativeQuery(
                "SELECT count(*) FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE'", Object.class)
                .getSingleResult()).longValue();
    }

    public JsonObject userFriends(Session session, long userId, int offset, int limit) {
        int safeOffset = Math.max(0, offset);
        int safeLimit = Math.max(1, Math.min(limit <= 0 ? DEFAULT_PAGE_SIZE : limit, MAX_PAGE_SIZE));

        String condition = "u.id IN (SELECT CASE WHEN f.user1_id = :uid THEN f.user2_id ELSE f.user1_id END "
                + "FROM friendships f WHERE f.user1_id = :uid OR f.user2_id = :uid)";

        List<AccountEntity> rows = session.createNativeQuery(
                        "SELECT u.* FROM users u WHERE " + condition + " ORDER BY lower(u.full_name) ASC, u.id ASC",
                        AccountEntity.class)
                .setParameter("uid", userId)
                .setFirstResult(safeOffset)
                .setMaxResults(safeLimit + 1)
                .getResultList();

        boolean hasMore = rows.size() > safeLimit;
        List<AccountEntity> page = hasMore ? rows.subList(0, safeLimit) : rows;
        long total = ((Number) session.createNativeQuery(
                "SELECT count(*) FROM users u WHERE " + condition, Object.class)
                .setParameter("uid", userId)
                .getSingleResult()).longValue();

        JsonArray items = new JsonArray();
        for (AccountEntity entity : page) {
            items.add(AccountJson.user(entity));
        }

        JsonObject result = new JsonObject();
        result.add("friends", items);
        result.addProperty("total", total);
        result.addProperty("nextOffset", hasMore ? safeOffset + safeLimit : -1);
        return result;
    }

    public JsonObject userLoginHistory(Session session, long userId, int offset, int limit) {
        int safeOffset = Math.max(0, offset);
        int safeLimit = Math.max(1, Math.min(limit <= 0 ? 10 : limit, 20));

        List<Object[]> rows = session.createNativeQuery(
                        "SELECT h.id, h.user_id, h.username, h.full_name, h.ip_address, h.device_info, "
                                + "to_char(h.login_time AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD\"T\"HH24:MI:SS') "
                                + "FROM login_history h WHERE h.user_id = :uid "
                                + "ORDER BY h.login_time DESC, h.id DESC",
                        Object[].class)
                .setParameter("uid", userId)
                .setFirstResult(safeOffset)
                .setMaxResults(safeLimit + 1)
                .getResultList();

        boolean hasMore = rows.size() > safeLimit;
        List<Object[]> page = hasMore ? rows.subList(0, safeLimit) : rows;
        long total = ((Number) session.createNativeQuery(
                "SELECT count(*) FROM login_history WHERE user_id = :uid", Object.class)
                .setParameter("uid", userId)
                .getSingleResult()).longValue();

        JsonArray items = new JsonArray();
        for (Object[] r : page) {
            items.add(LoginHistoryRepository.toJson(r));
        }

        JsonObject result = new JsonObject();
        result.add("histories", items);
        result.addProperty("total", total);
        result.addProperty("nextOffset", hasMore ? safeOffset + safeLimit : -1);
        return result;
    }

    static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
