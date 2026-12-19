package vn.chat.server.dao.spam;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.hibernate.Session;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.UserRole;
import vn.chat.server.entity.AccountEntity;
import vn.chat.server.handler.auth.AccountJson;
import vn.chat.server.handler.auth.BusinessError;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * DAO PostgreSQL/Hibernate cho báo cáo spam phía User (U12 - USR-05.01) và Admin (A04 - ADM-04.01..05).
 * Khóa tài khoản spammer và đánh dấu RESOLVED chạy nguyên tử trong cùng 1 transaction (NFR-18).
 * Phân công: [TV3].
 */
public final class SpamRepository {

    public static final int DEFAULT_PAGE_SIZE = 8;
    public static final int MAX_PAGE_SIZE = 15;
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public JsonObject createReport(Session session, long reporterId, long reportedUserId, Long messageId, String reason) {
        if (reporterId == reportedUserId) {
            throw new BusinessError("INVALID_REQUEST", "Không thể tự báo cáo chính mình.");
        }
        AccountEntity reported = session.find(AccountEntity.class, reportedUserId);
        if (reported == null) {
            throw new BusinessError("NOT_FOUND", "Không tìm thấy người dùng bị báo cáo.");
        }
        if (messageId != null) {
            // Chỉ nhận tin nhắn trong cuộc trò chuyện mà người báo cáo đang là thành viên; tin không tồn tại
            // và tin ở cuộc trò chuyện khác trả cùng một lỗi để không lộ cuộc trò chuyện của người khác.
            Object sender = session.createNativeQuery(
                            "SELECT m.sender_id FROM messages m "
                                    + "JOIN conversation_members cm ON cm.conversation_id = m.conversation_id "
                                    + "AND cm.user_id = :rep AND cm.left_at IS NULL "
                                    + "WHERE m.id = :mid FOR SHARE OF cm",
                            Object.class)
                    .setParameter("rep", reporterId)
                    .setParameter("mid", messageId)
                    .uniqueResult();
            if (sender == null) {
                throw new BusinessError("NOT_FOUND", "Không tìm thấy tin nhắn đính kèm.");
            }
            if (((Number) sender).longValue() != reportedUserId) {
                throw new BusinessError("INVALID_REQUEST", "Tin nhắn đính kèm không phải của người bị báo cáo.");
            }
        }
        long existingPending = ((Number) session.createNativeQuery(
                "SELECT count(*) FROM spam_reports WHERE reporter_id = :rep AND reported_user_id = :target AND status = 'PENDING'",
                Object.class)
                .setParameter("rep", reporterId)
                .setParameter("target", reportedUserId)
                .getSingleResult()).longValue();
        if (existingPending > 0) {
            throw new BusinessError("CONFLICT", "Bạn đã báo cáo người dùng này và báo cáo đang chờ xử lý.");
        }

        Object[] inserted = session.createNativeQuery(
                        "INSERT INTO spam_reports (reporter_id, reported_user_id, message_id, reason, status) "
                                + "VALUES (:rep, :target, :mid, :reason, 'PENDING') "
                                + "RETURNING id, to_char(reported_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD\"T\"HH24:MI:SS')",
                        Object[].class)
                .setParameter("rep", reporterId)
                .setParameter("target", reportedUserId)
                .setParameter("mid", messageId)
                .setParameter("reason", reason)
                .getSingleResult();

        JsonObject report = new JsonObject();
        report.addProperty("id", ((Number) inserted[0]).longValue());
        report.addProperty("reporterId", reporterId);
        report.addProperty("reportedUserId", reportedUserId);
        if (messageId != null) {
            report.addProperty("messageId", messageId);
        }
        report.addProperty("reason", reason);
        report.addProperty("status", "PENDING");
        report.addProperty("reportedAt", inserted[1].toString());
        return report;
    }

    public JsonObject searchReports(Session session, String userField, String usernameKeyword,
                                    LocalDate fromDate, LocalDate toDate, String status, String sort,
                                    int offset, int limit) {
        int safeOffset = Math.max(0, offset);
        int safeLimit = Math.max(1, Math.min(limit <= 0 ? DEFAULT_PAGE_SIZE : limit, MAX_PAGE_SIZE));

        String baseJoin = " FROM spam_reports sr "
                + "JOIN users rep ON rep.id = sr.reporter_id "
                + "JOIN users tgt ON tgt.id = sr.reported_user_id ";

        StringBuilder baseWhere = new StringBuilder(" WHERE 1=1 ");
        Map<String, Object> params = new LinkedHashMap<>();

        if (usernameKeyword != null && !usernameKeyword.isBlank()) {
            String escaped = "%" + usernameKeyword.trim().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            params.put("kw", escaped);
            if ("REPORTER".equalsIgnoreCase(userField)) {
                baseWhere.append(" AND (lower(rep.username) LIKE :kw ESCAPE '\\' OR lower(rep.email) LIKE :kw ESCAPE '\\' OR lower(rep.full_name) LIKE :kw ESCAPE '\\') ");
            } else {
                baseWhere.append(" AND (lower(tgt.username) LIKE :kw ESCAPE '\\' OR lower(tgt.email) LIKE :kw ESCAPE '\\' OR lower(tgt.full_name) LIKE :kw ESCAPE '\\') ");
            }
        }
        if (fromDate != null) {
            Instant fromInstant = fromDate.atStartOfDay(VN_ZONE).toInstant();
            baseWhere.append(" AND sr.reported_at >= :fromTime ");
            params.put("fromTime", fromInstant);
        }
        if (toDate != null) {
            Instant toExclusive = toDate.plusDays(1).atStartOfDay(VN_ZONE).toInstant();
            baseWhere.append(" AND sr.reported_at < :toTime ");
            params.put("toTime", toExclusive);
        }

        // Đếm theo trạng thái trên tập đã lọc ngày/user (phục vụ 3 tab A04)
        var countQuery = session.createNativeQuery(
                "SELECT count(*), "
                        + "coalesce(sum(CASE WHEN sr.status = 'PENDING' THEN 1 ELSE 0 END), 0), "
                        + "coalesce(sum(CASE WHEN sr.status = 'RESOLVED' THEN 1 ELSE 0 END), 0) "
                        + baseJoin + baseWhere,
                Object[].class);
        params.forEach(countQuery::setParameter);
        Object[] counts = countQuery.getSingleResult();

        StringBuilder listWhere = new StringBuilder(baseWhere);
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            listWhere.append(" AND sr.status = :status ");
            params.put("status", status.trim().toUpperCase(Locale.ROOT));
        }

        String orderBy = switch (sort == null ? "NEWEST" : sort.trim().toUpperCase(Locale.ROOT)) {
            case "OLDEST" -> " ORDER BY sr.reported_at ASC, sr.id ASC ";
            case "REPORTED_AZ" -> " ORDER BY lower(tgt.username) ASC, sr.id DESC ";
            case "REPORTED_ZA" -> " ORDER BY lower(tgt.username) DESC, sr.id DESC ";
            case "REPORTER_AZ" -> " ORDER BY lower(rep.username) ASC, sr.id DESC ";
            case "REPORTER_ZA" -> " ORDER BY lower(rep.username) DESC, sr.id DESC ";
            default -> " ORDER BY sr.reported_at DESC, sr.id DESC ";
        };

        var listQuery = session.createNativeQuery(
                "SELECT sr.id, sr.reporter_id, rep.username, rep.full_name, "
                        + "sr.reported_user_id, tgt.username, tgt.full_name, tgt.status, "
                        + "sr.message_id, sr.reason, sr.status, "
                        + "to_char(sr.reported_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD\"T\"HH24:MI:SS') "
                        + ", rep.email, tgt.email " + baseJoin + listWhere + orderBy,
                Object[].class);
        params.forEach(listQuery::setParameter);
        List<Object[]> rows = listQuery.setFirstResult(safeOffset).setMaxResults(safeLimit + 1).getResultList();

        boolean hasMore = rows.size() > safeLimit;
        List<Object[]> page = hasMore ? rows.subList(0, safeLimit) : rows;

        JsonArray items = new JsonArray();
        for (Object[] r : page) {
            JsonObject item = new JsonObject();
            item.addProperty("id", ((Number) r[0]).longValue());
            item.addProperty("reporterId", ((Number) r[1]).longValue());
            item.addProperty("reporterUsername", r[2].toString());
            item.addProperty("reporterFullName", r[3].toString());
            item.addProperty("reportedUserId", ((Number) r[4]).longValue());
            item.addProperty("reportedUsername", r[5].toString());
            item.addProperty("reportedFullName", r[6].toString());
            item.addProperty("reportedUserStatus", r[7].toString());
            if (r[8] != null) {
                item.addProperty("messageId", ((Number) r[8]).longValue());
            }
            item.addProperty("reason", r[9].toString());
            item.addProperty("status", r[10].toString());
            item.addProperty("reportedAt", r[11].toString());
            item.addProperty("reporterEmail", r[12] == null ? null : r[12].toString());
            item.addProperty("reportedEmail", r[13] == null ? null : r[13].toString());
            items.add(item);
        }

        JsonObject result = new JsonObject();
        result.add("reports", items);
        result.addProperty("total", ((Number) counts[0]).longValue());
        result.addProperty("pendingCount", ((Number) counts[1]).longValue());
        result.addProperty("resolvedCount", ((Number) counts[2]).longValue());
        result.addProperty("offset", safeOffset);
        result.addProperty("nextOffset", hasMore ? safeOffset + safeLimit : -1);
        return result;
    }

    public JsonObject findDetail(Session session, long reportId) {
        Object[] row = session.createNativeQuery(
                        "SELECT sr.id, sr.reporter_id, sr.reported_user_id, sr.message_id, sr.reason, sr.status, "
                                + "to_char(sr.reported_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD\"T\"HH24:MI:SS'), "
                                + "m.content, "
                                + "to_char(m.created_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD\"T\"HH24:MI:SS'), "
                                + "m.sender_id, snd.username, snd.full_name "
                                + "FROM spam_reports sr "
                                + "LEFT JOIN messages m ON m.id = sr.message_id "
                                + "LEFT JOIN users snd ON snd.id = m.sender_id "
                                + "WHERE sr.id = :id",
                        Object[].class)
                .setParameter("id", reportId)
                .uniqueResult();
        if (row == null) {
            throw new BusinessError("NOT_FOUND", "Không tìm thấy báo cáo spam #" + reportId);
        }
        AccountEntity reporter = session.find(AccountEntity.class, ((Number) row[1]).longValue());
        AccountEntity reported = session.find(AccountEntity.class, ((Number) row[2]).longValue());

        JsonObject detail = new JsonObject();
        detail.addProperty("id", ((Number) row[0]).longValue());
        detail.addProperty("reason", row[4].toString());
        detail.addProperty("status", row[5].toString());
        detail.addProperty("reportedAt", row[6].toString());
        if (reporter != null) {
            detail.add("reporter", AccountJson.user(reporter));
        }
        if (reported != null) {
            detail.add("reportedUser", AccountJson.user(reported));
        }
        if (row[3] != null) {
            JsonObject msg = new JsonObject();
            msg.addProperty("id", ((Number) row[3]).longValue());
            msg.addProperty("content", row[7] == null ? "" : row[7].toString());
            msg.addProperty("createdAt", row[8] == null ? "" : row[8].toString());
            // Người gửi thật của tin nhắn (dữ liệu cũ có thể khác người bị báo cáo)
            if (row[9] != null) {
                msg.addProperty("senderId", ((Number) row[9]).longValue());
                msg.addProperty("senderUsername", row[10] == null ? "" : row[10].toString());
                msg.addProperty("senderFullName", row[11] == null ? "" : row[11].toString());
            }
            detail.add("evidenceMessage", msg);
        }
        return detail;
    }

    /** Khóa người bị báo cáo + đánh dấu báo cáo RESOLVED nguyên tử trong cùng 1 transaction. */
    public long lockReportedUser(Session session, long reportId, long adminId) {
        Object[] row = session.createNativeQuery(
                        "SELECT id, reported_user_id, status FROM spam_reports WHERE id = :id FOR UPDATE",
                        Object[].class)
                .setParameter("id", reportId)
                .uniqueResult();
        if (row == null) {
            throw new BusinessError("NOT_FOUND", "Không tìm thấy báo cáo spam #" + reportId);
        }
        if (!"PENDING".equals(row[2].toString())) {
            throw new BusinessError("CONFLICT", "Báo cáo này đã được xử lý trước đó.");
        }
        long targetId = ((Number) row[1]).longValue();
        if (targetId == adminId) {
            throw new BusinessError("FORBIDDEN", "Không thể tự khóa tài khoản quản trị đang đăng nhập.");
        }

        AccountEntity target = session.find(AccountEntity.class, targetId, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (target == null) {
            throw new BusinessError("NOT_FOUND", "Tài khoản bị báo cáo không còn tồn tại.");
        }
        if (target.role == UserRole.ADMIN) {
            throw new BusinessError("FORBIDDEN", "Không thể khóa tài khoản quản trị viên qua mục báo cáo spam.");
        }

        target.status = AccountStatus.LOCKED;
        target.online = false;
        target.updatedAt = Instant.now();

        session.createNativeMutationQuery(
                        "UPDATE spam_reports SET status = 'RESOLVED' WHERE id = :id")
                .setParameter("id", reportId)
                .executeUpdate();
        return targetId;
    }

    public void dismissReport(Session session, long reportId) {
        Object[] row = session.createNativeQuery(
                        "SELECT id, status FROM spam_reports WHERE id = :id FOR UPDATE",
                        Object[].class)
                .setParameter("id", reportId)
                .uniqueResult();
        if (row == null) {
            throw new BusinessError("NOT_FOUND", "Không tìm thấy báo cáo spam #" + reportId);
        }
        if (!"PENDING".equals(row[1].toString())) {
            throw new BusinessError("CONFLICT", "Báo cáo này đã được xử lý trước đó.");
        }
        session.createNativeMutationQuery("UPDATE spam_reports SET status = 'RESOLVED' WHERE id = :id")
                .setParameter("id", reportId)
                .executeUpdate();
    }
}
