package vn.chat.user.dao;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.SpamReport;
import vn.chat.common.protocol.Commands;
import vn.chat.user.net.ClientRuntime;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * SpamReportDAO - Lưu báo cáo spam phía người dùng (USR-05.01).
 * Phân công: [TV3] Phụ trách chính. U12 gọi qua SpamReportBUS.
 *
 * V1 / unit test: đọc/ghi MockDatabase.
 * V2 (khi kết nối server): gọi lệnh {@code SPAM_REPORT_CREATE} qua {@link ClientRuntime}.
 */
public class SpamReportDAO {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final MockDatabase db = MockDatabase.getInstance();

    /** Đã có báo cáo PENDING của reporter đối với reportedUser chưa (chế độ mock). */
    public boolean existsPending(long reporterId, long reportedUserId) {
        return db.getSpamReports().stream().anyMatch(r ->
                r.getReporterId() == reporterId
                        && r.getReportedUserId() == reportedUserId
                        && r.getStatus() == SpamReportStatus.PENDING);
    }

    public SpamReport insert(long reporterId, long reportedUserId, Long messageId, String reason) {
        SpamReport report = new SpamReport(db.nextSpamReportId(), reporterId, reportedUserId,
                messageId, reason, SpamReportStatus.PENDING);
        db.getSpamReports().add(report);
        return report;
    }

    /** Chế độ server V2: gửi SPAM_REPORT_CREATE (reporterId lấy từ phiên trên server). */
    public SpamReport insertRemote(Object session, long reportedUserId, Long messageId, String reason) {
        JsonObject payload = new JsonObject();
        payload.addProperty("reportedUserId", reportedUserId);
        if (messageId != null) {
            payload.addProperty("messageId", messageId);
        }
        payload.addProperty("reason", reason);

        JsonObject response = ClientRuntime.callForSession(session, Commands.SPAM_REPORT_CREATE, payload);
        JsonObject item = response.getAsJsonObject("report");
        SpamReport report = new SpamReport();
        report.setId(longOrNull(item, "id"));
        report.setReporterId(longOrNull(item, "reporterId"));
        report.setReportedUserId(longOrNull(item, "reportedUserId"));
        report.setMessageId(longOrNull(item, "messageId"));
        report.setReason(stringOrNull(item, "reason"));
        String status = stringOrNull(item, "status");
        report.setStatus(status == null ? SpamReportStatus.PENDING : SpamReportStatus.valueOf(status));
        report.setReportedAt(parseDateTime(stringOrNull(item, "reportedAt")));
        return report;
    }

    private static Long longOrNull(JsonObject json, String key) {
        JsonElement el = json == null ? null : json.get(key);
        return el == null || el.isJsonNull() ? null : el.getAsLong();
    }

    private static String stringOrNull(JsonObject json, String key) {
        JsonElement el = json == null ? null : json.get(key);
        return el == null || el.isJsonNull() ? null : el.getAsString();
    }

    private static LocalDateTime parseDateTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.trim().replace(' ', 'T');
        if (s.endsWith("Z") || s.matches(".*[+-]\\d{2}(:?\\d{2})?$")) {
            if (s.matches(".*[+-]\\d{2}$")) {
                s = s + ":00";
            }
            return OffsetDateTime.parse(s).atZoneSameInstant(VN_ZONE).toLocalDateTime();
        }
        return LocalDateTime.parse(s);
    }
}
