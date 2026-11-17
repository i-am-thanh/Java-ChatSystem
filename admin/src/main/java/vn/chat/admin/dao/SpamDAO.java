package vn.chat.admin.dao;

import vn.chat.common.enums.AccountStatus;
import vn.chat.common.enums.SpamReportStatus;
import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.Message;
import vn.chat.common.model.SpamReport;
import vn.chat.common.model.User;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * SpamDAO - Truy xuất báo cáo spam, người dùng liên quan và tin nhắn đính kèm (A04).
 * V1 đọc/ghi MockDatabase; V2 chuyển các hàm này sang truy vấn PostgreSQL ở server.
 * Phân công: [TV3]
 */
public class SpamDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    /** Bản sao danh sách để tầng trên lọc/sắp xếp không ảnh hưởng dữ liệu gốc. */
    public List<SpamReport> findAllReports() {
        return new ArrayList<>(db.getSpamReports());
    }

    public Optional<SpamReport> findReportById(long reportId) {
        return db.getSpamReports().stream()
                .filter(r -> r.getId() != null && r.getId() == reportId)
                .findFirst();
    }

    public boolean updateReportStatus(long reportId, SpamReportStatus status) {
        Optional<SpamReport> report = findReportById(reportId);
        report.ifPresent(r -> r.setStatus(status));
        return report.isPresent();
    }

    public Optional<User> findUserById(long userId) {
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
        return db.getMessages().stream()
                .filter(m -> m.getId() != null && m.getId() == messageId)
                .findFirst();
    }

    public long countReportsAgainst(long userId) {
        return db.getSpamReports().stream()
                .filter(r -> Objects.equals(r.getReportedUserId(), userId))
                .count();
    }
}
