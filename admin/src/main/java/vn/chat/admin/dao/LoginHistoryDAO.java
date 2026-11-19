package vn.chat.admin.dao;

import vn.chat.common.mock.MockDatabase;
import vn.chat.common.model.LoginHistory;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Tầng truy xuất dữ liệu Lịch sử đăng nhập toàn hệ thống phía Admin (A02).
 * Phân công: [TV1] - Hỗ trợ hoàn thiện: [TV3]
 */
public class LoginHistoryDAO {

    private final MockDatabase db = MockDatabase.getInstance();

    public List<LoginHistory> findAll() {
        return new ArrayList<>(db.getLoginHistories());
    }

    public List<LoginHistory> findLoginHistories(Long userId, LocalDateTime from, LocalDateTime to) {
        return db.getLoginHistories().stream()
                .filter(lh -> userId == null || (lh.getUserId() != null && lh.getUserId().equals(userId)))
                .filter(lh -> from == null || (lh.getLoginTime() != null && !lh.getLoginTime().isBefore(from)))
                .filter(lh -> to == null || (lh.getLoginTime() != null && !lh.getLoginTime().isAfter(to)))
                .toList();
    }

    public synchronized boolean addLoginHistory(LoginHistory history) {
        if (history == null) return false;
        if (history.getId() == null) {
            history.setId(db.nextLoginHistoryId());
        }
        if (history.getLoginTime() == null) {
            history.setLoginTime(LocalDateTime.now());
        }
        return db.getLoginHistories().add(history);
    }
}
