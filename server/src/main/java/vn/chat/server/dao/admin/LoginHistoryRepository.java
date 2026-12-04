package vn.chat.server.dao.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.hibernate.Session;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * DAO PostgreSQL/Hibernate cho A02 (Nhật ký đăng nhập toàn hệ thống).
 * Đọc trực tiếp bảng login_history do LoginAudit (TV1) ghi khi đăng nhập thành công.
 * Phân công: [TV3].
 */
public final class LoginHistoryRepository {

    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 20;
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public JsonObject search(Session session, String query, LocalDate fromDate, LocalDate toDate,
                             String sort, int offset, int limit) {
        int safeOffset = Math.max(0, offset);
        int safeLimit = Math.max(1, Math.min(limit <= 0 ? DEFAULT_PAGE_SIZE : limit, MAX_PAGE_SIZE));

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        Map<String, Object> params = new LinkedHashMap<>();

        if (query != null && !query.isBlank()) {
            String pattern = "%" + AdminUserRepository.escapeLike(query.trim().toLowerCase(Locale.ROOT)) + "%";
            where.append(" AND (lower(h.username) LIKE :q ESCAPE '\\' "
                    + "OR lower(h.full_name) LIKE :q ESCAPE '\\' "
                    + "OR lower(h.ip_address) LIKE :q ESCAPE '\\' "
                    + "OR lower(h.device_info) LIKE :q ESCAPE '\\') ");
            params.put("q", pattern);
        }
        if (fromDate != null) {
            Instant fromInstant = fromDate.atStartOfDay(VN_ZONE).toInstant();
            where.append(" AND h.login_time >= :fromTime ");
            params.put("fromTime", fromInstant);
        }
        if (toDate != null) {
            Instant toExclusive = toDate.plusDays(1).atStartOfDay(VN_ZONE).toInstant();
            where.append(" AND h.login_time < :toTime ");
            params.put("toTime", toExclusive);
        }

        String orderBy = "TIME_ASC".equalsIgnoreCase(sort)
                ? " ORDER BY h.login_time ASC, h.id ASC "
                : " ORDER BY h.login_time DESC, h.id DESC ";

        var listQuery = session.createNativeQuery(
                "SELECT h.id, h.user_id, h.username, h.full_name, h.ip_address, h.device_info, "
                        + "to_char(h.login_time AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD\"T\"HH24:MI:SS') "
                        + "FROM login_history h " + where + orderBy,
                Object[].class);
        params.forEach(listQuery::setParameter);
        List<Object[]> rows = listQuery.setFirstResult(safeOffset).setMaxResults(safeLimit + 1).getResultList();

        boolean hasMore = rows.size() > safeLimit;
        List<Object[]> page = hasMore ? rows.subList(0, safeLimit) : rows;

        var countQuery = session.createNativeQuery("SELECT count(*) FROM login_history h " + where, Object.class);
        params.forEach(countQuery::setParameter);
        long total = ((Number) countQuery.getSingleResult()).longValue();

        JsonArray items = new JsonArray();
        for (Object[] row : page) {
            items.add(toJson(row));
        }

        JsonObject result = new JsonObject();
        result.add("histories", items);
        result.addProperty("total", total);
        result.addProperty("offset", safeOffset);
        result.addProperty("nextOffset", hasMore ? safeOffset + safeLimit : -1);
        return result;
    }

    static JsonObject toJson(Object[] row) {
        JsonObject item = new JsonObject();
        item.addProperty("id", ((Number) row[0]).longValue());
        item.addProperty("userId", ((Number) row[1]).longValue());
        item.addProperty("username", row[2] == null ? "" : row[2].toString());
        item.addProperty("fullName", row[3] == null ? "" : row[3].toString());
        item.addProperty("ipAddress", row[4] == null ? "" : row[4].toString());
        item.addProperty("deviceInfo", row[5] == null ? "" : row[5].toString());
        item.addProperty("loginTime", row[6] == null ? "" : row[6].toString());
        return item;
    }
}
