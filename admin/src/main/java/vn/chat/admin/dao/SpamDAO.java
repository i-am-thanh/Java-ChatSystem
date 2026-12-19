package vn.chat.admin.dao;

import com.google.gson.JsonObject;
import vn.chat.admin.net.AdminRuntime;
import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Message;
import vn.chat.common.model.SpamReport;
import vn.chat.common.model.User;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SpamDAO - Truy xuất báo cáo spam, người dùng liên quan và tin nhắn đính kèm (A04).
 * V1 đọc/ghi MockDatabase; khi {@link AdminRuntime#enabled()} (V2) gọi ADMIN_SPAM_* trên server PostgreSQL.
 * Phân công: [TV3]
 */
public class SpamDAO {

    // Bộ nhớ đệm phía client cho chế độ server: người dùng và tin nhắn đi kèm các báo cáo vừa tải.
    private static final Map<Long, User> remoteUsers = new ConcurrentHashMap<>();
    private static final Map<Long, Message> remoteMessages = new ConcurrentHashMap<>();
    private static volatile List<SpamReport> remoteReports;

    private final MockDatabase db = MockDatabase.getInstance();

    public static boolean isRemote() {
        return AdminRuntime.enabled();
    }

    /** Bản sao danh sách để tầng trên lọc/sắp xếp không ảnh hưởng dữ liệu gốc. */
    public List<SpamReport> findAllReports() {
        if (isRemote()) {
            List<SpamReport> reports = new ArrayList<>();
            JsonObject payload = AdminRuntime.data("status", "ALL", "sort", "NEWEST");
            for (JsonObject item : AdminRuntime.allPages("ADMIN_SPAM_LIST", payload, "reports")) {
                SpamReport r = report(item.get("id").getAsLong(), item.get("reporterId").getAsLong(),
                        item.get("reportedUserId").getAsLong(), AdminRuntime.longOrNull(item, "messageId"),
                        AdminRuntime.text(item, "reason"), AdminRuntime.text(item, "status"), AdminRuntime.text(item, "reportedAt"));
                reports.add(r);
                remoteUsers.put(r.getReporterId(), partialUser(r.getReporterId(),
                        AdminRuntime.text(item, "reporterUsername"), AdminRuntime.text(item, "reporterFullName"),
                        AdminRuntime.text(item, "reporterEmail"), null));
                remoteUsers.put(r.getReportedUserId(), partialUser(r.getReportedUserId(),
                        AdminRuntime.text(item, "reportedUsername"), AdminRuntime.text(item, "reportedFullName"),
                        AdminRuntime.text(item, "reportedEmail"), AdminRuntime.text(item, "reportedUserStatus")));
            }
            remoteReports = reports;
            return new ArrayList<>(reports);
        }
        return new ArrayList<>(db.getSpamReports());
    }

    public Optional<SpamReport> findReportById(long reportId) {
        if (isRemote()) {
            JsonObject detail = AdminRuntime.call("ADMIN_SPAM_DETAIL", AdminRuntime.data("reportId", reportId))
                    .getAsJsonObject("detail");
            User reporter = AdminRuntime.toUser(detail.getAsJsonObject("reporter"));
            User reported = AdminRuntime.toUser(detail.getAsJsonObject("reportedUser"));
            if (reporter != null) remoteUsers.put(reporter.getId(), reporter);
            if (reported != null) remoteUsers.put(reported.getId(), reported);
            Long messageId = null;
            if (detail.has("evidenceMessage") && detail.get("evidenceMessage").isJsonObject()) {
                JsonObject m = detail.getAsJsonObject("evidenceMessage");
                Message msg = new Message();
                msg.setId(m.get("id").getAsLong());
                msg.setContent(AdminRuntime.text(m, "content"));
                msg.setCreatedAt(AdminRuntime.parseDateTime(AdminRuntime.text(m, "createdAt")));
                // Người gửi thật do server trả về; không mặc định là người bị báo cáo
                Long senderId = AdminRuntime.longOrNull(m, "senderId");
                msg.setSenderId(senderId);
                if (senderId != null) {
                    remoteUsers.putIfAbsent(senderId, partialUser(senderId, AdminRuntime.text(m, "senderUsername"),
                            AdminRuntime.text(m, "senderFullName"), null, null));
                }
                remoteMessages.put(msg.getId(), msg);
                messageId = msg.getId();
            }
            return Optional.of(report(detail.get("id").getAsLong(), reporter == null ? null : reporter.getId(),
                    reported == null ? null : reported.getId(), messageId, AdminRuntime.text(detail, "reason"),
                    AdminRuntime.text(detail, "status"), AdminRuntime.text(detail, "reportedAt")));
        }
        return db.getSpamReports().stream()
                .filter(r -> r.getId() != null && r.getId() == reportId)
                .findFirst();
    }

    public boolean updateReportStatus(long reportId, SpamReportStatus status) {
        Optional<SpamReport> report = findReportById(reportId);
        report.ifPresent(r -> r.setStatus(status));
        return report.isPresent();
    }

    /** Chế độ server: khóa người bị báo cáo và đóng báo cáo trong một giao dịch (ADMIN_SPAM_LOCK_USER). */
    public void lockReportedUserRemote(long reportId) {
        AdminRuntime.call("ADMIN_SPAM_LOCK_USER", AdminRuntime.data("reportId", reportId));
        AdminUserDAO.invalidateCache();
    }

    /** Chế độ server: bỏ qua báo cáo (ADMIN_SPAM_DISMISS). */
    public void dismissReportRemote(long reportId) {
        AdminRuntime.call("ADMIN_SPAM_DISMISS", AdminRuntime.data("reportId", reportId));
    }

    public Optional<User> findUserById(long userId) {
        if (isRemote()) {
            User cached = remoteUsers.get(userId);
            if (cached != null) {
                return Optional.of(cached);
            }
            Optional<User> fetched = new AdminUserDAO().findUserById(userId);
            fetched.ifPresent(u -> remoteUsers.put(userId, u));
            return fetched;
        }
        return db.getUsers().stream()
                .filter(u -> u.getId() != null && u.getId() == userId)
                .findFirst();
    }

    /** Khóa tài khoản: đặt LOCKED và cho offline để phiên hiện tại không còn hiển thị trực tuyến. */
    public boolean lockUser(long userId) {
        Optional<User> user = findUserById(userId);
        user.ifPresent(u -> {
            u.setStatus(AccountStatus.LOCKED);
            u.setOnline(false);
        });
        return user.isPresent();
    }

    public Optional<Message> findMessageById(long messageId) {
        if (isRemote()) {
            return Optional.ofNullable(remoteMessages.get(messageId));
        }
        return db.getMessages().stream()
                .filter(m -> m.getId() != null && m.getId() == messageId)
                .findFirst();
    }

    public long countReportsAgainst(long userId) {
        if (isRemote()) {
            List<SpamReport> reports = remoteReports != null ? remoteReports : findAllReports();
            return reports.stream().filter(r -> Objects.equals(r.getReportedUserId(), userId)).count();
        }
        return db.getSpamReports().stream()
                .filter(r -> Objects.equals(r.getReportedUserId(), userId))
                .count();
    }

    private static SpamReport report(long id, Long reporterId, Long reportedUserId, Long messageId,
                                     String reason, String status, String reportedAt) {
        SpamReport r = new SpamReport();
        r.setId(id);
        r.setReporterId(reporterId);
        r.setReportedUserId(reportedUserId);
        r.setMessageId(messageId);
        r.setReason(reason);
        r.setStatus(status == null ? SpamReportStatus.PENDING : SpamReportStatus.valueOf(status));
        r.setReportedAt(AdminRuntime.parseDateTime(reportedAt));
        return r;
    }

    private static User partialUser(long id, String username, String fullName, String email, String status) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setFullName(fullName);
        u.setEmail(email);
        if (status != null) {
            u.setStatus(AccountStatus.valueOf(status));
        }
        return u;
    }
}
